package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/** Hands chat, pickups and ticks to the Zealot and gambling trackers, and values items once prices have loaded. */
public final class Trackers {
	/** Things that happened before prices loaded; valued as soon as they do. */
	private static final List<Runnable> unpriced = new ArrayList<>();
	private static int ticks;
	/** Features that read every chat line (clean, trimmed). */
	private static final List<java.util.function.Consumer<String>> READERS = List.of(
			SlayerTracker::onChat, RngMeter::onChat, Notify::onChat, Dungeons::onChat, Pets::onChat, Waypoints::onChat, CoinLog::onChat, TradeCheck::onChat,
			Kuudra::onChat, BazaarWatch::onChat, InvWatch::onChat, Diana::onChat);

	private Trackers() {
	}

	static void tick(Minecraft mc) {
		Hypixel.tick(mc);
		if (mc.player == null) return;
		if (Zealots.active() || Gamble.active() || Profit.active() || Values.wantsPrices() || !unpriced.isEmpty()) Prices.keepFresh();
		if (Prices.ready() && !unpriced.isEmpty()) {
			List<Runnable> todo = new ArrayList<>(unpriced);
			unpriced.clear();
			todo.forEach(Runnable::run);
			Config.save();
		}
		Zealots.tick();
		if (++ticks % 10 == 0) Zealots.readMenu(mc);
		Gamble.tick();
		LootWheel.tick(mc);
		Chests.tick(mc);
		Slayer.tick(mc);
		SlayerTracker.tick(mc);
		Highlights.tick(mc);
		Waypoints.tick(mc);
		Dungeons.tick();
		Pets.tick();
		Notify.tick();
		RngMeter.tick(mc);
		Routes.tick(mc);
		Goals.tick();
		Gear.tick(mc);
		ShopValue.tick(mc);
		Kuudra.tick(mc);
		KuudraSupplies.tick(mc);
		BazaarWatch.tick(mc);
		InvWatch.tick(mc);
		Recorder.tick(mc);
		Skills.tick();
		Timers.tick();
		Trophies.tick();
		Ticks.clientTick();
		Goldor.tick(mc);
		Bedtime.tick(mc);
		Updates.tick(mc);
		NucleusCard.tick(mc);
		Diana.tick();
	}

	/** Runs r now if prices have loaded, otherwise as soon as they do. */
	static void whenPriced(Runnable r) {
		if (Prices.ready()) r.run();
		else unpriced.add(r);
	}

	/** Gives sink the coins n of this item are worth, now or once prices have loaded. */
	static void value(String id, double n, DoubleConsumer sink) {
		if (Prices.ready()) sink.accept(Prices.price(id) * n);
		else unpriced.add(() -> sink.accept(Prices.price(id) * n));
	}

	/** Every game chat message, and the action bar (overlay). Never hides anything. */
	public static boolean onChat(Component message, boolean overlay) {
		if (message == null) return true;
		Recorder.onChat(message, overlay);
		if (overlay) {
			// the action bar: "+6.3 Foraging (24/750)" skill XP
			try {
				String bar = Glyphs.clean(message.getString());
				Skills.onActionBar(bar);
				Notify.onActionBar(bar);
				DeathRecap.onActionBar(bar);
			} catch (Exception e) {
				SkyzenClient.LOGGER.debug("[Skyzen] Skill XP check failed", e);
			}
			return true;
		}
		try {
			String clean = Glyphs.clean(message.getString());
			if (clean == null) return true;
			clean = clean.replace(' ', ' ');
			if (clean.startsWith("[Sacks]")) {
				Hypixel.onSackMessage(message);
				return true;
			}
			String line = clean.strip();
			// these only read the line, so a slayer or dungeon message still reaches the trackers below
			for (java.util.function.Consumer<String> reader : READERS) {
				try {
					reader.accept(line);
				} catch (Exception e) {
					SkyzenClient.LOGGER.debug("[Skyzen] Chat check failed", e);
				}
			}
			try {
				DropCard.onChat(message, line);
				DeathRecap.onChat(line);
				Goldor.onChat(line);
				Notes.onChat(line);
			} catch (Exception e) {
				SkyzenClient.LOGGER.debug("[Skyzen] Drop card / death check failed", e);
			}
			if (Sinkers.onChat(clean)) return true;
			if (Profit.onChat(clean)) return true;
			Zealots.onChat(clean);
			Gamble.onChat(clean);
			LootWheel.onChat(clean);
		} catch (Exception e) {
			SkyzenClient.LOGGER.debug("[Skyzen] Tracker chat check failed", e);
		}
		return true;
	}

	/** An item arrived in your inventory or sacks. */
	static void onGain(String id, int n, boolean sack) {
		if (!sack) Sinkers.onGain(id, n);
		LootWheel.onGain(id);
		if (sack) Profit.sackGain(id, n);
		else Profit.inventoryGain(id, n);
		if (Gamble.onGain(id, n)) return;
		Zealots.onGain(id, n);
	}

	/** Items your compactor used up: only the profit tracker cares, so they aren't counted twice. */
	static void onLoss(String id, int n) {
		Profit.loss(id, n);
	}

	// ---------- small helpers ----------

	static String num(long n) {
		return String.format(java.util.Locale.ROOT, "%,d", n);
	}

	static String perHour(double amount, long sinceMs) {
		double h = Math.max(1 / 60.0, sinceMs / 3_600_000.0);
		return Flips.coins(amount / h);
	}

	/** Lines said so far (for the in-game tests). */
	static int said;

	static void chat(Component c) {
		said++;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(c);
	}
}
