package dev.skyzen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Etherwarp routes (foraging trees, mining veins, anything): an ordered list of blocks you go round. The block to warp to
 * next gets a glowing outline you can see through walls from far away, the one after it a fainter one, each with its
 * number floating over it, and an arrow under your crosshair points the way. Reach one and the next lights up.
 * Each lap is timed like a speedrun, with a split at every point against your best lap.
 * Record a route just by teleporting along it, or paste one from Skyblocker, Skytils or Coleweight.
 *
 * The outlines are drawn by Minecraft itself: invisible shulkers (a 1×1×1 box) that only exist on your screen, given the
 * glowing outline. You can't hit them, bump into them or click them; the server never hears about them.
 */
public final class Routes {
	static final String SKYBLOCKER = "[Skyblocker-Waypoint-Data-V1]";
	static final String SKYBLOCKER_OLD = "[Skyblocker::OrderedWaypoints::v1]";
	static final String SKYTILS = "<Skytils-Waypoint-Data>(V";
	private static final int TARGET = 0x55FF55, NEXT = 0x55FFFF;

	static int target;
	static long lapStart;
	static final List<Long> splits = new ArrayList<>();
	static long lastLapMs;
	/** Recording: the route being made, and where you were a tick ago. */
	static Config.Route recording;
	private static double px, py, pz;
	private static String pIsland = "";
	private static boolean havePrev;

	// markers on screen
	private static Object world;
	private static Shulker targetBox, nextBox;
	private static final List<ArmorStand> labels = new ArrayList<>();
	private static int markerTarget = -1;
	private static String markerRoute = "";
	private static int nextId = -2_000_000;
	private static int ticks;

	private Routes() {
	}

	// ---------- which route ----------

	static Config.Route find(String name) {
		for (Config.Route r : Config.get().routes) if (r.name.equalsIgnoreCase(name.trim())) return r;
		return null;
	}

	/** The route to show here: the one you loaded, if it's for this island (or any island). */
	static Config.Route active() {
		Config c = Config.get();
		if (c.routeActive.isEmpty()) return null;
		Config.Route r = find(c.routeActive);
		if (r == null || r.points.isEmpty()) return null;
		if (!r.island.isEmpty() && !Hypixel.island.isEmpty() && !r.island.equalsIgnoreCase(Hypixel.island)) return null;
		return r;
	}

	// ---------- every tick ----------

	static void tick(Minecraft mc) {
		ticks++;
		if (mc.level != world) {   // a new world: the old markers went with it
			world = mc.level;
			targetBox = nextBox = null;
			labels.clear();
			markerTarget = -1;
			havePrev = false;
		}
		if (mc.player == null || mc.level == null) return;
		double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
		if (recording != null) record(x, y, z);
		px = x;
		py = y;
		pz = z;
		pIsland = Hypixel.island;
		havePrev = true;
		Config.Route r = active();
		if (r == null) {
			clearMarkers(mc);
			return;
		}
		if (target >= r.points.size()) target = 0;
		int[] p = r.points.get(target);
		double dx = p[0] + 0.5 - x, dz = p[2] + 0.5 - z, dy = y - (p[1] + 1);
		if (dx * dx + dz * dz <= Config.get().routeReach * Config.get().routeReach && Math.abs(dy) <= 2.5) reached(r);
		if (ticks % 4 == 0) markers(mc, r);
	}

	/** Teleports (etherwarp, AOTV, AOTE) add the block you land on. */
	private static void record(double x, double y, double z) {
		if (!havePrev || !pIsland.equals(Hypixel.island)) return;
		double dx = x - px, dy = y - py, dz = z - pz;
		double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (d < 6 || d > 120) return;   // walking, or a warp to somewhere else
		addPoint(recording, (int) Math.floor(x), (int) Math.floor(y - 0.05), (int) Math.floor(z), "");
	}

	/** Adds a block (the one under your feet: floor(y - 0.05) when you stand on it). */
	static void addPoint(Config.Route r, int x, int y, int z, String name) {
		int[] last = r.points.isEmpty() ? null : r.points.get(r.points.size() - 1);
		if (last != null && last[0] == x && last[1] == y && last[2] == z) return;
		r.points.add(new int[]{x, y, z});
		r.names.add(name);
		if (r == recording) {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> Fishing.blip(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f, 0.6f));
		}
	}

	private static void reached(Config.Route r) {
		long now = System.currentTimeMillis();
		if (target == 0) {
			if (lapStart > 0 && splits.size() >= r.points.size() - 1 && r.points.size() > 1) lapDone(r, now - lapStart);
			lapStart = now;
			splits.clear();
			splits.add(0L);
		} else if (lapStart > 0) {
			while (splits.size() < target) splits.add(-1L);
			if (splits.size() == target) splits.add(now - lapStart);
		}
		target = (target + 1) % r.points.size();
		if (target == 0 && r.points.size() == 1) target = 0;
	}

	private static void lapDone(Config.Route r, long ms) {
		lastLapMs = ms;
		boolean pb = r.pbLap <= 0 || ms < r.pbLap;
		long old = r.pbLap;
		if (pb && old > 0) Trophies.unlock("route_pb");
		if (pb) {
			r.pbLap = ms;
			r.pbSplits = new ArrayList<>(splits);
		}
		r.laps++;
		Config.save();
		Trackers.chat(Component.literal("[SZ] " + r.name + " lap " + r.laps + ": ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(SlayerTracker.time(ms)).withStyle(ChatFormatting.AQUA))
				.append(Component.literal(pb && old > 0 ? " · NEW PB! (was " + SlayerTracker.time(old) + ")" : old > 0 ? " · PB " + SlayerTracker.time(old) : " · first lap").withStyle(pb && old > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY)));
	}

	// ---------- the glowing boxes and numbers ----------

	private static void markers(Minecraft mc, Config.Route r) {
		if (markerTarget == target && markerRoute.equals(r.name) && targetBox != null) return;
		clearMarkers(mc);
		markerTarget = target;
		markerRoute = r.name;
		int[] p = r.points.get(target);
		targetBox = box(mc, p);
		if (r.points.size() > 1) nextBox = box(mc, r.points.get((target + 1) % r.points.size()));
		if (Config.get().routeLabels) for (int k = 0; k < Math.min(3, r.points.size()); k++) {
			int i = (target + k) % r.points.size();
			int[] q = r.points.get(i);
			String name = i < r.names.size() && !r.names.get(i).isEmpty() ? " " + r.names.get(i) : "";
			labels.add(label(mc, q, (i + 1) + name, k == 0));
		}
	}

	private static Shulker box(Minecraft mc, int[] p) {
		Shulker s = new Shulker(EntityTypes.SHULKER, mc.level);
		s.setId(newMarkerId());
		s.setPos(p[0] + 0.5, p[1], p[2] + 0.5);
		s.setInvisible(true);
		s.setNoGravity(true);
		s.setSilent(true);
		mc.level.addEntity(s);
		return s;
	}

	private static ArmorStand label(Minecraft mc, int[] p, String text, boolean first) {
		ArmorStand a = new ArmorStand(EntityTypes.ARMOR_STAND, mc.level);
		a.setId(newMarkerId());
		a.setPos(p[0] + 0.5, p[1] + (first ? 1.15 : 1.0), p[2] + 0.5);
		a.setInvisible(true);
		a.setNoGravity(true);
		a.setSilent(true);
		a.setCustomName(Component.literal(text).withStyle(first ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD));
		a.setCustomNameVisible(true);
		mc.level.addEntity(a);
		return a;
	}

	static void clearMarkers(Minecraft mc) {
		if (mc.level != null) {
			if (targetBox != null) mc.level.removeEntity(targetBox.getId(), Entity.RemovalReason.DISCARDED);
			if (nextBox != null) mc.level.removeEntity(nextBox.getId(), Entity.RemovalReason.DISCARDED);
			for (ArmorStand a : labels) mc.level.removeEntity(a.getId(), Entity.RemovalReason.DISCARDED);
		}
		targetBox = nextBox = null;
		labels.clear();
		markerTarget = -1;
	}

	/** Outline colour for Skyzen's own marker boxes (0 for anything else). */
	static int colour(Entity e) {
		int g = Goldor.colour(e);
		if (g != 0) return g;
		if (targetBox != null && e.getId() == targetBox.getId()) return TARGET;
		if (nextBox != null && e.getId() == nextBox.getId()) return NEXT;
		return 0;
	}

	/** An ID for a new marker entity (Skyzen's own, only on your screen). */
	static int newMarkerId() {
		return nextId--;
	}

	/** One of Skyzen's marker entities: not clickable, not solid. */
	public static boolean isMarker(int id) {
		return id <= -2_000_000 && id > nextId;
	}

	// ---------- HUD ----------

	static boolean visible() {
		return Config.get().routeBox.enabled && (active() != null || recording != null);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (recording != null) {
			out.add(new Stonks.Line("Recording · " + recording.name, Stonks.RED));
			out.add(new Stonks.Line(recording.points.size() + " points · teleport to add", Stonks.WHITE));
			out.add(new Stonks.Line("/sz route stop to save", Stonks.GRAY));
			return out;
		}
		Config.Route r = active();
		if (r == null || mc.player == null) {
			if (preview) {
				out.add(new Stonks.Line("Route · Galatea figs", Stonks.GOLD));
				out.add(new Stonks.Line("→ 4/27 · ↗ 38m · 12 up", Stonks.GREEN));
				out.add(new Stonks.Line("Lap 0:42 · PB 1:05.2", Stonks.WHITE));
				out.add(new Stonks.Line("Split -0.8s vs PB", Stonks.GREEN));
			}
			return out;
		}
		out.add(new Stonks.Line("Route · " + r.name, Stonks.GOLD));
		int[] p = r.points.get(Math.min(target, r.points.size() - 1));
		out.add(new Stonks.Line("→ " + (target + 1) + "/" + r.points.size() + " · " + direction(mc, p), Stonks.GREEN));
		long now = System.currentTimeMillis();
		if (lapStart > 0) out.add(new Stonks.Line("Lap " + SlayerTracker.clock(now - lapStart) + (r.pbLap > 0 ? " · PB " + SlayerTracker.time(r.pbLap) : ""), Stonks.WHITE));
		else out.add(new Stonks.Line("Go to point 1 to start the lap clock", Stonks.GRAY));
		int last = splits.size() - 1;
		if (last > 0 && r.pbSplits != null && last < r.pbSplits.size() && splits.get(last) >= 0 && r.pbSplits.get(last) >= 0) {
			long d = splits.get(last) - r.pbSplits.get(last);
			out.add(new Stonks.Line("Split " + (d <= 0 ? "-" : "+") + String.format(Locale.ROOT, "%.1fs", Math.abs(d) / 1000.0) + " vs PB", d <= 0 ? Stonks.GREEN : Stonks.RED));
		} else if (lastLapMs > 0) out.add(new Stonks.Line("Last lap " + SlayerTracker.time(lastLapMs), Stonks.GRAY));
		return out;
	}

	static String direction(Minecraft mc, int[] p) {
		double dx = p[0] + 0.5 - mc.player.getX(), dz = p[2] + 0.5 - mc.player.getZ();
		double flat = Math.sqrt(dx * dx + dz * dz);
		int dy = (int) Math.round(p[1] + 1 - mc.player.getY());
		String vert = Math.abs(dy) >= 3 ? " · " + Math.abs(dy) + (dy > 0 ? " up" : " down") : "";
		if (flat < 1.5) return "here" + vert;
		return arrow(mc, p) + " " + Math.round(flat) + "m" + vert;
	}

	static String arrow(Minecraft mc, int[] p) {
		double dx = p[0] + 0.5 - mc.player.getX(), dz = p[2] + 0.5 - mc.player.getZ();
		double rel = ((Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYRot()) % 360 + 540) % 360 - 180;
		return Chests.ARROWS[Math.floorMod((int) Math.round(rel / 45), 8)];
	}

	/** A small arrow and distance just under your crosshair, pointing at the next block. */
	static void drawCompass(GuiGraphicsExtractor g, Font font) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.get().routeCompass || mc.player == null || mc.gui.screen() != null) return;
		Config.Route r = active();
		if (r == null || recording != null) return;
		int[] p = r.points.get(Math.min(target, r.points.size() - 1));
		double dx = p[0] + 0.5 - mc.player.getX(), dz = p[2] + 0.5 - mc.player.getZ();
		String text = arrow(mc, p) + " " + Math.round(Math.sqrt(dx * dx + dz * dz)) + "m";
		g.centeredText(font, text, g.guiWidth() / 2, g.guiHeight() / 2 + 10, 0xFF55FF55);
	}

	// ---------- import / export ----------

	/** Reads routes copied from Skyblocker, Skytils or Coleweight (or a plain list of {x, y, z}). Points in order. */
	static Config.Route parse(String text, String name) {
		String s = text == null ? "" : text.trim();
		if (s.isEmpty()) throw new IllegalArgumentException("your clipboard is empty");
		String json;
		try {
			if (s.startsWith(SKYBLOCKER) || s.startsWith(SKYBLOCKER_OLD)) json = gunzip(Base64.getDecoder().decode(s.substring(s.indexOf(']') + 1).trim()));
			else if (s.startsWith(SKYTILS)) json = gunzip(Base64.getDecoder().decode(s.substring(s.indexOf(':') + 1).trim()));
			else if (s.startsWith("[") || s.startsWith("{")) json = s;
			else {
				byte[] raw = Base64.getDecoder().decode(s);
				json = raw.length > 2 && (raw[0] & 0xFF) == 0x1F && (raw[1] & 0xFF) == 0x8B ? gunzip(raw) : new String(raw, StandardCharsets.UTF_8);
			}
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("that isn't a route Skyzen can read");
		}
		JsonElement root;
		try {
			root = JsonParser.parseString(json);
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("that isn't a route Skyzen can read");
		}
		Config.Route r = new Config.Route();
		r.name = name;
		walk(root, r);
		if (r.points.isEmpty()) throw new IllegalArgumentException("no waypoints in it");
		// Coleweight numbers its points by name: put them in that order
		boolean numbered = true;
		for (String n : r.names) if (!n.matches("\\d+")) numbered = false;
		if (numbered && r.names.size() > 1) {
			List<Integer> order = new ArrayList<>();
			for (int i = 0; i < r.points.size(); i++) order.add(i);
			order.sort((a, b) -> Integer.compare(Integer.parseInt(r.names.get(a)), Integer.parseInt(r.names.get(b))));
			List<int[]> pts = new ArrayList<>();
			List<String> names = new ArrayList<>();
			for (int i : order) {
				pts.add(r.points.get(i));
				names.add("");
			}
			r.points = pts;
			r.names = names;
		}
		return r;
	}

	private static void walk(JsonElement e, Config.Route r) {
		if (e == null || e.isJsonNull()) return;
		if (e.isJsonArray()) {
			for (JsonElement x : e.getAsJsonArray()) walk(x, r);
			return;
		}
		if (!e.isJsonObject()) return;
		JsonObject o = e.getAsJsonObject();
		int[] p = null;
		if (num(o, "x") && num(o, "y") && num(o, "z")) p = new int[]{(int) Math.floor(o.get("x").getAsDouble()), (int) Math.floor(o.get("y").getAsDouble()), (int) Math.floor(o.get("z").getAsDouble())};
		else if (o.has("pos") && o.get("pos").isJsonArray() && o.getAsJsonArray("pos").size() == 3) {
			JsonArray a = o.getAsJsonArray("pos");
			p = new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()};
		}
		if (p != null) {
			if (o.has("enabled") && o.get("enabled").isJsonPrimitive() && !o.get("enabled").getAsBoolean()) return;
			r.points.add(p);
			r.names.add(nameOf(o));
			return;
		}
		for (String k : o.keySet()) walk(o.get(k), r);
	}

	private static boolean num(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber();
	}

	private static String nameOf(JsonObject o) {
		JsonElement n = o.has("name") ? o.get("name") : null;
		if (n == null && o.has("options") && o.get("options").isJsonObject() && o.getAsJsonObject("options").has("name")) n = o.getAsJsonObject("options").get("name");
		if (n == null || n.isJsonNull()) return "";
		if (n.isJsonPrimitive()) return Stonks.clean(n.getAsString());
		if (n.isJsonObject() && n.getAsJsonObject().has("text")) return Stonks.clean(n.getAsJsonObject().get("text").getAsString());
		return "";
	}

	private static String gunzip(byte[] b) {
		try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(b))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			throw new IllegalArgumentException("couldn't unpack it");
		}
	}

	/** Coleweight's format (Skyblocker and most route sites read it). */
	static String export(Config.Route r) {
		JsonArray a = new JsonArray();
		for (int i = 0; i < r.points.size(); i++) {
			int[] p = r.points.get(i);
			JsonObject o = new JsonObject();
			o.addProperty("x", p[0]);
			o.addProperty("y", p[1]);
			o.addProperty("z", p[2]);
			o.addProperty("r", 0);
			o.addProperty("g", 1);
			o.addProperty("b", 0);
			JsonObject opt = new JsonObject();
			opt.addProperty("name", String.valueOf(i + 1));
			o.add("options", opt);
			a.add(o);
		}
		return a.toString();
	}

	// ---------- /sz route ----------

	static Component load(String name) {
		Config.Route r = find(name);
		if (r == null) return Component.literal("[SZ] No route called \"" + name.trim() + "\". /sz route lists them.").withStyle(ChatFormatting.GRAY);
		Config.get().routeActive = r.name;
		Config.save();
		restart();
		return Component.literal("[SZ] Route \"" + r.name + "\" on · " + r.points.size() + " points" + (r.island.isEmpty() ? "" : " · shows on " + r.island) + ". Go to point 1.").withStyle(ChatFormatting.GREEN);
	}

	static Component off() {
		Config.get().routeActive = "";
		Config.save();
		clearMarkers(Minecraft.getInstance());
		return Component.literal("[SZ] Route off.").withStyle(ChatFormatting.GOLD);
	}

	static void restart() {
		target = 0;
		lapStart = 0;
		splits.clear();
		markerTarget = -1;
	}

	static Component startRecording(String name) {
		if (name.isBlank()) return Component.literal("[SZ] Give it a name: /sz route record Figs").withStyle(ChatFormatting.GRAY);
		Config.Route r = new Config.Route();
		r.name = name.trim();
		r.island = Hypixel.island;
		recording = r;
		Minecraft mc = Minecraft.getInstance();
		havePrev = mc.player != null;
		if (mc.player != null) {
			// start from where you are now, so even a warp straight after the command counts
			px = mc.player.getX();
			py = mc.player.getY();
			pz = mc.player.getZ();
			pIsland = Hypixel.island;
			addPoint(r, (int) Math.floor(px), (int) Math.floor(py - 0.05), (int) Math.floor(pz), "");
		}
		return Component.literal("[SZ] Recording \"" + r.name + "\". Your spot is point 1; every etherwarp or teleport adds the block you land on. /sz route add adds where you stand, /sz route undo takes one off, /sz route stop saves it.").withStyle(ChatFormatting.GREEN);
	}

	static Component stopRecording() {
		if (recording == null) return Component.literal("[SZ] Not recording a route.").withStyle(ChatFormatting.GRAY);
		Config.Route r = recording;
		recording = null;
		if (r.points.size() < 2) return Component.literal("[SZ] That route only had " + r.points.size() + " point, so it wasn't saved.").withStyle(ChatFormatting.GRAY);
		save(r);
		load(r.name);
		return Component.literal("[SZ] Saved \"" + r.name + "\" · " + r.points.size() + " points, and turned it on. /sz route export copies it to share.").withStyle(ChatFormatting.GREEN);
	}

	private static void save(Config.Route r) {
		Config c = Config.get();
		c.routes.removeIf(o -> o.name.equalsIgnoreCase(r.name));
		c.routes.add(r);
		Config.save();
	}

	static Component addHere() {
		Minecraft mc = Minecraft.getInstance();
		Config.Route r = recording != null ? recording : find(Config.get().routeActive);
		if (r == null || mc.player == null) return Component.literal("[SZ] Start one first: /sz route record <name>").withStyle(ChatFormatting.GRAY);
		addPoint(r, (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY() - 0.05), (int) Math.floor(mc.player.getZ()), "");
		if (r != recording) {
			Config.save();
			markerTarget = -1;
		}
		return Component.literal("[SZ] Point " + r.points.size() + " added to \"" + r.name + "\".").withStyle(ChatFormatting.GREEN);
	}

	static Component undo() {
		Config.Route r = recording != null ? recording : find(Config.get().routeActive);
		if (r == null || r.points.isEmpty()) return Component.literal("[SZ] Nothing to undo.").withStyle(ChatFormatting.GRAY);
		r.points.remove(r.points.size() - 1);
		if (!r.names.isEmpty()) r.names.remove(r.names.size() - 1);
		if (r != recording) Config.save();
		markerTarget = -1;
		if (target >= r.points.size()) target = 0;
		return Component.literal("[SZ] Took the last point off \"" + r.name + "\" (" + r.points.size() + " left).").withStyle(ChatFormatting.GOLD);
	}

	static Component importClipboard(String name) {
		if (name.isBlank()) return Component.literal("[SZ] Give it a name: /sz route import Figs").withStyle(ChatFormatting.GRAY);
		try {
			Config.Route r = parse(Minecraft.getInstance().keyboardHandler.getClipboard(), name.trim());
			r.island = Hypixel.island;
			save(r);
			load(r.name);
			return Component.literal("[SZ] Imported \"" + r.name + "\" · " + r.points.size() + " points, on " + (r.island.isEmpty() ? "any island" : r.island) + ". It's on now.").withStyle(ChatFormatting.GREEN);
		} catch (IllegalArgumentException e) {
			return Component.literal("[SZ] Couldn't import: " + e.getMessage() + ". Copy a route (Skyblocker, Skytils or Coleweight) first.").withStyle(ChatFormatting.RED);
		}
	}

	static Component exportClipboard(String name) {
		Config.Route r = name.isBlank() ? find(Config.get().routeActive) : find(name);
		if (r == null) return Component.literal("[SZ] Which route? /sz route export <name>").withStyle(ChatFormatting.GRAY);
		Minecraft.getInstance().keyboardHandler.setClipboard(export(r));
		return Component.literal("[SZ] Copied \"" + r.name + "\" (" + r.points.size() + " points) in Coleweight format. Skyblocker and most route sites can read it.").withStyle(ChatFormatting.GREEN);
	}

	static Component delete(String name) {
		Config c = Config.get();
		boolean gone = c.routes.removeIf(o -> o.name.equalsIgnoreCase(name.trim()));
		if (c.routeActive.equalsIgnoreCase(name.trim())) off();
		Config.save();
		return Component.literal(gone ? "[SZ] Deleted \"" + name.trim() + "\"." : "[SZ] No route called \"" + name.trim() + "\".").withStyle(gone ? ChatFormatting.GOLD : ChatFormatting.GRAY);
	}

	static Component skip(int by) {
		Config.Route r = active();
		if (r == null) return Component.literal("[SZ] No route on here.").withStyle(ChatFormatting.GRAY);
		target = Math.floorMod(target + by, r.points.size());
		lapStart = 0;   // a skipped lap doesn't count
		splits.clear();
		return Component.literal("[SZ] Next point: " + (target + 1) + "/" + r.points.size() + " (lap clock stopped until point 1).").withStyle(ChatFormatting.GOLD);
	}

	static void showList(FabricClientCommandSource src) {
		Config c = Config.get();
		if (c.routes.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No routes yet. /sz route presets has ready-made foraging routes, or /sz route record <name> and etherwarp along it, or copy one and /sz route import <name>.").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("[SZ] Routes").withStyle(ChatFormatting.GOLD));
		for (Config.Route r : c.routes)
			src.sendFeedback(Component.literal("  " + (r.name.equalsIgnoreCase(c.routeActive) ? "▶ " : "  ") + r.name + " · " + r.points.size() + " points" + (r.island.isEmpty() ? "" : " · " + r.island)
					+ (r.pbLap > 0 ? " · PB " + SlayerTracker.time(r.pbLap) + " (" + r.laps + " laps)" : "")).withStyle(r.name.equalsIgnoreCase(c.routeActive) ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		src.sendFeedback(Component.literal("  load <name> · presets · preset <name> · off · record <name> · add · undo · stop · import <name> · export [name] · delete <name> · skip · back · restart").withStyle(ChatFormatting.DARK_GRAY));
	}

	static String text() {
		Config c = Config.get();
		if (recording != null) return "Recording " + recording.name + " (" + recording.points.size() + ")";
		if (c.routeActive.isEmpty()) return c.routes.isEmpty() ? "None yet" : c.routes.size() + " saved, none on";
		Config.Route r = find(c.routeActive);
		return r == null ? "None" : r.name + " · " + (target + 1) + "/" + r.points.size();
	}
}
