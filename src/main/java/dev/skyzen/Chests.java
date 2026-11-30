package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers what's in each chest you open on your own island (the server only sends a chest's items when you open it),
 * values it with current prices, and points out the most valuable one: a particle beacon on the chest and a HUD box with
 * an arrow, its value and how far it is.
 */
public final class Chests {
	private static final Pattern PROFILE = Pattern.compile("^\\s*Profile: (\\S+)");
	static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
	private static final Random RNG = new Random();

	/** The chest whose menu is open: where it is (and its other half), and what's in it right now. */
	private static BlockPos open, open2;
	private static boolean lookedForChest, openIsChest;
	private static Map<String, Integer> openItems;
	private static Map<String, String> openNames;
	private static int ticks;
	/** Values are worked out at most once a second (prices change, items don't). */
	private static long valuedAt;
	private static String valuedFor = "";
	private static Config.IslandChest best;
	private static double bestValue;

	private Chests() {
	}

	/** On your own island (not visiting someone else's). */
	static boolean onOwnIsland() {
		return Hypixel.island.equals("Private Island") && Hypixel.subArea.equals("Your Island") && !Hypixel.guest;
	}

	/** Your profile's name from the tab list ("Profile: Mango"), so each profile's island has its own chests. */
	static String profile() {
		for (String line : Hypixel.tab) {
			Matcher m = PROFILE.matcher(line);
			if (m.find()) return m.group(1);
		}
		return "";
	}

	/** Every client tick. */
	static void tick(Minecraft mc) {
		Config c = Config.get();
		if (mc.player == null || mc.level == null) return;
		ChestMenu menu = mc.gui.screen() instanceof AbstractContainerScreen<?> s && s.getMenu() instanceof ChestMenu cm ? cm : null;
		if (menu != null && c.chestTracking) {
			if (!lookedForChest) {
				lookedForChest = true;
				open = onOwnIsland() ? lookedAt(mc) : null;
				openIsChest = open != null;
				open2 = openIsChest ? otherHalf(mc, open, menu.getContainer().getContainerSize()) : null;
				openItems = null;
			}
			if (openIsChest) read(menu.getContainer());
		} else if (lookedForChest) {
			if (openIsChest && openItems != null) save(mc);
			lookedForChest = openIsChest = false;
			open = open2 = null;
		}
		if (++ticks % 2 == 0) highlight(mc);
	}

	/** The chest block you were looking at when the menu opened. */
	private static BlockPos lookedAt(Minecraft mc) {
		if (!(mc.hitResult instanceof BlockHitResult hit) || mc.hitResult.getType() != HitResult.Type.BLOCK) return null;
		BlockPos p = hit.getBlockPos();
		return isChest(mc.level.getBlockState(p)) ? p : null;
	}

	private static boolean isChest(BlockState s) {
		return s.is(Blocks.CHEST) || s.is(Blocks.TRAPPED_CHEST);
	}

	/** For a large chest (54 slots), the chest next to it, if there's exactly one. */
	private static BlockPos otherHalf(Minecraft mc, BlockPos p, int size) {
		if (size < 54) return null;
		BlockPos found = null;
		for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
			BlockPos q = p.relative(d);
			if (isChest(mc.level.getBlockState(q))) {
				if (found != null) return null;   // two chests next to it: can't tell which is the other half
				found = q;
			}
		}
		return found;
	}

	/** What's in the open chest (items arrive a moment after it opens, so this runs every tick it's open). */
	private static void read(Container box) {
		Map<String, Integer> items = new LinkedHashMap<>();
		Map<String, String> names = new LinkedHashMap<>();
		for (int i = 0; i < box.getContainerSize(); i++) {
			ItemStack st = box.getItem(i);
			if (st.isEmpty()) continue;
			String id = Prices.key(st);
			if (id.isEmpty()) continue;
			items.merge(id, st.getCount(), Integer::sum);
			names.putIfAbsent(id, Stonks.clean(st.getHoverName().getString()));
		}
		openItems = items;
		openNames = names;
	}

	/** The chest was closed: remember what's in it. */
	private static void save(Minecraft mc) {
		Config c = Config.get();
		String prof = profile();
		Config.IslandChest rec = find(prof, open);
		if (rec == null) {
			rec = new Config.IslandChest();
			rec.profile = prof;
			c.islandChests.add(rec);
		}
		rec.x = open.getX();
		rec.y = open.getY();
		rec.z = open.getZ();
		rec.paired = open2 != null;
		if (open2 != null) {
			rec.x2 = open2.getX();
			rec.y2 = open2.getY();
			rec.z2 = open2.getZ();
		}
		rec.items = openItems;
		rec.names = openNames;
		rec.seen = System.currentTimeMillis();
		// a large chest opened from its other half is the same chest
		final Config.IslandChest saved = rec;
		final BlockPos other = open2;
		if (other != null) c.islandChests.removeIf(o -> o != saved && o.profile.equals(prof) && o.x == other.getX() && o.y == other.getY() && o.z == other.getZ());
		if (openItems.isEmpty()) c.islandChests.remove(rec);
		Config.save();
		Config.IslandChest before = best;
		valuedAt = 0;
		refresh();
		if (best == rec && before != rec && bestValue > 0 && Prices.ready())
			Trackers.chat(Component.literal("[SZ] Most valuable chest on your island now: " + Flips.coins(bestValue) + topText(rec)).withStyle(ChatFormatting.GOLD));
	}

	private static Config.IslandChest find(String prof, BlockPos p) {
		for (Config.IslandChest o : Config.get().islandChests) {
			if (!o.profile.equals(prof)) continue;
			if (o.x == p.getX() && o.y == p.getY() && o.z == p.getZ()) return o;
			if (o.paired && o.x2 == p.getX() && o.y2 == p.getY() && o.z2 == p.getZ()) return o;
		}
		return null;
	}

	// ---------- values ----------

	static double value(Config.IslandChest ch) {
		if (ch.items == null || !Prices.ready()) return 0;
		double v = 0;
		for (Map.Entry<String, Integer> e : ch.items.entrySet()) v += Prices.price(e.getKey()) * e.getValue();
		return v;
	}

	static int count(Config.IslandChest ch) {
		int n = 0;
		if (ch.items != null) for (int k : ch.items.values()) n += k;
		return n;
	}

	/** " (Hyperion ×1)": the most valuable item in it. */
	static String topText(Config.IslandChest ch) {
		String top = null;
		double tv = 0;
		if (ch.items != null) for (Map.Entry<String, Integer> e : ch.items.entrySet()) {
			double v = Prices.price(e.getKey()) * e.getValue();
			if (v > tv) {
				tv = v;
				top = e.getKey();
			}
		}
		if (top == null) return "";
		String name = ch.names != null ? ch.names.getOrDefault(top, top) : top;
		return " (" + name + " ×" + ch.items.get(top) + ")";
	}

	/** This profile's chests, most valuable first. */
	static List<Config.IslandChest> ranked() {
		String prof = profile();
		List<Config.IslandChest> out = new ArrayList<>();
		for (Config.IslandChest o : Config.get().islandChests) if (o.profile.equals(prof)) out.add(o);
		out.sort(Comparator.comparingDouble(Chests::value).reversed());
		return out;
	}

	private static void refresh() {
		long now = System.currentTimeMillis();
		String prof = profile();
		if (now - valuedAt < 1000 && prof.equals(valuedFor)) return;   // a new profile is worked out straight away
		valuedAt = now;
		valuedFor = prof;
		List<Config.IslandChest> r = ranked();
		best = r.isEmpty() ? null : r.get(0);
		bestValue = best == null ? 0 : value(best);
		if (bestValue <= 0) best = null;
	}

	// ---------- pointing it out ----------

	/** Sparkles round the best chest and a beam of light rising from it. Also forgets chests that were broken. */
	private static void highlight(Minecraft mc) {
		Config c = Config.get();
		if (!c.chestTracking || !onOwnIsland()) return;
		refresh();
		if (best == null) return;
		double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
		double dist = Math.sqrt(sq(best.x + 0.5 - px) + sq(best.z + 0.5 - pz));
		if (dist < 40 && !isChest(mc.level.getBlockState(new BlockPos(best.x, best.y, best.z)))) {
			c.islandChests.remove(best);   // it's gone (that part of the island is loaded, so this isn't just far away)
			Config.save();
			valuedAt = 0;
			refresh();
			return;
		}
		if (!c.chestParticles || dist > 96) return;
		double x0 = Math.min(best.x, best.paired ? best.x2 : best.x), z0 = Math.min(best.z, best.paired ? best.z2 : best.z);
		double x1 = Math.max(best.x, best.paired ? best.x2 : best.x) + 1, z1 = Math.max(best.z, best.paired ? best.z2 : best.z) + 1;
		double y0 = best.y, y1 = best.y + 0.9;
		if (ticks % 6 == 0) mc.level.addParticle(ParticleTypes.END_ROD, (x0 + x1) / 2, y1 + 0.15, (z0 + z1) / 2, 0, 0.11, 0);
		for (int i = 0; i < 2; i++) {   // a random point on one of the box's 12 edges
			double t = RNG.nextDouble();
			int edge = RNG.nextInt(12);
			double x, y, z;
			if (edge < 4) {
				x = x0 + (x1 - x0) * t;
				y = (edge & 1) == 0 ? y0 : y1;
				z = (edge & 2) == 0 ? z0 : z1;
			} else if (edge < 8) {
				x = (edge & 1) == 0 ? x0 : x1;
				y = y0 + (y1 - y0) * t;
				z = (edge & 2) == 0 ? z0 : z1;
			} else {
				x = (edge & 1) == 0 ? x0 : x1;
				y = (edge & 2) == 0 ? y0 : y1;
				z = z0 + (z1 - z0) * t;
			}
			mc.level.addParticle(ParticleTypes.WAX_ON, x, y, z, 0, 0, 0);
		}
	}

	private static double sq(double v) {
		return v * v;
	}

	static boolean visible() {
		if (!Config.get().chestTracking || !onOwnIsland()) return false;
		refresh();
		return best != null;
	}

	/** The HUD box: value, the best item in it, and an arrow pointing to it. */
	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Best chest", Stonks.GOLD));
		Minecraft mc = Minecraft.getInstance();
		if (preview && (best == null || mc.player == null)) {
			out.add(new Stonks.Line("1.24B · 27 items", Stonks.GOLD));
			out.add(new Stonks.Line("Hyperion ×1", Stonks.WHITE));
			out.add(new Stonks.Line("↗ 14m away", Stonks.AQUA));
			return out;
		}
		if (best == null || mc.player == null) return out;
		out.add(new Stonks.Line(Flips.coins(bestValue) + " · " + count(best) + " item" + (count(best) == 1 ? "" : "s"), Stonks.GOLD));
		String top = topText(best);
		if (!top.isEmpty()) out.add(new Stonks.Line(top.substring(2, top.length() - 1), Stonks.WHITE));
		out.add(new Stonks.Line(direction(mc), Stonks.AQUA));
		return out;
	}

	/** "↗ 14m away · 3 up". */
	static String direction(Minecraft mc) {
		double cx = best.paired ? (best.x + best.x2) / 2.0 + 0.5 : best.x + 0.5;
		double cz = best.paired ? (best.z + best.z2) / 2.0 + 0.5 : best.z + 0.5;
		double dx = cx - mc.player.getX(), dz = cz - mc.player.getZ();
		double dist = Math.sqrt(dx * dx + dz * dz);
		int dy = (int) Math.round(best.y - mc.player.getY());
		String vert = Math.abs(dy) >= 3 ? " · " + Math.abs(dy) + (dy > 0 ? " up" : " down") : "";
		if (dist < 1.5) return "Here" + vert;
		double target = Math.toDegrees(Math.atan2(-dx, dz));          // Minecraft yaw: 0 = south, 90 = west
		double rel = ((target - mc.player.getYRot()) % 360 + 540) % 360 - 180;   // -180..180, positive = to your right
		String arrow = ARROWS[Math.floorMod((int) Math.round(rel / 45), 8)];
		return arrow + " " + Math.round(dist) + "m away" + vert;
	}

	// ---------- commands and settings ----------

	static void showList(FabricClientCommandSource src) {
		List<Config.IslandChest> r = ranked();
		if (r.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No chests saved yet. Open the chests on your island and Skyzen will remember what's in them.").withStyle(ChatFormatting.GRAY));
			return;
		}
		double total = 0;
		for (Config.IslandChest ch : r) total += value(ch);
		src.sendFeedback(Component.literal("[SZ] Chests on your island · " + r.size() + " saved · " + Flips.coins(total) + " in all").withStyle(ChatFormatting.GOLD));
		for (int i = 0; i < Math.min(10, r.size()); i++) {
			Config.IslandChest ch = r.get(i);
			src.sendFeedback(Component.literal("  #" + (i + 1) + " ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(Flips.coins(value(ch))).withStyle(ChatFormatting.GOLD))
					.append(Component.literal(" · " + ch.x + ", " + ch.y + ", " + ch.z + topText(ch) + " · " + count(ch) + " item" + (count(ch) == 1 ? "" : "s")).withStyle(ChatFormatting.GRAY)));
		}
		if (!Prices.ready()) src.sendFeedback(Component.literal("  Prices are still loading, so values may show as 0.").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void clear() {
		String prof = profile();
		Config.get().islandChests.removeIf(o -> o.profile.equals(prof));
		Config.save();
		best = null;
		valuedAt = 0;
	}

	static String bestText() {
		refresh();
		if (best == null) return "None yet";
		return Flips.coins(bestValue) + " at " + best.x + ", " + best.y + ", " + best.z;
	}

	static String savedText() {
		List<Config.IslandChest> r = ranked();
		double total = 0;
		for (Config.IslandChest ch : r) total += value(ch);
		return r.size() + " · " + Flips.coins(total);
	}
}
