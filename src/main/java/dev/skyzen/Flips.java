package dev.skyzen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Flip list, chat messages and the commands the web page may ask for. */
public final class Flips {
	public static final int MAX_LIST = 20;

	/** Only these commands can ever be sent. They open a page; they never buy anything. */
	private static final Pattern VIEW_AUCTION = Pattern.compile("^/viewauction [0-9a-fA-F-]{32,36}$");
	private static final Pattern BAZAAR = Pattern.compile("^/bz [A-Za-z0-9 '()\\-.,:]{1,60}$");

	record Flip(String name, String detail, double profit, String cmd) {
	}

	/** A flip sent as an alert. The open key takes them newest first. */
	private record Alert(Flip flip, long at) {
	}

	/** Alerts older than this have probably sold, so the key skips them. */
	private static final long ALERT_TTL = 3 * 60_000;
	private static final Deque<Alert> recent = new ArrayDeque<>();

	/** A flip alert as the HUD shows it. */
	record Shown(String name, double profit, long at) {
	}

	/** Up to n alerts that have not been opened yet and are still fresh, newest first. */
	static List<Shown> forHud(int n) {
		List<Shown> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		synchronized (recent) {
			for (Alert a : recent) {
				if (out.size() >= n) break;
				if (now - a.at() <= ALERT_TTL) out.add(new Shown(a.flip().name(), a.flip().profit(), a.at()));
			}
		}
		return out;
	}

	private static volatile List<Flip> list = List.of();
	private static volatile boolean muted = false;
	private static volatile long lastContact = 0;
	private static long windowStart = 0;
	private static int windowCount = 0;

	private Flips() {
	}

	static boolean allowed(String cmd) {
		return cmd != null && (VIEW_AUCTION.matcher(cmd).matches() || BAZAAR.matcher(cmd).matches());
	}

	// ---------- HTTP handlers (run on the link thread) ----------

	static String ping() {
		lastContact = System.currentTimeMillis();
		boolean inGame = Minecraft.getInstance().player != null;
		return "{\"ok\":true,\"mod\":\"skyzen\",\"version\":\"" + SkyzenClient.VERSION + "\",\"inGame\":" + inGame + ",\"muted\":" + muted + "}";
	}

	static String open(String body) {
		lastContact = System.currentTimeMillis();
		String cmd = str(parse(body), "cmd");
		if (!allowed(cmd)) return error("That command is not allowed");
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return error("Join a server first");
		mc.execute(() -> runCommand(cmd));
		return "{\"ok\":true}";
	}

	static String notify(String body) {
		lastContact = System.currentTimeMillis();
		List<Flip> flips = readFlips(parse(body), 5);
		if (muted || flips.isEmpty()) return "{\"ok\":true,\"shown\":0}";
		if (!rateOk(flips.size())) return error("Too many messages, slow down");
		long now = System.currentTimeMillis();
		synchronized (recent) {
			// the page sends the best flip first; keep it at the front so one key press opens it
			for (int i = flips.size() - 1; i >= 0; i--) if (allowed(flips.get(i).cmd())) recent.addFirst(new Alert(flips.get(i), now));
			while (recent.size() > 20) recent.removeLast();
		}
		Minecraft mc = Minecraft.getInstance();
		Flip best = flips.get(0);
		mc.execute(() -> {
			if (mc.player == null) return;
			Config c = Config.get();
			if (c.chatAlerts) for (Flip f : flips) mc.player.sendSystemMessage(line(f, 0));
			if (c.alertSound) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.0f));
			if (c.actionBar && allowed(best.cmd())) mc.player.sendOverlayMessage(Component.literal("Flip: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(best.name()).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(best.profit() > 0 ? " +" + coins(best.profit()) : "").withStyle(ChatFormatting.GREEN))
					.append(Component.literal("  press ").withStyle(ChatFormatting.GRAY))
					.append(keyName().copy().withStyle(ChatFormatting.AQUA))
					.append(Component.literal(" to open").withStyle(ChatFormatting.GRAY)));
		});
		return "{\"ok\":true,\"shown\":" + flips.size() + "}";
	}

	static String setList(String body) {
		lastContact = System.currentTimeMillis();
		list = List.copyOf(readFlips(parse(body), MAX_LIST));
		return "{\"ok\":true,\"count\":" + list.size() + "}";
	}

	// ---------- /sz commands (run on the game thread) ----------

	static void showList(FabricClientCommandSource source) {
		List<Flip> l = list;
		if (l.isEmpty()) {
			source.sendFeedback(Component.literal("[SZ] No flips yet. Open the Skyzen page (/sz app) and scan the auction house.").withStyle(ChatFormatting.GRAY));
			return;
		}
		source.sendFeedback(Component.literal("[SZ] Top flips. Click OPEN or use /sz open <number>:").withStyle(ChatFormatting.GOLD));
		for (int i = 0; i < l.size(); i++) source.sendFeedback(line(l.get(i), i + 1));
	}

	static void openNumber(FabricClientCommandSource source, int number) {
		List<Flip> l = list;
		if (number > l.size()) {
			source.sendError(Component.literal("[SZ] There is no flip number " + number + ". Type /sz to see the list."));
			return;
		}
		Flip f = l.get(number - 1);
		if (!allowed(f.cmd())) {
			source.sendError(Component.literal("[SZ] That flip has no auction to open."));
			return;
		}
		runCommand(f.cmd());
	}

	/** Opens the newest alert not opened yet (the open key and /sz last). Game thread only. */
	static void openLatest() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Flip next = null;
		long now = System.currentTimeMillis();
		synchronized (recent) {
			for (Iterator<Alert> it = recent.iterator(); it.hasNext(); ) {
				Alert a = it.next();
				it.remove();
				if (now - a.at() <= ALERT_TTL) {
					next = a.flip();
					break;
				}
			}
		}
		if (next == null) {
			mc.player.sendOverlayMessage(Component.literal("[SZ] No new flips yet. Type /sz for the list.").withStyle(ChatFormatting.GRAY));
			return;
		}
		mc.player.sendOverlayMessage(Component.literal("Opening " + next.name()).withStyle(ChatFormatting.GOLD));
		runCommand(next.cmd());
	}

	static Component keyName() {
		KeyMapping k = SkyzenClient.openKey;
		return k == null || k.isUnbound() ? Component.literal("/sz last") : k.getTranslatedKeyMessage();
	}

	static void setMuted(FabricClientCommandSource source, boolean mute) {
		muted = mute;
		source.sendFeedback(Component.literal(mute ? "[SZ] Flip alerts muted. /sz unmute turns them back on." : "[SZ] Flip alerts on.").withStyle(ChatFormatting.GOLD));
	}

	/** Short link status for the settings screen. */
	static String linkStatus() {
		if (!SkyzenClient.SERVER.isRunning()) return "port " + LinkServer.PORT + " is busy";
		long ago = lastContact == 0 ? -1 : (System.currentTimeMillis() - lastContact) / 1000;
		return ago < 0 ? "waiting for the page" : ago < 30 ? "page connected" : "page seen " + ago + "s ago";
	}

	static void status(FabricClientCommandSource source, LinkServer server) {
		String link = server.isRunning() ? "running on 127.0.0.1:" + LinkServer.PORT : "not running (port " + LinkServer.PORT + " is busy)";
		long ago = lastContact == 0 ? -1 : (System.currentTimeMillis() - lastContact) / 1000;
		String page = ago < 0 ? "has not connected yet" : ago < 30 ? "is connected" : "last connected " + ago + "s ago";
		source.sendFeedback(Component.literal("[SZ] Link " + link + ". The Skyzen page " + page + ". Alerts are " + (muted ? "muted" : "on") + ".").withStyle(ChatFormatting.GOLD));
	}

	// ---------- helpers ----------

	private static void runCommand(String cmd) {
		Minecraft mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null || !allowed(cmd)) return;
		player.connection.sendCommand(cmd.substring(1));
	}

	private static MutableComponent line(Flip f, int number) {
		MutableComponent msg = Component.literal("[SZ] ").withStyle(ChatFormatting.GOLD);
		if (number > 0) msg.append(Component.literal(number + ". ").withStyle(ChatFormatting.DARK_GRAY));
		msg.append(Component.literal(f.name()).withStyle(ChatFormatting.WHITE));
		if (!f.detail().isEmpty()) msg.append(Component.literal(" " + f.detail()).withStyle(ChatFormatting.GRAY));
		if (f.profit() > 0) msg.append(Component.literal(" +" + coins(f.profit())).withStyle(ChatFormatting.GREEN));
		if (allowed(f.cmd())) {
			String cmd = f.cmd();
			msg.append(Component.literal(" [OPEN]").withStyle(style -> style
					.withColor(ChatFormatting.AQUA)
					.withBold(true)
					.withClickEvent(new ClickEvent.RunCommand(cmd))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + cmd)))));
		}
		return msg;
	}

	private static synchronized boolean rateOk(int n) {
		long now = System.currentTimeMillis();
		if (now - windowStart > 10_000) {
			windowStart = now;
			windowCount = 0;
		}
		windowCount += n;
		return windowCount <= 8;
	}

	private static List<Flip> readFlips(JsonObject root, int max) {
		List<Flip> out = new ArrayList<>();
		if (root == null || !root.has("flips") || !root.get("flips").isJsonArray()) return out;
		JsonArray arr = root.getAsJsonArray("flips");
		for (JsonElement el : arr) {
			if (out.size() >= max) break;
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			String name = clean(str(o, "name"), 48);
			if (name.isEmpty()) continue;
			double profit = 0;
			try {
				if (o.has("profit")) profit = o.get("profit").getAsDouble();
			} catch (RuntimeException ignored) {
			}
			out.add(new Flip(name, clean(str(o, "detail"), 60), profit, str(o, "cmd")));
		}
		return out;
	}

	private static JsonObject parse(String body) {
		try {
			JsonElement el = JsonParser.parseString(body == null ? "" : body);
			return el.isJsonObject() ? el.getAsJsonObject() : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static String str(JsonObject o, String key) {
		try {
			return o != null && o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString().trim() : "";
		} catch (RuntimeException e) {
			return "";
		}
	}

	/** Strips colour codes and control characters and limits the length. */
	private static String clean(String s, int max) {
		String t = s.replaceAll("§.", "").replaceAll("\\p{Cntrl}", "");
		return t.length() > max ? t.substring(0, max) : t;
	}

	private static String error(String message) {
		JsonObject o = new JsonObject();
		o.addProperty("ok", false);
		o.addProperty("error", message);
		return o.toString();
	}

	static String coins(double n) {
		double a = Math.abs(n);
		if (a >= 1e12) return trim(n / 1e12) + "T";
		if (a >= 1e9) return trim(n / 1e9) + "B";
		if (a >= 1e6) return trim(n / 1e6) + "M";
		if (a >= 1e3) return trim(n / 1e3) + "k";
		return String.valueOf(Math.round(n));
	}

	private static String trim(double v) {
		String s = String.format(Locale.ROOT, Math.abs(v) >= 100 ? "%.0f" : "%.2f", v);
		return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
	}
}
