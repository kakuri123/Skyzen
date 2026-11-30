package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Profit per skill, and overall. Counts what you collect: items that land in your inventory or sacks
 * (valued at bazaar or lowest BIN, like the other trackers), plus mob coins from kills.
 * Each gain goes to the skill you were training (XP in the last minute), otherwise to "Other".
 * When your compactor turns collected items into enchanted ones, the raw items it used are taken off again,
 * so nothing is counted twice. Session only: resets when you restart the game.
 */
public final class Profit {
	static final String OTHER = "Other";
	static final String SLAYER = "Slayer";
	/** "Moved 64 Enchanted Melon from your Sacks to your inventory." (/gfs, or sack buttons) */
	static final Pattern FROM_SACKS = Pattern.compile("^Moved ([\\d,]+) (.+?) from your Sacks to your inventory\\.?$");

	/** Coins and items for one skill (or overall). */
	static final class Bucket {
		double coins;
		double killCoins;
		final Map<String, Long> items = new LinkedHashMap<>();
		final Map<String, Double> itemCoins = new HashMap<>();
		long lastAt;
	}

	static final Map<String, Bucket> perSkill = new LinkedHashMap<>();
	static final Bucket overall = new Bucket();
	/** Items you put away from your inventory while a menu was open: count, and until when a sack message may still report them. */
	static final Map<String, long[]> stash = new HashMap<>();
	/** Items you took out of your sacks with /gfs that haven't shown up in your inventory yet: count, until when. */
	static final Map<String, long[]> fromSacks = new HashMap<>();
	/** Items that just showed up in your inventory: count, when (in case the /gfs message comes a moment later). */
	static final Map<String, long[]> justGained = new HashMap<>();
	/** Time spent earning (gaps longer than the skill pause time don't count). */
	static long activeMs, lastActivityAt;

	private Profit() {
	}

	static boolean enabled() {
		return Config.get().profitEnabled;
	}

	/** Earned anything in the last 5 minutes (keeps prices fresh, shows the box). */
	static boolean active() {
		return lastActivityAt > 0 && System.currentTimeMillis() - lastActivityAt < 5 * 60_000;
	}

	static boolean visible() {
		Config c = Config.get();
		if (!c.profitEnabled) return false;
		return !c.profitOnlyRecent || active();
	}

	/** Something earning happened (skill XP or an item): the clock for coins per hour runs. */
	static void touch() {
		long now = System.currentTimeMillis();
		if (lastActivityAt > 0 && now - lastActivityAt < Skills.idleMs()) activeMs += now - lastActivityAt;
		lastActivityAt = now;
	}

	/** The skill that gets the credit: the one you gained XP in during the last minute, else "Other". */
	static String owner() {
		String skill = OTHER;
		Skills.Skill s = Skills.active;
		if (s != null) {
			Skills.State st = Skills.states.get(s);
			if (st != null && System.currentTimeMillis() - st.lastGainAt < 60_000) skill = s.display;
		}
		if (Config.get().slayerProfit && SlayerTracker.inQuest(skill)) return SLAYER;
		return skill;
	}

	static Bucket bucket(String name) {
		return perSkill.computeIfAbsent(name, k -> new Bucket());
	}

	// ---------- what you collect ----------

	/** n of this item arrived (inventory or sacks). */
	static void gain(String id, int n) {
		if (!enabled() || id == null || id.isEmpty() || n <= 0) return;
		Bucket b = bucket(owner());
		touch();
		count(b, id, n);
		count(overall, id, n);
		Trackers.whenPriced(() -> {
			double v = Prices.price(id) * n;
			value(b, id, v);
			value(overall, id, v);
		});
	}

	/**
	 * You put n of this item away while a menu was open (sacks, a chest, selling). They still count as earned, but if a
	 * "[Sacks]" message reports them in the next 45 seconds, they aren't counted a second time.
	 */
	static void stashed(String id, int n) {
		if (!enabled() || n <= 0) return;
		long now = System.currentTimeMillis();
		stash.values().removeIf(v -> v[1] < now);
		long[] v = stash.computeIfAbsent(id, k -> new long[2]);
		v[0] += n;
		v[1] = now + 45_000;
	}

	/** Items taken out of your sacks aren't new, so they don't count. True if this was that message. */
	static boolean onChat(String clean) {
		if (!clean.startsWith("Moved ")) return false;
		Matcher m = FROM_SACKS.matcher(clean.strip());
		if (!m.matches()) return false;
		String id = Prices.idForName(m.group(2));
		if (id == null || !enabled()) return true;
		long n = Long.parseLong(m.group(1).replace(",", ""));
		long now = System.currentTimeMillis();
		long[] g = justGained.get(id);
		if (g != null && now - g[1] < 3000) {
			// already counted from your inventory: take it back off
			long k = Math.min(n, g[0]);
			g[0] -= k;
			n -= k;
			if (k > 0) loss(id, (int) k);
		}
		if (n > 0) {
			fromSacks.values().removeIf(v -> v[1] < now);
			long[] v = fromSacks.computeIfAbsent(id, x -> new long[2]);
			v[0] += n;
			v[1] = now + 5000;
		}
		return true;
	}

	/** n of this item showed up in your inventory (outside menus). */
	static void inventoryGain(String id, int n) {
		long now = System.currentTimeMillis();
		long[] v = fromSacks.get(id);
		if (v != null && v[1] >= now) {
			long k = Math.min(n, v[0]);
			v[0] -= k;
			n -= (int) k;
			if (v[0] <= 0) fromSacks.remove(id);
		}
		if (n <= 0) return;
		justGained.values().removeIf(g -> now - g[1] > 3000);
		long[] g = justGained.computeIfAbsent(id, x -> new long[2]);
		g[0] = (now - g[1] < 3000 ? g[0] : 0) + n;
		g[1] = now;
		gain(id, n);
	}

	/** Items reported by a "[Sacks]" message: new ones only, not ones you just put in from your inventory. */
	static void sackGain(String id, int n) {
		long[] v = stash.get(id);
		if (v != null && v[1] >= System.currentTimeMillis()) {
			long k = Math.min(n, v[0]);
			v[0] -= k;
			n -= (int) k;
			if (v[0] <= 0) stash.remove(id);
		}
		gain(id, n);
	}

	/**
	 * Your compactor used up n of this item (it left your inventory while something else turned up). Only items you
	 * collected this session come off, so the raw items aren't counted as well as the enchanted one.
	 */
	static void loss(String id, int n) {
		if (!enabled() || id == null || id.isEmpty() || n <= 0) return;
		long collected = overall.items.getOrDefault(id, 0L);
		if (collected <= 0) return;
		Bucket b = bucket(owner());
		if (b.items.getOrDefault(id, 0L) <= 0) {
			for (Bucket other : perSkill.values()) if (other.items.getOrDefault(id, 0L) > 0) {
				b = other;
				break;
			}
		}
		Bucket from = b;
		long k = Math.min(n, Math.min(collected, Math.max(0, from.items.getOrDefault(id, 0L))));
		if (k <= 0) return;
		count(from, id, -k);
		count(overall, id, -k);
		Trackers.whenPriced(() -> {
			double v = Prices.price(id) * k;
			value(from, id, -v);
			value(overall, id, -v);
		});
	}

	/** Purse went up. Small rises right after skill XP are coins from kills (Combat, sea creatures...). */
	static void onPurse(long delta) {
		Config c = Config.get();
		if (!c.profitEnabled || !c.profitKillCoins || delta <= 0 || delta > 50_000) return;
		Skills.Skill s = Skills.active;
		if (s == null) return;
		Skills.State st = Skills.states.get(s);
		if (st == null || System.currentTimeMillis() - st.lastGainAt > 5000) return;
		touch();
		Bucket b = bucket(s.display);
		b.coins += delta;
		b.killCoins += delta;
		b.lastAt = System.currentTimeMillis();
		overall.coins += delta;
		overall.killCoins += delta;
		overall.lastAt = b.lastAt;
	}

	private static void count(Bucket b, String id, long n) {
		long left = b.items.getOrDefault(id, 0L) + n;
		if (left <= 0) b.items.remove(id);
		else b.items.put(id, left);
		b.lastAt = System.currentTimeMillis();
	}

	private static void value(Bucket b, String id, double v) {
		b.coins += v;
		double left = b.itemCoins.getOrDefault(id, 0.0) + v;
		if (!b.items.containsKey(id) || left <= 0.5) b.itemCoins.remove(id);
		else b.itemCoins.put(id, left);
	}

	// ---------- numbers ----------

	/** Coins per hour for a skill (using the time you spent training it), or overall. -1 until there's a minute of data. */
	static double perHour(String skill) {
		if (skill == null) return activeMs < 60_000 ? -1 : overall.coins / (activeMs / 3_600_000.0);
		Bucket b = perSkill.get(skill);
		if (skill.equals(SLAYER)) {
			double h = SlayerTracker.sessionHours();
			return b == null || h < 1 / 60.0 ? -1 : b.coins / h;
		}
		Skills.Skill s = Skills.Skill.byName(skill);
		Skills.State st = s == null ? null : Skills.states.get(s);
		if (b == null || st == null || st.activeMs < 60_000) return -1;
		return b.coins / (st.activeMs / 3_600_000.0);
	}

	/** "+2.4M · 3.1M/h" (or "-120k") */
	static String line(double coins, double rate) {
		return (coins >= 0 ? "+" : "-") + Flips.coins(Math.abs(coins)) + (rate > 0 ? " · " + Flips.coins(rate) + "/h" : "");
	}

	static List<Map.Entry<String, Double>> topItems(Bucket b, int n) {
		List<Map.Entry<String, Double>> l = new ArrayList<>(b.itemCoins.entrySet());
		l.removeIf(e -> e.getValue() <= 0);
		l.sort(Map.Entry.<String, Double>comparingByValue().reversed());
		return l.subList(0, Math.min(n, l.size()));
	}

	/** The profit line for the skill box, or null if there's nothing for this skill yet. */
	static String skillLine(Skills.Skill s) {
		Bucket b = perSkill.get(s.display);
		if (!enabled() || !Config.get().profitInSkillBox || b == null || b.coins == 0) return null;
		return line(b.coins, perHour(s.display)) + " coins";
	}

	// ---------- the overall profit box ----------

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Profit", Stonks.GOLD));
		if (preview && overall.coins == 0 && overall.items.isEmpty()) {
			out.add(new Stonks.Line("Total +12.4M · 4.1M/h", Stonks.GREEN));
			out.add(new Stonks.Line("Farming +8.1M · 3.2M/h", Stonks.WHITE));
			out.add(new Stonks.Line("Combat +4.3M · 1.9M/h", Stonks.WHITE));
			out.add(new Stonks.Line("Enchanted Melon ×412  5.2M", Stonks.GRAY));
			out.add(new Stonks.Line("Coins from kills  1.1M", Stonks.GRAY));
			return out;
		}
		if (overall.coins == 0 && overall.items.isEmpty()) {
			out.add(new Stonks.Line("Nothing collected yet", Stonks.GRAY));
			return out;
		}
		out.add(new Stonks.Line("Total " + line(overall.coins, perHour(null)), overall.coins >= 0 ? Stonks.GREEN : Stonks.RED));
		List<Map.Entry<String, Bucket>> skills = new ArrayList<>(perSkill.entrySet());
		skills.removeIf(e -> e.getValue().coins == 0);
		skills.sort(Comparator.comparingDouble((Map.Entry<String, Bucket> e) -> e.getValue().coins).reversed());
		for (Map.Entry<String, Bucket> e : skills.subList(0, Math.min(5, skills.size())))
			out.add(new Stonks.Line(e.getKey() + " " + line(e.getValue().coins, e.getKey().equals(OTHER) ? -1 : perHour(e.getKey())), Stonks.WHITE));
		for (Map.Entry<String, Double> e : topItems(overall, 3))
			out.add(new Stonks.Line(Gamble.pretty(e.getKey()) + " ×" + Trackers.num(overall.items.getOrDefault(e.getKey(), 0L)) + "  " + Flips.coins(e.getValue()), Stonks.GRAY));
		if (overall.killCoins > 0) out.add(new Stonks.Line("Coins from kills  " + Flips.coins(overall.killCoins), Stonks.GRAY));
		return out;
	}

	// ---------- /sz profit ----------

	static void showSummary(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("[SZ] Profit (this session)").withStyle(ChatFormatting.GOLD));
		if (overall.coins == 0 && overall.items.isEmpty()) {
			src.sendFeedback(Component.literal("  Nothing collected yet. Items you pick up or that go into sacks while training a skill count here.").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("  Total: ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal(line(overall.coins, perHour(null))).withStyle(overall.coins >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
		List<Map.Entry<String, Bucket>> skills = new ArrayList<>(perSkill.entrySet());
		skills.removeIf(e -> e.getValue().coins == 0);
		skills.sort(Comparator.comparingDouble((Map.Entry<String, Bucket> e) -> e.getValue().coins).reversed());
		for (Map.Entry<String, Bucket> e : skills) {
			Bucket b = e.getValue();
			StringBuilder top = new StringBuilder();
			for (Map.Entry<String, Double> it : topItems(b, 3))
				top.append(top.length() > 0 ? ", " : "").append(Gamble.pretty(it.getKey())).append(" ×").append(Trackers.num(b.items.getOrDefault(it.getKey(), 0L))).append(" (").append(Flips.coins(it.getValue())).append(")");
			if (b.killCoins > 0) top.append(top.length() > 0 ? ", " : "").append("kill coins ").append(Flips.coins(b.killCoins));
			src.sendFeedback(Component.literal("  " + e.getKey() + ": ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(line(b.coins, e.getKey().equals(OTHER) ? -1 : perHour(e.getKey()))).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(top.length() > 0 ? "  " + top : "").withStyle(ChatFormatting.GRAY)));
		}
		src.sendFeedback(Component.literal("  Items are valued at the bazaar (" + ("insta".equals(Config.get().trackPriceMode) ? "instant sell" : "sell offer")
				+ ") or lowest BIN. Coins per hour only count time you're earning. /sz profit reset starts again.").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void reset() {
		perSkill.clear();
		Bucket o = overall;
		o.coins = o.killCoins = 0;
		o.items.clear();
		o.itemCoins.clear();
		activeMs = lastActivityAt = 0;
		stash.clear();
		fromSacks.clear();
		justGained.clear();
	}

	static String sessionText() {
		if (overall.coins == 0 && overall.items.isEmpty()) return "nothing yet";
		return line(overall.coins, perHour(null));
	}
}
