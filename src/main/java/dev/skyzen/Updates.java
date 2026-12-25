package dev.skyzen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks at Skyzen's newest release on GitHub now and then and says once per version when yours is older. It only tells
 * you; it never downloads or replaces anything.
 */
public final class Updates {
	static final String API = "https://api.github.com/repos/kakuri123/Skyzen/releases/latest", PAGE = "https://github.com/kakuri123/Skyzen/releases/latest";
	private static final Pattern JAR = Pattern.compile("^skyzen-(\\d+(?:\\.\\d+)*)(?:-mc(\\d+(?:\\.\\d+)*))?\\.jar$");
	private static final long EVERY = 6 * 3_600_000L;
	/** The newest version there is, empty until it's been looked up. */
	static volatile String latest = "";
	private static volatile long checkedAt;
	private static volatile boolean checking;
	private static int ticks;

	private Updates() {
	}

	static boolean available() {
		return Config.get().updateCheck && newer(latest, SkyzenClient.VERSION);
	}

	/** Is version a later than version b ("1.10.0" is later than "1.9.2")? Anything unreadable isn't. */
	static boolean newer(String a, String b) {
		if (!a.matches("\\d+(\\.\\d+)*") || !b.matches("\\d+(\\.\\d+)*")) return false;
		String[] x = a.split("\\."), y = b.split("\\.");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0;
			if (p != q) return p > q;
		}
		return false;
	}

	static void tick(Minecraft mc) {
		Config c = Config.get();
		if (!c.updateCheck || ++ticks % 100 != 0 || mc.player == null) return;
		long now = System.currentTimeMillis();
		if (!checking && now - checkedAt > EVERY) check();
		if (available() && !latest.equals(c.updateSeen)) {
			c.updateSeen = latest;
			Config.save();
			Trackers.chat(Component.literal("[SZ] Skyzen " + latest + " is out (you have " + SkyzenClient.VERSION + "). ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal("[GET IT]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.OpenUrl(URI.create(PAGE)))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal("Opens the download page. Get the jar for Minecraft " + SkyzenClient.MINECRAFT + " and swap it for the old one in your mods folder."))))));
		}
	}

	private static void check() {
		checking = true;
		checkedAt = System.currentTimeMillis();
		CompletableFuture.runAsync(() -> {
			try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
				HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(20))
						.header("User-Agent", "Skyzen/" + SkyzenClient.VERSION).header("Accept", "application/vnd.github+json").GET().build(), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) latest = version(r.body());
			} catch (Exception e) {
				SkyzenClient.LOGGER.debug("[Skyzen] Could not look for updates", e);
			} finally {
				checking = false;
			}
		});
	}

	/** The version in the release's jar name for this Minecraft ("skyzen-1.7.0.jar" is 26.2, "skyzen-1.10.0-mc26.3.jar" says), or empty. */
	static String version(String json) {
		return version(json, SkyzenClient.MINECRAFT);
	}

	static String version(String json, String minecraft) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (!o.has("assets")) return "";
		for (JsonElement e : o.getAsJsonArray("assets")) {
			Matcher m = JAR.matcher(e.getAsJsonObject().get("name").getAsString());
			if (m.matches() && minecraft.equals(m.group(2) == null ? "26.2" : m.group(2))) return m.group(1);
		}
		return "";
	}

	static String text() {
		if (latest.isEmpty()) return "Tells you in chat when a newer Skyzen is out.";
		return available() ? "Skyzen " + latest + " is out, you have " + SkyzenClient.VERSION + "." : "You have the newest one.";
	}

	static void openPage() {
		SkyzenClient.browse(PAGE);
	}
}
