package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Waypoints: coordinates people post in party, guild or co-op chat ("x: 12, y: 70, z: -40") become a beam of light with
 * a HUD line pointing to it. /sz wp add marks where you stand, /sz wp share sends your spot to party chat.
 */
public final class Waypoints {
	/** One waypoint. */
	static final class Point {
		final String name, from;
		final int x, y, z;
		final long at;

		Point(String name, String from, int x, int y, int z, long at) {
			this.name = name;
			this.from = from;
			this.x = x;
			this.y = y;
			this.z = z;
			this.at = at;
		}
	}

	static final String[] EXPIRE_CHOICES = {"1 minute", "3 minutes", "5 minutes", "10 minutes", "Never"};
	static final long[] EXPIRE_MS = {60_000, 180_000, 300_000, 600_000, Long.MAX_VALUE};
	/** "x: 12, y: 70, z: -40" (what most mods send), any case, commas optional. */
	static final Pattern XYZ = Pattern.compile("(?i)x\\s*:\\s*(-?\\d{1,7})\\s*,?\\s*y\\s*:\\s*(-?\\d{1,3})\\s*,?\\s*z\\s*:\\s*(-?\\d{1,7})");
	/** "12 70 -40" (three plain numbers), only trusted from party / guild / co-op chat. */
	static final Pattern PLAIN = Pattern.compile("(?<![\\d.])(-?\\d{1,7})[ ,]+(-?\\d{1,3})[ ,]+(-?\\d{1,7})(?![\\d.])");
	/** "Party > [MVP+] Bob: hi", "Guild > Bob [Rank]: hi", "Co-op > Bob: hi". */
	static final Pattern CHANNEL = Pattern.compile("^(Party|Guild|Co-op|Officer) > (.+?): (.*)$");
	/** All chat: "[300] ♲ [MVP+] Bob: hi" or "Bob: hi". */
	static final Pattern PUBLIC = Pattern.compile("^((?:\\[[^]]*] )*(?:\\S )?(?:\\[[^]]*] )?[A-Za-z0-9_]{2,16}): (.*)$");
	private static final Random RNG = new Random();

	static final List<Point> points = new ArrayList<>();
	private static Object world;
	private static int ticks;

	private Waypoints() {
	}

	/** "☠ You were killed by Zealot." · "☠ You died." · "☠ You burned to death." */
	static final Pattern DEATH = Pattern.compile("^☠ You (?:were killed by .+|died|burned to death|fell .+|drowned|suffocated|were .+)$");
	static int deaths;

	/** Chat line (clean text). */
	static void onChat(String clean) {
		Config c = Config.get();
		if (DEATH.matcher(clean.strip()).matches()) {
			deaths++;
			Minecraft mc = Minecraft.getInstance();
			if (c.wpDeath && mc.player != null) {
				// the message comes as you die, before Hypixel moves you, so this is where it happened
				add("Death " + deaths, "", (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()));
				world = mc.level;   // keep it if you respawn in the same world
			}
			return;
		}
		if (!c.wpFromChat) return;
		String from, text;
		boolean trusted;
		Matcher m = CHANNEL.matcher(clean);
		if (m.matches()) {
			from = sender(m.group(2));
			text = m.group(3);
			trusted = true;
		} else {
			if (c.wpOnlyParty) return;
			m = PUBLIC.matcher(clean);
			if (!m.matches()) return;
			from = sender(m.group(1));
			text = m.group(2);
			trusted = false;
		}
		Matcher p = XYZ.matcher(text);
		if (!p.find()) {
			if (!trusted) return;
			p = PLAIN.matcher(text);
			// three plain numbers only when the message is mostly them ("100 64 -200 inq"), not "need 3 4 5 more of these"
			if (!p.find() || text.length() - (p.end() - p.start()) > 20) return;
		}
		int x = Integer.parseInt(p.group(1)), y = Integer.parseInt(p.group(2)), z = Integer.parseInt(p.group(3));
		if (y < -64 || y > 320 || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000) return;
		String rest = (text.substring(0, p.start()) + " " + text.substring(p.end())).replaceAll("[|,:]+", " ").replaceAll("\\s+", " ").trim();
		if (rest.length() > 24) rest = rest.substring(0, 24).trim() + "…";
		add(rest.isEmpty() ? from : rest, from, x, y, z);
	}

	/** The player's name out of "[MVP+] Bob" or "Bob [Guild Rank]". */
	static String sender(String s) {
		String t = s.replaceAll("\\[[^]]*]", " ").replaceAll("[^A-Za-z0-9_ ]", " ").trim();
		String[] parts = t.split("\\s+");
		for (String part : parts) if (part.matches("[A-Za-z0-9_]{2,16}") && !part.matches("\\d+")) return part;
		return t.isEmpty() ? "?" : parts[0];
	}

	static Point add(String name, String from, int x, int y, int z) {
		points.removeIf(p -> p.x == x && p.y == y && p.z == z);
		Point p = new Point(name, from, x, y, z, System.currentTimeMillis());
		points.add(p);
		while (points.size() > 8) points.remove(0);
		return p;
	}

	static void tick(Minecraft mc) {
		ticks++;
		if (mc.level != world) {   // new server or island: old waypoints don't belong here
			world = mc.level;
			points.clear();
		}
		if (mc.player == null || points.isEmpty()) return;
		Config c = Config.get();
		long now = System.currentTimeMillis(), life = EXPIRE_MS[Math.floorMod(c.wpExpire, EXPIRE_MS.length)];
		points.removeIf(p -> now - p.at > life || (c.wpAutoRemove && dist(mc, p) < 4 && now - p.at > 3000));
		if (!c.wpBeam) return;
		for (Point p : points) {
			double d = dist(mc, p);
			if (d > 30) continue;   // Minecraft doesn't draw particles further away than that
			if (ticks % 3 == 0) mc.level.addParticle(ParticleTypes.END_ROD, p.x + 0.5, p.y + 1.2, p.z + 0.5, 0, 0.18, 0);
			if (ticks % 2 == 0) {
				double a = RNG.nextDouble() * Math.PI * 2;
				mc.level.addParticle(ParticleTypes.WAX_ON, p.x + 0.5 + Math.cos(a) * 0.6, p.y + 0.2, p.z + 0.5 + Math.sin(a) * 0.6, 0, 0, 0);
			}
		}
	}

	static double dist(Minecraft mc, Point p) {
		double dx = p.x + 0.5 - mc.player.getX(), dz = p.z + 0.5 - mc.player.getZ(), dy = p.y - mc.player.getY();
		return Math.sqrt(dx * dx + dz * dz + dy * dy);
	}

	static boolean visible() {
		return Config.get().wpBox.enabled && !points.isEmpty();
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Waypoints", Stonks.GOLD));
		Minecraft mc = Minecraft.getInstance();
		if (points.isEmpty() || mc.player == null) {
			if (preview) {
				out.add(new Stonks.Line("Inquisitor (Bob)", Stonks.WHITE));
				out.add(new Stonks.Line("  ↗ 34m · 12 up · 20s ago", Stonks.AQUA));
			}
			return out;
		}
		List<Point> l = new ArrayList<>(points);
		l.sort((a, b) -> Double.compare(dist(mc, a), dist(mc, b)));
		long now = System.currentTimeMillis();
		for (Point p : l.subList(0, Math.min(3, l.size()))) {
			out.add(new Stonks.Line(p.name + (p.from.isEmpty() || p.from.equals(p.name) ? "" : " (" + p.from + ")"), Stonks.WHITE));
			out.add(new Stonks.Line("  " + direction(mc, p) + " · " + age(now - p.at), Stonks.AQUA));
		}
		return out;
	}

	/** "↗ 34m · 12 up" */
	static String direction(Minecraft mc, Point p) {
		double dx = p.x + 0.5 - mc.player.getX(), dz = p.z + 0.5 - mc.player.getZ();
		double flat = Math.sqrt(dx * dx + dz * dz);
		int dy = (int) Math.round(p.y - mc.player.getY());
		String vert = Math.abs(dy) >= 3 ? " · " + Math.abs(dy) + (dy > 0 ? " up" : " down") : "";
		if (flat < 1.5) return "Here" + vert;
		double target = Math.toDegrees(Math.atan2(-dx, dz));
		double rel = ((target - mc.player.getYRot()) % 360 + 540) % 360 - 180;
		return Chests.ARROWS[Math.floorMod((int) Math.round(rel / 45), 8)] + " " + Math.round(flat) + "m" + vert;
	}

	private static String age(long ms) {
		long s = ms / 1000;
		return s < 60 ? s + "s ago" : (s / 60) + "m ago";
	}

	// ---------- /sz wp ----------

	static Component addHere(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return Component.literal("[SZ] Join a world first.");
		int x = (int) Math.floor(mc.player.getX()), y = (int) Math.floor(mc.player.getY()), z = (int) Math.floor(mc.player.getZ());
		add(name.isBlank() ? "Marked" : name.trim(), "", x, y, z);
		return Component.literal("[SZ] Waypoint \"" + (name.isBlank() ? "Marked" : name.trim()) + "\" at " + x + ", " + y + ", " + z + ".").withStyle(ChatFormatting.GREEN);
	}

	/** Sends your coordinates to party chat in the format other mods read. */
	static void share(String note) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		int x = (int) Math.floor(mc.player.getX()), y = (int) Math.floor(mc.player.getY()), z = (int) Math.floor(mc.player.getZ());
		String text = "x: " + x + ", y: " + y + ", z: " + z + (note.isBlank() ? "" : " " + note.trim());
		mc.execute(() -> {
			if (mc.player != null) mc.player.connection.sendCommand("pc " + text);
		});
	}

	static void showList(FabricClientCommandSource src) {
		Minecraft mc = Minecraft.getInstance();
		if (points.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No waypoints. Coordinates in party chat show up here, or /sz wp add <name>.").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("[SZ] Waypoints").withStyle(ChatFormatting.GOLD));
		for (int i = 0; i < points.size(); i++) {
			Point p = points.get(i);
			src.sendFeedback(Component.literal("  " + (i + 1) + ". " + p.name + (p.from.isEmpty() ? "" : " from " + p.from) + " · " + p.x + ", " + p.y + ", " + p.z
					+ (mc.player != null ? " · " + direction(mc, p) : "")).withStyle(ChatFormatting.YELLOW));
		}
		src.sendFeedback(Component.literal("  /sz wp remove <number> · /sz wp clear · /sz wp share").withStyle(ChatFormatting.DARK_GRAY));
	}

	static Component remove(int n) {
		if (n < 1 || n > points.size()) return Component.literal("[SZ] No waypoint " + n + ". /sz wp lists them.").withStyle(ChatFormatting.GRAY);
		Point p = points.remove(n - 1);
		return Component.literal("[SZ] Removed \"" + p.name + "\".").withStyle(ChatFormatting.GOLD);
	}

	static String countText() {
		return points.isEmpty() ? "None" : points.size() + " · newest " + points.get(points.size() - 1).name;
	}
}
