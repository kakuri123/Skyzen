package dev.skyzen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Item prices for the Zealot and gambling trackers.
 * Bazaar items: Hypixel's bazaar. Auction items: the public lowest-BIN list Skyblocker uses (hysky.de).
 * Item names to IDs and NPC prices: Hypixel's item list. Only downloads while a tracker is in use.
 */
public final class Prices {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	/** id -> {instant sell (top buy order), sell offer (just under the lowest offer), lowest sell offer} */
	private static volatile Map<String, double[]> bazaar = Map.of();
	private static volatile Map<String, Double> bins = Map.of();
	private static volatile Map<String, Double> npc = Map.of();
	/** normalised item name -> id */
	private static volatile Map<String, String> idByName = Map.of();
	/** id -> name as Hypixel writes it */
	private static volatile Map<String, String> nameById = Map.of();
	static volatile long bazaarAt, binsAt, itemsAt;
	private static volatile boolean fetching;
	/** Bazaar every minute instead of every 5 (while the order watcher has orders to check). */
	static volatile boolean fastBazaar;
	private static long lastTry;

	private Prices() {
	}

	/** Keeps prices fresh: bazaar every 5 min, BINs every 10 min, item list every 6 h. Call from the game thread. */
	static void keepFresh() {
		long now = System.currentTimeMillis();
		boolean bz = now - bazaarAt > (fastBazaar ? 60_000 : 5 * 60_000), bin = now - binsAt > 10 * 60_000, items = now - itemsAt > 6 * 3_600_000L;
		if (fetching || !(bz || bin || items) || now - lastTry < (fastBazaar ? 20_000 : 60_000)) return;
		lastTry = now;
		fetching = true;
		CompletableFuture.runAsync(() -> {
			try {
				if (items) loadItems();
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not load the item list: {}", e.toString());
			}
			try {
				if (bz) loadBazaar();
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not load bazaar prices: {}", e.toString());
			}
			try {
				if (bin) loadBins();
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not load lowest BINs: {}", e.toString());
			} finally {
				fetching = false;
			}
		});
	}

	static boolean ready() {
		return bazaarAt > 0;
	}

	/** Coins one of this item is worth: bazaar (sell offer or instant sell, from settings), else lowest BIN, else NPC price. */
	public static double price(String id) {
		if (id == null || id.isEmpty()) return 0;
		double[] b = bazaar.get(id);
		if (b != null) {
			boolean insta = "insta".equals(Config.get().trackPriceMode);
			double v = insta ? b[0] : b[1];
			if (v <= 0) v = insta ? b[1] : b[0];
			if (v > 0) return v;
		}
		Double bin = bins.get(id);
		if (bin != null && bin > 0) return bin;
		Double n = npc.get(id);
		return n != null ? n : 0;
	}

	/** Bazaar {instant sell, sell offer} for an item, or null if it isn't on the bazaar. */
	static double[] bazaar(String id) {
		return id == null ? null : bazaar.get(id);
	}

	/** Highest buy order on the bazaar (what instant-selling gets you), or 0. */
	static double topBuyOrder(String id) {
		double[] b = bazaar(id);
		return b == null ? 0 : b[0];
	}

	/** Lowest sell offer on the bazaar (what instant-buying costs), or 0. */
	static double lowestOffer(String id) {
		double[] b = bazaar(id);
		if (b == null) return 0;
		if (b.length > 2 && b[2] > 0) return b[2];
		return b[1] > 0 ? Math.round((b[1] + 0.1) * 10) / 10.0 : 0;
	}

	/** What buying one costs right now: lowest bazaar offer, else lowest BIN, else 0. */
	static double buyPrice(String id) {
		double ask = lowestOffer(id);
		if (ask > 0) return ask;
		double[] b = bazaar(id);
		if (b != null && b[0] > 0) return b[0];
		return bin(id);
	}

	/** Cheapest item whose ID starts with prefix (bazaar offer or lowest BIN): {price, id}, or null. */
	static Object[] cheapest(String prefix) {
		double best = 0;
		String bestId = null;
		for (String id : bazaar.keySet()) {
			if (!id.startsWith(prefix)) continue;
			double v = lowestOffer(id);
			if (v > 0 && (bestId == null || v < best)) {
				best = v;
				bestId = id;
			}
		}
		for (Map.Entry<String, Double> e : bins.entrySet()) {
			if (!e.getKey().startsWith(prefix) || e.getValue() == null || e.getValue() <= 0) continue;
			if (bestId == null || e.getValue() < best) {
				best = e.getValue();
				bestId = e.getKey();
			}
		}
		return bestId == null ? null : new Object[]{best, bestId};
	}

	/** Lowest BIN, or 0. */
	static double bin(String id) {
		Double v = id == null ? null : bins.get(id);
		return v == null ? 0 : v;
	}

	/** NPC sell price, or 0. */
	static double npc(String id) {
		Double v = id == null ? null : npc.get(id);
		return v == null ? 0 : v;
	}

	/** Item name for an ID ("Enchanted Diamond"), or a tidied ID. */
	static String name(String id) {
		String n = nameById.get(id);
		return n != null ? n : Gamble.pretty(id);
	}

	/** Best match for something typed ("hype", "e diamond"): exact name, then starts with, then contains (shortest wins). */
	static String search(String typed) {
		String q = norm(typed);
		if (q.isEmpty()) return null;
		String exact = idByName.get(q);
		if (exact != null) return exact;
		String upper = typed.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		if (bazaar.containsKey(upper) || bins.containsKey(upper)) return upper;
		String best = null;
		int bestScore = Integer.MAX_VALUE;
		String[] words = q.split(" ");
		for (Map.Entry<String, String> e : idByName.entrySet()) {
			String n = e.getKey();
			int score;
			if (n.startsWith(q)) score = n.length();
			else if (n.contains(q)) score = 1000 + n.length();
			else {
				boolean all = true;
				for (String w : words) if (!n.contains(w)) all = false;
				if (!all) continue;
				score = 2000 + n.length();
			}
			// items with a price first
			if (!bazaar.containsKey(e.getValue()) && !bins.containsKey(e.getValue())) score += 5000;
			if (score < bestScore) {
				bestScore = score;
				best = e.getValue();
			}
		}
		return best;
	}

	/** Every item name (tidied: lower case, letters and numbers) → its ID, for finding names in text. */
	static Map<String, String> namesForSearch() {
		return idByName;
	}

	/** Item ID for a name as shown in chat or sack messages ("Superior Dragon Fragment"), or null. */
	static String idForName(String name) {
		return idByName.get(norm(name));
	}

	static String norm(String name) {
		String s = Stonks.clean(name).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' -]", " ").replaceAll("\\s+", " ").trim();
		return s;
	}

	/** SkyBlock ID of an item stack, "" if none. Pets become their BIN key (LVL_1_EPIC_ENDER_DRAGON). */
	static String key(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		String id = tag.getStringOr("id", "");
		if (id.equals("PET")) {
			try {
				JsonObject info = JsonParser.parseString(tag.getStringOr("petInfo", "{}")).getAsJsonObject();
				String type = info.has("type") ? info.get("type").getAsString() : "";
				String tier = info.has("tier") ? info.get("tier").getAsString() : "";
				if (!type.isEmpty() && !tier.isEmpty()) return "LVL_1_" + tier + "_" + type;
			} catch (Exception ignored) {
			}
		}
		return id;
	}

	// ---------- downloads ----------

	private static InputStream get(String url) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(40)).header("User-Agent", "Skyzen/" + SkyzenClient.VERSION).GET().build();
		HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
		if (res.statusCode() != 200) {
			res.body().close();
			throw new IllegalStateException("HTTP " + res.statusCode());
		}
		return res.body();
	}

	private static void loadBazaar() throws Exception {
		Map<String, double[]> out = new HashMap<>();
		try (JsonReader r = new JsonReader(new InputStreamReader(get("https://api.hypixel.net/v2/skyblock/bazaar"), StandardCharsets.UTF_8))) {
			r.beginObject();
			while (r.hasNext()) {
				if (!r.nextName().equals("products")) {
					r.skipValue();
					continue;
				}
				r.beginObject();
				while (r.hasNext()) {
					String id = r.nextName();
					JsonObject p = JsonParser.parseReader(r).getAsJsonObject();
					double insta = top(p, "sell_summary"), ask = top(p, "buy_summary");
					double offer = ask > 0 ? Math.round((ask - 0.1) * 10) / 10.0 : 0;
					if (insta <= 0 || offer <= 0) {
						JsonObject q = p.has("quick_status") && p.get("quick_status").isJsonObject() ? p.getAsJsonObject("quick_status") : null;
						if (q != null) {
							if (insta <= 0 && q.has("sellPrice")) insta = q.get("sellPrice").getAsDouble();
							if (offer <= 0 && q.has("buyPrice")) offer = q.get("buyPrice").getAsDouble();
						}
					}
					out.put(id, new double[]{insta, offer, ask > 0 ? ask : offer > 0 ? offer + 0.1 : 0});
				}
				r.endObject();
			}
		}
		if (!out.isEmpty()) {
			bazaar = out;
			bazaarAt = System.currentTimeMillis();
		}
	}

	private static double top(JsonObject p, String side) {
		JsonElement e = p.get(side);
		if (e == null || !e.isJsonArray()) return 0;
		JsonArray a = e.getAsJsonArray();
		if (a.isEmpty() || !a.get(0).isJsonObject()) return 0;
		JsonElement v = a.get(0).getAsJsonObject().get("pricePerUnit");
		return v == null ? 0 : v.getAsDouble();
	}

	private static void loadBins() throws Exception {
		Map<String, Double> out = new HashMap<>();
		try (JsonReader r = new JsonReader(new InputStreamReader(get("https://hysky.de/api/auctions/lowestbins"), StandardCharsets.UTF_8))) {
			r.beginObject();
			while (r.hasNext()) {
				String id = r.nextName();
				if (r.peek() == JsonToken.NUMBER) out.put(id, r.nextDouble());
				else r.skipValue();
			}
			r.endObject();
		}
		if (!out.isEmpty()) {
			bins = out;
			binsAt = System.currentTimeMillis();
		}
	}

	private static void loadItems() throws Exception {
		Map<String, String> names = new HashMap<>();
		Map<String, String> display = new HashMap<>();
		Map<String, Double> sell = new HashMap<>();
		try (JsonReader r = new JsonReader(new InputStreamReader(get("https://api.hypixel.net/v2/resources/skyblock/items"), StandardCharsets.UTF_8))) {
			r.beginObject();
			while (r.hasNext()) {
				if (!r.nextName().equals("items")) {
					r.skipValue();
					continue;
				}
				r.beginArray();
				while (r.hasNext()) {
					JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
					if (!o.has("id") || !o.has("name")) continue;
					String id = o.get("id").getAsString();
					names.putIfAbsent(norm(o.get("name").getAsString()), id);
					display.put(id, Stonks.clean(o.get("name").getAsString()));
					if (o.has("npc_sell_price")) sell.put(id, o.get("npc_sell_price").getAsDouble());
				}
				r.endArray();
			}
		}
		if (!names.isEmpty()) {
			idByName = names;
			nameById = display;
			npc = sell;
			itemsAt = System.currentTimeMillis();
		}
	}

	/** For tests: set NPC prices directly. */
	static void setNpcForTest(Map<String, Double> sell) {
		npc = sell;
	}

	/** For tests: set prices directly. */
	static void setForTest(Map<String, double[]> bz, Map<String, Double> bin, Map<String, String> names) {
		bazaar = bz;
		bins = bin;
		Map<String, String> n = new HashMap<>();
		Map<String, String> d = new HashMap<>();
		names.forEach((k, v) -> {
			n.put(norm(k), v);
			d.put(v, k);
		});
		idByName = n;
		nameById = d;
		bazaarAt = binsAt = itemsAt = System.currentTimeMillis();
	}
}
