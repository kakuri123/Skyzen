package dev.skyzen;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * /sz record: writes what happens around you to a text file, for working out how a new boss works. It saves chat,
 * the action bar, titles, sidebar changes, and every mob and name tag near you (what it is, its name with colours,
 * size, glowing, health, what it wears) as they appear, change and leave. Only reads; nothing is sent.
 */
public final class Recorder {
	private static BufferedWriter out;
	private static Path file;
	private static long startedAt, until;
	private static int ticks, lines;
	private static final Map<Integer, String> seen = new HashMap<>();
	private static List<String> lastSidebar = List.of();
	private static String lastBar = "";

	private Recorder() {
	}

	static boolean active() {
		return out != null;
	}

	/** Starts recording for this many seconds. Returns what to tell the player. */
	static String start(int seconds) {
		if (out != null) stop();
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve("skyzen").resolve("records");
			Files.createDirectories(dir);
			file = dir.resolve("record-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt");
			out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
		} catch (IOException e) {
			out = null;
			return "Couldn't create the file: " + e.getMessage();
		}
		startedAt = System.currentTimeMillis();
		until = startedAt + seconds * 1000L;
		ticks = lines = 0;
		seen.clear();
		lastSidebar = List.of();
		lastBar = "";
		raw("Skyzen recording · " + LocalDateTime.now() + " · " + seconds + "s");
		raw("Island: " + Hypixel.island + " · area: " + Hypixel.subArea);
		raw("Lines: [seconds] CHAT/BAR/TITLE/SUBTITLE text (§ colour codes kept), SIDEBAR, + new mob, ~ changed, - gone, POS positions, HIGHLIGHT what Skyzen glowed");
		raw("Mob lines: id type @x,y,z name=... size=WxH hp=now/max head=... hand=... flags");
		return "Recording for " + seconds + "s. Do the fight, then send me " + file.getFileName() + " (in .minecraft/config/skyzen/records). /sz record stop ends it early.";
	}

	/** Stops and saves. Returns what to tell the player. */
	static String stop() {
		if (out == null) return "Not recording.";
		raw("End · " + lines + " lines");
		try {
			out.close();
		} catch (IOException ignored) {
		}
		out = null;
		return "Saved " + file.getFileName() + " (" + lines + " lines) in .minecraft/config/skyzen/records.";
	}

	static Path file() {
		return file;
	}

	/** Every client tick. */
	static void tick(Minecraft mc) {
		if (out == null) return;
		if (System.currentTimeMillis() > until) {
			Trackers.chat(Component.literal("[SZ] " + stop()).withStyle(ChatFormatting.GREEN));
			return;
		}
		if (++ticks % 10 != 0 || mc.player == null || mc.level == null) return;
		if (!Hypixel.sidebar.equals(lastSidebar)) {
			lastSidebar = Hypixel.sidebar;
			line("SIDEBAR " + String.join(" / ", lastSidebar));
		}
		Set<Integer> now = new HashSet<>();
		List<String> pos = new ArrayList<>();
		for (Entity e : mc.level.getEntitiesOfClass(Entity.class, mc.player.getBoundingBox().inflate(24))) {
			if (e == mc.player) continue;
			now.add(e.getId());
			String d = describe(e);
			String before = seen.put(e.getId(), d);
			if (before == null) line("+ " + e.getId() + " " + type(e) + " @" + at(e) + " " + d);
			else if (!before.equals(d)) line("~ " + e.getId() + " " + type(e) + " @" + at(e) + " " + d);
			if (ticks % 20 == 0 && (e instanceof LivingEntity || e.getCustomName() != null)) pos.add(e.getId() + "@" + at(e));
		}
		for (Integer id : new ArrayList<>(seen.keySet())) {
			if (!now.contains(id)) {
				seen.remove(id);
				line("- " + id);
			}
		}
		if (!pos.isEmpty()) line("POS " + String.join(" ", pos));
		flush();
	}

	static void onChat(Component message, boolean overlay) {
		if (out == null || message == null) return;
		String s = legacy(message);
		if (overlay) {
			if (s.equals(lastBar)) return;
			lastBar = s;
			line("BAR " + s);
		} else line("CHAT " + s);
	}

	/** Big text in the middle of the screen (from the title mixin). */
	public static void onTitle(String kind, Component c) {
		if (out != null && c != null) line(kind + " " + legacy(c));
	}

	/** Something Skyzen itself did, like what it highlighted. */
	static void note(String s) {
		if (out != null) line(s);
	}

	// ---------- writing ----------

	private static String describe(Entity e) {
		StringBuilder sb = new StringBuilder();
		if (e.getCustomName() != null) sb.append("name=\"").append(legacy(e.getCustomName())).append("\" ");
		sb.append(String.format(Locale.ROOT, "size=%.2fx%.2f", e.getBbWidth(), e.getBbHeight()));
		if (e instanceof LivingEntity le) {
			sb.append(String.format(Locale.ROOT, " hp=%.0f/%.0f", le.getHealth(), le.getMaxHealth()));
			String head = item(le.getItemBySlot(EquipmentSlot.HEAD)), hand = item(le.getItemBySlot(EquipmentSlot.MAINHAND));
			if (!head.isEmpty()) sb.append(" head=").append(head);
			if (!hand.isEmpty()) sb.append(" hand=").append(hand);
		}
		if (e.isInvisible()) sb.append(" invisible");
		if (e.isCurrentlyGlowing()) sb.append(" glowing");
		if (Slayer.glowColour(e) != 0) sb.append(" skyzen-glow");
		if (e.getVehicle() != null) sb.append(" riding=").append(e.getVehicle().getId());
		return sb.toString();
	}

	private static String type(Entity e) {
		String t = e.getType().toString();
		int dot = t.lastIndexOf('.');
		return dot >= 0 ? t.substring(dot + 1) : t;
	}

	private static String at(Entity e) {
		return String.format(Locale.ROOT, "%.1f,%.1f,%.1f", e.getX(), e.getY(), e.getZ());
	}

	private static String item(ItemStack st) {
		if (st == null || st.isEmpty()) return "";
		String id = Prices.key(st);
		String name = Stonks.clean(st.getHoverName().getString());
		return (id.isEmpty() ? "" : id + ":") + "\"" + name + "\"" + (st.getCount() > 1 ? "x" + st.getCount() : "");
	}

	/** The text with § colour codes put back, so colours show in the file. */
	static String legacy(Component c) {
		StringBuilder sb = new StringBuilder();
		c.visit((Style style, String text) -> {
			if (!text.isEmpty()) {
				TextColor col = style.getColor();
				if (col != null) sb.append('§').append(nearest(col.getValue()));
				if (style.isBold()) sb.append("§l");
				sb.append(text);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return sb.toString().replace("\n", "\\n");
	}

	/** Minecraft's 16 chat colours (§0-§f). */
	private static final String CODES = "0123456789abcdef";
	private static final int[] CODE_RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
			0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

	private static char nearest(int rgb) {
		char best = 'f';
		long bd = Long.MAX_VALUE;
		for (int i = 0; i < CODE_RGB.length; i++) {
			int v = CODE_RGB[i];
			long dr = ((v >> 16) & 255) - ((rgb >> 16) & 255), dg = ((v >> 8) & 255) - ((rgb >> 8) & 255), db = (v & 255) - (rgb & 255);
			long d = dr * dr + dg * dg + db * db;
			if (d < bd) {
				bd = d;
				best = CODES.charAt(i);
			}
		}
		return best;
	}

	private static void line(String s) {
		raw(String.format(Locale.ROOT, "[%7.2f] %s", (System.currentTimeMillis() - startedAt) / 1000.0, s));
	}

	private static void raw(String s) {
		if (out == null) return;
		try {
			out.write(s);
			out.newLine();
			lines++;
		} catch (IOException e) {
			out = null;
		}
	}

	private static void flush() {
		try {
			if (out != null) out.flush();
		} catch (IOException ignored) {
		}
	}
}
