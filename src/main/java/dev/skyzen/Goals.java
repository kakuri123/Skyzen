package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Goals: tell Skyzen what you're grinding for ("/sz goal coins 100m", "/sz goal bosses 50", "/sz goal xp farming 5m",
 * "/sz goal zealots 1000") and a box shows how far you are, your rate, and when you'll get there at that rate. When you
 * reach it you get a title and your alert sound.
 */
public final class Goals {
	static final String[] KINDS = {"coins", "bosses", "xp", "zealots"};
	/** What it was when the goal was set (so only progress from then counts). */
	private static double start = Double.NaN;
	private static long startAt;
	private static boolean done;

	private Goals() {
	}

	/** Where you are now for this kind of goal. */
	static double now(Config c) {
		return switch (c.goalKind) {
			case "coins" -> Profit.overall.coins;
			case "bosses" -> SlayerTracker.kills;
			case "zealots" -> Zealots.sessionKills;
			case "xp" -> {
				Skills.Skill s = Skills.Skill.byName(c.goalSkill);
				Skills.State st = s == null ? null : Skills.states.get(s);
				yield st == null ? 0 : st.sessionXp;
			}
			default -> 0;
		};
	}

	static String label(Config c) {
		return switch (c.goalKind) {
			case "coins" -> Flips.coins(c.goalTarget) + " profit";
			case "bosses" -> Trackers.num(Math.round(c.goalTarget)) + " slayer bosses";
			case "zealots" -> Trackers.num(Math.round(c.goalTarget)) + " Zealots";
			case "xp" -> Skills.xp(c.goalTarget) + " " + c.goalSkill + " XP";
			default -> "";
		};
	}

	static boolean visible() {
		Config c = Config.get();
		return c.goalBox.enabled && !c.goalKind.isEmpty();
	}

	static void tick() {
		Config c = Config.get();
		if (c.goalKind.isEmpty()) return;
		double v = now(c);
		if (Double.isNaN(start)) {
			start = v;
			startAt = System.currentTimeMillis();
		}
		if (v < start) start = v;   // a tracker was reset
		if (!done && v - start >= c.goalTarget) {
			done = true;
			Trophies.unlock("mo_goal");
			Catches.showTitle("GOAL REACHED!", label(c), 0xFF55FF55, 5000);
			Catches.addEvent("notify", "Goal reached", label(c), 4);
			Fishing.playAlert(c.rareSoundType);
			Trackers.chat(Component.literal("[SZ] Goal reached: " + label(c) + " in " + Skills.duration(System.currentTimeMillis() - startAt) + "!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		}
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		Config c = Config.get();
		if (c.goalKind.isEmpty() || Double.isNaN(start)) {
			out.add(new Stonks.Line("Goal · 100M profit", Stonks.GOLD));
			if (preview) {
				out.add(new Stonks.Line(Skills.bar(34) + " 34%", Stonks.GREEN));
				out.add(new Stonks.Line("34.2M of 100M · 12.1M/h", Stonks.WHITE));
				out.add(new Stonks.Line("There in ~5h 26m", Stonks.AQUA));
			}
			return out;
		}
		double got = Math.max(0, now(c) - start), pct = Math.min(100, got * 100 / Math.max(1, c.goalTarget));
		double hours = (System.currentTimeMillis() - startAt) / 3_600_000.0;
		double rate = hours > 1 / 60.0 ? got / hours : 0;
		out.add(new Stonks.Line("Goal · " + label(c), Stonks.GOLD));
		out.add(new Stonks.Line(Skills.bar(pct) + " " + String.format(Locale.ROOT, pct < 10 ? "%.1f%%" : "%.0f%%", pct), done ? Stonks.GREEN : Stonks.WHITE));
		out.add(new Stonks.Line(fmt(c, got) + " of " + fmt(c, c.goalTarget) + (rate > 0 ? " · " + fmt(c, rate) + "/h" : ""), Stonks.WHITE));
		if (done) out.add(new Stonks.Line("Done!", Stonks.GREEN));
		else if (rate > 0) out.add(new Stonks.Line("There in ~" + Skills.duration((long) ((c.goalTarget - got) / rate * 3_600_000)), Stonks.AQUA));
		return out;
	}

	private static String fmt(Config c, double v) {
		return switch (c.goalKind) {
			case "coins" -> Flips.coins(v);
			case "xp" -> Skills.xp(v);
			default -> Trackers.num(Math.round(v));
		};
	}

	/** /sz goal coins 100m · bosses 50 · xp farming 5m · zealots 1000 · clear */
	static Component command(String args) {
		Config c = Config.get();
		String[] a = args.trim().toLowerCase(Locale.ROOT).split("\\s+");
		if (a.length == 0 || a[0].isEmpty()) return help();
		if (a[0].equals("clear") || a[0].equals("off")) {
			c.goalKind = "";
			Config.save();
			return Component.literal("[SZ] Goal cleared.").withStyle(ChatFormatting.GOLD);
		}
		String kind = a[0].equals("profit") || a[0].equals("money") ? "coins" : a[0].equals("slayer") || a[0].equals("boss") ? "bosses" : a[0];
		String skill = "";
		int numAt = 1;
		if (kind.equals("xp")) {
			if (a.length < 3) return help();
			Skills.Skill s = Skills.Skill.byName(cap(a[1]));
			if (s == null) return Component.literal("[SZ] Which skill? Farming, Mining, Combat, Foraging, Fishing, Enchanting, Alchemy, Taming…").withStyle(ChatFormatting.RED);
			skill = s.display;
			numAt = 2;
		}
		if (!List.of(KINDS).contains(kind) || a.length <= numAt) return help();
		double target = Stonks.parseCoins(a[numAt]);
		if (Double.isNaN(target) || target <= 0) return help();
		c.goalKind = kind;
		c.goalSkill = skill;
		c.goalTarget = target;
		Config.save();
		start = Double.NaN;
		done = false;
		tick();
		return Component.literal("[SZ] New goal: " + label(c) + ". Progress counts from now; see it in the goal box.").withStyle(ChatFormatting.GREEN);
	}

	private static String cap(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static Component help() {
		return Component.literal("[SZ] /sz goal coins 100m · /sz goal bosses 50 · /sz goal xp farming 5m · /sz goal zealots 1000 · /sz goal clear").withStyle(ChatFormatting.GRAY);
	}

	static String text() {
		Config c = Config.get();
		return c.goalKind.isEmpty() ? "None (/sz goal)" : label(c);
	}

	/** For tests. */
	static void reset() {
		start = Double.NaN;
		done = false;
	}
}
