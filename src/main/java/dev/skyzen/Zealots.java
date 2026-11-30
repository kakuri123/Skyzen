package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zealot tracker. Kills come from Hypixel's own numbers in the tab list, so bow, magic and any other kill counts:
 * the Bestiary widget (" Zealot 15: 1,234/2,500", " Zealot Bruiser 10: 52/100") and the Pity widget
 * (" Special Zealots: 312/400"). The Pity line keeps counting when your Zealot Bestiary is maxed.
 * Hypixel's pity: 400 combined Zealot and Zealot Bruiser kills guarantee a Special Zealot, and it resets when you get one.
 */
public final class Zealots {
	private static final Pattern BEST_ZEALOT = Pattern.compile("^\\s*Zealot (?:\\d+|[IVXLCDM]+): ([\\d,]+)/[\\d,.]+[kKmM]?\\s*$");
	private static final Pattern BEST_ZEALOT_MAX = Pattern.compile("^\\s*Zealot (?:\\d+|[IVXLCDM]+): MAX\\s*$");
	private static final Pattern BEST_BRUISER = Pattern.compile("^\\s*Zealot Bruiser (?:\\d+|[IVXLCDM]+): ([\\d,]+)/[\\d,.]+[kKmM]?\\s*$");
	private static final Pattern PITY = Pattern.compile("(?i)^\\s*Special Zealots?:?\\s*([\\d,]+)\\s*/\\s*([\\d,]+)");
	private static final Pattern PITY_PCT = Pattern.compile("(?i)^\\s*Special Zealots?:?\\s*([\\d.]+)%");
	private static final Pattern SPECIAL = Pattern.compile("^A special Zealot has spawned nearby!");
	/** Bestiary page "The End ➜ Zealot": the family total is in slot 4, Special Zealots in slot 22 (as Skyblocker reads it). */
	private static final Pattern BESTIARY_PAGE = Pattern.compile(".*➜\\s*Zealot\\s*$");
	private static final Pattern MENU_KILLS = Pattern.compile("Kills: ([\\d,]+)");
	private static final int TOTAL_SLOT = 4, SPECIAL_SLOT = 22;
	static final Set<String> DROPS = Set.of("ENDER_PEARL", "ENCHANTED_ENDER_PEARL", "ENCHANTED_END_STONE", "ENCHANTED_OBSIDIAN",
			"CRYSTAL_FRAGMENT", "ENCHANTED_EYE_OF_ENDER", "DYE_PEARLESCENT");
	/** Bigger jumps than this between two reads are a reconnect or a new widget, not kills. */
	private static final long MAX_STEP = 60;

	// what the tab list showed last time (-1: not shown)
	private static long lastZealot = -1, lastBruiser = -1, lastPity = -1;
	/** Kills seen this session by each source; the larger one is used, so a widget that updates late isn't counted twice. */
	private static long fromBestiary, fromPity, counted;
	static volatile int pity = -1;
	static volatile int pityMax = 400;
	static volatile boolean bestiarySeen, bestiaryMax, pitySeen;

	static long sessionKills, sessionEyes, sessionStart, lastKillAt;
	static double sessionDropCoins;
	private static int ticks;

	private Zealots() {
	}

	static boolean active() {
		return Hypixel.inEnd() || System.currentTimeMillis() - lastKillAt < 5 * 60_000;
	}

	/** Should the HUD box show right now? */
	static boolean visible() {
		return !Config.get().zealotOnlyInEnd || active();
	}

	// ---------- reading the tab list (once a second) ----------

	private static boolean dirty;

	static void tick() {
		if (++ticks % 20 != 0) return;
		read(Hypixel.tab);
		if (dirty && ticks % 600 == 0) {
			dirty = false;
			Config.save();
		}
	}

	static void read(List<String> lines) {
		long z = -1, b = -1;
		int p = -1, pMax = 400;
		boolean zMax = false;
		for (String line : lines) {
			Matcher m;
			if ((m = BEST_ZEALOT.matcher(line)).find()) z = parse(m.group(1));
			else if (BEST_ZEALOT_MAX.matcher(line).find()) zMax = true;
			else if ((m = BEST_BRUISER.matcher(line)).find()) b = parse(m.group(1));
			else if ((m = PITY.matcher(line)).find()) {
				p = (int) parse(m.group(1));
				pMax = (int) Math.max(1, parse(m.group(2)));
			} else if ((m = PITY_PCT.matcher(line)).find()) p = (int) Math.round(Double.parseDouble(m.group(1)) * 4);
		}
		bestiarySeen = z >= 0 || zMax || b >= 0;
		bestiaryMax = zMax && b < 0;
		pitySeen = p >= 0;
		if (z >= 0) {
			if (lastZealot >= 0 && z > lastZealot && z - lastZealot <= MAX_STEP) fromBestiary += z - lastZealot;
			lastZealot = z;
		}
		if (b >= 0) {
			if (lastBruiser >= 0 && b > lastBruiser && b - lastBruiser <= MAX_STEP) fromBestiary += b - lastBruiser;
			lastBruiser = b;
		}
		if (p >= 0) {
			if (lastPity >= 0) {
				if (p > lastPity && p - lastPity <= MAX_STEP) fromPity += p - lastPity;
				else if (p < lastPity && p <= MAX_STEP) fromPity += p + 1;   // reset by a Special Zealot: the kill that spawned it, plus kills since
			}
			lastPity = p;
			pity = p;
			pityMax = pMax;
		} else pity = -1;
		long total = Math.max(fromBestiary, fromPity);
		if (total > counted) {
			addKills(total - counted);
			counted = total;
		}
	}

	private static void addKills(long n) {
		Config.ZealotStats s = Config.get().zealots;
		long now = System.currentTimeMillis();
		s.kills += n;
		s.sinceEye += n;
		if (sessionKills == 0) sessionStart = now;
		sessionKills += n;
		lastKillAt = now;
		dirty = true;
	}

	// ---------- all-time totals from your Bestiary page ----------

	/** While "The End ➜ Zealot" is open in /bestiary: reads your all-time Zealot kills and Special Zealots. */
	static void readMenu(Minecraft mc) {
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		if (!BESTIARY_PAGE.matcher(Stonks.clean(screen.getTitle().getString())).matches()) return;
		long total = -1, special = -1, slot22 = -1;
		List<Slot> slots = screen.getMenu().slots;
		for (int i = 0; i < slots.size(); i++) {
			ItemStack st = slots.get(i).getItem();
			if (st.isEmpty()) continue;
			long k = -1;
			for (String line : Stonks.lore(st)) {
				Matcher m = MENU_KILLS.matcher(line);
				if (m.find()) {
					k = parse(m.group(1));
					break;
				}
			}
			if (k < 0) continue;
			if (Stonks.clean(st.getHoverName().getString()).contains("Special Zealot")) special = k;
			else if (i == TOTAL_SLOT) total = k;
			else if (i == SPECIAL_SLOT) slot22 = k;
		}
		if (special < 0) special = slot22;
		if (total < 0 && special < 0) return;
		Config.ZealotStats s = Config.get().zealots;
		boolean first = s.bestiaryKills < 0 && s.bestiaryEyes < 0;
		boolean changed = false;
		if (total >= 0 && lifeKills() != total) {
			s.bestiaryKills = total;
			s.killsAtRead = s.kills;
			changed = true;
		}
		if (special >= 0 && lifeEyes() != special) {
			s.bestiaryEyes = special;
			s.eyesAtRead = s.eyes;
			changed = true;
		}
		if (!changed) return;
		Config.save();
		if (first) Trackers.chat(Component.literal("[SZ] Loaded your Zealot totals from the Bestiary: " + Trackers.num(Math.max(0, lifeKills())) + " kills, "
				+ Trackers.num(Math.max(0, lifeEyes())) + " Special Zealots" + (lifeKills() > 0 && lifeEyes() > 0 ? " (1 every " + Trackers.num(Math.round(lifeKills() / (double) lifeEyes())) + " kills)" : "") + ".").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	/** All-time Zealot kills: your Bestiary page plus what's been counted since, or -1 if the page hasn't been opened. */
	static long lifeKills() {
		Config.ZealotStats s = Config.get().zealots;
		return s.bestiaryKills < 0 ? -1 : s.bestiaryKills + Math.max(0, s.kills - s.killsAtRead);
	}

	/** All-time Summoning Eyes (Special Zealots), the same way. */
	static long lifeEyes() {
		Config.ZealotStats s = Config.get().zealots;
		return s.bestiaryEyes < 0 ? -1 : s.bestiaryEyes + Math.max(0, s.eyes - s.eyesAtRead);
	}

	/** Average kills per eye: all time (all kills ÷ all eyes) or your last 50 eyes, from settings. 0 if there's nothing yet. */
	static long avgPerEye() {
		Config c = Config.get();
		Config.ZealotStats s = c.zealots;
		if (!c.zealotAvgAllTime) return average(s);
		long k = lifeKills(), e = lifeEyes();
		if (k >= 0 && e > 0) return Math.round(k / (double) e);
		return s.eyes > 0 ? Math.round(s.kills / (double) s.eyes) : 0;
	}

	// ---------- Special Zealots and drops ----------

	static void onChat(String msg) {
		if (!SPECIAL.matcher(msg).find()) return;
		Config c = Config.get();
		Config.ZealotStats s = c.zealots;
		long gap = s.sinceEye;
		s.eyes++;
		s.gaps.add(gap);
		while (s.gaps.size() > 50) s.gaps.remove(0);
		s.sinceEye = 0;
		sessionEyes++;
		lastKillAt = System.currentTimeMillis();
		Config.save();
		if (c.zealotAlert) {
			Catches.addEvent("zealot", "Special Zealot!", "Summoning Eye after " + Trackers.num(gap) + " kills", 5);
			Trackers.chat(Component.literal("[SZ] Special Zealot after " + Trackers.num(gap) + " kills").withStyle(ChatFormatting.LIGHT_PURPLE)
					.append(Component.literal(" · eye #" + Trackers.num(lifeEyes() > 0 ? lifeEyes() : s.eyes) + (avgPerEye() > 0 && (s.eyes > 1 || lifeEyes() > 1) ? ", average " + Trackers.num(avgPerEye()) + " kills" : "")).withStyle(ChatFormatting.GRAY)));
		}
	}

	static void onGain(String id, int n) {
		if (!DROPS.contains(id) || System.currentTimeMillis() - lastKillAt > 60_000) return;
		Config.ZealotStats s = Config.get().zealots;
		s.drops.merge(id, (long) n, Long::sum);
		Trackers.value(id, n, v -> {
			s.dropCoins += v;
			sessionDropCoins += v;
		});
	}

	static long average(Config.ZealotStats s) {
		if (s.gaps.isEmpty()) return 0;
		long sum = 0;
		for (long g : s.gaps) sum += g;
		return Math.round(sum / (double) s.gaps.size());
	}

	/** Kills toward the guaranteed Special Zealot: Hypixel's Pity number if it's in your tab list, else our own count. */
	static long pityNow() {
		return pity >= 0 ? pity : Math.min(Config.get().zealots.sinceEye, 400);
	}

	/** Which tab widgets the kills come from, for the settings window. */
	static String sourceText() {
		if (bestiarySeen && pitySeen) return bestiaryMax ? "Pity (Bestiary maxed)" : "Bestiary + Pity";
		if (bestiarySeen) return bestiaryMax ? "maxed: turn on Pity" : "Bestiary";
		if (pitySeen) return "Pity";
		return Hypixel.inEnd() ? "not found: /widget" : "go to the End";
	}

	static double eyeValue() {
		return Prices.price("SUMMONING_EYE");
	}

	// ---------- HUD ----------

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		Config c = Config.get();
		Config.ZealotStats s = c.zealots;
		out.add(new Stonks.Line("Zealots", Stonks.GOLD));
		if (preview && s.kills == 0) {
			out.add(new Stonks.Line("Kills 8,412 · session 655 (1.2k/h)", Stonks.WHITE));
			out.add(new Stonks.Line("Pity 312/400 " + bar(312, 400) + " 78%", Stonks.GOLD));
			out.add(new Stonks.Line("Eyes 27 · avg 306 kills · 312 since last", Stonks.WHITE));
			if (c.zealotTotals) out.add(new Stonks.Line("All time: 412 eyes · 126,340 kills", Stonks.AQUA));
			out.add(new Stonks.Line("Made +38.4M · 3.1M/h", Stonks.GREEN));
			return out;
		}
		long now = System.currentTimeMillis();
		// rates only once the session has run 5 minutes, so the first few kills don't show silly numbers
		boolean rates = sessionKills > 0 && now - sessionStart >= 5 * 60_000;
		String session = sessionKills > 0 ? " · session " + Trackers.num(sessionKills) + (rates ? " (" + shortNum(sessionKills / ((now - sessionStart) / 3_600_000.0)) + "/h)" : "") : "";
		out.add(new Stonks.Line("Kills " + Trackers.num(s.kills) + session, Stonks.WHITE));
		long p = pityNow();
		int max = pity >= 0 ? pityMax : 400;
		int pct = (int) Math.min(100, Math.round(p * 100.0 / max));
		out.add(new Stonks.Line((pity >= 0 ? "Pity " : "Pity ~") + p + "/" + max + " " + bar(p, max) + " " + pct + "%",
				pct >= 90 ? Stonks.GREEN : pct >= 75 ? Stonks.GOLD : Stonks.WHITE));
		long avg = avgPerEye();
		out.add(new Stonks.Line("Eyes " + Trackers.num(s.eyes) + (avg > 0 ? " · avg " + Trackers.num(avg) + " kills" : "") + " · " + Trackers.num(s.sinceEye) + " since last", Stonks.WHITE));
		if (c.zealotTotals) {
			if (lifeEyes() >= 0 || lifeKills() >= 0) out.add(new Stonks.Line("All time: " + (lifeEyes() >= 0 ? Trackers.num(lifeEyes()) + " eyes" : "")
					+ (lifeEyes() >= 0 && lifeKills() >= 0 ? " · " : "") + (lifeKills() >= 0 ? Trackers.num(lifeKills()) + " kills" : ""), Stonks.AQUA));
			else out.add(new Stonks.Line("All time: open /be → The End → Zealot", Stonks.GRAY));
		}
		if (c.zealotProfit) {
			double eye = eyeValue();
			double made = s.eyes * eye + s.dropCoins, sessionMade = sessionEyes * eye + sessionDropCoins;
			String rate = rates && sessionMade > 0 ? " · " + Trackers.perHour(sessionMade, now - sessionStart) + "/h" : "";
			out.add(new Stonks.Line(eye > 0 || s.dropCoins > 0 ? "Made +" + Flips.coins(made) + rate : "Made: prices loading…", eye > 0 ? Stonks.GREEN : Stonks.GRAY));
		}
		if (!bestiarySeen && !pitySeen) out.add(new Stonks.Line("Turn on Bestiary or Pity in /widget", Stonks.GRAY));
		else if (bestiaryMax && !pitySeen) out.add(new Stonks.Line("Bestiary maxed: turn on Pity in /widget", Stonks.GRAY));
		return out;
	}

	static String bar(long value, long max) {
		int filled = (int) Math.max(0, Math.min(10, Math.round(value * 10.0 / Math.max(1, max))));
		return "■".repeat(filled) + "□".repeat(10 - filled);
	}

	static String shortNum(double n) {
		if (n >= 1000) return String.format(java.util.Locale.ROOT, "%.1fk", n / 1000);
		return String.valueOf(Math.round(n));
	}

	// ---------- /sz zealot ----------

	static void showSummary(FabricClientCommandSource src) {
		Config.ZealotStats s = Config.get().zealots;
		src.sendFeedback(Component.literal("[SZ] Zealot tracker").withStyle(ChatFormatting.GOLD));
		for (Stonks.Line l : hudLines(false)) if (l.color() != Stonks.GOLD || !l.text().equals("Zealots")) src.sendFeedback(Component.literal("  " + l.text()).withStyle(ChatFormatting.WHITE));
		if (!s.gaps.isEmpty()) {
			List<Long> last = s.gaps.subList(Math.max(0, s.gaps.size() - 8), s.gaps.size());
			src.sendFeedback(Component.literal("  Kills per eye, newest last: " + String.join(", ", last.stream().map(Trackers::num).toList())).withStyle(ChatFormatting.GRAY));
		}
		if (!s.drops.isEmpty()) {
			StringBuilder sb = new StringBuilder("  Drops picked up: ");
			int i = 0;
			for (Map.Entry<String, Long> e : s.drops.entrySet()) sb.append(i++ > 0 ? ", " : "").append(Trackers.num(e.getValue())).append("× ").append(e.getKey());
			src.sendFeedback(Component.literal(sb.toString()).withStyle(ChatFormatting.GRAY));
		}
		src.sendFeedback(Component.literal("  Kills come from your Bestiary and Pity tab widgets (/widget), so bow and magic kills count. /sz zealot reset clears this session · /sz zealot clear confirm clears everything").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void resetSession() {
		sessionKills = sessionEyes = sessionStart = 0;
		sessionDropCoins = 0;
	}

	static void clearAll() {
		Config.get().zealots = new Config.ZealotStats();
		resetSession();
		Config.save();
	}

	private static long parse(String s) {
		try {
			return Long.parseLong(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
