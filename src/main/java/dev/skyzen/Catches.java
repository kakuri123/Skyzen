package dev.skyzen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rare catch alerts. Reads chat for: rare sea creatures (by their spawn message), rare drops,
 * trophy fish, big treasure (Great / Outstanding catch) and double hooks.
 * Each one shows a big title in game, plays your rare sound, and goes to the second-screen alert page.
 */
public final class Catches {
	public static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
	public static final int[] RARITY_COLORS = {0xFFFFFFFF, 0xFF55FF55, 0xFF5555FF, 0xFFAA00AA, 0xFFFFAA00, 0xFFFF55FF};
	/** Settings choices for sea creatures: the lowest rarity that alerts (index into RARITIES), or off. */
	public static final String[] CREATURE_CHOICES = {"Off", "Mythic only", "Legendary and up", "Epic and up", "Rare and up"};
	private static final int[] CREATURE_MIN = {99, 5, 4, 3, 2};
	public static final String[] DROP_CHOICES = {"Off", "While fishing", "Always"};
	public static final String[] TROPHY_CHOICES = {"Off", "Diamond", "Gold and up", "Silver and up"};
	private static final String[] TROPHY_TIERS = {"BRONZE", "SILVER", "GOLD", "DIAMOND"};

	public record Creature(String name, String message, int rarity, String area) {
	}

	/** One alert, as shown in game and sent to the alert page. */
	public record Event(long seq, long at, String kind, String title, String detail, int rarity) {
	}

	private static final Map<String, Creature> BY_MESSAGE = new HashMap<>();
	private static final ArrayDeque<Event> events = new ArrayDeque<>();
	static volatile long seq;
	/** Last rod cast or bite, for "rare drops while fishing". */
	static volatile long lastFishingAt;
	/** Sea creatures (and mythic ones) seen this session, for Session Wrapped. */
	static int sessionCreatures, sessionMythics;
	private static long doubleHookAt;

	/** True if this is a sea creature's spawn message. */
	static boolean isCreatureMessage(String msg) {
		return BY_MESSAGE.containsKey(msg);
	}

	// what the in-game title shows
	static volatile long titleUntil;
	static volatile String titleText = "";
	static volatile String titleSub = "";
	static volatile int titleColor = 0xFFFFAA00;

	private static final Pattern TROPHY = Pattern.compile("TROPHY FISH! You caught (?:an? )?(.+?) (BRONZE|SILVER|GOLD|DIAMOND)!?\\s*$");
	/** The newer wording: "TROPHY FISH! You caught your 3rd SILVER Volcanic Stonefish!" */
	private static final Pattern TROPHY_NTH = Pattern.compile("TROPHY FISH! You caught your \\S+ (BRONZE|SILVER|GOLD|DIAMOND) (.+?)[.!]?\\s*$");
	private static final Pattern TREASURE = Pattern.compile("^(GREAT|OUTSTANDING) CATCH! You (?:caught|found) (.+?)[.!]?\\s*$");
	private static final Pattern DOUBLE_HOOK = Pattern.compile("Double Hook!(?: Woot woot!)?");

	private Catches() {
	}

	/** Loads the sea creature list (assets/skyzen/sea_creatures.json). */
	static void load() {
		try (InputStream in = Catches.class.getResourceAsStream("/assets/skyzen/sea_creatures.json")) {
			if (in == null) return;
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (JsonElement e : root.getAsJsonArray("creatures")) {
				JsonArray a = e.getAsJsonArray();
				int r = rarityIndex(a.get(2).getAsString());
				Creature c = new Creature(a.get(0).getAsString(), a.get(1).getAsString(), r, a.size() > 3 ? a.get(3).getAsString() : "");
				BY_MESSAGE.put(c.message(), c);
			}
		} catch (Exception e) {
			SkyzenClient.LOGGER.warn("[Skyzen] Could not read the sea creature list", e);
		}
	}

	static int creatureCount() {
		return BY_MESSAGE.size();
	}

	/** Names of the sea creatures of at least this rarity (index into RARITIES), longest first. */
	static java.util.List<String> creatureNames(int minRarity) {
		java.util.List<String> out = new java.util.ArrayList<>();
		for (Creature c : BY_MESSAGE.values()) if (c.rarity() >= minRarity && !out.contains(c.name())) out.add(c.name());
		out.sort(java.util.Comparator.comparingInt(String::length).reversed());
		return out;
	}

	static int rarityIndex(String s) {
		String u = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
		for (int i = 0; i < RARITIES.length; i++) if (RARITIES[i].equals(u)) return i;
		return u.contains("MYTHIC") ? 5 : u.contains("LEGENDARY") ? 4 : u.contains("EPIC") ? 3 : u.contains("RARE") ? 2 : 0;
	}

	// ---------- chat ----------

	/** Called for every game chat message. Never hides anything. */
	public static boolean onChat(Component message, boolean overlay) {
		if (overlay || message == null) return true;
		try {
			handle(message, Glyphs.clean(message.getString()).trim());
		} catch (Exception e) {
			SkyzenClient.LOGGER.debug("[Skyzen] Catch check failed", e);
		}
		return true;
	}

	static void handle(String msg) {
		handle(null, msg);
	}

	private static void handle(Component message, String msg) {
		if (msg.isEmpty()) return;
		Config c = Config.get();
		long now = System.currentTimeMillis();

		if (DOUBLE_HOOK.matcher(msg).find()) {
			doubleHookAt = now;
			Trophies.unlock("fi_double");
			if (c.doubleHook) alert("double", "Double Hook!", "Two sea creatures on this catch", 3);
			return;
		}
		Creature cr = BY_MESSAGE.get(msg);
		if (cr != null) {
			lastFishingAt = now;
			sessionCreatures++;
			int n = now - doubleHookAt < 3000 ? 2 : 1;
			c.seaCreatures += n;
			if (cr.rarity() >= 4) c.seaLegendary += n;
			Config.save();
			if (cr.name().endsWith("Shark")) Trophies.unlock("fi_shark");
			if (cr.rarity() >= 5) {
				sessionMythics++;
				Trophies.unlock("mythic_sc");
			}
			if (cr.rarity() >= CREATURE_MIN[Math.floorMod(c.rareCreatures, CREATURE_MIN.length)])
				alert("creature", cr.name() + (now - doubleHookAt < 3000 ? " ×2" : ""), RARITIES[cr.rarity()] + " sea creature" + (cr.area().isEmpty() ? "" : " · " + cr.area()), cr.rarity());
			return;
		}
		Matcher m = TROPHY.matcher(msg), nth = TROPHY_NTH.matcher(msg);
		boolean isNth = nth.find();
		if (isNth || m.find()) {
			lastFishingAt = now;
			String fish = isNth ? nth.group(2) : m.group(1), tierName = isNth ? nth.group(1) : m.group(2);
			int tier = indexOf(TROPHY_TIERS, tierName);
			int min = switch (Math.floorMod(c.trophyFish, 4)) { case 1 -> 3; case 2 -> 2; case 3 -> 1; default -> 99; };
			if (tier == 3) Trophies.unlock("diamond_fish");
			c.trophyFishBest = Math.max(c.trophyFishBest, tier + 1);
			c.trophyFishKinds.add(fish);
			Config.save();
			if (tier >= min) alert("trophy", fish + " " + tierName, "Trophy fish", tier == 3 ? 5 : tier == 2 ? 4 : 2);
			return;
		}
		m = TREASURE.matcher(msg);
		if (m.find()) {
			lastFishingAt = now;
			if (m.group(1).equals("OUTSTANDING")) Trophies.unlock("outstanding");
			if (c.bigTreasure) alert("treasure", m.group(1) + " CATCH!", clip(m.group(2), 48), m.group(1).equals("OUTSTANDING") ? 5 : 4);
			return;
		}
		Drops.Drop d = Drops.parse(msg);
		if (d == null) return;
		int mode = Math.floorMod(c.rareDrops, 3);
		boolean fishing = Fishing.fishingNow || now - lastFishingAt < 5 * 60_000;
		if (mode == 0 || (mode == 1 && !fishing)) return;
		int rarity = Drops.rarity(message, d);
		Trackers.whenPriced(() -> {
			if (System.currentTimeMillis() - now > 30_000) return;   // prices took too long: old news
			drop(d, rarity);
		});
	}

	/** A drop, once it can be priced: only the ones that are really worth something make a fuss. */
	private static void drop(Drops.Drop d, int rarity) {
		if (!Drops.rare(d, rarity, Drops.MIN[Math.floorMod(Config.get().rareDropMin, Drops.MIN.length)])) return;
		double v = Drops.value(d, rarity);
		String title = clip((d.count() > 1 ? d.count() + "x " : "") + d.name(), 40), detail = d.kind() + " DROP!" + (v > 0 ? " · " + Flips.coins(v) : "");
		int r = Math.max(rarity, d.big() ? 5 : 3);
		// a drop card is on its way: it has its own sounds, so only the alert page hears about it
		if (DropCard.claims(d, rarity)) addEvent("drop", title, detail, r);
		else alert("drop", title, detail, r);
	}

	/** Adds an alert to the list the alert page reads. Also used by the Stonks warning. */
	static Event addEvent(String kind, String title, String detail, int rarity) {
		synchronized (events) {
			Event e = new Event(seq + 1, System.currentTimeMillis(), kind, title, detail, Math.max(0, Math.min(5, rarity)));
			events.addLast(e);
			while (events.size() > 20) events.removeFirst();
			seq = e.seq();
			return e;
		}
	}

	/** Shows the big title in the middle of the screen for ms milliseconds. */
	static void showTitle(String title, String detail, int color, long ms) {
		titleText = title;
		titleSub = detail;
		titleColor = color;
		titleUntil = System.currentTimeMillis() + ms;
	}

	private static void alert(String kind, String title, String detail, int rarity) {
		Event e = addEvent(kind, title, detail, rarity);
		Config c = Config.get();
		if (c.rareTitle) showTitle(title, detail, RARITY_COLORS[e.rarity()], 3500);
		if (c.rareSound) {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> Fishing.playAlert(c.rareSoundType));
		}
	}

	/** Test button in the settings window and /sz rare. */
	public static void test() {
		alert("creature", "Lord Jawbus", "MYTHIC sea creature · test alert", 5);
	}

	/** Recent alerts for the page, as JSON (link thread). */
	static String eventsJson() {
		List<Event> copy;
		synchronized (events) {
			copy = new ArrayList<>(events);
		}
		StringBuilder sb = new StringBuilder("[");
		for (int i = 0; i < copy.size(); i++) {
			Event e = copy.get(i);
			if (i > 0) sb.append(',');
			sb.append("{\"seq\":").append(e.seq()).append(",\"at\":").append(e.at())
					.append(",\"kind\":").append(q(e.kind())).append(",\"title\":").append(q(e.title()))
					.append(",\"detail\":").append(q(e.detail())).append(",\"rarity\":").append(q(RARITIES[e.rarity()])).append('}');
		}
		return sb.append(']').toString();
	}

	private static String q(String s) {
		JsonObject o = new JsonObject();
		o.addProperty("v", s);
		String t = o.toString();
		return t.substring(5, t.length() - 1);
	}

	private static int indexOf(String[] a, String v) {
		for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
		return -1;
	}

	private static String clip(String s, int max) {
		return s.length() > max ? s.substring(0, max - 1) + "…" : s;
	}
}
