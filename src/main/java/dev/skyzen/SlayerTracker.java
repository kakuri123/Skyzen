package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer tracker for every slayer (Revenant, Tarantula, Sven, Voidgloom, Blaze, Riftstalker): finds your boss by its
 * "Spawned by: you" tag, shows its health, phase and time left in a HUD box, and times each boss from spawn to kill with
 * a personal best per boss and tier. Also counts bosses per hour, slayer XP per hour and your RNG meter.
 * Message texts are Hypixel's, as matched by Skyblocker and SkyHanni and seen in a recorded fight.
 */
public final class SlayerTracker {
	static final Pattern QUEST_BOSS = Pattern.compile("\\b(Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend|Bloodfiend)(?:\\s+(V|IV|III|II|I))?\\b");
	static final Pattern XP_LINE = Pattern.compile("^(Wolf|Zombie|Spider|Enderman|Blaze|Vampire) Slayer LVL (\\d) - (?:Next LVL in ([\\d,]+) XP!|LVL MAXED OUT!)$");
	static final Pattern RNG_LINE = Pattern.compile("^RNG Meter - ([\\d,]+) Stored XP$");
	static final Pattern MINIBOSS = Pattern.compile("^(?:SLAYER )?MINI-?BOSS!? (?:(?:An?|The) )?(.+?) (?:has )?spawned!$");
	/** "36.1M/40M❤" or "1.2M❤" (the number right before the heart). */
	static final Pattern HP = Pattern.compile("([\\d.,]+[kKMB]?)(?:/([\\d.,]+[kKMB]?))?\\s*❤");
	static final Pattern CLOCK = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b");
	/** Sidebar while you grind for a spawn: "(1,820/2,400) Combat XP". */
	static final Pattern QUEST_XP = Pattern.compile("\\(([\\d,.]+[kKM]?)/([\\d,.]+[kKM]?)\\) Combat XP");
	/** The boss's own name tag: "[Lv487] ☠ Packmaster Soul 36.1M/40M❤" or "☠ Sven Packmaster 1.2M❤". */
	static final Pattern BOSS_NAME = Pattern.compile("☠\\s*(.+?)\\s+[\\d.,]+[kKMB]?(?:/[\\d.,]+[kKMB]?)?\\s*❤");

	// ---------- the quest ----------
	/** From the sidebar ("Sven Packmaster IV") when Hypixel shows it. */
	static String questBoss = "", questTier = "";
	static boolean questActive;
	static long questStartAt;
	/** This quest's boss already counted (Hypixel sends both "NICE! SLAYER BOSS SLAIN!" and "SLAYER QUEST COMPLETE!"). */
	private static boolean killedThisQuest, xpCounted;

	// ---------- your boss ----------
	static long spawnAt;
	static int bossTagId = -1;
	static String bossName = "";
	static double hp, maxHp;
	/** Extra words on the boss's timer tag ("Vulnerable (5s) Protected (80%)"), and the time left ("03:30"). */
	static String status = "", timeLeft = "";
	private static long bossSeenAt;

	// ---------- this session ----------
	static int kills, fails, timed;
	static long sessionStart, lastKillAt, lastKillMs, lastSpawnMs, killMsTotal, questMsTotal;
	static double xp;
	static long rng = -1;
	private static int lastNextLvl = -1;
	static String lastXpType = "";
	private static int ticks;
	/** The clock (tests swap it to play a recorded fight back at its real pace). */
	static java.util.function.LongSupplier clock = System::currentTimeMillis;

	static long now() {
		return clock.getAsLong();
	}

	private SlayerTracker() {
	}

	static boolean visible() {
		Config c = Config.get();
		if (!c.slayerBox.enabled) return false;
		long now = now();
		if (spawnAt > 0 || (lastKillAt > 0 && now - lastKillAt < 5 * 60_000)) return true;
		// a quest that's on but nothing's happened for 10 minutes (you went off to do something else): hide it
		return questActive && now - Math.max(questStartAt, lastKillAt) < 10 * 60_000;
	}

	/** Doing slayer right now (for the profit tracker's Slayer bucket): fighting your boss, just killed it, or killing
	 * mobs (Combat XP) with a quest on. Farming with a quest left running doesn't count. */
	static boolean inQuest(String skillNow) {
		if (spawnAt > 0 || (lastKillAt > 0 && now() - lastKillAt < 60_000)) return true;
		return questActive && "Combat".equals(skillNow);
	}

	static double sessionHours() {
		return sessionStart <= 0 ? 0 : (now() - sessionStart) / 3_600_000.0;
	}

	/** "Sven Packmaster V" from the sidebar, else the name on the boss ("Packmaster Soul"). */
	static String label() {
		if (!questBoss.isEmpty()) return questBoss + (questTier.isEmpty() ? "" : " " + questTier);
		return bossName.isEmpty() ? "Slayer boss" : bossName;
	}

	// ---------- chat ----------

	/** Every chat line (clean text). Returns true if it was a slayer message. */
	static boolean onChat(String raw) {
		String msg = raw.strip();
		long now = now();
		switch (msg) {
			case "SLAYER QUEST STARTED!" -> {
				startQuest(now);
				return true;
			}
			case "NICE! SLAYER BOSS SLAIN!", "SLAYER QUEST COMPLETE!", "YOU COCOONED YOUR SLAYER BOSS" -> {
				if (!killedThisQuest) killed(now);
				if (msg.equals("SLAYER QUEST COMPLETE!")) questActive = false;
				return true;
			}
			case "SLAYER QUEST FAILED!", "Your Slayer Quest has been cancelled!" -> {
				if (msg.startsWith("SLAYER")) fails++;
				questActive = false;
				killedThisQuest = true;   // this quest is over (stops the sidebar switching it back on)
				BossPace.reset();
				BossPace.clearQuest();
				clearBoss();
				return true;
			}
			default -> {
			}
		}
		if (msg.startsWith("SLAYER BOSS!") && msg.contains("spawned")) {   // "SLAYER BOSS! The ☠ Packmaster Soul spawned!"
			if (spawnAt == 0 && !killedThisQuest) spawned(now, "");
			return true;
		}
		Matcher m = XP_LINE.matcher(msg);
		if (m.matches()) {
			if (m.group(3) != null) {
				int next = Integer.parseInt(m.group(3).replace(",", ""));
				if (lastNextLvl > next && m.group(1).equals(lastXpType)) addXp(lastNextLvl - next);
				lastNextLvl = next;
			} else lastNextLvl = -1;
			lastXpType = m.group(1);
			return true;
		}
		m = RNG_LINE.matcher(msg);
		if (m.matches()) {
			long v = Long.parseLong(m.group(1).replace(",", ""));
			// when your level is maxed the RNG meter is the only place the XP shows
			if (rng >= 0 && v > rng && v - rng < 100_000 && !xpCounted) addXp(v - rng);
			rng = v;
			String key = RngMeter.bossKey(lastXpType);
			RngMeter.onMeter(key.isEmpty() ? RngMeter.current() : key, v);
			return true;
		}
		m = MINIBOSS.matcher(msg);
		if (m.matches()) {
			Config c = Config.get();
			if (c.slayerMinibossAlert) alert("MINI-BOSS", m.group(1), 0xFFFFAA00);
			return true;
		}
		return false;
	}

	private static void addXp(double n) {
		xp += n;
		xpCounted = true;
	}

	private static void startQuest(long now) {
		BossPace.clearQuest();
		BossPace.reset();
		questActive = true;
		questStartAt = now;
		killedThisQuest = false;
		xpCounted = false;
		clearBoss();
		if (sessionStart == 0) sessionStart = now;
	}

	private static void spawned(long now, String name) {
		spawnAt = now;
		bossSeenAt = now;
		if (!name.isEmpty()) bossName = name;
		if (sessionStart == 0) sessionStart = now;
		lastSpawnMs = questStartAt > 0 ? now - questStartAt : 0;
		Config c = Config.get();
		if (c.slayerSpawnAlert) alert("BOSS SPAWNED", label(), 0xFFFF5555);
	}

	private static void killed(long now) {
		killedThisQuest = true;
		lastKillAt = now;
		kills++;
		RngMeter.onKill(RngMeter.current());
		BossPace.clearQuest();
		if (spawnAt <= 0) {   // missed the spawn (joined mid-fight): count it, but no time
			BossPace.reset();
			clearBoss();
			return;
		}
		long ms = now - spawnAt;
		timed++;
		lastKillMs = ms;
		killMsTotal += ms;
		if (questStartAt > 0) questMsTotal += now - questStartAt;
		Config c = Config.get();
		String key = label();
		Long pb = c.slayerPbs.get(key);
		boolean newPb = pb == null || ms < pb;
		if (newPb) c.slayerPbs.put(key, ms);
		c.slayerKills.merge(key, 1L, Long::sum);
		if (newPb && pb != null) Trophies.unlock("slayer_pb");
		BossPace.onKill(key, ms, newPb);
		Config.save();
		if (c.slayerKillChat) {
			MutableComponent line = Component.literal("[SZ] ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(key + " down in ").withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(time(ms)).withStyle(ChatFormatting.AQUA));
			if (lastSpawnMs > 0) line.append(Component.literal(" · spawned after " + time(lastSpawnMs)).withStyle(ChatFormatting.GRAY));
			if (newPb && pb != null) line.append(Component.literal(" · NEW PB! (was " + time(pb) + ")").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			else if (pb != null) line.append(Component.literal(" · PB " + time(pb)).withStyle(ChatFormatting.GRAY));
			if (!BossPace.lastFight.isEmpty()) line.append(Component.literal("  " + BossPace.graph(BossPace.lastFight, 16)).withStyle(ChatFormatting.DARK_AQUA));
			Trackers.chat(line);
		}
		if (c.slayerPartyChat) {
			String text = key + " killed in " + time(ms) + (newPb && pb != null ? " (new PB!)" : pb != null ? " (PB " + time(pb) + ")" : "");
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> {
				if (mc.player != null) mc.player.connection.sendCommand("pc " + text);
			});
		}
		clearBoss();
	}

	private static void clearBoss() {
		spawnAt = 0;
		bossTagId = -1;
		bossName = "";
		hp = maxHp = 0;
		status = timeLeft = "";
	}

	private static void alert(String title, String detail, int colour) {
		Catches.showTitle(title, detail, colour, 2200);
		Config c = Config.get();
		if (c.slayerSound >= 0) {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> Fishing.playAlert(c.slayerSound));
		}
	}

	// ---------- every tick ----------

	static void tick(Minecraft mc) {
		if (++ticks % 5 != 0 || mc.player == null || mc.level == null) return;
		readSidebar();
		findBoss(mc);
	}

	private static void readSidebar() {
		boolean found = false;
		for (String l : Hypixel.sidebar) {
			Matcher m = QUEST_BOSS.matcher(l);
			if (m.find()) {
				questBoss = m.group(1);
				questTier = m.group(2) == null ? "" : m.group(2);
				found = true;
			}
			Matcher q = QUEST_XP.matcher(l);
			if (q.find() && spawnAt == 0) BossPace.questProgress(num(q.group(1)), num(q.group(2)), now());
		}
		if (found && !questActive && !killedThisQuest) {
			// a quest from before Skyzen was watching (or Hypixel doesn't say "STARTED" this time)
			questActive = true;
			if (sessionStart == 0) sessionStart = now();
		}
	}

	/** Your boss: the "☠ name 1.2M❤" tag next to your "Spawned by: you" (or "you's SLAYER BOSS") tag. */
	static void findBoss(Minecraft mc) {
		String me = mc.player.getName().getString();
		if (me.isEmpty()) return;
		String meLow = me.toLowerCase(Locale.ROOT);
		var box = mc.player.getBoundingBox().inflate(40);
		List<ArmorStand> owners = new ArrayList<>(), named = new ArrayList<>();
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, box)) {
			if (s.getCustomName() == null) continue;
			String t = Stonks.clean(s.getCustomName().getString());
			String low = t.toLowerCase(Locale.ROOT);
			if (low.contains(meLow) && (low.startsWith("spawned by") || low.endsWith("'s slayer boss"))) owners.add(s);
			else named.add(s);
		}
		// T5 bosses bring helpers that carry your tag too (Sven's four wolves), so the boss is the one with the most health
		ArmorStand boss = null, bossOwner = null;
		double bestHp = -2;
		for (ArmorStand o : owners) {
			for (ArmorStand s : named) {
				if (!near(s, o)) continue;
				String t = Stonks.clean(s.getCustomName().getString());
				if (!t.contains("❤") || !(t.contains("☠") || QUEST_BOSS.matcher(t).find())) continue;
				Matcher hm = HP.matcher(t);
				double h = -1;
				if (hm.find()) h = num(hm.group(2) != null ? hm.group(2) : hm.group(1));
				if (QUEST_BOSS.matcher(t).find()) h += 1e15;   // the boss's own name always wins
				if (h > bestHp) {
					bestHp = h;
					boss = s;
					bossOwner = o;
				}
			}
		}
		ArmorStand timer = null;
		double td = Double.MAX_VALUE;
		if (bossOwner != null) for (ArmorStand s : named) {
			if (s == boss || !near(s, bossOwner)) continue;
			String t = Stonks.clean(s.getCustomName().getString());
			double d = Math.abs(s.getY() - bossOwner.getY());
			if (!t.contains("❤") && CLOCK.matcher(t).find() && d < td) {
				td = d;
				timer = s;
			}
		}
		long now = now();
		if (boss == null) {
			// gone for a few seconds with no kill message (you left, died, or it despawned): stop the fight clock
			if (spawnAt > 0 && now - bossSeenAt > 8000) clearBoss();
			return;
		}
		String t = Stonks.clean(boss.getCustomName().getString());
		Matcher nm = BOSS_NAME.matcher(t);
		String name = nm.find() ? nm.group(1).replaceAll("^\\[Lv\\d+]\\s*", "").trim() : bossName;
		if (spawnAt == 0 && !killedThisQuest) spawned(now, name);
		bossSeenAt = now;
		bossTagId = boss.getId();
		if (!name.isEmpty()) bossName = name;
		Matcher hm = HP.matcher(t);
		if (hm.find()) {
			double cur = num(hm.group(1));
			double max = hm.group(2) != null ? num(hm.group(2)) : 0;
			if (cur >= 0) {
				hp = cur;
				maxHp = max > 0 ? max : Math.max(maxHp, cur);
				BossPace.sample(spawnAt, now, hp, maxHp);
			}
		}
		if (timer != null) {
			String tt = Stonks.clean(timer.getCustomName().getString());
			Matcher cm = CLOCK.matcher(tt);
			if (cm.find()) {
				timeLeft = cm.group();
				status = tt.replace(cm.group(), "").replaceAll("\\s{2,}", " ").trim();
			}
		} else {
			timeLeft = "";
			status = "";
		}
	}

	/** Two name tags of the same mob (stacked right above each other). */
	private static boolean near(ArmorStand a, ArmorStand b) {
		double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
		return dx * dx + dz * dz <= 0.8 * 0.8 && Math.abs(a.getY() - b.getY()) <= 2.2;
	}

	// ---------- HUD ----------

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		if (preview && !questActive && spawnAt == 0 && kills == 0) {
			out.add(new Stonks.Line("Slayer · Sven Packmaster V", Stonks.GOLD));
			out.add(new Stonks.Line("Packmaster Soul  36.1M/40M", Stonks.WHITE));
			out.add(new Stonks.Line(Skills.bar(90) + " 90%", Stonks.GREEN));
			out.add(new Stonks.Line("Vulnerable (5s) Protected (80%)", Stonks.AQUA));
			out.add(new Stonks.Line("Fight 0:38 · 03:30 left", Stonks.GRAY));
			out.add(new Stonks.Line("Possessed: Ranger Wolf", Stonks.RED));
			out.add(new Stonks.Line("DPS 1.2M · dead in ~30s", Stonks.WHITE));
			out.add(new Stonks.Line("1.4s ahead of your PB", Stonks.GREEN));
			out.add(new Stonks.Line("Bosses 12 · 24/h", Stonks.WHITE));
			out.add(new Stonks.Line("Avg 1m 10s · PB 38.2s", Stonks.WHITE));
			out.add(new Stonks.Line("XP 18,000 · 36k/h", Stonks.WHITE));
			out.add(new Stonks.Line("RNG Overflux Capacitor 42% · 476 left", 0xFFFF55FF));
			out.add(new Stonks.Line("  0.0078% (1 in 12.9k)/boss · 4.7% early", 0xFFDD88EE));
			return out;
		}
		long now = now();
		out.add(new Stonks.Line("Slayer · " + label(), Stonks.GOLD));
		if (spawnAt > 0) {
			if (!bossName.isEmpty() || hp > 0)
				out.add(new Stonks.Line((bossName.isEmpty() ? "Boss" : bossName) + "  " + Skills.xp(hp) + (maxHp > 0 ? "/" + Skills.xp(maxHp) : ""), Stonks.WHITE));
			if (maxHp > 0) {
				double pct = Math.max(0, Math.min(100, hp * 100 / maxHp));
				out.add(new Stonks.Line(Skills.bar(pct) + " " + Math.round(pct) + "%", pct > 50 ? Stonks.GREEN : pct > 20 ? Stonks.GOLD : Stonks.RED));
			}
			if (!status.isEmpty()) out.add(new Stonks.Line(status, Stonks.AQUA));
			out.add(new Stonks.Line("Fight " + clock(now - spawnAt) + (timeLeft.isEmpty() ? "" : " · " + timeLeft + " left"), Stonks.GRAY));
			if (!Slayer.possessed.isEmpty()) out.add(new Stonks.Line("Possessed: " + Slayer.possessed, Stonks.RED));
			Config c = Config.get();
			if (c.slayerPaceOn) {
				double dps = BossPace.dps(), left = BossPace.secondsLeft(hp);
				if (dps > 0) out.add(new Stonks.Line("DPS " + Skills.xp(dps) + (left >= 0 ? " · dead in ~" + Math.round(left) + "s" : ""), Stonks.WHITE));
				long pace = BossPace.pace(label(), spawnAt, now, hp, maxHp);
				if (pace != Long.MIN_VALUE) out.add(new Stonks.Line(BossPace.paceText(pace), pace <= 0 ? Stonks.GREEN : Stonks.RED));
			}
		} else if (questActive && questStartAt > 0) {
			double in = BossPace.spawnIn(now);
			out.add(new Stonks.Line("Spawning… " + clock(now - questStartAt) + (in >= 0 ? " · boss in ~" + Math.round(in) + "s" : "")
					+ (BossPace.questNeed > 0 ? " (" + Math.round(BossPace.questHave * 100 / BossPace.questNeed) + "%)" : ""), Stonks.GRAY));
		}
		if (spawnAt == 0 && !BossPace.lastFight.isEmpty() && now - lastKillAt < 10 * 60_000)
			out.add(new Stonks.Line("Last " + BossPace.graph(BossPace.lastFight, 14) + " " + time(BossPace.lastFightMs), Stonks.AQUA));
		if (kills > 0 || fails > 0) {
			double h = sessionHours();
			out.add(new Stonks.Line("Bosses " + kills + (h > 1 / 60.0 ? " · " + Math.round(kills / h) + "/h" : "") + (fails > 0 ? " · " + fails + " failed" : ""), Stonks.WHITE));
		}
		Long pb = Config.get().slayerPbs.get(label());
		int timed = timedKills();
		List<String> times = new ArrayList<>();
		if (timed > 0) times.add("Avg " + time(killMsTotal / timed));
		if (pb != null) times.add("PB " + time(pb));
		if (!times.isEmpty()) out.add(new Stonks.Line(String.join(" · ", times), Stonks.WHITE));
		if (xp > 0) out.add(new Stonks.Line("XP " + Trackers.num(Math.round(xp)) + (sessionHours() > 1 / 60.0 ? " · " + Skills.xp(xp / sessionHours()) + "/h" : ""), Stonks.WHITE));
		List<Stonks.Line> odds = RngMeter.hudLines();
		if (!odds.isEmpty()) out.addAll(odds);
		else if (rng >= 0) out.add(new Stonks.Line("RNG meter " + Trackers.num(rng) + " XP", 0xFFFF55FF));
		return out;
	}

	private static int timedKills() {
		return timed;
	}

	/** "36.1M" → 36,100,000; -1 if it isn't a number. */
	static double num(String s) {
		double v = Stonks.parseCoins(s);
		return Double.isNaN(v) ? -1 : v;
	}

	/** 38.2s, 1m 10s */
	static String time(long ms) {
		if (ms < 60_000) return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
		long s = ms / 1000;
		return (s / 60) + "m " + (s % 60) + "s";
	}

	/** 0:38, 12:04 */
	static String clock(long ms) {
		long s = Math.max(0, ms / 1000);
		return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
	}

	// ---------- /sz slayer ----------

	static void showSummary(FabricClientCommandSource src) {
		Config c = Config.get();
		src.sendFeedback(Component.literal("[SZ] Slayer · " + (questActive ? "quest on: " + label() : "no quest on")).withStyle(ChatFormatting.GOLD));
		if (spawnAt > 0) src.sendFeedback(Component.literal("  Fighting " + (bossName.isEmpty() ? "your boss" : bossName) + " for " + clock(now() - spawnAt)
				+ (maxHp > 0 ? " · " + Skills.xp(hp) + "/" + Skills.xp(maxHp) + " HP" : "")).withStyle(ChatFormatting.RED));
		double h = sessionHours();
		src.sendFeedback(Component.literal("  This session: " + kills + " boss" + (kills == 1 ? "" : "es") + (h > 1 / 60.0 ? " (" + Math.round(kills / h) + "/h)" : "")
				+ (fails > 0 ? ", " + fails + " failed" : "") + (xp > 0 ? " · " + Trackers.num(Math.round(xp)) + " XP" : "")).withStyle(ChatFormatting.YELLOW));
		int timed = timedKills();
		if (timed > 0) src.sendFeedback(Component.literal("  Average kill " + time(killMsTotal / timed) + (questMsTotal > 0 ? " · average per boss (spawn included) " + time(questMsTotal / timed) : "")).withStyle(ChatFormatting.GRAY));
		if (rng >= 0) src.sendFeedback(Component.literal("  RNG meter: " + Trackers.num(rng) + " stored XP").withStyle(ChatFormatting.LIGHT_PURPLE));
		if (!c.slayerPbs.isEmpty()) {
			src.sendFeedback(Component.literal("  Personal bests (spawn to kill):").withStyle(ChatFormatting.GOLD));
			for (Map.Entry<String, Long> e : c.slayerPbs.entrySet())
				src.sendFeedback(Component.literal("    " + e.getKey() + ": " + time(e.getValue()) + " · " + Trackers.num(c.slayerKills.getOrDefault(e.getKey(), 0L)) + " killed").withStyle(ChatFormatting.GRAY));
		}
		src.sendFeedback(Component.literal("  /sz slayer reset starts the session again · /sz slayer pbs clear forgets your bests").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void resetSession() {
		kills = fails = timed = 0;
		sessionStart = lastKillAt = lastKillMs = lastSpawnMs = killMsTotal = questMsTotal = 0;
		xp = 0;
		if (questActive) sessionStart = now();
	}

	static void clearPbs() {
		Config c = Config.get();
		c.slayerPbs.clear();
		c.slayerKills.clear();
		Config.save();
	}

	static String sessionText() {
		if (kills == 0) return questActive ? "Quest on, no kills yet" : "No bosses yet";
		int timed = timedKills();
		return kills + " boss" + (kills == 1 ? "" : "es") + (timed > 0 ? " · avg " + time(killMsTotal / timed) : "");
	}

	static String pbText() {
		Long pb = Config.get().slayerPbs.get(label());
		if (pb != null) return label() + " " + time(pb);
		return Config.get().slayerPbs.isEmpty() ? "None yet" : Config.get().slayerPbs.size() + " bosses timed";
	}

	/** For tests. */
	static void resetForTest() {
		questBoss = questTier = "";
		questActive = false;
		questStartAt = 0;
		killedThisQuest = xpCounted = false;
		clearBoss();
		resetSession();
		rng = -1;
		lastNextLvl = -1;
		lastXpType = "";
	}
}
