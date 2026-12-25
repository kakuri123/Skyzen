package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Crystal Nucleus slot machine. When a Divan run's loot bundle comes in, a little slot machine drops onto the screen:
 * three drum reels spin and stop one by one, left to right, on the three most valuable things in the bundle, a payout
 * counter rolls up to what the whole bundle is worth, and the run's profit flashes underneath. A big run (or a Divan's
 * Alloy) is a jackpot: the lights go wild and gold coins tumble down the screen. Just for show: the loot is already yours.
 */
public final class SlotMachine {
	/** One prize on a reel: what it is, how many, and what they're worth together. */
	record Prize(String id, String name, long count, double value) {
	}

	static final double JACKPOT_PROFIT = 10_000_000, JACKPOT_ITEM = 5_000_000;
	private static final int REELS = 3, STRIP = 14;
	/** Reels stop at these times (ms after the start). */
	private static final long[] STOP_AT = {1500, 2300, 3200};
	private static final long SPIN_IN = 350, COUNT_FOR = 1300, SHOW_FOR = 9500;
	private static final Random RNG = new Random();

	static int phase;   // 0 hidden, 1 running
	static boolean test, jackpot;
	/** Real spins and jackpots this session, for Session Wrapped. */
	static int sessionSpins, sessionJackpots;
	static long startAt;
	static double total, cost, profit;
	static final List<Prize> prizes = new ArrayList<>();
	/** Each reel's strip of symbols, and where it stops (the index that ends under the payline). */
	private static final List<List<Prize>> strips = new ArrayList<>();
	private static final double[] stopFrom = new double[REELS];
	private static final double[] pos = new double[REELS];
	private static final boolean[] stopped = new boolean[REELS];
	private static final int[] lastTick = new int[REELS];
	private static final List<double[]> coins = new ArrayList<>();
	private static long lastFrame;
	/** Says the result in chat, held back until the reels have stopped. */
	private static Runnable tell;

	private SlotMachine() {
	}

	/** A Divan run's loot bundle came in (items by ID, the run's cost and the loot's total value). */
	static void start(Map<String, Long> items, double runCost, double lootValue, boolean isTest, Runnable afterwards) {
		if (tell != null) tell.run();   // the last spin was cut short
		tell = afterwards;
		if (items.isEmpty()) return;
		List<Prize> all = new ArrayList<>();
		for (Map.Entry<String, Long> e : items.entrySet()) {
			String id = e.getKey().startsWith("?") ? "" : e.getKey();
			String name = e.getKey().startsWith("?") ? e.getKey().substring(1) : Gamble.pretty(e.getKey());
			double v = id.isEmpty() ? 0 : Prices.price(id) * e.getValue();
			all.add(new Prize(id, name, e.getValue(), v));
		}
		all.sort(Comparator.comparingDouble(Prize::value).reversed());
		prizes.clear();
		for (int i = 0; i < REELS; i++) prizes.add(all.get(Math.min(i, all.size() - 1)));
		total = lootValue;
		cost = runCost;
		profit = lootValue - runCost;
		test = isTest;
		jackpot = profit >= JACKPOT_PROFIT || all.get(0).value() >= JACKPOT_ITEM || items.containsKey("DIVAN_ALLOY");
		// each reel: the rest of the bundle as filler, with its prize somewhere near the end of the strip
		strips.clear();
		for (int r = 0; r < REELS; r++) {
			List<Prize> strip = new ArrayList<>();
			for (int i = 0; i < STRIP; i++) strip.add(all.get(RNG.nextInt(all.size())));
			strips.add(strip);
			planned[r] = false;
			pos[r] = RNG.nextInt(STRIP);
			stopped[r] = false;
			lastTick[r] = (int) Math.floor(pos[r]);
		}
		coins.clear();
		startAt = lastFrame = System.currentTimeMillis();
		phase = 1;
	}

	/** /sz slots: a test spin with a made-up bundle. */
	static void test() {
		Trophies.tested();
		Map<String, Long> items = new LinkedHashMap<>();
		String[] pool = {"FLAWLESS_AMBER_GEM", "FINE_JADE_GEM", "FLAWLESS_SAPPHIRE_GEM", "DIVAN_FRAGMENT", "GEMSTONE_MIXTURE", "TREASURITE", "FINE_AMETHYST_GEM", "JUNGLE_HEART"};
		for (String id : pool) if (RNG.nextInt(3) > 0) items.put(id, 1L + RNG.nextInt(4));
		if (items.isEmpty()) items.put("FINE_RUBY_GEM", 3L);
		double value = 0;
		for (Map.Entry<String, Long> e : items.entrySet()) value += Prices.price(e.getKey()) * e.getValue();
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() != null) mc.gui.setScreen(null);
		start(items, Gamble.runCost(), value, true, null);
	}

	// ---------- motion ----------

	/**
	 * Where a reel is (in symbols) at time t ms. Reels speed up and spin; 0.7 s before a reel stops, its prize is put
	 * four symbols ahead (out of sight, round the back of the drum) and the reel eases onto it with a little bounce.
	 */
	private static double reelPos(int r, long t) {
		long stopStart = STOP_AT[r] - 700;
		if (t < stopStart) return pos[r] + 0.018 * (t < SPIN_IN ? t * t / (2.0 * SPIN_IN) : t - SPIN_IN / 2.0);
		if (!planned[r]) {
			planned[r] = true;
			stopFrom[r] = reelPos(r, stopStart - 1) + 0.018;
			stopTarget[r] = Math.floor(stopFrom[r]) + 4;
			strips.get(r).set(Math.floorMod((int) stopTarget[r], STRIP), prizes.get(r));
		}
		double u = Math.min(1, (t - stopStart) / 700.0);
		return stopFrom[r] + (stopTarget[r] - stopFrom[r]) * easeOutBack(u, 1.3);
	}

	private static final double[] stopTarget = new double[REELS];
	private static final boolean[] planned = new boolean[REELS];

	static void render(GuiGraphicsExtractor g, Font font) {
		if (phase == 0) return;
		long now = System.currentTimeMillis(), t = now - startAt;
		double dt = Math.max(0, Math.min(0.1, (now - lastFrame) / 1000.0));
		lastFrame = now;
		if (t > SHOW_FOR + 600) {
			phase = 0;
			return;
		}
		double[] at = new double[REELS];
		for (int r = 0; r < REELS; r++) {
			at[r] = reelPos(r, t);
			int tick = (int) Math.floor(at[r] + 0.5);
			if (tick != lastTick[r]) {
				lastTick[r] = tick;
				if (Config.get().wheelTicks && !stopped[r]) Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 1.5f + r * 0.15f, 0.25f);
			}
			if (!stopped[r] && t >= STOP_AT[r]) {
				stopped[r] = true;
				Fishing.blip(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f + r * 0.25f, 0.7f);
				if (r == REELS - 1) finished();
			}
		}
		if (jackpot && stopped[REELS - 1]) moveCoins(dt, g.guiWidth(), g.guiHeight());
		draw(g, font, t, at);
	}

	private static void finished() {
		if (tell != null) tell.run();
		tell = null;
		if (!test) {
			sessionSpins++;
			if (jackpot) sessionJackpots++;
			Trophies.unlock("first_spin");
			if (jackpot) Trophies.unlock("jackpot");
		}
		if (jackpot) {
			Fishing.playAlert(Fishing.soundIndex("Fanfare"));
			for (int i = 0; i < 70; i++) coins.add(newCoin(true));
		} else Fishing.playAlert(Fishing.soundIndex(profit >= 0 ? "Level up" : "Soft chime"));
	}

	/** A coin: x (0-1 across the screen), y, speed down, spin phase, spin speed, size. */
	private static double[] newCoin(boolean first) {
		return new double[]{RNG.nextDouble(), first ? -RNG.nextDouble() * 0.6 : -0.05, 0.25 + RNG.nextDouble() * 0.35, RNG.nextDouble() * 6.28, 6 + RNG.nextDouble() * 8, 3 + RNG.nextInt(3)};
	}

	private static void moveCoins(double dt, int w, int h) {
		for (double[] c : coins) {
			c[1] += c[2] * dt;
			c[3] += c[4] * dt;
		}
	}

	// ---------- drawing ----------

	private static void draw(GuiGraphicsExtractor g, Font font, long t, double[] at) {
		Config c = Config.get();
		int w = g.guiWidth(), h = g.guiHeight();
		float appear = (float) Math.min(1, t / 380.0);
		float alpha = Math.min(1, appear * 1.6f);
		if (t > SHOW_FOR) alpha *= Math.max(0, 1 - (t - SHOW_FOR) / 600f);
		if (alpha < 0.04f) return;
		boolean done = stopped[REELS - 1];
		long since = done ? t - STOP_AT[REELS - 1] : 0;

		// falling coins behind the machine
		if (jackpot && done) {
			for (double[] co : coins) {
				float x = (float) (co[0] * w), y = (float) (co[1] * h);
				if (y < -10 || y > h + 10) continue;
				int size = (int) co[5];
				float squash = (float) Math.abs(Math.cos(co[3]));
				var pose = g.pose();
				pose.pushMatrix();
				pose.translate(x, y);
				pose.scale(Math.max(0.15f, squash), 1);
				g.fill(-size, -size, size, size, a(0xFF8A5A12, alpha));
				g.fill(-size + 1, -size + 1, size - 1, size - 1, a(0xFFFFC93C, alpha));
				g.fill(-size + 1, -size + 1, 0, 0, a(0xFFFFF1B0, alpha));
				pose.popMatrix();
			}
		}

		float fit = Math.min((h - 10) / 190f, (w - 10) / 230f);
		float scale = Math.min(Math.max(0.5f, Math.min(1.6f, c.wheelSize / 100f)), fit);
		// it drops in from above and settles with a bounce
		float drop = (float) (1 - easeOutBack(appear, 1.6));
		float cx = w / 2f, cy = h / 2f - drop * 60;
		switch (Math.floorMod(c.wheelPosition, LootWheel.POSITIONS.length)) {
			case 1 -> cy = 95 * scale - drop * 60;
			case 2 -> cx = 118 * scale;
			case 3 -> cx = w - 118 * scale;
			default -> {
			}
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);

		int gold = 0xFFE9C46A, deep = 0xFF1B1030, trim = jackpot && done && (since / 120) % 2 == 0 ? 0xFFFFF1B0 : gold;
		// shadow and cabinet
		g.fill(-104, -60, 108, 76, a(0x000000, 0.35f * alpha));
		Hud.panel(g, -106, -62, 212, 136, 0.95f * alpha, 0x2A1748, 0x120A22);
		g.fill(-106, -62, 106, -60, a(trim, alpha));
		g.fill(-106, 72, 106, 74, a(darken(trim, 0.7f), alpha));
		// marquee on top
		Hud.panel(g, -84, -86, 168, 22, 0.97f * alpha, 0x3B1F66, 0x1E1038);
		g.fill(-84, -86, 84, -85, a(trim, alpha));
		centred(g, font, "C R Y S T A L   N U C L E U S", -80, 0.6f, a(0xFFB9A6E0, alpha));
		centred(g, font, test ? "TEST SPIN" : "DIVAN RUN", -73, 0.95f, a(gold, alpha));
		// chasing bulbs round the marquee
		for (int i = 0; i < 18; i++) {
			int bx = -80 + i * 9 + 4;
			boolean lit = done ? (jackpot ? (since / 90 + i) % 2 == 0 : (since / 300) % 2 == 0) : Math.floorMod(i - (int) (t / 70), 3) == 0;
			int y0 = -90;
			g.fill(bx - 2, y0 - 2, bx + 2, y0 + 2, a(0xFF3A2C10, alpha));
			g.fill(bx - 1, y0 - 1, bx + 1, y0 + 1, a(lit ? 0xFFFFF7D6 : 0xFF7A6228, alpha));
			if (lit) g.fill(bx - 3, y0 - 3, bx + 3, y0 + 3, a(0xFFFFE9A8, 0.25f * alpha));
		}

		// the three reels
		for (int r = 0; r < REELS; r++) {
			int rx = (r - 1) * 62;
			// reel window: a drum lit from the front, darker at the top and bottom
			g.fill(rx - 27, -46, rx + 27, 30, a(0xFF0B0D12, alpha));
			g.fillGradient(rx - 26, -45, rx + 26, -8, a(0xFF8E8496, alpha), a(0xFFF4EEE2, alpha));
			g.fillGradient(rx - 26, -8, rx + 26, 29, a(0xFFF4EEE2, alpha), a(0xFF8E8496, alpha));
			List<Prize> strip = strips.get(r);
			// symbols on the drum: spaced round a cylinder, squashed as they turn away
			double p = at[r];
			int centre = (int) Math.floor(p);
			for (int k = centre - 2; k <= centre + 3; k++) {
				double off = k - p;   // symbols below the line have positive offsets as the reel turns down
				double ang = off * 0.62;
				if (Math.abs(ang) > 1.35) continue;
				float y = (float) (Math.sin(ang) * 34) - 8;
				float sy = (float) Math.cos(ang);
				Prize pr = strip.get(Math.floorMod(k, STRIP));
				boolean win = stopped[r] && k == (int) Math.round(p);
				pose.pushMatrix();
				pose.translate(rx, y);
				float s = win && done ? 1.25f + 0.06f * (float) Math.sin(since / 140.0) : 1.1f;
				pose.scale(s, s * Math.max(0.12f, sy));
				g.item(SkyItems.forId(pr.id()), -8, -8);
				pose.popMatrix();
			}
			// lit-up frame once it stops
			int frame = stopped[r] ? (jackpot && done ? trim : 0xFFB9A6E0) : 0xFF3B2A55;
			g.fill(rx - 27, -46, rx + 27, -45, a(frame, alpha));
			g.fill(rx - 27, 29, rx + 27, 30, a(frame, alpha));
			g.fill(rx - 27, -46, rx - 26, 30, a(frame, alpha));
			g.fill(rx + 26, -46, rx + 27, 30, a(frame, alpha));
			// what it landed on
			if (stopped[r]) {
				Prize pr = prizes.get(r);
				String label = shorten(font, pr.name(), 64) + (pr.count() > 1 ? " x" + pr.count() : "");
				centred(g, font, label, 33, Math.min(0.55f, 58f / Math.max(1, font.width(label))), a(0xFFE6DDF5, alpha), rx);   // no wider than its reel
				if (pr.value() > 0) centred(g, font, Flips.coins(pr.value()), 39, 0.55f, a(gold, alpha), rx);
			}
		}
		// the payline across all three, with arrows at each end
		int line = jackpot && done ? trim : 0xFFE24B4B;
		g.fill(-92, -9, 92, -7, a(line, 0.55f * alpha));
		for (int i = 0; i < 4; i++) {
			g.fill(-98 + i, -11 + i, -97 + i, -5 - i, a(line, alpha));
			g.fill(97 - i, -11 + i, 98 - i, -5 - i, a(line, alpha));
		}

		// payout: counts up once the last reel stops, then the run's profit
		Hud.panel(g, -70, 48, 140, 20, 0.95f * alpha, 0x0E1118, 0x0A0C12);
		double shown = done ? total * Math.min(1, since / (double) COUNT_FOR) : 0;
		String pay = done ? Flips.coins(shown) : spinner(t);
		centred(g, font, "PAYOUT", 50, 0.5f, a(0xFF8A90A0, alpha));
		centred(g, font, pay, 56, 0.95f, a(done ? 0xFFFFD34D : 0xFF6E7486, alpha));
		if (done && since > COUNT_FOR) {
			String res = (profit >= 0 ? "PROFIT " : "LOSS ") + Stonks.signed(profit) + (cost > 0 ? "  ·  run cost " + Flips.coins(cost) : "");
			float pop = (float) Math.min(1, (since - COUNT_FOR) / 250.0);
			pose.pushMatrix();
			pose.translate(0, 80);
			pose.scale(0.6f + 0.4f * pop, 0.6f + 0.4f * pop);
			int col = profit >= 0 ? 0xFF6BE07A : 0xFFFF6B6B;
			int tw = Math.round(font.width(res) * 0.8f) + 14;
			Hud.panel(g, -tw / 2, -1, tw, 11, 0.9f * alpha, 0x1C2030, 0x10131C);
			centred(g, font, res, 1, 0.8f, a(col, alpha));
			pose.popMatrix();
		}
		if (jackpot && done) {
			float wob = (float) Math.sin(since / 90.0) * 4;
			pose.pushMatrix();
			pose.translate(0, -104);
			pose.rotate((float) Math.toRadians(wob));
			centred(g, font, "J A C K P O T !", 0, 1.4f, a((since / 150) % 2 == 0 ? 0xFFFFD34D : 0xFFFFF1B0, alpha));
			pose.popMatrix();
		}
		pose.popMatrix();
	}

	/** "· · ·" while the reels spin. */
	private static String spinner(long t) {
		int n = (int) ((t / 200) % 4);
		return "· ".repeat(n).trim();
	}

	private static String shorten(Font font, String s, int maxWidthAtHalf) {
		if (font.width(s) * 0.55f <= maxWidthAtHalf) return s;
		while (s.length() > 3 && font.width(s + "…") * 0.55f > maxWidthAtHalf) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	private static void centred(GuiGraphicsExtractor g, Font font, String s, float y, float scale, int col) {
		centred(g, font, s, y, scale, col, 0);
	}

	private static void centred(GuiGraphicsExtractor g, Font font, String s, float y, float scale, int col, float x) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.centeredText(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static int a(int col, float alpha) {
		return Hud.alpha(col, ((col >>> 24) == 0 ? 1f : (col >>> 24) / 255f) * Math.max(0, Math.min(1, alpha)));
	}

	private static int darken(int c, float f) {
		return 0xFF000000 | (Math.round(((c >> 16) & 255) * f) << 16) | (Math.round(((c >> 8) & 255) * f) << 8) | Math.round((c & 255) * f);
	}

	private static double easeOutBack(double x, double c1) {
		double c3 = c1 + 1;
		return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
	}
}
