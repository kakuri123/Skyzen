package dev.skyzen;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Server ticks. Hypixel sends a ping packet every server tick, so counting them keeps boss timers right even when the
 * server lags (a lagging server sends fewer). When the pings stop coming (another server, or the hook isn't working)
 * timers fall back to counting the game's own ticks.
 */
public final class Ticks {
	private static final AtomicLong server = new AtomicLong();
	private static volatile long lastPingAt;
	private static long client;

	private Ticks() {
	}

	/** From the network thread, once per server tick. */
	public static void onServerTick() {
		server.incrementAndGet();
		lastPingAt = System.currentTimeMillis();
	}

	/** Every game tick. */
	static void clientTick() {
		client++;
	}

	static boolean serverRunning() {
		return System.currentTimeMillis() - lastPingAt < 1500;
	}

	/** A moment, in both kinds of tick. */
	record Mark(long server, long client) {
	}

	static Mark mark() {
		return new Mark(server.get(), client);
	}

	/** Ticks since the mark, or -1 for no mark. */
	static long since(Mark m) {
		if (m == null) return -1;
		return serverRunning() ? server.get() - m.server() : client - m.client();
	}
}
