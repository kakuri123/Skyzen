package dev.skyzen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Racing your own best fight, like a speedrun ghost. Every half second of a slayer fight Skyzen notes how much health the
 * boss has left. Your fastest kill's curve is saved, so during the next fight it can tell you how far ahead or behind
 * that pace you are right now, your damage per second over the last few seconds, and when the boss should die at that
 * rate. After the fight it draws the health curve as a tiny graph.
 * Also: while you grind for a spawn, how long until the boss shows up, from how fast the quest's Combat XP is filling.
 */
public final class BossPace {
	static final String BARS = "▁▂▃▄▅▆▇█";
	/** Boss health share (1 = full) every 500 ms since it spawned. */
	static final List<Double> fight = new ArrayList<>();
	/** The last finished fight, for its graph. */
	static List<Double> lastFight = List.of();
	static long lastFightMs;
	/** Recent (time, health) readings for damage per second. */
	private static final List<double[]> recent = new ArrayList<>();
	/** Quest progress readings (time, Combat XP) while waiting for a spawn. */
	private static final List<double[]> quest = new ArrayList<>();
	static double questHave = -1, questNeed = -1;

	private BossPace() {
	}

	/** A health reading during a fight (from the slayer tracker every few ticks). */
	static void sample(long spawnAt, long now, double hp, double maxHp) {
		if (maxHp <= 0 || hp < 0 || spawnAt <= 0) return;
		double f = Math.max(0, Math.min(1, hp / maxHp));
		int idx = (int) ((now - spawnAt) / 500);
		if (idx > 2400) return;   // 20 minutes is plenty
		while (fight.size() <= idx) fight.add(f);
		fight.set(idx, f);
		recent.add(new double[]{now, hp});
		while (recent.size() > 2 && now - recent.get(0)[0] > 6000) recent.remove(0);
	}

	/** Damage per second over the last few seconds (health lost; healing counts against it). */
	static double dps() {
		if (recent.size() < 2) return 0;
		double[] a = recent.get(0), b = recent.get(recent.size() - 1);
		double sec = (b[0] - a[0]) / 1000.0;
		return sec < 1.5 ? 0 : Math.max(0, (a[1] - b[1]) / sec);
	}

	/** Seconds until it dies at your current damage, or -1. */
	static double secondsLeft(double hp) {
		double d = dps();
		return d <= 0 || hp <= 0 ? -1 : hp / d;
	}

	/**
	 * How far ahead (negative) or behind (positive) your best fight you are, in ms: when did that fight reach the health
	 * this boss has now? Long.MIN_VALUE if there's no best fight saved yet.
	 */
	static long pace(String key, long spawnAt, long now, double hp, double maxHp) {
		List<Double> pb = Config.get().slayerPace.get(key);
		if (pb == null || pb.size() < 2 || maxHp <= 0 || spawnAt <= 0) return Long.MIN_VALUE;
		double f = Math.max(0, Math.min(1, hp / maxHp));
		long t = now - spawnAt;
		for (int i = 0; i < pb.size(); i++) {
			if (pb.get(i) > f) continue;
			double tp;
			if (i == 0) tp = 0;
			else {
				double hi = pb.get(i - 1), lo = pb.get(i);
				double frac = hi == lo ? 1 : (hi - f) / (hi - lo);
				tp = (i - 1 + frac) * 500;
			}
			return t - Math.round(tp);
		}
		return t - (pb.size() - 1) * 500L;   // your best never had it this low: you're past its end
	}

	/** At a kill: keep the curve for the graph, and save it as the one to race if this was a new best. */
	static void onKill(String key, long ms, boolean newPb) {
		if (!fight.isEmpty()) {
			fight.add(0.0);
			lastFight = new ArrayList<>(fight);
			lastFightMs = ms;
			if (newPb || !Config.get().slayerPace.containsKey(key)) {
				Config.get().slayerPace.put(key, shrink(lastFight, 240));
			}
		}
		reset();
	}

	static void reset() {
		fight.clear();
		recent.clear();
	}

	/** At most n points (every other one dropped until it fits), so the config stays small. */
	static List<Double> shrink(List<Double> l, int n) {
		List<Double> out = new ArrayList<>();
		int step = Math.max(1, (int) Math.ceil(l.size() / (double) n));
		for (int i = 0; i < l.size(); i += step) out.add(Math.round(l.get(i) * 1000) / 1000.0);
		if (step > 1) {
			// keep the time scale: each saved point stands for `step` half-seconds, so stretch it back out
			List<Double> stretched = new ArrayList<>();
			for (double v : out) for (int k = 0; k < step; k++) stretched.add(v);
			return stretched;
		}
		return out;
	}

	/** A health curve as a little graph: "█▇▆▅▃▂▁". */
	static String graph(List<Double> l, int width) {
		if (l.isEmpty()) return "";
		StringBuilder sb = new StringBuilder();
		int n = Math.min(width, l.size());
		for (int i = 0; i < n; i++) {
			int from = (int) ((long) i * l.size() / n), to = (int) ((long) (i + 1) * l.size() / n);
			double v = 0;
			for (int k = from; k < Math.max(from + 1, to); k++) v += l.get(Math.min(k, l.size() - 1));
			v /= Math.max(1, to - from);
			sb.append(BARS.charAt((int) Math.max(0, Math.min(BARS.length() - 1, Math.round(v * (BARS.length() - 1))))));
		}
		return sb.toString();
	}

	// ---------- spawn ETA ----------

	/** Sidebar "(1,820/2,400) Combat XP" while the quest is filling. */
	static void questProgress(double have, double need, long now) {
		if (need <= 0) return;
		if (have < questHave) quest.clear();   // a new quest
		questHave = have;
		questNeed = need;
		if (quest.isEmpty() || quest.get(quest.size() - 1)[1] != have) quest.add(new double[]{now, have});
		while (quest.size() > 2 && now - quest.get(0)[0] > 90_000) quest.remove(0);
	}

	static void clearQuest() {
		quest.clear();
		questHave = questNeed = -1;
	}

	/** Seconds until the boss spawns at your current rate, or -1. */
	static double spawnIn(long now) {
		if (quest.size() < 2 || questNeed <= 0 || questHave < 0) return -1;
		double[] a = quest.get(0), b = quest.get(quest.size() - 1);
		double sec = (now - a[0]) / 1000.0, rate = sec <= 5 ? 0 : (b[1] - a[1]) / sec;
		if (rate <= 0) return -1;
		return Math.max(0, (questNeed - questHave) / rate);
	}

	/** "1.4s ahead" / "2.0s behind" */
	static String paceText(long ms) {
		String s = String.format(Locale.ROOT, "%.1fs", Math.abs(ms) / 1000.0);
		return Math.abs(ms) < 100 ? "dead even with your PB" : s + (ms < 0 ? " ahead of" : " behind") + " your PB";
	}
}
