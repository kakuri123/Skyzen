package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dungeon run splits: blood open, blood clear, boss, each Floor 7 phase and the end, timed from Mort's first line, with
 * your personal best for every split on every floor. Message texts are Hypixel's, as matched by Skyblocker.
 */
public final class Dungeons {
	static final Pattern FLOOR = Pattern.compile("The Catacombs \\(([EFM]\\d?)\\)");
	static final Pattern START = Pattern.compile("^\\[NPC] Mort: (?:Here, I found this map when I first entered the dungeon\\.|Right-click the Orb for spells, and Left-click \\(or Drop\\) to use your Ultimate!)$");
	static final Pattern BLOOD_OPEN = Pattern.compile("^\\[BOSS] The Watcher: (?:Congratulations, you made it through the Entrance\\.|Ah, you've finally arrived\\.|Ah, we meet again\\.\\.\\.|So you made it this far\\.\\.\\. interesting\\.|You've managed to scratch and claw your way here, eh\\?|I'm starting to get tired of seeing you around here\\.\\.|Oh\\.\\. hello\\?|Things feel a little more roomy now, eh\\?)$|^The BLOOD DOOR has been opened!$");
	static final Pattern BLOOD_CLEAR = Pattern.compile("^\\[BOSS] The Watcher: You have proven yourself\\. You may pass\\.$");
	static final Pattern BOSS = Pattern.compile("^\\[BOSS] (?:Bonzo: Gratz for making it this far, but I'm basically unbeatable\\.|Scarf: This is where the journey ends for you, Adventurers\\.|The Professor: I was burdened with terrible news recently\\.\\.\\.|Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!|Livid: Welcome, you've arrived right on time\\. I am Livid, the Master of Shadows\\.|Sadan: So you made it all the way here\\.\\.\\. Now you wish to defy me\\? Sadan\\?!|Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!)$");
	static final Pattern MAXOR_DONE = Pattern.compile("^\\[BOSS] Storm: Pathetic Maxor, just like expected\\.$");
	static final Pattern STORM_DONE = Pattern.compile("^\\[BOSS] Goldor: Who dares trespass into my domain\\?$");
	static final Pattern TERMINALS_DONE = Pattern.compile("^The Core entrance is opening!$");
	static final Pattern GOLDOR_DONE = Pattern.compile("^\\[BOSS] Necron: You went further than any human before, congratulations\\.$");
	static final Pattern NECRON_DONE = Pattern.compile("^\\[BOSS] Necron: All this, for nothing\\.\\.\\.$");
	static final Pattern END = Pattern.compile("^☠ Defeated (.+) in 0?([\\dhms ]+?)\\s*(\\(NEW RECORD!\\))?$");

	static final List<String> BASIC = List.of("Blood open", "Blood clear", "Boss", "Done");
	static final List<String> FLOOR7 = List.of("Blood open", "Blood clear", "Boss", "Maxor", "Storm", "Terminals", "Goldor", "Necron", "Done");

	static String floor = "";
	static long startAt, endAt;
	/** Last time the sidebar said you were in the Catacombs. */
	private static long inDungeonAt;
	/** Split name → ms after the start. */
	static final Map<String, Long> splits = new LinkedHashMap<>();
	static int runs;
	private static int ticks;
	/** The clock (tests swap it to play a recorded fight back at its real pace). */
	static java.util.function.LongSupplier clock = System::currentTimeMillis;

	static long now() {
		return clock.getAsLong();
	}

	private Dungeons() {
	}

	static List<String> order() {
		return floor.endsWith("7") ? FLOOR7 : BASIC;
	}

	static boolean inDungeon() {
		return FLOOR.matcher(Hypixel.subArea).find() || Hypixel.island.equals("Catacombs");
	}

	static boolean visible() {
		Config c = Config.get();
		if (!c.dungeonBox.enabled) return false;
		return running() || (endAt > 0 && now() - endAt < 60_000);
	}

	/** A run is on. If the sidebar showed the Catacombs during it and then stops for 20 seconds, you left. If Hypixel never
	 * showed it (a different sidebar), the run gives up after 30 minutes. */
	static boolean running() {
		if (startAt == 0 || endAt > 0) return false;
		long now = now();
		if (inDungeonAt >= startAt - 60_000) return now - inDungeonAt < 20_000;
		return now - startAt < 30 * 60_000;
	}

	static void tick() {
		if (++ticks % 20 != 0) return;
		Matcher m = FLOOR.matcher(Hypixel.subArea);
		if (m.find()) {
			floor = m.group(1);
			inDungeonAt = now();
		} else if (startAt > 0 && endAt == 0 && !running()) {
			startAt = 0;   // left mid-run
			splits.clear();
		}
	}

	/** Chat line (clean text). */
	static void onChat(String clean) {
		if (!Config.get().dungeonSplits) return;
		long now = now();
		if (START.matcher(clean).matches()) {
			if (startAt == 0 || endAt > 0 || now - startAt > 3000) {
				startAt = now;
				endAt = 0;
				splits.clear();
				Matcher m = FLOOR.matcher(Hypixel.subArea);
				if (m.find()) floor = m.group(1);
			}
			return;
		}
		if (startAt == 0 || endAt > 0) return;
		if (BLOOD_OPEN.matcher(clean).matches()) split("Blood open", now);
		else if (BLOOD_CLEAR.matcher(clean).matches()) split("Blood clear", now);
		else if (BOSS.matcher(clean).matches()) split("Boss", now);
		else if (MAXOR_DONE.matcher(clean).matches()) split("Maxor", now);
		else if (STORM_DONE.matcher(clean).matches()) split("Storm", now);
		else if (TERMINALS_DONE.matcher(clean).matches()) split("Terminals", now);
		else if (GOLDOR_DONE.matcher(clean).matches()) split("Goldor", now);
		else if (NECRON_DONE.matcher(clean).matches()) split("Necron", now);
		else if (END.matcher(clean.strip()).matches() || clean.contains("> EXTRA STATS <")) finish(now);
	}

	private static void split(String name, long now) {
		splits.putIfAbsent(name, now - startAt);
	}

	private static void finish(long now) {
		split("Done", now);
		endAt = now;
		runs++;
		Config c = Config.get();
		String f = floor.isEmpty() ? "?" : floor;
		Long oldPb = c.dungeonPbs.get(f + "|Done");
		for (Map.Entry<String, Long> e : splits.entrySet()) {
			String key = f + "|" + e.getKey();
			Long pb = c.dungeonPbs.get(key);
			if (pb == null || e.getValue() < pb) c.dungeonPbs.put(key, e.getValue());
		}
		Config.save();
		long total = splits.get("Done");
		if (oldPb != null && total < oldPb) Trophies.unlock("dungeon_pb");
		MutableComponent line = Component.literal("[SZ] ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(f + " done in ").withStyle(ChatFormatting.YELLOW))
				.append(Component.literal(clock(total)).withStyle(ChatFormatting.AQUA));
		if (oldPb == null) line.append(Component.literal(" · first timed run").withStyle(ChatFormatting.GRAY));
		else if (total < oldPb) line.append(Component.literal(" · NEW PB! (was " + clock(oldPb) + ")").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		else line.append(Component.literal(" · PB " + clock(oldPb)).withStyle(ChatFormatting.GRAY));
		Long blood = splits.get("Blood clear"), boss = splits.get("Boss");
		if (blood != null) line.append(Component.literal(" · blood " + clock(blood)).withStyle(ChatFormatting.GRAY));
		if (boss != null) line.append(Component.literal(" · boss " + clock(total - boss)).withStyle(ChatFormatting.GRAY));
		if (c.dungeonChat) Trackers.chat(line);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		if (preview && startAt == 0) {
			out.add(new Stonks.Line("Dungeon · F7", Stonks.GOLD));
			out.add(new Stonks.Line("Blood open  0:41", Stonks.GREEN));
			out.add(new Stonks.Line("Blood clear  1:52", Stonks.RED));
			out.add(new Stonks.Line("Boss  2:30", Stonks.GREEN));
			out.add(new Stonks.Line("Maxor  …3:05  PB 3:01", Stonks.GRAY));
			return out;
		}
		Config c = Config.get();
		String f = floor.isEmpty() ? "?" : floor;
		out.add(new Stonks.Line("Dungeon · " + f + (endAt > 0 ? " · done" : ""), Stonks.GOLD));
		long now = endAt > 0 ? endAt : now();
		boolean nextShown = false;
		for (String s : order()) {
			Long t = splits.get(s);
			Long pb = c.dungeonPbs.get(f + "|" + s);
			if (t != null) {
				int col = pb == null ? Stonks.WHITE : t <= pb ? Stonks.GREEN : Stonks.RED;
				out.add(new Stonks.Line(s + "  " + clock(t) + (pb != null && !t.equals(pb) ? "  " + (t < pb ? "-" : "+") + clock(Math.abs(t - pb)) : ""), col));
			} else if (!nextShown && endAt == 0) {
				nextShown = true;
				out.add(new Stonks.Line(s + "  …" + clock(now - startAt) + (pb != null ? "  PB " + clock(pb) : ""), Stonks.GRAY));
			}
		}
		return out;
	}

	/** 6:12 */
	static String clock(long ms) {
		long s = Math.max(0, ms / 1000);
		return (s / 60) + ":" + String.format("%02d", s % 60);
	}

	static void showPbs(FabricClientCommandSource src) {
		Config c = Config.get();
		if (c.dungeonPbs.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No dungeon runs timed yet. Splits start from Mort's first line.").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("[SZ] Dungeon personal bests").withStyle(ChatFormatting.GOLD));
		Map<String, List<String>> byFloor = new LinkedHashMap<>();
		for (Map.Entry<String, Long> e : c.dungeonPbs.entrySet()) {
			String[] k = e.getKey().split("\\|", 2);
			if (k.length < 2) continue;
			byFloor.computeIfAbsent(k[0], x -> new ArrayList<>()).add(k[1] + " " + clock(e.getValue()));
		}
		for (Map.Entry<String, List<String>> e : byFloor.entrySet())
			src.sendFeedback(Component.literal("  " + e.getKey() + ": " + String.join(" · ", e.getValue())).withStyle(ChatFormatting.YELLOW));
	}

	static String pbText() {
		Long f7 = Config.get().dungeonPbs.get((floor.isEmpty() ? "F7" : floor) + "|Done");
		return f7 != null ? (floor.isEmpty() ? "F7" : floor) + " " + clock(f7) : Config.get().dungeonPbs.isEmpty() ? "None yet" : "Other floors timed";
	}

	/** For tests. */
	static void resetForTest() {
		floor = "";
		startAt = endAt = inDungeonAt = 0;
		splits.clear();
		runs = 0;
	}
}
