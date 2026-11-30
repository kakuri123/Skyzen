package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Death recap: when you die, a card slides in showing what killed you, your health over the last 12 seconds as a
 * graph, the biggest hit you took, how long you lasted from full health and the coins you lost. /sz deaths lists the
 * session's deaths and names your nemesis (whatever killed you most).
 */
public final class DeathRecap {
	static final Pattern KILLED = Pattern.compile("^☠ You were killed by (.+?)(?: and became a ghost)?\\.?$");
	static final long WINDOW = 12_000, SHOW_FOR = 9000, IN = 240, OUT = 420, COIN_WINDOW = 5000;
	static final int W = 160, H = 94;

	record Sample(long at, double hp, double max) {
	}

	static final class Death {
		final long at;
		final String cause, where;
		final List<Sample> hp;
		final double biggestHit;
		final long hitAt, lasted;
		final int number;
		long coinsLost;

		Death(long at, String cause, String where, List<Sample> hp, double biggestHit, long hitAt, long lasted, int number) {
			this.at = at;
			this.cause = cause;
			this.where = where;
			this.hp = hp;
			this.biggestHit = biggestHit;
			this.hitAt = hitAt;
			this.lasted = lasted;
			this.number = number;
		}
	}

	private static final Deque<Sample> samples = new ArrayDeque<>();
	static final List<Death> deaths = new ArrayList<>();
	static final Map<String, Integer> killers = new HashMap<>();
	private static Death showing;
	private static long shownAt;

	private DeathRecap() {
	}

	// ---------- reading ----------

	/** Action bar (clean): your health, first thing on it. */
	static void onActionBar(String bar) {
		Matcher m = Notify.HEALTH.matcher(bar);
		if (!m.find()) return;
		double hp = Notify.parse(m.group(1)), max = Notify.parse(m.group(2));
		if (max <= 0) return;
		add(new Sample(System.currentTimeMillis(), hp, max));
	}

	static void add(Sample s) {
		Sample last = samples.peekLast();
		if (last != null && last.hp() == s.hp() && last.max() == s.max() && s.at() - last.at() < 250) return;   // the bar repeats itself many times a second
		samples.addLast(s);
		while (!samples.isEmpty() && s.at() - samples.peekFirst().at() > WINDOW + 3000) samples.removeFirst();
	}

	/** Chat line (clean, trimmed). */
	static void onChat(String line) {
		if (!Waypoints.DEATH.matcher(line).matches()) return;
		died(cause(line), System.currentTimeMillis());
	}

	/** What the death message blames: "Zealot", "The Void", "Fire"... */
	static String cause(String line) {
		Matcher m = KILLED.matcher(line);
		if (m.matches()) return m.group(1).trim();
		String s = line.replaceFirst("^☠ You ", "").replaceAll("\\.$", "").trim();
		if (s.startsWith("fell into the void") || s.contains("void")) return "The Void";
		if (s.startsWith("burned")) return "Fire";
		if (s.startsWith("fell")) return "Fall damage";
		if (s.startsWith("drowned")) return "Drowning";
		if (s.startsWith("suffocated")) return "Suffocation";
		if (s.equals("died")) return "Unknown causes";
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	static void died(String cause, long now) {
		List<Sample> window = new ArrayList<>();
		for (Sample s : samples) if (now - s.at() <= WINDOW) window.add(s);
		// the biggest single drop between two readings, counting the last reading down to nothing
		double biggest = 0;
		long hitAt = now;
		for (int i = 1; i < window.size(); i++) {
			double d = window.get(i - 1).hp() - window.get(i).hp();
			if (d > biggest) {
				biggest = d;
				hitAt = window.get(i).at();
			}
		}
		if (!window.isEmpty() && window.get(window.size() - 1).hp() >= biggest) {
			biggest = window.get(window.size() - 1).hp();
			hitAt = now;
		}
		// how long since you were last at (nearly) full health
		long lasted = -1;
		for (int i = window.size() - 1; i >= 0; i--) {
			Sample s = window.get(i);
			if (s.hp() >= s.max() * 0.9) {
				lasted = now - s.at();
				break;
			}
		}
		window.add(new Sample(now, 0, window.isEmpty() ? 1 : window.get(window.size() - 1).max()));
		Death d = new Death(now, cause, Hypixel.subArea == null ? "" : Hypixel.subArea, window, biggest, hitAt, lasted, deaths.size() + 1);
		deaths.add(d);
		while (deaths.size() > 50) deaths.remove(0);
		killers.merge(cause, 1, Integer::sum);
		samples.clear();
		// trophies
		if (lasted >= 0 && lasted <= 1000 && window.size() > 1) Trophies.unlock("one_shot");
		int recent = 0;
		for (Death x : deaths) if (now - x.at <= 10 * 60_000) recent++;
		if (recent >= 5) Trophies.unlock("deaths5");
		if (Config.get().deathRecap) {
			showing = d;
			shownAt = now;
		}
	}

	/** Purse changes (from the sidebar): money lost just after a death counts against it. */
	static void onPurse(long delta) {
		if (delta >= 0 || deaths.isEmpty()) return;
		Death d = deaths.get(deaths.size() - 1);
		if (System.currentTimeMillis() - d.at <= COIN_WINDOW) d.coinsLost += -delta;
	}

	/** Whatever killed you most this session, or "". */
	static String nemesis() {
		String best = "";
		int n = 0;
		for (Map.Entry<String, Integer> e : killers.entrySet()) {
			if (e.getValue() > n) {
				n = e.getValue();
				best = e.getKey();
			}
		}
		return best;
	}

	/** /sz deaths */
	static void show(FabricClientCommandSource src) {
		if (deaths.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No deaths this session. Keep it up.").withStyle(ChatFormatting.GREEN));
			return;
		}
		String nem = nemesis();
		src.sendFeedback(Component.literal("[SZ] Deaths this session: " + deaths.size() + (nem.isEmpty() ? "" : " · nemesis: " + nem + " (" + killers.get(nem) + ")")).withStyle(ChatFormatting.RED));
		long now = System.currentTimeMillis();
		for (int i = deaths.size() - 1; i >= Math.max(0, deaths.size() - 6); i--) {
			Death d = deaths.get(i);
			StringBuilder s = new StringBuilder("  " + Skills.duration(now - d.at) + " ago · " + d.cause);
			if (!d.where.isEmpty()) s.append(" · ").append(d.where);
			if (d.lasted >= 0) s.append(" · full to dead in ").append(seconds(d.lasted));
			if (d.coinsLost > 0) s.append(" · lost ").append(Flips.coins(d.coinsLost)).append(" coins");
			src.sendFeedback(Component.literal(s.toString()).withStyle(ChatFormatting.GRAY));
		}
	}

	static void test() {
		long now = System.currentTimeMillis();
		samples.clear();
		double max = 5883, hp = max;
		for (int i = 0; i < 24; i++) {
			long at = now - WINDOW + i * 500L;
			if (i > 8) hp -= 120 + Math.random() * 260;
			if (i == 18) hp -= 1900;
			if (i == 12) hp += 400;
			add(new Sample(at, Math.max(1, Math.min(max, hp)), max));
		}
		boolean was = Config.get().deathRecap;
		Config.get().deathRecap = true;
		died("Voidgloom Seraph (test)", now);
		Config.get().deathRecap = was;
		deaths.remove(deaths.size() - 1);
		killers.merge("Voidgloom Seraph (test)", -1, Integer::sum);
		killers.remove("Voidgloom Seraph (test)", 0);
		showing.coinsLost = 1_234_567;
	}

	/** Health numbers: exact up to 100k, short after that. */
	static String hits(double hp) {
		return hp < 100_000 ? Trackers.num(Math.round(hp)) : Flips.coins(hp);
	}

	static String seconds(long ms) {
		return ms < 10_000 ? String.format(java.util.Locale.ROOT, "%.1fs", ms / 1000.0) : (ms / 1000) + "s";
	}

	// ---------- drawing ----------

	static void render(GuiGraphicsExtractor g, Font font) {
		Death d = showing;
		if (d == null) return;
		long t = System.currentTimeMillis() - shownAt;
		if (t > SHOW_FOR + OUT) {
			showing = null;
			return;
		}
		float alpha = t > SHOW_FOR ? 1 - (t - SHOW_FOR) / (float) OUT : 1;
		float in = (float) DropCard.easeOutCubic(t / (double) IN);
		int x = Math.round(8 - (1 - in) * (W + 12)), y = g.guiHeight() / 2 - H / 2;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);

		Hud.panel(g, 0, 0, W, H, 0.94f * alpha, 0x22161A, 0x0F0B0E);
		g.fillGradient(0, 0, W, 13, a(0xFF8E1F2B, alpha), a(0xFF4A0F18, alpha));
		g.fill(0, 13, W, 14, a(0xFFFF5555, alpha));
		g.text(font, "☠ DEATH RECAP", 5, 3, a(0xFFFFE0E0, alpha));
		String num = "#" + d.number;
		g.text(font, num, W - 5 - font.width(num), 3, a(0xFFFFAAAA, alpha));

		String by = "Killed by ";
		small(g, font, by, 6, 18, 0.75f, a(0xFF9AA0B4, alpha));
		float bw = font.width(by) * 0.75f;
		String cause = d.cause;
		while (cause.length() > 3 && font.width(cause) * 0.85f > W - 12 - bw) cause = cause.substring(0, cause.length() - 2);
		if (!cause.equals(d.cause)) cause += "…";
		small(g, font, cause, 6 + bw, 17.5f, 0.85f, a(0xFFFF6B6B, alpha));

		graph(g, font, d, 6, 29, W - 12, 34, t, alpha);

		String lasted = d.lasted < 0 ? "Under 90% for 12s+" : "Full → dead in " + seconds(d.lasted);
		small(g, font, lasted, 6, 67, 0.7f, a(d.lasted >= 0 && d.lasted <= 1500 ? 0xFFFFAA00 : 0xFFE6DDF5, alpha));
		String hit = "Biggest hit " + hits(d.biggestHit);
		small(g, font, hit, W - 6 - font.width(hit) * 0.7f, 67, 0.7f, a(0xFFFF8A8A, alpha));
		String coins = d.coinsLost > 0 ? "Lost " + Flips.coins(d.coinsLost) + " coins" : t < COIN_WINDOW ? "Checking purse…" : "Purse safe";
		small(g, font, coins, 6, 77, 0.7f, a(d.coinsLost > 0 ? 0xFFFF5555 : t < COIN_WINDOW ? 0xFF7C8396 : 0xFF6BE07A, alpha));
		if (!d.where.isEmpty()) {
			String w = d.where;
			while (w.length() > 3 && font.width(w) * 0.7f > 70) w = w.substring(0, w.length() - 1);
			small(g, font, w, W - 6 - font.width(w) * 0.7f, 77, 0.7f, a(0xFF8A90A0, alpha));
		}
		String nem = nemesis();
		if (killers.getOrDefault(nem, 0) >= 2) small(g, font, "Nemesis: " + nem + " ×" + killers.get(nem), 6, 86, 0.6f, a(0xFFB98AE0, alpha));
		pose.popMatrix();
	}

	/** Health over the last 12 seconds, drawn left to right as the card arrives. */
	private static void graph(GuiGraphicsExtractor g, Font font, Death d, int gx, int gy, int gw, int gh, long t, float alpha) {
		g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, a(0xFF2A1E24, alpha));
		g.fill(gx, gy, gx + gw, gy + gh, a(0xFF0A080B, alpha));
		for (int i = 1; i < 4; i++) for (int xx = gx; xx < gx + gw; xx += 4) g.fill(xx, gy + gh * i / 4, xx + 2, gy + gh * i / 4 + 1, a(0xFF1E171B, alpha));
		long start = d.at - WINDOW;
		float reveal = (float) Math.min(1, Math.max(0, (t - IN) / 900.0));
		int shown = Math.round(gw * reveal);
		List<Sample> hp = d.hp;
		int idx = 0;
		int hitX = -1;
		for (int i = 0; i < shown; i++) {
			long at = start + (long) ((i + 0.5) * WINDOW / gw);
			while (idx + 1 < hp.size() && hp.get(idx + 1).at() <= at) idx++;
			double pct;
			if (hp.isEmpty() || at < hp.get(0).at()) pct = hp.isEmpty() ? 0 : Math.min(1, hp.get(0).hp() / hp.get(0).max());
			else pct = Math.min(1.0, hp.get(idx).hp() / hp.get(idx).max());
			if (at >= d.at) pct = 0;
			int top = gy + gh - (int) Math.round(gh * pct);
			int col = pct > 0.6 ? 0xFF55FF55 : pct > 0.3 ? 0xFFFFD34D : 0xFFFF5555;
			if (top < gy + gh) {
				g.fill(gx + i, top, gx + i + 1, top + 1, a(col, alpha));
				g.fill(gx + i, top + 1, gx + i + 1, gy + gh, a(col, 0.28f * alpha));
			}
			if (hitX < 0 && d.biggestHit > 0 && at >= d.hitAt) hitX = gx + i;
		}
		if (reveal >= 1 && d.biggestHit > 0) {
			if (hitX < 0) hitX = gx + gw - 1;
			g.fill(hitX, gy, hitX + 1, gy + gh, a(0xFFFF5555, 0.7f * alpha));
			String lab = "-" + hits(d.biggestHit);
			float lw = font.width(lab) * 0.6f;
			float lx = Math.max(gx + 1, Math.min(gx + gw - lw - 1, hitX - lw / 2));
			small(g, font, lab, lx, gy + 1, 0.6f, a(0xFFFFB0B0, alpha));
		}
		small(g, font, "-12s", gx + 1, gy + gh - 5, 0.5f, a(0xFF5E6474, alpha));
		small(g, font, "☠", gx + gw - 6, gy + gh - 6, 0.6f, a(0xFFFF5555, alpha * (reveal >= 1 ? 1 : 0)));
	}

	private static void small(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(sc, sc);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
