package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Alerts that matter while you're busy: a bazaar order filled, an auction sold, someone outbid you, the server is about
 * to restart, and (if you turn it on) low health. Each one is a title, your alert sound and the second-screen page.
 */
public final class Notify {
	static final Pattern BZ_FILLED = Pattern.compile("^\\[Bazaar] Your (Buy Order|Sell Offer) for ([\\d,]+)x (.+?) was filled!(?: .*)?$");
	static final Pattern AH_SOLD = Pattern.compile("^\\[Auction] (.+?) bought (.+?) for ([\\d,]+) coins CLICK$");
	static final Pattern AH_OUTBID = Pattern.compile("^\\[Auction] (.+?) outbid you by ([\\d,]+) coins for (.+?) CLICK$");
	static final Pattern RESTART_CHAT = Pattern.compile("^\\[Important] This server will restart soon: (.+)$");
	/** Sidebar: "Server closing: 03:11 m77A". */
	static final Pattern CLOSING = Pattern.compile("Server closing: (\\d+):(\\d+)");
	/** Action bar, first thing: your health "4,818/5,883". */
	static final Pattern HEALTH = Pattern.compile("^\\s*([\\d,]+)/([\\d,]+)");
	static final String[] HEALTH_CHOICES = {"Off", "Below 15%", "Below 25%", "Below 35%", "Below 50%"};
	static final int[] HEALTH_PCT = {0, 15, 25, 35, 50};

	private static long restartAlertedAt;
	private static int lastRestartLeft = -1;
	static volatile long lowHealthAt;
	private static long lowSoundAt;
	private static int ticks;

	private Notify() {
	}

	/** Chat line (clean text). */
	static void onChat(String clean) {
		Config c = Config.get();
		Matcher m = BZ_FILLED.matcher(clean);
		if (m.matches()) {
			c.bazaarFills++;
			Config.save();
			if (c.notifyBazaar) alert(m.group(1).equals("Buy Order") ? "BUY ORDER FILLED" : "SELL OFFER FILLED", m.group(2) + "x " + m.group(3), 0xFF55FF55);
			return;
		}
		m = AH_SOLD.matcher(clean);
		if (m.matches()) {
			c.auctionsSold++;
			c.auctionBest = Math.max(c.auctionBest, parse(m.group(3)));
			Config.save();
			if (c.notifyAuction) alert("AUCTION SOLD", m.group(2) + " · " + Flips.coins(parse(m.group(3))) + " to " + lastWord(m.group(1)), 0xFFFFAA00);
			return;
		}
		m = AH_OUTBID.matcher(clean);
		if (m.matches()) {
			if (c.notifyOutbid) alert("OUTBID", m.group(3) + " · by " + Flips.coins(parse(m.group(2))) + " (" + lastWord(m.group(1)) + ")", 0xFFFF5555);
			return;
		}
		m = RESTART_CHAT.matcher(clean);
		if (m.matches() && c.notifyRestart && System.currentTimeMillis() - restartAlertedAt > 60_000) {
			restartAlertedAt = System.currentTimeMillis();
			alert("SERVER RESTARTING", m.group(1).trim(), 0xFFFF5555);
		}
	}

	/** Action bar text (clean): low health check. */
	static void onActionBar(String clean) {
		int pct = HEALTH_PCT[Math.floorMod(Config.get().lowHealth, HEALTH_PCT.length)];
		if (pct == 0) return;
		Matcher m = HEALTH.matcher(clean);
		if (!m.find()) return;
		double hp = parse(m.group(1)), max = parse(m.group(2));
		if (max <= 0 || hp <= 0) return;
		if (hp * 100 / max < pct) {
			long now = System.currentTimeMillis();
			lowHealthAt = now;
			if (now - lowSoundAt > 3000) {
				lowSoundAt = now;
				Minecraft.getInstance().execute(() -> Fishing.play(Fishing.soundIndex("Pling (loud)"), Config.get().alertLoudness, 0.7f));
			}
		}
	}

	/** Every tick: the sidebar's "Server closing" countdown. */
	static void tick() {
		if (++ticks % 20 != 0 || !Config.get().notifyRestart) return;
		int left = -1;
		for (String l : Hypixel.sidebar) {
			Matcher m = CLOSING.matcher(l);
			if (m.find()) left = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
		}
		if (left < 0) {
			lastRestartLeft = -1;
			return;
		}
		boolean first = lastRestartLeft < 0;
		boolean mark = crossed(60, left) || crossed(30, left) || crossed(10, left);
		lastRestartLeft = left;
		if (first || mark) {
			restartAlertedAt = System.currentTimeMillis();
			alert("SERVER RESTARTING", "in " + (left / 60) + ":" + String.format("%02d", left % 60) + " · warp out to keep your spot", 0xFFFF5555);
		}
	}

	private static boolean crossed(int mark, int left) {
		return lastRestartLeft > mark && left <= mark;
	}

	static void alert(String title, String detail, int colour) {
		Config c = Config.get();
		Catches.showTitle(title, detail, colour, 3000);
		if (c.notifyPage) Catches.addEvent("notify", title, detail, 4);
		if (c.notifySound >= 0) {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> Fishing.playAlert(c.notifySound));
		}
	}

	/** A red glow round the edge of the screen while your health is low. */
	static void drawLowHealth(GuiGraphicsExtractor g) {
		long since = System.currentTimeMillis() - lowHealthAt;
		if (lowHealthAt == 0 || since > 1200) return;
		float pulse = (float) (0.55 + 0.45 * Math.sin(System.currentTimeMillis() / 120.0));
		float a = Math.min(1f, (1200 - since) / 400f) * pulse * 0.55f;
		int w = g.guiWidth(), h = g.guiHeight(), e = Math.max(12, Math.min(w, h) / 10);
		int red = Hud.alpha(0xFF2020, a), clear = Hud.alpha(0xFF2020, 0);
		g.fillGradient(0, 0, w, e, red, clear);
		g.fillGradient(0, h - e, w, h, clear, red);
		for (int i = 0; i < e; i += 2) {   // sides: fillGradient only goes top to bottom, so fade the sides in thin strips
			int col = Hud.alpha(0xFF2020, a * (1 - i / (float) e));
			g.fill(i, e, i + 2, h - e, col);
			g.fill(w - i - 2, e, w - i, h - e, col);
		}
	}

	static double parse(String s) {
		try {
			return Double.parseDouble(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static String lastWord(String s) {
		String t = s.trim();
		int i = t.lastIndexOf(' ');
		return i >= 0 ? t.substring(i + 1) : t;
	}
}
