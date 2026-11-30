package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kuudra. Before a tentacle slams down Hypixel lights up the floor it will hit in coloured terracotta (the "highlighted
 * area"). Skyzen finds that floor around you, outlines it with particles, warns you the moment you're standing in it and
 * points to the nearest floor that's out of reach. Also times every phase of the run against your best for that tier.
 * Chat lines are Hypixel's, as Skyblocker and the Kuudra split mods match them.
 */
public final class Kuudra {
	static final Pattern TIER = Pattern.compile("Kuudra's Hollow \\(T(\\d)\\)");
	static final String[] TIER_NAMES = {"", "Basic", "Hot", "Burning", "Fiery", "Infernal"};
	static final Pattern START = Pattern.compile("^\\[NPC] Elle: Okay adventurers, I will go and fish up Kuudra!$");
	static final Pattern SUPPLIES_DONE = Pattern.compile("^\\[NPC] Elle: OMG! Great work collecting my supplies!$");
	static final Pattern BUILT = Pattern.compile("^\\[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!$");
	static final Pattern POD = Pattern.compile("^(?:\\[[^]]+] )?(\\w{2,16}) destroyed one of Kuudra's pods!$");
	static final Pattern POW = Pattern.compile("^\\[NPC] Elle: POW! SURELY THAT'S IT! I don't think he has any more in him!$");
	static final Pattern LAIR = Pattern.compile("^\\[NPC] Elle: What just happened!\\? Is this Kuudra's real lair\\?$");
	static final Pattern SUPPLY = Pattern.compile("^(?:\\[[^]]+] )?(\\w{2,16}) recovered one of Elle's supplies! \\((\\d+)/(\\d+)\\)$");
	static final Pattern EATEN = Pattern.compile("^(?:\\[[^]]+] )?(\\w{2,16}) has been eaten by Kuudra!$");

	/** The floor colours Hypixel paints where a tentacle is about to slam. */
	static final String[] DANGER_NAMES = {"green", "lime", "yellow", "orange", "pink", "red"};
	static final int[] DANGER_RGB = {0x5E7C16, 0x80C71F, 0xFED83D, 0xF9801D, 0xF38BAA, 0xB02E26};
	static final int RADIUS = 12, UP = 2, DOWN = 7;

	// ---------- run state ----------
	static int tier;
	static long startAt, endAt;
	static boolean won;
	static int supplies = -1, suppliesOf = 6;
	/** Phase → when it ended, in ms after the start. */
	static final Map<String, Long> splits = new LinkedHashMap<>();
	static int runs;
	private static long inKuudraAt;

	// ---------- danger ----------
	/** Colour (RGB) of the slam floor under you, 0 when you're clear. */
	static int standing;
	/** Slam floor around you: block → index into DANGER_RGB. */
	static final Map<BlockPos, Integer> danger = new HashMap<>();
	/** Nearest floor out of reach of every slam zone, or null. */
	static BlockPos safe;
	static double nearestDanger = -1;
	private static int ticks;
	private static boolean wasStanding;
	static int dodges;
	/** The clock (tests swap it). */
	static java.util.function.LongSupplier clock = System::currentTimeMillis;

	private Kuudra() {
	}

	static long now() {
		return clock.getAsLong();
	}

	static boolean inKuudra() {
		return TIER.matcher(Hypixel.subArea).find() || Hypixel.island.equals("Kuudra") || running();
	}

	/** A run is on. If the sidebar showed Kuudra's Hollow during it and then stops for 30 seconds, you left. */
	static boolean running() {
		if (startAt == 0 || endAt > 0) return false;
		long now = now();
		if (now - startAt > 30 * 60_000) return false;
		return inKuudraAt < startAt - 60_000 || now - inKuudraAt < 30_000;
	}

	static List<String> order() {
		if (tier == 5) return List.of("Supplies", "Build", "Stun", "DPS", "Skip", "Lair");
		if (tier == 1) return List.of("Supplies", "Build", "Fuel", "Kill");
		return List.of("Supplies", "Build", "Stun", "DPS", "Kill");
	}

	static void tick(Minecraft mc) {
		ticks++;
		if (ticks % 20 == 0) {
			Matcher m = TIER.matcher(Hypixel.subArea);
			if (m.find()) {
				tier = Integer.parseInt(m.group(1));
				inKuudraAt = now();
			}
		}
		if (ticks % 4 != 0) return;
		Config c = Config.get();
		if (!c.kuudraDanger || mc.player == null || mc.level == null || !inKuudra()) {
			if (!danger.isEmpty() || standing != 0) clearDanger();
			return;
		}
		scan(mc);
		showDanger(mc, c);
	}

	private static void clearDanger() {
		danger.clear();
		standing = 0;
		safe = null;
		nearestDanger = -1;
		wasStanding = false;
	}

	/** Index into DANGER_RGB for a slam-floor block, or -1. */
	static int dangerIndex(BlockState state) {
		if (state == null) return -1;
		Block b = state.getBlock();
		if (b == Blocks.DYED_TERRACOTTA.green()) return 0;
		if (b == Blocks.DYED_TERRACOTTA.lime()) return 1;
		if (b == Blocks.DYED_TERRACOTTA.yellow()) return 2;
		if (b == Blocks.DYED_TERRACOTTA.orange()) return 3;
		if (b == Blocks.DYED_TERRACOTTA.pink()) return 4;
		if (b == Blocks.DYED_TERRACOTTA.red()) return 5;
		return -1;
	}

	private static boolean open(BlockState s) {
		return s.isAir();
	}

	/** Looks at the floor in a 25×25 square round you: which of it is slam floor, and the nearest that's well clear. */
	static void scan(Minecraft mc) {
		BlockPos me = mc.player.blockPosition();
		standing = 0;
		for (int i = 1; i <= 5; i++) {   // what you stand on (or will land on), like Skyblocker's warning
			BlockState s = mc.level.getBlockState(me.below(i));
			int d = dangerIndex(s);
			if (d >= 0) {
				standing = DANGER_RGB[d];
				break;
			}
			if (!open(s)) break;
		}
		danger.clear();
		List<BlockPos> floors = new ArrayList<>();
		Set<Long> dangerColumns = new HashSet<>();
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				// the first solid block going down from just above your head is that column's floor
				for (int dy = UP; dy >= -DOWN; dy--) {
					BlockPos p = me.offset(dx, dy, dz);
					BlockState s = mc.level.getBlockState(p);
					if (open(s)) continue;
					int d = dangerIndex(s);
					if (d >= 0) {
						danger.put(p, d);
						dangerColumns.add(column(p.getX(), p.getZ()));
					} else if (s.getFluidState().isEmpty() && dy < UP && open(mc.level.getBlockState(p.above(2)))) floors.add(p);
					break;
				}
			}
		}
		double px = mc.player.getX(), pz = mc.player.getZ();
		nearestDanger = -1;
		for (BlockPos p : danger.keySet()) {
			double d = flat(p, px, pz);
			if (nearestDanger < 0 || d < nearestDanger) nearestDanger = d;
		}
		safe = null;
		double best = Double.MAX_VALUE;
		for (BlockPos p : floors) {
			// clear means no slam floor in the 3×3 around it either: the edge of a slam still catches you
			boolean clear = true;
			for (int ox = -1; ox <= 1 && clear; ox++)
				for (int oz = -1; oz <= 1 && clear; oz++)
					if (dangerColumns.contains(column(p.getX() + ox, p.getZ() + oz))) clear = false;
			if (!clear || Math.abs(p.getY() - (me.getY() - 1)) > 3) continue;
			double d = flat(p, px, pz);
			if (d < best) {
				best = d;
				safe = p;
			}
		}
	}

	private static long column(int x, int z) {
		return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
	}

	private static double flat(BlockPos p, double x, double z) {
		double dx = p.getX() + 0.5 - x, dz = p.getZ() + 0.5 - z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** Outline particles, the MOVE! warning and a marker on the safe spot. */
	private static void showDanger(Minecraft mc, Config c) {
		if (c.kuudraOutline && !danger.isEmpty()) {
			// only the edge of each zone (blocks with a non-slam neighbour), nearest first, so the outline stays readable
			List<BlockPos> edge = new ArrayList<>();
			for (BlockPos p : danger.keySet()) {
				boolean inner = true;
				for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					boolean found = false;
					for (BlockPos q : neighbours(p, o[0], o[1])) if (danger.containsKey(q)) found = true;
					if (!found) inner = false;
				}
				if (!inner) edge.add(p);
			}
			double px = mc.player.getX(), pz = mc.player.getZ();
			edge.sort((a, b) -> Double.compare(flat(a, px, pz), flat(b, px, pz)));
			for (BlockPos p : edge.subList(0, Math.min(140, edge.size()))) {
				int rgb = DANGER_RGB[danger.get(p)];
				mc.level.addParticle(new DustParticleOptions(rgb, 1.4f), p.getX() + 0.5, p.getY() + 1.15, p.getZ() + 0.5, 0, 0, 0);
			}
		}
		boolean in = standing != 0;
		if (in) {
			String where = safe == null ? "no clear floor close by" : "safe " + arrow(mc, safe) + " " + Math.max(1, Math.round(flat(safe, mc.player.getX(), mc.player.getZ()))) + "m";
			if (c.kuudraTitle) Catches.showTitle("MOVE!", "Tentacle slam zone · " + where, 0xFF000000 | standing, 700);
			if (!wasStanding && c.kuudraSound && c.notifySound >= 0) mc.execute(() -> Fishing.playAlert(c.notifySound));
		} else if (wasStanding) dodges++;
		wasStanding = in;
		if (safe != null && (in || (nearestDanger >= 0 && nearestDanger < 3))) {
			for (int i = 0; i < 3; i++)
				mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, safe.getX() + 0.2 + i * 0.3, safe.getY() + 1.2, safe.getZ() + 0.5, 0, 0.05, 0);
		}
	}

	/** The same column one block over, at the same height or one up or down (floors aren't always flat). */
	private static List<BlockPos> neighbours(BlockPos p, int ox, int oz) {
		return List.of(p.offset(ox, 0, oz), p.offset(ox, 1, oz), p.offset(ox, -1, oz));
	}

	static String arrow(Minecraft mc, BlockPos p) {
		double dx = p.getX() + 0.5 - mc.player.getX(), dz = p.getZ() + 0.5 - mc.player.getZ();
		double target = Math.toDegrees(Math.atan2(-dx, dz));
		double rel = ((target - mc.player.getYRot()) % 360 + 540) % 360 - 180;
		return Chests.ARROWS[Math.floorMod((int) Math.round(rel / 45), 8)];
	}

	// ---------- run splits ----------

	/** Chat line (clean text). */
	static void onChat(String clean) {
		String t = clean.strip();
		long now = now();
		if (START.matcher(t).matches()) {
			if (startAt == 0 || endAt > 0 || now - startAt > 5000) {
				startAt = now;
				endAt = 0;
				won = false;
				supplies = 0;
				splits.clear();
				Matcher m = TIER.matcher(Hypixel.subArea);
				if (m.find()) tier = Integer.parseInt(m.group(1));
			}
			return;
		}
		if (startAt == 0 || endAt > 0) return;
		Matcher sm = SUPPLY.matcher(t);
		if (sm.matches()) {
			supplies = Integer.parseInt(sm.group(2));
			suppliesOf = Integer.parseInt(sm.group(3));
			return;
		}
		if (SUPPLIES_DONE.matcher(t).matches()) split("Supplies", now);
		else if (BUILT.matcher(t).matches()) split("Build", now);
		else if (POD.matcher(t).matches()) {
			if (order().contains("Stun")) split("Stun", now);
		} else if (POW.matcher(t).matches()) split(order().contains("DPS") ? "DPS" : "Fuel", now);
		else if (LAIR.matcher(t).matches()) split("Skip", now);
		else if (t.equals("KUUDRA DOWN!")) finish(now, true);
		else if (t.equals("DEFEAT")) finish(now, false);
	}

	private static void split(String name, long now) {
		splits.putIfAbsent(name, now - startAt);
	}

	/** How long a phase took, or null if it hasn't ended (or its line was missed). */
	static Long duration(String phase) {
		Long end = splits.get(phase);
		if (end == null) return null;
		long from = 0;
		for (String p : order()) {
			if (p.equals(phase)) break;
			Long e = splits.get(p);
			if (e != null) from = e;
		}
		return end - from;
	}

	private static void finish(long now, boolean success) {
		won = success;
		endAt = now;
		runs++;
		List<String> o = order();
		if (success) split(o.get(o.size() - 1), now);
		long total = now - startAt;
		Config c = Config.get();
		String key = "T" + (tier == 0 ? "?" : tier);
		Long oldPb = c.kuudraPbs.get(key + "|Total");
		if (success) {
			for (String p : o) {
				Long d = duration(p);
				if (d == null) continue;
				Long pb = c.kuudraPbs.get(key + "|" + p);
				if (pb == null || d < pb) c.kuudraPbs.put(key + "|" + p, d);
			}
			if (oldPb == null || total < oldPb) c.kuudraPbs.put(key + "|Total", total);
			Config.save();
		}
		if (!c.kuudraChat) return;
		MutableComponent line = Component.literal("[SZ] ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal("Kuudra " + key + (success ? " done in " : " failed after ")).withStyle(ChatFormatting.YELLOW))
				.append(Component.literal(Dungeons.clock(total)).withStyle(ChatFormatting.AQUA));
		if (success) {
			if (oldPb == null) line.append(Component.literal(" · first timed run").withStyle(ChatFormatting.GRAY));
			else if (total < oldPb) line.append(Component.literal(" · NEW PB! (was " + Dungeons.clock(oldPb) + ")").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			else line.append(Component.literal(" · PB " + Dungeons.clock(oldPb)).withStyle(ChatFormatting.GRAY));
		}
		StringBuilder b = new StringBuilder();
		for (String p : o) {
			Long d = duration(p);
			if (d != null) b.append(" · ").append(p.toLowerCase(Locale.ROOT)).append(' ').append(Dungeons.clock(d));
		}
		line.append(Component.literal(b.toString()).withStyle(ChatFormatting.GRAY));
		Trackers.chat(line);
	}

	static boolean visible() {
		Config c = Config.get();
		if (!c.kuudraBox.enabled) return false;
		return running() || (endAt > 0 && now() - endAt < 60_000) || (inKuudra() && c.kuudraDanger);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		if (preview && startAt == 0) {
			out.add(new Stonks.Line("Kuudra · Infernal · 2:41", Stonks.GOLD));
			out.add(new Stonks.Line("Supplies  1:12  -0:03", Stonks.GREEN));
			out.add(new Stonks.Line("Build  0:31  +0:04", Stonks.RED));
			out.add(new Stonks.Line("Stun  …0:09  PB 0:07", Stonks.GRAY));
			out.add(new Stonks.Line("MOVE · slam zone · safe ↗ 3m", Stonks.RED));
			return out;
		}
		Config c = Config.get();
		String key = "T" + (tier == 0 ? "?" : tier);
		long now = endAt > 0 ? endAt : now();
		String head = "Kuudra" + (tier > 0 && tier < TIER_NAMES.length ? " · " + TIER_NAMES[tier] : "");
		if (startAt > 0) head += " · " + Dungeons.clock(now - startAt) + (endAt > 0 ? (won ? " · done" : " · failed") : "");
		out.add(new Stonks.Line(head, Stonks.GOLD));
		if (startAt > 0) {
			boolean nextShown = false;
			long last = 0;
			for (String p : order()) {
				Long d = duration(p);
				Long pb = c.kuudraPbs.get(key + "|" + p);
				Long end = splits.get(p);
				if (d != null) {
					last = end;
					int col = pb == null ? Stonks.WHITE : d <= pb ? Stonks.GREEN : Stonks.RED;
					out.add(new Stonks.Line(p + "  " + Dungeons.clock(d) + (pb != null && !d.equals(pb) ? "  " + (d < pb ? "-" : "+") + Dungeons.clock(Math.abs(d - pb)) : ""), col));
				} else if (!nextShown && endAt == 0) {
					nextShown = true;
					out.add(new Stonks.Line(p + "  …" + Dungeons.clock(now - startAt - last) + (pb != null ? "  PB " + Dungeons.clock(pb) : ""), Stonks.GRAY));
				}
			}
			if (endAt == 0 && supplies >= 0 && !splits.containsKey("Supplies"))
				out.add(new Stonks.Line("Supplies " + supplies + "/" + suppliesOf, Stonks.AQUA));
			out.addAll(KuudraSupplies.hudLines());
		}
		if (c.kuudraDanger && inKuudra()) out.add(dangerLine());
		return out;
	}

	static Stonks.Line dangerLine() {
		Minecraft mc = Minecraft.getInstance();
		if (standing != 0) {
			String where = safe == null || mc.player == null ? "move!" : "safe " + arrow(mc, safe) + " " + Math.max(1, Math.round(flat(safe, mc.player.getX(), mc.player.getZ()))) + "m";
			return new Stonks.Line("MOVE · slam zone · " + where, Stonks.RED);
		}
		if (nearestDanger >= 0) return new Stonks.Line("Slam zone " + Math.round(nearestDanger) + "m away", nearestDanger < 3 ? Stonks.GOLD : Stonks.GRAY);
		return new Stonks.Line("Floor clear", Stonks.GREEN);
	}

	static String text() {
		if (startAt > 0 && endAt == 0) return "Run on · " + Dungeons.clock(now() - startAt);
		Long pb = Config.get().kuudraPbs.get("T" + (tier == 0 ? 5 : tier) + "|Total");
		return pb != null ? "T" + (tier == 0 ? 5 : tier) + " PB " + Dungeons.clock(pb) : Config.get().kuudraPbs.isEmpty() ? "No runs timed yet" : "Other tiers timed";
	}

	/** /sz kuudra */
	static void show(FabricClientCommandSource src) {
		Config c = Config.get();
		src.sendFeedback(Component.literal("[SZ] Kuudra").withStyle(ChatFormatting.GOLD));
		if (inKuudra()) src.sendFeedback(Component.literal("  Floor: " + dangerLine().text() + (dodges > 0 ? " · stepped out of a slam zone " + dodges + (dodges == 1 ? " time" : " times") : "")).withStyle(ChatFormatting.YELLOW));
		else src.sendFeedback(Component.literal("  Slam warnings switch on inside Kuudra's Hollow.").withStyle(ChatFormatting.GRAY));
		if (c.kuudraPbs.isEmpty()) {
			src.sendFeedback(Component.literal("  No runs timed yet. Splits start from Elle's \"I will go and fish up Kuudra!\".").withStyle(ChatFormatting.GRAY));
			return;
		}
		Map<String, List<String>> byTier = new LinkedHashMap<>();
		for (Map.Entry<String, Long> e : c.kuudraPbs.entrySet()) {
			String[] k = e.getKey().split("\\|", 2);
			if (k.length < 2) continue;
			byTier.computeIfAbsent(k[0], x -> new ArrayList<>()).add(k[1].toLowerCase(Locale.ROOT) + " " + Dungeons.clock(e.getValue()));
		}
		for (Map.Entry<String, List<String>> e : byTier.entrySet())
			src.sendFeedback(Component.literal("  " + e.getKey() + " bests: " + String.join(" · ", e.getValue())).withStyle(ChatFormatting.YELLOW));
	}
}
