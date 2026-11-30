package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bazaar order watcher: remembers the buy orders and sell offers you set up and checks them against the live bazaar
 * every minute. Tells you when someone outbids your buy order or undercuts your sell offer, and by how much.
 */
public final class BazaarWatch {
	/** "[Bazaar] Buy Order Setup! 64x Enchanted Diamond for 10,240 coins." */
	static final Pattern SETUP = Pattern.compile("^\\[Bazaar] (Buy Order|Sell Offer) Setup! ([\\d,]+)x (.+?) for ([\\d,]+(?:\\.\\d+)?) coins\\.?$");
	static final Pattern FILLED = Notify.BZ_FILLED;
	/** "[Bazaar] Cancelled! Refunded 10,240 coins from cancelling Buy Order!" · "...Refunded 64x Enchanted Diamond from cancelling Sell Offer!" */
	static final Pattern CANCELLED = Pattern.compile("^\\[Bazaar] Cancelled! Refunded (?:([\\d,]+(?:\\.\\d+)?) coins|([\\d,]+)x (.+?)) from cancelling (Buy Order|Sell Offer)!$");
	/** "[Bazaar] Claimed 64x Enchanted Diamond worth 10,240 coins bought for 160 each!" */
	static final Pattern CLAIMED_BUY = Pattern.compile("^\\[Bazaar] Claimed ([\\d,]+)x (.+?) worth ([\\d,]+(?:\\.\\d+)?) coins bought for ([\\d,]+(?:\\.\\d+)?) each!$");
	/** "[Bazaar] Claimed 11,000 coins from selling 64x Enchanted Diamond at 171.9 each!" */
	static final Pattern CLAIMED_SELL = Pattern.compile("^\\[Bazaar] Claimed ([\\d,]+(?:\\.\\d+)?) coins from selling ([\\d,]+)x (.+?) at ([\\d,]+(?:\\.\\d+)?) each!$");
	/** The orders menu: items named "BUY Enchanted Diamond" with "Price per unit: 160.0 coins" in the lore. */
	static final Pattern MENU_ITEM = Pattern.compile("^(BUY|SELL) (.+)$");
	static final Pattern MENU_PRICE = Pattern.compile("^Price per unit: ([\\d,]+(?:\\.\\d+)?) coins$");
	static final Pattern MENU_AMOUNT = Pattern.compile("^(?:Order|Offer) amount: ([\\d,]+)x$");
	static final Pattern MENU_FILLED = Pattern.compile("^Filled: ([\\d,]+)/([\\d,]+).*$");
	static final long FORGET_AFTER = 7L * 24 * 3_600_000;
	static final double STEP = 0.05;

	private static int ticks;
	static long checkedAt;
	/** The clock (tests swap it). */
	static java.util.function.LongSupplier clock = System::currentTimeMillis;

	private BazaarWatch() {
	}

	static List<Config.BzOrder> orders() {
		return Config.get().bzOrders;
	}

	/** Chat line (clean text). */
	static void onChat(String clean) {
		Config c = Config.get();
		if (!c.bzWatch) return;
		String t = clean.strip();
		Matcher m = SETUP.matcher(t);
		if (m.matches()) {
			int amount = (int) num(m.group(2));
			double total = num(m.group(4));
			if (amount > 0) add(m.group(1).equals("Buy Order"), m.group(3), amount, Math.round(total / amount * 10) / 10.0);
			return;
		}
		m = FILLED.matcher(t);
		if (m.matches()) {
			remove(m.group(1).equals("Buy Order"), m.group(3), (int) num(m.group(2)), -1);
			return;
		}
		m = CANCELLED.matcher(t);
		if (m.matches()) {
			boolean buy = m.group(4).equals("Buy Order");
			if (m.group(1) != null) remove(buy, null, -1, num(m.group(1)));
			else remove(buy, m.group(3), (int) num(m.group(2)), -1);
			return;
		}
		m = CLAIMED_BUY.matcher(t);
		if (m.matches()) {
			remove(true, m.group(2), -1, -1, num(m.group(4)));
			return;
		}
		m = CLAIMED_SELL.matcher(t);
		if (m.matches()) remove(false, m.group(3), -1, -1, num(m.group(4)));
	}

	static void add(boolean buy, String name, int amount, double price) {
		Config.BzOrder o = new Config.BzOrder();
		o.buy = buy;
		o.name = name;
		o.id = Prices.idForName(name);
		if (o.id == null) o.id = "";
		o.amount = amount;
		o.price = price;
		o.at = clock.getAsLong();
		orders().add(o);
		while (orders().size() > 30) orders().remove(0);
		Config.save();
	}

	private static void remove(boolean buy, String name, int amount, double refund) {
		remove(buy, name, amount, refund, -1);
	}

	/** Drops the order that best matches: same side and item (and amount, or refund, or price, when known). */
	private static void remove(boolean buy, String name, int amount, double refund, double price) {
		Config.BzOrder best = null;
		for (Config.BzOrder o : orders()) {
			if (o.buy != buy) continue;
			if (name != null && !o.name.equalsIgnoreCase(name)) continue;
			if (refund > 0 && Math.abs(o.price * o.amount - refund) > Math.max(1, refund * 0.01)) continue;
			if (best == null) best = o;
			boolean exact = (amount > 0 && o.amount == amount) || (price > 0 && Math.abs(o.price - price) < STEP);
			if (exact) {
				best = o;
				break;
			}
		}
		if (best != null) {
			orders().remove(best);
			Config.save();
		}
	}

	static void tick(Minecraft mc) {
		if (++ticks % 20 != 0) return;
		Config c = Config.get();
		Prices.fastBazaar = c.bzWatch && !orders().isEmpty();
		if (!c.bzWatch) return;
		long now = clock.getAsLong();
		if (orders().removeIf(o -> now - o.at > FORGET_AFTER)) Config.save();
		readMenu(mc);
		if (orders().isEmpty()) return;
		Prices.keepFresh();
		if (Prices.bazaarAt > checkedAt) {
			checkedAt = Prices.bazaarAt;
			check();
		}
	}

	/** Compares every order with the bazaar and alerts on the ones that just lost their spot. */
	static void check() {
		Config c = Config.get();
		for (Config.BzOrder o : orders()) {
			double top = live(o);
			if (top <= 0) continue;
			boolean beaten = beaten(o, top);
			if (beaten && Math.abs(top - o.alertedAt) >= STEP) {
				o.alertedAt = top;
				if (c.bzWatchAlert)
					Notify.alert(o.buy ? "OUTBID" : "UNDERCUT", o.name + " · " + (o.buy ? "top order " : "lowest offer ") + unit(top) + " (yours " + unit(o.price) + ")", 0xFFFFAA00);
			}
			if (!beaten) o.alertedAt = 0;
		}
	}

	/** Best price on the other side of your order right now: top buy order for a buy order, lowest offer for a sell offer. */
	static double live(Config.BzOrder o) {
		if (o.id == null || o.id.isEmpty()) {
			String id = Prices.idForName(o.name);
			if (id == null) return 0;
			o.id = id;
		}
		return o.buy ? Prices.topBuyOrder(o.id) : Prices.lowestOffer(o.id);
	}

	static boolean beaten(Config.BzOrder o, double top) {
		return o.buy ? top > o.price + STEP / 2 : top < o.price - STEP / 2;
	}

	/** Syncs with the "Your Bazaar Orders" menu when you open it: that list is the real one. */
	static void readMenu(Minecraft mc) {
		if (mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) return;
		String title = Stonks.clean(s.getTitle().getString());
		if (!title.endsWith("Bazaar Orders")) return;
		List<Config.BzOrder> seen = new ArrayList<>();
		for (Slot slot : s.getMenu().slots) {
			if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
			Config.BzOrder o = fromMenu(slot.getItem());
			if (o != null) seen.add(o);
		}
		if (seen.isEmpty()) return;   // still loading, or a layout we don't know: keep what we have
		List<Config.BzOrder> old = new ArrayList<>(orders());
		orders().clear();
		for (Config.BzOrder o : seen) {
			for (Config.BzOrder p : old)
				if (p.buy == o.buy && p.name.equalsIgnoreCase(o.name) && Math.abs(p.price - o.price) < STEP) {
					o.at = p.at;
					o.alertedAt = p.alertedAt;
				}
			orders().add(o);
		}
	}

	static Config.BzOrder fromMenu(ItemStack st) {
		Matcher m = MENU_ITEM.matcher(Stonks.clean(st.getHoverName().getString()));
		if (!m.matches()) return null;
		double price = -1;
		int amount = 0;
		for (String l : Stonks.lore(st)) {
			Matcher fm = MENU_FILLED.matcher(l.strip());
			if (fm.matches() && num(fm.group(1)) >= num(fm.group(2))) return null;   // filled, just waiting to be claimed
			Matcher pm = MENU_PRICE.matcher(l.strip());
			if (pm.matches()) price = num(pm.group(1));
			Matcher am = MENU_AMOUNT.matcher(l.strip());
			if (am.matches()) amount = (int) num(am.group(1));
		}
		if (price <= 0) return null;
		Config.BzOrder o = new Config.BzOrder();
		o.buy = m.group(1).equals("BUY");
		o.name = m.group(2).strip();
		String id = Prices.idForName(o.name);
		o.id = id == null ? "" : id;
		o.amount = amount;
		o.price = price;
		o.at = clock.getAsLong();
		return o;
	}

	/** Bazaar prices keep their decimal: 160.4, 7.1M. */
	static String unit(double v) {
		if (Math.abs(v) >= 10_000) return Flips.coins(v);
		String t = String.format(java.util.Locale.ROOT, "%,.1f", v);
		return t.endsWith(".0") ? t.substring(0, t.length() - 2) : t;
	}

	private static double num(String s) {
		try {
			return Double.parseDouble(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ---------- HUD and /sz orders ----------

	static boolean visible() {
		Config c = Config.get();
		return c.bzWatch && c.bzBox.enabled && !orders().isEmpty();
	}

	static String status(Config.BzOrder o) {
		double top = live(o);
		if (top <= 0) return Prices.ready() ? "no price" : "loading";
		if (!beaten(o, top)) return o.buy ? "top order" : "lowest offer";
		return (o.buy ? "outbid " : "undercut ") + unit(top) + " (" + (o.buy ? "+" : "-") + unit(Math.abs(top - o.price)) + ")";
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Bazaar orders", Stonks.GOLD));
		if (orders().isEmpty()) {
			if (preview) {
				out.add(new Stonks.Line("Buy 64x Enchanted Diamond @ 160", Stonks.WHITE));
				out.add(new Stonks.Line("  outbid 160.4 (+0.4)", Stonks.RED));
				out.add(new Stonks.Line("Sell 5x Hot Potato Book @ 98.5k", Stonks.WHITE));
				out.add(new Stonks.Line("  lowest offer", Stonks.GREEN));
			}
			return out;
		}
		List<Config.BzOrder> l = orders();
		for (Config.BzOrder o : l.subList(Math.max(0, l.size() - 5), l.size())) {
			out.add(new Stonks.Line((o.buy ? "Buy " : "Sell ") + (o.amount > 0 ? o.amount + "x " : "") + o.name + " @ " + unit(o.price), Stonks.WHITE));
			String st = status(o);
			out.add(new Stonks.Line("  " + st, st.startsWith("outbid") || st.startsWith("undercut") ? Stonks.RED : st.startsWith("top") || st.startsWith("lowest") ? Stonks.GREEN : Stonks.GRAY));
		}
		if (checkedAt > 0) out.add(new Stonks.Line("prices from " + Math.max(0, (System.currentTimeMillis() - checkedAt) / 1000) + "s ago", Stonks.GRAY));
		return out;
	}

	static void show(FabricClientCommandSource src) {
		List<Config.BzOrder> l = orders();
		if (l.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No bazaar orders watched. Set one up (or open Manage Orders in /bz) and it shows up here.").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("[SZ] Bazaar orders (checked every minute)").withStyle(ChatFormatting.GOLD));
		for (Config.BzOrder o : l) {
			String st = status(o);
			src.sendFeedback(Component.literal("  " + (o.buy ? "Buy " : "Sell ") + (o.amount > 0 ? o.amount + "x " : "") + o.name + " @ " + unit(o.price) + " · ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(st).withStyle(st.startsWith("outbid") || st.startsWith("undercut") ? ChatFormatting.RED : ChatFormatting.GREEN)));
		}
		src.sendFeedback(Component.literal("  /sz orders clear forgets them all").withStyle(ChatFormatting.DARK_GRAY));
	}

	static void clear() {
		orders().clear();
		Config.save();
	}
}
