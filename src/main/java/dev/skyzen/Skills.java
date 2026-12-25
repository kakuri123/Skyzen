package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Skill XP tracker for every skill. Reads Hypixel's own numbers:
 * the action bar ("+6.3 Foraging (24/750)" or "+1.1 Mining (48.39%)") for each XP gain, and
 * the Skills tab widget (" Farming 35: 12.4%", " Combat 49: 7,678/4M", " Farming 60: MAX") for your level.
 * Works out XP per hour (paused while you're not gaining XP), progress, and how long until the next level.
 */
public final class Skills {
	public enum Skill {
		FARMING("Farming", 60), MINING("Mining", 60), COMBAT("Combat", 60), FORAGING("Foraging", 57), FISHING("Fishing", 50),
		ENCHANTING("Enchanting", 60), ALCHEMY("Alchemy", 50), TAMING("Taming", 60), CARPENTRY("Carpentry", 50), HUNTING("Hunting", 50),
		RUNECRAFTING("Runecrafting", 25), SOCIAL("Social", 25);

		final String display;
		final int max;

		Skill(String display, int max) {
			this.display = display;
			this.max = max;
		}

		/** XP needed for each level: table[i] takes you from level i to i+1. */
		long[] table() {
			return this == RUNECRAFTING ? RUNECRAFTING_XP : this == SOCIAL ? SOCIAL_XP : XP;
		}

		static Skill byName(String name) {
			for (Skill s : values()) if (s.display.equalsIgnoreCase(name)) return s;
			return null;
		}
	}

	// from the NEU repo (constants/leveling.json)
	static final long[] XP = {50, 125, 200, 300, 500, 750, 1000, 1500, 2000, 3500, 5000, 7500, 10000, 15000, 20000, 30000, 50000, 75000, 100000,
			200000, 300000, 400000, 500000, 600000, 700000, 800000, 900000, 1000000, 1100000, 1200000, 1300000, 1400000, 1500000, 1600000, 1700000,
			1800000, 1900000, 2000000, 2100000, 2200000, 2300000, 2400000, 2500000, 2600000, 2750000, 2900000, 3100000, 3400000, 3700000, 4000000,
			4300000, 4600000, 4900000, 5200000, 5500000, 5800000, 6100000, 6400000, 6700000, 7000000};
	static final long[] RUNECRAFTING_XP = {50, 100, 125, 160, 200, 250, 315, 400, 500, 625, 785, 1000, 1250, 1600, 2000, 2465, 3125, 4000, 5000, 6200,
			7800, 9800, 12200, 15300, 19050};
	static final long[] SOCIAL_XP = {50, 100, 150, 250, 500, 750, 1000, 1250, 1500, 2000, 2500, 3000, 3750, 4500, 6000, 8000, 10000, 12500, 15000,
			20000, 25000, 30000, 35000, 40000, 50000};

	// "+6.3 Foraging (24/750)"   "+207.2 Hunting (5,183,244/0)" when maxed
	private static final Pattern GAIN_NUM = Pattern.compile("\\+([\\d.,]+) (\\w+) \\(([\\d.,]+)/([\\d,.]+[kKmMbB]?)\\)");
	// "+1.1 Mining (48.39%)"
	private static final Pattern GAIN_PCT = Pattern.compile("\\+([\\d.,]+) (\\w+) \\(([\\d.,]+)%\\)");
	// tab list
	private static final Pattern TAB_PCT = Pattern.compile("^\\s?(\\w+)(?: (\\d+))?: ([0-9.]+)%");
	private static final Pattern TAB_MAX = Pattern.compile("^\\s?(\\w+) (\\d+): MAX");
	private static final Pattern TAB_NUM = Pattern.compile("^\\s?(\\w+)(?: (\\d+))?: ([0-9,.]+)/([\\d,.]+[kKmMbB]?)");
	/** Settings choices for "Pause after". */
	public static final String[] IDLE_CHOICES = {"30 s", "1 min", "2 min", "5 min"};
	static final int[] IDLE_SECONDS = {30, 60, 120, 300};

	/** What's known about one skill this session. */
	static final class State {
		int level = -1;
		/** Progress into the current level. needed == 0 means the skill is maxed. -1: not seen yet. */
		double current = -1, needed = -1;
		double percent = -1;
		double sessionXp;
		/** Time spent actually gaining XP (gaps longer than the pause time don't count). */
		long activeMs, lastGainAt;
		String lastText = "";
		long lastTextAt;
		int levelsGained;
	}

	static final Map<Skill, State> states = new EnumMap<>(Skill.class);
	static Skill active;
	private static int ticks;

	private Skills() {
	}

	static State state(Skill s) {
		return states.computeIfAbsent(s, k -> new State());
	}

	static long idleMs() {
		return IDLE_SECONDS[Math.floorMod(Config.get().skillIdle, IDLE_SECONDS.length)] * 1000L;
	}

	// ---------- action bar ----------

	/** The action bar text (Hypixel sends it as an overlay message). Parts are separated by several spaces. */
	static void onActionBar(String text) {
		if (text == null || !text.contains("+")) return;
		for (String part : text.split(" {2,}")) {
			String p = part.strip();
			Matcher m;
			if ((m = GAIN_NUM.matcher(p)).find()) {
				Skill s = Skill.byName(m.group(2));
				if (s != null) gainNumbers(s, num(m.group(1)), num(m.group(3)), num(m.group(4)));
			} else if ((m = GAIN_PCT.matcher(p)).find()) {
				Skill s = Skill.byName(m.group(2));
				if (s != null) gainPercent(s, num(m.group(1)), num(m.group(3)), p);
			}
		}
	}

	/** "(current/needed)": the XP gained is the change in current (Hypixel repeats the same text for a few seconds). */
	static void gainNumbers(Skill s, double plus, double cur, double need) {
		State st = state(s);
		double gained;
		boolean levelled = false;
		if (st.current < 0 || st.needed < 0) gained = plus;            // first time this session
		else if (need == st.needed) gained = cur - st.current;         // same level
		else if (st.needed > 0 && need > st.needed) {                  // the XP needed went up: you levelled up
			gained = (st.needed - st.current) + cur;
			levelled = true;
		} else gained = plus;
		if (gained < 0 || gained > Math.max(1000, plus * 100)) gained = plus;   // switched profile or something odd
		st.current = cur;
		st.needed = need;
		st.percent = need > 0 ? Math.min(100, cur * 100 / need) : 100;
		if (levelled) levelUp(s, st);
		if (st.level < 0 && need > 0) st.level = levelFromNeeded(s, need);
		if (gained > 0) add(s, st, gained);
	}

	/** "(48.39%)": only the "+X" is known, so the same text twice in a row is the same gain shown again. */
	static void gainPercent(Skill s, double plus, double pct, String raw) {
		State st = state(s);
		long now = System.currentTimeMillis();
		if (raw.equals(st.lastText) && now - st.lastTextAt < 4000) {
			st.lastTextAt = now;
			return;
		}
		st.lastText = raw;
		st.lastTextAt = now;
		if (st.percent >= 0 && pct + 50 < st.percent) levelUp(s, st);  // went from 99% back to a low number
		st.percent = pct;
		long[] t = s.table();
		if (st.level >= 0 && st.level < t.length) {
			st.needed = t[st.level];
			st.current = pct / 100 * st.needed;
		}
		add(s, st, plus);
	}

	private static void add(Skill s, State st, double gained) {
		long now = System.currentTimeMillis();
		if (st.lastGainAt > 0 && now - st.lastGainAt < idleMs()) st.activeMs += now - st.lastGainAt;
		st.lastGainAt = now;
		st.sessionXp += gained;
		active = s;
		Profit.touch();
	}

	private static void levelUp(Skill s, State st) {
		if (st.level >= 0) st.level++;
		st.levelsGained++;
		Trophies.unlock("level_up");
		if (!Config.get().skillLevelAlert) return;
		String title = s.display + (st.level > 0 ? " " + st.level : "") + "!";
		Catches.addEvent("skill", title, "Skill level up", 3);
		Catches.showTitle(title, "Skill level up", 0xFF55FFFF, 3000);
		net.minecraft.client.Minecraft.getInstance().execute(() -> Fishing.playAlert(Fishing.soundIndex("Level up")));
	}

	/** The level whose next step needs this much XP (needed may be rounded, like "75k" or "4M"). */
	static int levelFromNeeded(Skill s, double need) {
		long[] t = s.table();
		int best = -1;
		for (int i = 0; i < t.length; i++) {
			if (Math.abs(t[i] - need) <= Math.max(1, t[i] * 0.005)) {
				if (best >= 0) return -1;   // more than one fits: don't guess
				best = i;
			}
		}
		return best;
	}

	// ---------- tab list (once a second): your levels ----------

	static void tick() {
		if (++ticks % 20 != 0) return;
		readTab(Hypixel.tab);
	}

	static void readTab(List<String> lines) {
		for (String line : lines) {
			Matcher m;
			if ((m = TAB_MAX.matcher(line)).find()) {
				Skill s = Skill.byName(m.group(1));
				if (s == null) continue;
				State st = state(s);
				st.level = Integer.parseInt(m.group(2));
				st.percent = 100;
				if (st.needed < 0) st.needed = 0;
			} else if ((m = TAB_NUM.matcher(line)).find()) {
				Skill s = Skill.byName(m.group(1));
				if (s == null || m.group(2) == null) continue;
				State st = state(s);
				st.level = Integer.parseInt(m.group(2));
				if (st.current < 0) {
					st.current = num(m.group(3));
					st.needed = num(m.group(4));
					st.percent = st.needed > 0 ? Math.min(100, st.current * 100 / st.needed) : 100;
				}
			} else if ((m = TAB_PCT.matcher(line)).find()) {
				Skill s = Skill.byName(m.group(1));
				if (s == null || m.group(2) == null) continue;
				State st = state(s);
				st.level = Integer.parseInt(m.group(2));
				if (st.percent < 0) st.percent = Double.parseDouble(m.group(3));
			}
		}
	}

	// ---------- numbers ----------

	/** XP per hour while gaining XP, or -1 until there's a minute of data. */
	static double perHour(State st) {
		if (st.activeMs < 60_000) return -1;
		return st.sessionXp / (st.activeMs / 3_600_000.0);
	}

	/** Milliseconds until the next level at the current rate, or -1 if unknown. */
	static long toNextLevel(State st) {
		double rate = perHour(st);
		if (rate <= 0 || st.needed <= 0 || st.current < 0) return -1;
		return Math.round((st.needed - st.current) / rate * 3_600_000.0);
	}

	static boolean paused(State st) {
		return st.lastGainAt > 0 && System.currentTimeMillis() - st.lastGainAt > idleMs();
	}

	static boolean visible() {
		Config c = Config.get();
		if (!c.skillOnlyRecent) return true;
		long now = System.currentTimeMillis();
		for (State st : states.values()) if (st.lastGainAt > 0 && now - st.lastGainAt < 5 * 60_000) return true;
		return false;
	}

	// ---------- HUD ----------

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		Config c = Config.get();
		if (preview && active == null) {
			if (c.skillAllMode) {
				out.add(new Stonks.Line("Skills", Stonks.GOLD));
				out.add(new Stonks.Line("Farming 54  61%  1.84M/h", Stonks.WHITE));
				out.add(new Stonks.Line("Foraging 41  12%  210k/h", Stonks.GRAY));
			} else {
				out.add(new Stonks.Line("Farming 54", Stonks.GOLD));
				out.add(new Stonks.Line(bar(61.2) + " 61.2% · 2.45M/4M", Stonks.WHITE));
				out.add(new Stonks.Line("1.84M XP/h · +2.3M this session", Stonks.GREEN));
				out.add(new Stonks.Line("Level 55 in 51m", Stonks.AQUA));
				if (c.profitInSkillBox) out.add(new Stonks.Line("+4.2M · 3.4M/h coins", Stonks.GOLD));
			}
			return out;
		}
		if (c.skillAllMode) {
			out.add(new Stonks.Line("Skills", Stonks.GOLD));
			List<Map.Entry<Skill, State>> list = new ArrayList<>(states.entrySet());
			list.removeIf(e -> e.getValue().sessionXp <= 0);
			list.sort(Comparator.comparingLong((Map.Entry<Skill, State> e) -> e.getValue().lastGainAt).reversed());
			for (Map.Entry<Skill, State> e : list) {
				State st = e.getValue();
				double rate = perHour(st);
				String pct = st.needed == 0 ? "MAX" : st.percent >= 0 ? Math.round(st.percent) + "%" : "";
				Profit.Bucket pb = Config.get().profitEnabled && Config.get().profitInSkillBox ? Profit.perSkill.get(e.getKey().display) : null;
				out.add(new Stonks.Line(e.getKey().display + (st.level >= 0 ? " " + st.level : "") + "  " + pct + "  "
						+ (rate > 0 ? xp(rate) + "/h" : "+" + xp(st.sessionXp)) + (pb != null && pb.coins != 0 ? "  " + Profit.line(pb.coins, -1) + " coins" : ""),
						paused(st) ? Stonks.GRAY : e.getKey() == active ? Stonks.WHITE : Stonks.GRAY));
			}
			if (out.size() == 1) out.add(new Stonks.Line("Gain some skill XP to start", Stonks.GRAY));
			return out;
		}
		if (active == null) {
			out.add(new Stonks.Line("Skills", Stonks.GOLD));
			out.add(new Stonks.Line("Gain some skill XP to start", Stonks.GRAY));
			return out;
		}
		State st = state(active);
		out.add(new Stonks.Line(active.display + (st.level >= 0 ? " " + st.level : ""), Stonks.GOLD));
		if (st.needed == 0) out.add(new Stonks.Line("Maxed", Stonks.GREEN));
		else if (st.current >= 0 && st.needed > 0)
			out.add(new Stonks.Line(bar(st.percent) + " " + String.format(Locale.ROOT, "%.1f", st.percent) + "% · " + xp(st.current) + "/" + xp(st.needed), Stonks.WHITE));
		else if (st.percent >= 0) out.add(new Stonks.Line(bar(st.percent) + " " + String.format(Locale.ROOT, "%.1f", st.percent) + "%", Stonks.WHITE));
		double rate = perHour(st);
		boolean paused = paused(st);
		out.add(new Stonks.Line((rate > 0 ? xp(rate) + " XP/h" : "Working out XP/h…") + " · +" + xp(st.sessionXp) + " this session" + (paused ? " (paused)" : ""),
				paused ? Stonks.GRAY : Stonks.GREEN));
		long eta = toNextLevel(st);
		if (st.needed != 0 && st.level >= 0 && st.level < active.max)
			out.add(new Stonks.Line("Level " + (st.level + 1) + (eta >= 0 ? " in " + duration(eta) : ""), Stonks.AQUA));
		if (st.levelsGained > 0) out.add(new Stonks.Line("+" + st.levelsGained + " level" + (st.levelsGained == 1 ? "" : "s") + " this session", Stonks.AQUA));
		String profit = Profit.skillLine(active);
		if (profit != null) out.add(new Stonks.Line(profit, Stonks.GOLD));
		return out;
	}

	static String bar(double pct) {
		int filled = (int) Math.max(0, Math.min(10, Math.round(pct / 10)));
		return "■".repeat(filled) + "□".repeat(10 - filled);
	}

	/** 6.3, 12.3k, 2.45M */
	static String xp(double n) {
		if (n >= 1_000_000) return trim(String.format(Locale.ROOT, "%.2f", n / 1_000_000)) + "M";
		if (n >= 10_000) return trim(String.format(Locale.ROOT, "%.1f", n / 1000)) + "k";
		if (n >= 100) return String.format(Locale.ROOT, "%,d", Math.round(n));
		return trim(String.format(Locale.ROOT, "%.1f", n));
	}

	private static String trim(String s) {
		return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
	}

	/** 51m, 3h 12m, 2d 4h */
	static String duration(long ms) {
		long m = Math.max(1, Math.round(ms / 60_000.0));
		if (m < 60) return m + "m";
		long h = m / 60;
		if (h < 48) return h + "h " + (m % 60) + "m";
		return (h / 24) + "d " + (h % 24) + "h";
	}

	private static double num(String s) {
		String t = s.replace(",", "").trim();
		double mult = 1;
		char last = Character.toLowerCase(t.charAt(t.length() - 1));
		if (last == 'k' || last == 'm' || last == 'b') {
			mult = last == 'k' ? 1e3 : last == 'm' ? 1e6 : 1e9;
			t = t.substring(0, t.length() - 1);
		}
		try {
			return Double.parseDouble(t) * mult;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** "Farming 54 · 1.84M XP/h" for the settings window. */
	static String nowText() {
		if (active == null) return "nothing yet";
		State st = state(active);
		double rate = perHour(st);
		return active.display + (st.level >= 0 ? " " + st.level : "") + (rate > 0 ? " · " + xp(rate) + "/h" : "");
	}

	// ---------- /sz skills ----------

	static void showSummary(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("[SZ] Skill tracker (this session)").withStyle(ChatFormatting.GOLD));
		boolean any = false;
		for (Skill s : Skill.values()) {
			State st = states.get(s);
			if (st == null || st.sessionXp <= 0) continue;
			any = true;
			double rate = perHour(st);
			long eta = toNextLevel(st);
			String lvl = st.level >= 0 ? " " + st.level : "";
			String prog = st.needed == 0 ? "maxed" : st.percent >= 0 ? String.format(Locale.ROOT, "%.1f%%", st.percent) : "";
			src.sendFeedback(Component.literal("  " + s.display + lvl + ": ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal("+" + xp(st.sessionXp) + " XP" + (rate > 0 ? " · " + xp(rate) + "/h" : "") + (prog.isEmpty() ? "" : " · " + prog)
							+ (eta >= 0 && st.level >= 0 ? " · level " + (st.level + 1) + " in " + duration(eta) : "")
							+ (st.levelsGained > 0 ? " · +" + st.levelsGained + " level" + (st.levelsGained == 1 ? "" : "s") : "")).withStyle(ChatFormatting.WHITE)));
		}
		if (!any) src.sendFeedback(Component.literal("  No skill XP yet this session.").withStyle(ChatFormatting.GRAY));
		src.sendFeedback(Component.literal("  XP/h only counts time you're gaining XP. Turn on Skills in /widget for your levels. /sz skills reset starts again.").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void reset() {
		states.clear();
		active = null;
	}
}
