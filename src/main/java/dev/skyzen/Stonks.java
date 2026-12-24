package dev.skyzen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stock of Stonks profit tracker.
 * While Diaz is mayor with Stock Exchange, Richard runs a Stonks Auction every SkyBlock month (10h 20m).
 * Your bid's placement decides how many stocks you get (top 100: 25 ... everyone else: 1).
 * This reads Richard's menu (tiers, minimum bids, your bid, time left), prices stocks from the bazaar,
 * and keeps a history of your rounds with the profit of each.
 */
public final class Stonks {
	static final String STOCK_ID = "STOCK_OF_STONKS";
	static final double BZ_TAX = 0.0125;
	static final long MIN_BID = 2_000_000L;

	// lines in the "Stonks Auction" item (same wording SkyHanni reads)
	private static final Pattern TOP = Pattern.compile("TOP ([\\d,]+) - Stock of Stonks x(\\d+)");
	private static final Pattern TIER_BID = Pattern.compile("Minimum Bid: ([\\d,]+) Coins");
	private static final Pattern YOUR_BID = Pattern.compile("Your current bid: (?:None|([\\d,]+) Coins)");
	private static final Pattern ENDS = Pattern.compile("Auction ends in ((?:\\d+[dhms] ?)+)");
	private static final Pattern PART = Pattern.compile("(\\d+)([dhms])");

	/** A placement tier: bid at least minBid to get this many stocks. */
	record Tier(String place, int rank, int stocks, long minBid) {
		double perStock() {
			return (double) Math.max(minBid, MIN_BID) / Math.max(1, stocks);
		}
	}

	// SkyBlock calendar: a month is 10h 20m, counted from the start of Year 1 (the same numbers SkyHanni uses).
	// Rounds end when a SkyBlock month ends, so the end time is known even before you open Richard's menu.
	static final long SB_EPOCH = 1_559_829_300_000L, SB_MONTH = 37_200_000L;

	/** Settings choices for the "round is ending" warning. */
	public static final String[] WARN_CHOICES = {"Off", "1 min", "2 min", "5 min", "10 min", "15 min"};
	static final int[] WARN_MINS = {0, 1, 2, 5, 10, 15};
	/** End of the round already warned about, so each round warns once. */
	private static long warnedEnd;
	private static long lastMayorTry;
	/** Round end and your bid, for the alert page (read on the link thread). */
	static volatile long pageEnd;
	static volatile long pageBid;

	static List<Tier> tiers = List.of();
	static long tiersSeenAt;
	/** End of the round shown in the menu, from the last read, and when that read was. */
	static long menuRoundEnd;
	static long menuSeenAt;

	// bazaar and mayor data, fetched in the background
	static volatile double offerPrice;
	static volatile double instaPrice;
	static volatile long priceAt;
	static volatile boolean exchangeOn;
	static volatile boolean exchangeKnown;
	static volatile String mayorName = "";
	private static volatile boolean fetching;
	private static long lastPriceTry;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

	private static int ticks;
	private static int lastStockCount = -1;
	/** When Richard's Stonks Auction menu was last open: stocks only count as a round's payout around then. */
	static long auctionMenuAt;
	/** How long after closing Richard's menu stocks can still arrive and count. */
	static final long CLAIM_WINDOW = 20_000;
	private static long hintedFor;

	private Stonks() {
	}

	// ---------- reading Richard's menu ----------

	static boolean isStonksMenu(Minecraft mc) {
		return mc.gui.screen() instanceof AbstractContainerScreen<?> s && clean(s.getTitle().getString()).contains("Stonks Auction");
	}

	static List<String> lore(ItemStack stack) {
		List<String> out = new ArrayList<>();
		for (Component c : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).styledLines()) out.add(clean(c.getString()));
		return out;
	}

	/** Reads the lore of the "Stonks Auction" item. Returns false if the lines are not that item. */
	static boolean read(List<String> lines) {
		List<Tier> found = new ArrayList<>();
		String place = null;
		int rank = 0, stocks = 0;
		Long bid = null;
		long endsIn = -1;
		for (String line : lines) {
			Matcher m = TOP.matcher(line);
			if (m.find()) {
				place = "TOP " + m.group(1);
				rank = parseInt(m.group(1));
				stocks = Integer.parseInt(m.group(2));
				continue;
			}
			m = TIER_BID.matcher(line);
			if (m.find() && place != null) {
				found.add(new Tier(place, rank, stocks, parseLong(m.group(1))));
				place = null;
				continue;
			}
			m = YOUR_BID.matcher(line);
			if (m.find()) {
				bid = m.group(1) == null ? 0L : parseLong(m.group(1));
				continue;
			}
			m = ENDS.matcher(line);
			if (m.find()) endsIn = parseDuration(m.group(1));
		}
		if (found.isEmpty() && bid == null && endsIn < 0) return false;
		long now = System.currentTimeMillis();
		if (!found.isEmpty()) {
			found.sort(Comparator.comparingInt(Tier::stocks).reversed());
			tiers = List.copyOf(found);
			tiersSeenAt = now;
		}
		if (endsIn >= 0) {
			menuRoundEnd = now + endsIn;
			menuSeenAt = now;
		}
		if (bid != null && bid > 0 && menuRoundEnd > now) recordBid(bid, menuRoundEnd);
		return true;
	}

	/** Saves your bid for the round that ends at roundEnd (one round per end time, 5 min tolerance). */
	static void recordBid(long bid, long roundEnd) {
		Config c = Config.get();
		Config.Round r = roundAt(roundEnd);
		if (r == null) {
			r = new Config.Round();
			r.endsAt = roundEnd;
			c.rounds.add(r);
		}
		Tier t = tierFor(bid);
		int expected = t != null ? t.stocks() : bid >= MIN_BID ? 1 : 0;
		String place = t != null ? t.place() : bid >= MIN_BID ? "everyone else" : "";
		if (r.bid != bid || r.expected != expected || !place.equals(r.place)) {
			r.bid = bid;
			r.expected = expected;
			r.place = place;
			r.endsAt = roundEnd;
			Config.save();
		}
	}

	static Config.Round roundAt(long end) {
		for (Config.Round r : Config.get().rounds) if (Math.abs(r.endsAt - end) <= 5 * 60_000) return r;
		return null;
	}

	/** Best tier this bid currently reaches, or null if it only gets the "everyone else" stock. */
	static Tier tierFor(long bid) {
		for (Tier t : tiers) if (bid >= t.minBid()) return t;
		return null;
	}

	static Config.Round current() {
		long now = System.currentTimeMillis();
		Config.Round best = null;
		for (Config.Round r : Config.get().rounds) if (r.endsAt > now && (best == null || r.endsAt < best.endsAt)) best = r;
		return best;
	}

	static Config.Round lastFinished() {
		long now = System.currentTimeMillis();
		Config.Round best = null;
		for (Config.Round r : Config.get().rounds) if (r.endsAt <= now && (best == null || r.endsAt > best.endsAt)) best = r;
		return best;
	}

	/** When the SkyBlock month we're in ends, which is when a Stonks Auction round ends. */
	static long calendarEnd(long now) {
		return SB_EPOCH + (Math.floorDiv(now - SB_EPOCH, SB_MONTH) + 1) * SB_MONTH;
	}

	/** When the round running now ends, or 0 if no round is known to be running. */
	static long roundEnd() {
		long now = System.currentTimeMillis();
		if (menuRoundEnd > now) return menuRoundEnd;          // what Richard's menu said
		Config.Round cur = current();
		if (cur != null) return cur.endsAt;                   // a round you bid in
		if (exchangeOn || roundsLately(now)) return calendarEnd(now);   // end of this SkyBlock month
		return 0;
	}

	/**
	 * True if rounds were running lately (you saw Richard's menu or a round you bid in ended recently) and the mayor
	 * check can't say otherwise: it failed, or Jerry is mayor (his Perkpocalypse perks don't show in the API).
	 */
	private static boolean roundsLately(long now) {
		if (exchangeKnown && !"Jerry".equalsIgnoreCase(mayorName)) return false;
		Config.Round last = lastFinished();
		return now - menuSeenAt < 2 * SB_MONTH || (last != null && now - last.endsAt < SB_MONTH);
	}

	/** Where the end time comes from, for the settings window. */
	static String endSource() {
		long now = System.currentTimeMillis();
		if (menuRoundEnd > now) return "From Richard's menu.";
		if (current() != null) return "From your saved bid.";
		if (exchangeOn) return "End of this SkyBlock month.";
		if (roundsLately(now)) return "Rounds ran lately: end of this month.";
		return exchangeKnown ? "Only while Diaz has Stock Exchange." : "Checking the mayor…";
	}

	static int warnMinutes() {
		return WARN_MINS[Math.floorMod(Config.get().stonksWarn, WARN_MINS.length)];
	}

	// ---------- "round ends soon" warning ----------

	/** Once a second: warns once per round when it gets close to the end. */
	private static void checkWarning() {
		long now = System.currentTimeMillis(), end = roundEnd();
		Config.Round r = end > now ? roundAt(end) : null;
		pageEnd = end > now ? end : 0;
		pageBid = r != null ? r.bid : 0;
		int mins = warnMinutes();
		if (mins == 0 || end <= now || end - now > mins * 60_000L) return;
		if (Math.abs(end - warnedEnd) <= 5 * 60_000) return;   // already warned for this round
		warnedEnd = end;
		warn(end - now, r, false);
	}

	/** The warning: big title, a bell, a chat line, and an alert on the second-screen page. */
	static void warn(long left, Config.Round r, boolean test) {
		Minecraft mc = Minecraft.getInstance();
		String when = left < 60_000 ? "under a minute" : ((left + 30_000) / 60_000) + " min";
		boolean bid = r != null && r.bid > 0;
		String title = "Stonks Auction: " + when + " left";
		String sub = (test ? "Test · " : "") + (bid
				? "Your bid " + coins(r.bid) + (r.expected > 0 ? " → " + r.expected + " stock" + (r.expected == 1 ? "" : "s") + (r.place.isEmpty() ? "" : " (" + r.place + ")") : "")
				: "You haven't bid yet · minimum " + coins(MIN_BID));
		Catches.addEvent("stonks", title, sub, 4);
		Catches.showTitle(title, sub, GOLD, 6000);
		Fishing.playAlert(Fishing.soundIndex("Bell"));
		if (mc.player == null) return;
		MutableComponent msg = Component.literal("[SZ] " + (test ? "Test: " : "") + "The Stonks Auction ends in " + when + "! ").withStyle(ChatFormatting.GOLD);
		if (bid) msg.append(Component.literal("Your bid is " + coins(r.bid) + (r.place.isEmpty() ? "" : ", in " + r.place) + ". ").withStyle(ChatFormatting.WHITE))
				.append(Component.literal("Bids go up near the end, so check Richard's menu that you're still in your tier.").withStyle(ChatFormatting.GRAY));
		else msg.append(Component.literal("You haven't bid yet (minimum " + coins(MIN_BID) + ").").withStyle(ChatFormatting.RED));
		mc.player.sendSystemMessage(msg);
	}

	/** Test button in the settings window and /sz stonks test. */
	public static void testWarning() {
		long end = roundEnd();
		warn(warnMinutes() > 0 ? warnMinutes() * 60_000L : 5 * 60_000L, end > System.currentTimeMillis() ? roundAt(end) : null, true);
	}

	// ---------- every tick ----------

	static void tick(Minecraft mc) {
		ticks++;
		if (mc.player == null) return;
		if (mc.gui.screen() instanceof AbstractContainerScreen<?> open && clean(open.getTitle().getString()).contains("Stonks Auction")) auctionMenuAt = System.currentTimeMillis();
		if (ticks % 10 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s && clean(s.getTitle().getString()).contains("Stonks Auction")) {
			for (Slot slot : s.getMenu().slots) {
				ItemStack st = slot.getItem();
				if (st.isEmpty() || !clean(st.getHoverName().getString()).equals("Stonks Auction")) continue;
				read(lore(st));
				break;
			}
			refreshPrices(false);
		}
		if (ticks % 20 == 0) {
			watchInventory(mc);
			settle();
			checkWarning();
		}
		if (ticks % 1200 == 0 && (current() != null || exchangeOn)) refreshPrices(false);
		// whether rounds run at all depends on the mayor, so check now and then (the warning needs it)
		if (ticks % 200 == 0 && Config.get().stonksWarn > 0) refreshMayor();
	}

	/** Mayor only (small): soon after joining, then every 30 minutes (every 5 while it hasn't worked yet). */
	private static void refreshMayor() {
		long now = System.currentTimeMillis();
		if (fetching || now - lastMayorTry < (exchangeKnown ? 30 : 5) * 60_000L) return;
		lastMayorTry = now;
		fetching = true;
		CompletableFuture.runAsync(() -> {
			try {
				fetchElection();
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not load the mayor: {}", e.toString());
			} finally {
				fetching = false;
			}
		});
	}

	/**
	 * Spots Stock of Stonks arriving in your inventory after a round and logs them against it. Only stocks that arrive
	 * while Richard's Stonks Auction menu is open (or just after) count: buying stocks on the bazaar, cancelling a sell
	 * offer or taking them out of a chest changes your count too, and none of that is a round's payout.
	 */
	private static void watchInventory(Minecraft mc) {
		var inv = mc.player.getInventory();
		int count = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty() && clean(st.getHoverName().getString()).contains("Stock of Stonks")) count += st.getCount();
		}
		int before = lastStockCount;
		lastStockCount = count;
		if (before < 0 || count <= before) return;
		int gained = count - before;
		long now = System.currentTimeMillis();
		if (!fromRichard(mc, now)) {
			// not from Richard's menu: don't count it, but if a round is still waiting for its stocks, say how to log them
			Config.Round w = lastFinished();
			boolean bazaar = mc.gui.screen() instanceof AbstractContainerScreen<?> bs && clean(bs.getTitle().getString()).matches(".*(Bazaar|Orders).*");
			if (!bazaar && w != null && w.received < 0 && now - w.endsAt < 2 * 86_400_000L && w.endsAt != hintedFor) {
				hintedFor = w.endsAt;
				mc.player.sendSystemMessage(Component.literal("[SZ] " + gained + " Stock of Stonks came in outside Richard's menu, so they weren't counted. If they're your round's payout: /sz stonks got " + gained).withStyle(ChatFormatting.GRAY));
			}
			return;
		}
		Config.Round r = lastFinished();
		if (r == null || now - r.endsAt > 7 * 86_400_000L) return;
		if (r.received < 0) r.received = gained;
		else if (now - r.receivedAt < 10 * 60_000) r.received += gained;   // stocks that come in more than one go
		else return;
		r.receivedAt = now;
		Config.save();
		Trophies.unlock("stonks");
		mc.player.sendSystemMessage(Component.literal("[SZ] Logged " + r.received + " Stock of Stonks for the round that ended " + ago(r.endsAt) + " ago. Wrong? Type /sz stonks got <number>.").withStyle(ChatFormatting.GOLD));
	}

	/** Were these stocks paid out by Richard? His menu is open or was a moment ago, and no bazaar menu is open. */
	static boolean fromRichard(Minecraft mc, long now) {
		if (mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
			String title = clean(s.getTitle().getString());
			if (title.contains("Bazaar") || title.contains("Orders")) return false;
		}
		return auctionMenuAt > 0 && now - auctionMenuAt <= CLAIM_WINDOW;
	}

	/** Fixes the stock price of rounds that have ended, so their profit stops moving. */
	private static void settle() {
		double v = value();
		if (v <= 0) return;
		boolean changed = false;
		long now = System.currentTimeMillis();
		for (Config.Round r : Config.get().rounds) if (r.endsAt <= now && r.price <= 0) { r.price = v; changed = true; }
		if (changed) Config.save();
	}

	// ---------- prices ----------

	static double value() {
		boolean insta = "insta".equals(Config.get().priceMode);
		double a = insta ? instaPrice : offerPrice, b = insta ? offerPrice : instaPrice;
		return a > 0 ? a : b;
	}

	static double profit(Config.Round r) {
		double p = r.price > 0 ? r.price : value();
		return r.stocks() * p * (1 - BZ_TAX) - r.bid;
	}

	static void refreshPrices(boolean force) {
		long now = System.currentTimeMillis();
		if (fetching || (!force && now - lastPriceTry < 5 * 60_000)) return;
		lastPriceTry = now;
		lastMayorTry = now;
		fetching = true;
		CompletableFuture.runAsync(() -> {
			try {
				fetchBazaar();
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not load the Stock of Stonks price: {}", e.toString());
			}
			try {
				fetchElection();
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not load the mayor: {}", e.toString());
			} finally {
				fetching = false;
			}
		});
	}

	private static InputStream get(String url) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "Skyzen/" + SkyzenClient.VERSION).GET().build();
		HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
		if (res.statusCode() != 200) {
			res.body().close();
			throw new IllegalStateException("HTTP " + res.statusCode());
		}
		return res.body();
	}

	/** Reads only the Stock of Stonks entry out of the (large) bazaar response. */
	private static void fetchBazaar() throws Exception {
		try (JsonReader r = new JsonReader(new InputStreamReader(get("https://api.hypixel.net/v2/skyblock/bazaar"), StandardCharsets.UTF_8))) {
			r.beginObject();
			while (r.hasNext()) {
				if (!r.nextName().equals("products")) {
					r.skipValue();
					continue;
				}
				r.beginObject();
				while (r.hasNext()) {
					if (!r.nextName().equals(STOCK_ID)) {
						r.skipValue();
						continue;
					}
					JsonObject p = JsonParser.parseReader(r).getAsJsonObject();
					double ask = top(p, "buy_summary"), bid = top(p, "sell_summary");
					offerPrice = ask > 0 ? Math.round((ask - 0.1) * 10) / 10.0 : bid;
					instaPrice = bid;
					priceAt = System.currentTimeMillis();
				}
				r.endObject();
			}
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

	private static void fetchElection() throws Exception {
		try (InputStreamReader in = new InputStreamReader(get("https://api.hypixel.net/v2/resources/skyblock/election"), StandardCharsets.UTF_8)) {
			JsonObject j = JsonParser.parseReader(in).getAsJsonObject();
			boolean on = false;
			if (j.has("mayor") && j.get("mayor").isJsonObject()) {
				JsonObject mayor = j.getAsJsonObject("mayor");
				mayorName = mayor.has("name") && mayor.get("name").isJsonPrimitive() ? clean(mayor.get("name").getAsString()) : "";
				if (mayor.has("perks") && mayor.get("perks").isJsonArray())
					for (JsonElement perk : mayor.getAsJsonArray("perks")) on |= isExchange(perk);
				if (mayor.has("minister") && mayor.get("minister").isJsonObject() && mayor.getAsJsonObject("minister").has("perk"))
					on |= isExchange(mayor.getAsJsonObject("minister").get("perk"));
			}
			exchangeOn = on;
			exchangeKnown = true;
		}
	}

	private static boolean isExchange(JsonElement perk) {
		return perk != null && perk.isJsonObject() && perk.getAsJsonObject().has("name")
				&& clean(perk.getAsJsonObject().get("name").getAsString()).equalsIgnoreCase("Stock Exchange");
	}

	// ---------- text for the HUD, tooltip and /sz stonks ----------

	record Line(String text, int color) {
	}

	static final int GOLD = 0xFFFFAA00, WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, GREEN = 0xFF55FF55, RED = 0xFFFF5555, AQUA = 0xFF55FFFF, PINK = 0xFFFF77FF;

	/** True when the HUD box has something worth showing. */
	static boolean active() {
		if (!Config.get().stonksOnlyWhenActive) return true;
		long now = System.currentTimeMillis();
		Config.Round last = lastFinished();
		return current() != null || roundEnd() > now || (last != null && now - last.endsAt < 3_600_000);
	}

	static List<Line> hudLines(boolean preview) {
		List<Line> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		double v = value();
		out.add(new Line("Stonks Auction" + (exchangeKnown && !exchangeOn ? " (Diaz not mayor)" : ""), GOLD));
		Config.Round cur = current();
		long end = roundEnd();
		if (preview && cur == null && end <= now) {
			out.add(new Line("Ends in 3h 12m", WHITE));
			out.add(new Line("Your bid: 5.2M → 15 stocks (TOP 500)", WHITE));
			out.add(new Line("Worth 16.3M → +11.1M", GREEN));
			out.add(new Line("Stock price 1.1M · cheapest per stock: TOP 100", GRAY));
			out.add(new Line("Total: +45.2M over 6 rounds", GREEN));
			return out;
		}
		if (end > now) {
			long left = end - now;
			boolean soon = left <= Math.max(1, warnMinutes()) * 60_000L;
			// last 15 minutes: count down in seconds too
			String t = left < 15 * 60_000 ? (left / 60_000) + "m " + String.format(Locale.ROOT, "%02d", (left / 1000) % 60) + "s" : until(end);
			out.add(new Line("Ends in " + t, soon ? RED : WHITE));
		}
		if (cur != null) {
			out.add(new Line("Your bid: " + coins(cur.bid) + " → " + cur.expected + " stock" + (cur.expected == 1 ? "" : "s") + (cur.place.isEmpty() ? "" : " (" + cur.place + ")"), WHITE));
			if (v > 0) {
				double p = profit(cur);
				out.add(new Line("Worth " + coins(cur.stocks() * v * (1 - BZ_TAX)) + " → " + signed(p), p >= 0 ? GREEN : RED));
			}
		} else if (end > now) {
			out.add(new Line("No bid yet · minimum " + coins(MIN_BID), GRAY));
		} else {
			Config.Round last = lastFinished();
			if (last != null) out.add(new Line("Last round: " + last.stocks() + " stocks → " + signed(profit(last)), profit(last) >= 0 ? GREEN : RED));
			else out.add(new Line("Open Richard's Stonks Auction to start", GRAY));
		}
		if (v > 0) {
			Tier best = bestTier(v);
			out.add(new Line("Stock price " + coins(v) + (best != null ? " · cheapest per stock: " + best.place() : ""), GRAY));
		} else out.add(new Line("Stock price loading…", GRAY));
		double[] tot = totals();
		if (tot[1] > 0) out.add(new Line("Total: " + signed(tot[0]) + " over " + (int) tot[1] + " round" + (tot[1] == 1 ? "" : "s"), tot[0] >= 0 ? GREEN : RED));
		return out;
	}

	/** {profit, rounds} over finished rounds with a bid. */
	static double[] totals() {
		double sum = 0;
		int n = 0;
		long now = System.currentTimeMillis();
		for (Config.Round r : Config.get().rounds) {
			if (r.endsAt > now || r.bid <= 0) continue;
			sum += profit(r);
			n++;
		}
		return new double[]{sum, n};
	}

	/** Tier with the lowest cost per stock (only worth it if that cost is under the stock price). */
	static Tier bestTier(double v) {
		Tier best = null;
		for (Tier t : tiers) if (best == null || t.perStock() < best.perStock()) best = t;
		return best;
	}

	/** Lines added under the Stonks Auction item in Richard's menu. */
	static List<Component> tooltip() {
		List<Component> out = new ArrayList<>();
		double v = value();
		out.add(Component.empty());
		if (v <= 0) {
			out.add(Component.literal("Skyzen: loading the stock price…").withStyle(ChatFormatting.GRAY));
			refreshPrices(false);
			return out;
		}
		out.add(Component.literal("Skyzen · stock sells for " + coins(v) + " (" + ("insta".equals(Config.get().priceMode) ? "instant sell" : "sell offer") + ")").withStyle(ChatFormatting.GOLD));
		Tier best = null;
		for (Tier t : tiers) {
			double worth = t.stocks() * v * (1 - BZ_TAX), p = worth - Math.max(t.minBid(), MIN_BID);
			if (best == null || p > (best.stocks() * v * (1 - BZ_TAX) - Math.max(best.minBid(), MIN_BID))) best = t;
			out.add(Component.literal(" " + t.place() + ": " + t.stocks() + "× at " + coins(t.minBid()) + " → ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(signed(p)).withStyle(p >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
		}
		double one = v * (1 - BZ_TAX) - MIN_BID;
		out.add(Component.literal(" Everyone else: 1× at " + coins(MIN_BID) + " → ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(signed(one)).withStyle(one >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
		if (best != null) out.add(Component.literal(" Most profit right now: " + best.place()).withStyle(ChatFormatting.AQUA));
		out.add(Component.literal(" Bids go up before the round ends, so leave some room.").withStyle(ChatFormatting.DARK_GRAY));
		return out;
	}

	static void showSummary(FabricClientCommandSource src) {
		refreshPrices(false);
		src.sendFeedback(Component.literal("[SZ] Stonks tracker").withStyle(ChatFormatting.GOLD));
		for (Line l : hudLines(false)) if (l.color() != GOLD) src.sendFeedback(Component.literal("  " + l.text()).withStyle(l.color() == GREEN ? ChatFormatting.GREEN : l.color() == RED ? ChatFormatting.RED : l.color() == GRAY ? ChatFormatting.GRAY : ChatFormatting.WHITE));
		List<Config.Round> rs = new ArrayList<>(Config.get().rounds);
		rs.removeIf(r -> r.bid <= 0);
		rs.sort(Comparator.comparingLong((Config.Round r) -> r.endsAt).reversed());
		if (rs.isEmpty()) {
			src.sendFeedback(Component.literal("  No rounds yet. Open Richard's Stonks Auction after you bid and it is saved automatically.").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("  Recent rounds:").withStyle(ChatFormatting.GOLD));
		long now = System.currentTimeMillis();
		for (int i = 0; i < Math.min(8, rs.size()); i++) {
			Config.Round r = rs.get(i);
			double p = profit(r);
			MutableComponent line = Component.literal("  " + (r.endsAt > now ? "now" : ago(r.endsAt) + " ago") + ": bid " + coins(r.bid) + ", " + r.stocks()
					+ (r.received >= 0 ? "" : " (expected)") + " stocks → ").withStyle(ChatFormatting.GRAY);
			line.append(Component.literal(signed(p)).withStyle(p >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
			src.sendFeedback(line);
		}
		src.sendFeedback(Component.literal("  /sz stonks got <n> fixes the stocks of your last round · /sz stonks bid <coins> adds a bid · /sz stonks price offer|insta").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void setReceived(FabricClientCommandSource src, int n) {
		Config.Round r = lastFinished();
		if (r == null) r = current();
		if (r == null) {
			src.sendError(Component.literal("[SZ] No Stonks round saved yet. Open Richard's Stonks Auction first, or add one with /sz stonks bid <coins>."));
			return;
		}
		r.received = n;
		r.receivedAt = System.currentTimeMillis();
		Config.save();
		src.sendFeedback(Component.literal("[SZ] Set " + n + " stocks for the round " + (r.endsAt > System.currentTimeMillis() ? "running now" : "that ended " + ago(r.endsAt) + " ago") + ". Profit: " + signed(profit(r))).withStyle(ChatFormatting.GOLD));
	}

	static void setBid(FabricClientCommandSource src, String text) {
		double b = parseCoins(text);
		if (!(b >= MIN_BID)) {
			src.sendError(Component.literal("[SZ] Bids start at 2M. Example: /sz stonks bid 5.5m"));
			return;
		}
		long now = System.currentTimeMillis();
		long end = menuRoundEnd > now ? menuRoundEnd : current() != null ? current().endsAt : calendarEnd(now);
		recordBid((long) b, end);
		Config.Round r = roundAt(end);
		src.sendFeedback(Component.literal("[SZ] Saved a " + coins((long) b) + " bid" + (r != null && r.expected > 0 ? ", on track for " + r.expected + " stocks" : "") + ".").withStyle(ChatFormatting.GOLD));
	}

	static void setPriceMode(FabricClientCommandSource src, String mode) {
		Config.get().priceMode = mode.startsWith("i") ? "insta" : "offer";
		Config.save();
		src.sendFeedback(Component.literal("[SZ] Stocks are now valued at the " + ("insta".equals(Config.get().priceMode) ? "instant sell price" : "sell offer price") + ".").withStyle(ChatFormatting.GOLD));
	}

	static void clear(FabricClientCommandSource src) {
		Config.get().rounds.clear();
		Config.save();
		src.sendFeedback(Component.literal("[SZ] Stonks history cleared.").withStyle(ChatFormatting.GOLD));
	}

	// ---------- helpers ----------

	static String clean(String s) {
		return s == null ? "" : Glyphs.clean(s.replaceAll("§.", "")).trim();
	}

	private static int parseInt(String s) {
		try {
			return Integer.parseInt(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static long parseLong(String s) {
		try {
			return Long.parseLong(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	static long parseDuration(String s) {
		long ms = 0;
		Matcher m = PART.matcher(s);
		while (m.find()) {
			long n = Long.parseLong(m.group(1));
			ms += switch (m.group(2)) {
				case "d" -> n * 86_400_000L;
				case "h" -> n * 3_600_000L;
				case "m" -> n * 60_000L;
				default -> n * 1000L;
			};
		}
		return ms;
	}

	static double parseCoins(String s) {
		String t = s.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "");
		double mult = 1;
		if (t.endsWith("k")) mult = 1e3;
		else if (t.endsWith("m")) mult = 1e6;
		else if (t.endsWith("b")) mult = 1e9;
		if (mult > 1) t = t.substring(0, t.length() - 1);
		try {
			return Double.parseDouble(t) * mult;
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}

	static String coins(double n) {
		return Flips.coins(n);
	}

	static String signed(double n) {
		return (n >= 0 ? "+" : "-") + Flips.coins(Math.abs(n));
	}

	static String until(long t) {
		return span(t - System.currentTimeMillis());
	}

	static String ago(long t) {
		return span(System.currentTimeMillis() - t);
	}

	static String span(long ms) {
		long m = Math.max(0, ms) / 60_000;
		if (m < 60) return m + "m";
		long h = m / 60;
		if (h < 48) return h + "h " + (m % 60) + "m";
		return (h / 24) + "d";
	}
}
