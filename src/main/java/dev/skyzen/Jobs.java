package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/** Daily jobs: three small things to do each day, picked from what you actually play. Each pays a card pack, all three a golden one. */
final class Jobs {
	/** say: what to do, with %s where the number goes. art: a card's picture. coins: counts profit, which can go down too. */
	record Kind(String id, String say, String art, boolean coins, double[] goals, BooleanSupplier yours, DoubleSupplier now) {
	}

	static final List<Kind> KINDS = List.of(
			new Kind("profit", "Make %s profit", "million", true, new double[]{1_000_000, 2_000_000, 5_000_000}, () -> true, () -> Profit.overall.coins),
			new Kind("bosses", "Kill %s slayer bosses", "slayer_1", false, new double[]{5, 8, 12}, () -> true, () -> sum(c().slayerKills)),
			new Kind("sea", "Catch %s sea creatures", "fi_first", false, new double[]{15, 25, 40}, () -> true, () -> c().seaCreatures),
			new Kind("play", "Play for %s minutes", "gr_streak3", false, new double[]{45, 60, 90}, () -> true, () -> c().playMs / 60_000.0),
			new Kind("burrows", "Dig %s burrows", "burrows_1k", false, new double[]{75, 150, 250}, () -> c().diana.event.burrows > 0 && c().diana.event.id == Diana.term(System.currentTimeMillis()), () -> c().diana.total.burrows),
			new Kind("zealots", "Kill %s Zealots", "zealots_5k", false, new double[]{100, 200, 350}, () -> c().zealots.kills > 0, () -> Zealots.sessionKills),
			new Kind("dragons", "Beat %s dragons with your eyes in", "dragon_top", false, new double[]{2, 3, 4}, () -> c().gamble.dragons.done > 2, () -> c().gamble.dragons.done),
			new Kind("divan", "Finish %s Divan runs", "divan_10", false, new double[]{1, 2, 3}, () -> c().gamble.nucleus.done > 0, () -> c().gamble.nucleus.done),
			new Kind("dungeons", "Finish %s dungeon runs", "dungeon_1", false, new double[]{2, 3, 4}, () -> !c().dungeonPbs.isEmpty(), () -> Dungeons.runs),
			new Kind("kuudra", "Beat Kuudra %s times", "kuudra_1", false, new double[]{2, 3, 5}, () -> c().kuudraRuns > 0, () -> c().kuudraRuns));

	private static final Random RNG = new Random();
	/** Where each count was the last time we looked. */
	private static final Map<String, Double> seen = new HashMap<>();

	private Jobs() {
	}

	private static Config c() {
		return Config.get();
	}

	private static double sum(Map<String, Long> m) {
		double n = 0;
		for (long v : m.values()) n += v;
		return n;
	}

	static Kind kind(String id) {
		for (Kind k : KINDS) if (k.id().equals(id)) return k;
		return null;
	}

	static String text(Config.Job j) {
		Kind k = kind(j.kind);
		return k == null ? "" : String.format(java.util.Locale.ROOT, k.say(), k.coins() ? Flips.coins(j.goal) : Trackers.num((long) j.goal));
	}

	static String progress(Config.Job j) {
		Kind k = kind(j.kind);
		double n = Math.min(j.have, j.goal);
		return k != null && k.coins() ? Flips.coins(Math.floor(n)) + " / " + Flips.coins(j.goal) : Trackers.num((long) n) + " / " + Trackers.num((long) j.goal);
	}

	/** Every couple of seconds: a new day's jobs, and how far you've got with them. */
	static void tick(LocalDate today) {
		if (!c().dailyJobs) return;
		if (!today.toString().equals(c().jobDay)) deal(today);
		for (Config.Job j : List.copyOf(c().jobs)) {
			Kind k = kind(j.kind);
			if (k == null || j.done) continue;
			double v = k.now().getAsDouble();
			Double was = seen.get(k.id());
			if (was == null) seen.put(k.id(), v);
			else if (v > was) {
				j.have += v - was;
				seen.put(k.id(), v);
			} else if (v < was && (!k.coins() || v <= 0)) seen.put(k.id(), v);   // a tracker was reset; profit going down and back up doesn't count twice
			if (j.have >= j.goal) finish(j);
		}
	}

	private static void finish(Config.Job j) {
		j.done = true;
		c().packs++;
		boolean all = !c().jobsPaid && c().jobs.size() == 3 && c().jobs.stream().allMatch(o -> o.done);
		if (all) {
			c().jobsPaid = true;
			c().goldPacks++;
		}
		Config.save();
		Trackers.chat(Component.literal("[SZ] Daily job done: ").withStyle(ChatFormatting.GREEN).append(Component.literal(text(j)).withStyle(ChatFormatting.WHITE))
				.append(Component.literal(" · +1 card pack").withStyle(ChatFormatting.LIGHT_PURPLE))
				.append(Component.literal(all ? " · all three: +1 golden pack!" : "").withStyle(ChatFormatting.GOLD))
				.append(Component.literal(" /sz packs").withStyle(ChatFormatting.GRAY)));
		Fishing.playAlert(Fishing.soundIndex("Level up"));
	}

	static void deal(LocalDate today) {
		List<Config.Job> jobs = new ArrayList<>();
		c().jobs = jobs;
		c().jobDay = today.toString();
		c().jobsPaid = false;
		seen.clear();
		while (jobs.size() < 3) jobs.add(pick(jobs));
		Config.save();
	}

	/** A job of a kind that isn't on the list already, from the things you do. */
	private static Config.Job pick(List<Config.Job> not) {
		List<Kind> open = new ArrayList<>();
		for (Kind k : KINDS) if (k.yours().getAsBoolean() && not.stream().noneMatch(j -> j.kind.equals(k.id()))) open.add(k);
		Collections.shuffle(open, RNG);
		Kind k = open.get(0);
		Config.Job j = new Config.Job();
		j.kind = k.id();
		j.goal = k.goals()[RNG.nextInt(k.goals().length)];
		return j;
	}

	/** Don't fancy it: a different job instead, once for each of the three. */
	static boolean swap(int i) {
		if (i < 0 || i >= c().jobs.size() || c().jobs.get(i).done || c().jobs.get(i).swapped) return false;
		Config.Job j = pick(c().jobs);
		j.swapped = true;
		c().jobs.set(i, j);
		seen.remove(j.kind);
		Config.save();
		return true;
	}

	static String newIn(LocalDateTime now) {
		return Skills.duration(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis());
	}
}
