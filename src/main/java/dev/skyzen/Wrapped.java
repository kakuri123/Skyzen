package dev.skyzen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleFunction;

/**
 * Session Wrapped (/sz wrapped): your play session as a run of story slides — time played, coins made, best drop,
 * bosses, sea creatures, slot spins, deaths and trophies — finishing with the SkyBlock persona the session earned you.
 */
public final class Wrapped {
	/** One slide. value >= 0 counts up from zero using fmt; otherwise big is shown as it is. */
	record Slide(String title, String big, double value, DoubleFunction<String> fmt, String caption, int accent) {
	}

	static final long SLIDE = 3600, SWAP = 380;
	private static final List<Slide> slides = new ArrayList<>();
	private static long startAt;
	private static boolean on;
	private static final Random RNG = new Random();
	private static final float[][] bits = new float[18][4];

	private Wrapped() {
	}

	static boolean showing() {
		return on;
	}

	/** /sz wrapped: starts the slides, or stops them if they're showing. */
	static String toggle() {
		if (on) {
			on = false;
			return "Session Wrapped closed.";
		}
		slides.clear();
		slides.addAll(build());
		startAt = System.currentTimeMillis();
		for (float[] b : bits) {
			b[0] = RNG.nextFloat();
			b[1] = RNG.nextFloat();
			b[2] = 0.02f + RNG.nextFloat() * 0.05f;
			b[3] = 2 + RNG.nextInt(4);
		}
		on = true;
		return "Session Wrapped: " + slides.size() + " slides. /sz wrapped again to close.";
	}

	static List<Slide> build() {
		List<Slide> out = new ArrayList<>();
		long played = System.currentTimeMillis() - Session.STARTED;
		out.add(new Slide("SESSION WRAPPED", Skills.duration(played), -1, null, "of SkyBlock, with Skyzen keeping score", 0xFF9B6BFF));
		double profit = Profit.overall.coins;
		if (profit != 0) {
			double rate = Profit.perHour(null);
			out.add(new Slide("YOU MADE", "", profit, v -> Flips.coins(v) + " coins", (rate != 0 ? Flips.coins(rate) + " an hour" : "") , profit >= 0 ? 0xFFFFD34D : 0xFFFF6B6B));
		}
		if (DropCard.sessionCards > 0) {
			out.add(new Slide("BEST DROP", DropCard.sessionBestName, -1, null,
					(DropCard.sessionBest > 0 ? "worth " + Flips.coins(DropCard.sessionBest) + " · " : "") + DropCard.sessionCards + " drop card" + (DropCard.sessionCards == 1 ? "" : "s") + " dealt",
					DropCard.sessionBest >= DropCard.HOLO ? 0xFFFF55FF : 0xFF55FFFF));
		}
		if (SlayerTracker.kills > 0) {
			out.add(new Slide("SLAYER", "", SlayerTracker.kills, v -> Math.round(v) + (Math.round(v) == 1 ? " boss" : " bosses"),
					SlayerTracker.xp > 0 ? Trackers.num(Math.round(SlayerTracker.xp)) + " slayer XP" : "taken down", 0xFFFF5555));
		}
		if (Zealots.sessionKills > 0) {
			out.add(new Slide("ZEALOTS", "", Zealots.sessionKills, v -> Trackers.num(Math.round(v)) + " kills",
					Zealots.sessionEyes + " summoning eye" + (Zealots.sessionEyes == 1 ? "" : "s"), 0xFFB060FF));
		}
		if (Diana.sessionBurrows > 0) {
			out.add(new Slide("DIANA", "", Diana.sessionBurrows, v -> Trackers.num(Math.round(v)) + (Math.round(v) == 1 ? " burrow" : " burrows"),
					ScratchCard.sessionCards > 0 ? ScratchCard.sessionCards + " scratch card" + (ScratchCard.sessionCards == 1 ? "" : "s") : "dug up", 0xFF4FD1A5));
		}
		if (Catches.sessionCreatures > 0) {
			out.add(new Slide("SEA CREATURES", "", Catches.sessionCreatures, v -> Trackers.num(Math.round(v)) + " caught",
					Catches.sessionMythics > 0 ? Catches.sessionMythics + " mythic!" : "no mythics... this time", 0xFF4FC3F7));
		}
		if (SlotMachine.sessionSpins > 0) {
			out.add(new Slide("SLOT MACHINE", "", SlotMachine.sessionSpins, v -> Math.round(v) + " spin" + (Math.round(v) == 1 ? "" : "s"),
					SlotMachine.sessionJackpots > 0 ? SlotMachine.sessionJackpots + " JACKPOT" + (SlotMachine.sessionJackpots == 1 ? "" : "S") + "!" : "no jackpot yet", 0xFFE9C46A));
		}
		if (NucleusCard.sessionCards > 0) {
			out.add(new Slide("NUCLEUS RUNS", "", NucleusCard.sessionCards, v -> Math.round(v) + " geode" + (Math.round(v) == 1 ? "" : "s") + " cracked",
					NucleusCard.sessionJackpots > 0 ? NucleusCard.sessionJackpots + " JACKPOT" + (NucleusCard.sessionJackpots == 1 ? "" : "S") + "!" : "no jackpot yet", 0xFFFF5FC0));
		}
		int deaths = DeathRecap.deaths.size();
		String nem = DeathRecap.nemesis();
		out.add(new Slide("DEATHS", "", deaths, v -> String.valueOf(Math.round(v)),
				deaths == 0 ? "Not a single one. Clean." : nem.isEmpty() ? "" : "nemesis: " + nem, deaths == 0 ? 0xFF6BE07A : 0xFFFF6B6B));
		out.add(new Slide("TROPHY CARDS", "", Trophies.sessionUnlocks, v -> Math.round(v) + " new",
				Trophies.count() + "/" + Trophies.ALL.size() + " unlocked overall", 0xFFFFD34D));
		String[] persona = persona(played, profit, deaths);
		out.add(new Slide("YOUR SKYBLOCK PERSONA", persona[0], -1, null, persona[1], 0xFF9B6BFF));
		return out;
	}

	/** What kind of session it was: {name, line}. */
	static String[] persona(long played, double profit, int deaths) {
		if (SlotMachine.sessionJackpots + NucleusCard.sessionJackpots > 0 || SlotMachine.sessionSpins + NucleusCard.sessionCards >= 3) return new String[]{"The High Roller", "The house knows your name."};
		if (deaths >= 8) return new String[]{"The Daredevil", deaths + " deaths and still going."};
		if (SlayerTracker.kills >= 10) return new String[]{"The Slayer", SlayerTracker.kills + " bosses never stood a chance."};
		if (Catches.sessionCreatures >= 50) return new String[]{"The Angler", "The sea fears you."};
		if (profit >= 10_000_000) return new String[]{"The Tycoon", "Money printer goes brrr."};
		if (Zealots.sessionKills >= 200) return new String[]{"The Zealot Hunter", "The End is a little emptier now."};
		if (DropCard.sessionCards >= 3) return new String[]{"The Lucky One", "RNGesus was watching."};
		if (played >= 4 * 3_600_000L) return new String[]{"The Marathoner", "Remember to drink some water."};
		return new String[]{"The Explorer", "Every session counts."};
	}

	// ---------- drawing ----------

	static void render(GuiGraphicsExtractor g, Font font) {
		if (!on || slides.isEmpty()) return;
		long t = System.currentTimeMillis() - startAt;
		int n = slides.size();
		if (t > n * SLIDE + 500) {
			on = false;
			return;
		}
		int idx = (int) Math.min(n - 1, t / SLIDE);
		long in = t - idx * SLIDE;
		float closing = t > n * SLIDE ? 1 - (t - n * SLIDE) / 500f : 1;
		int w = g.guiWidth(), h = g.guiHeight();
		float scale = Math.min(1.4f, Math.min((w - 20) / 240f, (h - 20) / 150f));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(w / 2f, h / 2f);
		pose.scale(scale, scale);
		int pw = 230, ph = 132;
		Slide s = slides.get(idx);
		Slide prev = idx > 0 ? slides.get(idx - 1) : null;
		float swap = idx > 0 ? Math.min(1, in / (float) SWAP) : 1;
		int accent = prev != null && swap < 1 ? DropCard.mix(prev.accent(), s.accent(), swap) : s.accent();
		float appear = Math.min(1, t / 300f) * closing;

		// the frame: dark, washed with the slide's colour, drifting squares behind the words
		Hud.panel(g, -pw / 2, -ph / 2, pw, ph, 0.96f * appear, 0x14121E, 0x0A0910);
		g.fillGradient(-pw / 2, -ph / 2 + 1, pw / 2, ph / 2 - 1, a(DropCard.mix(0xFF0A0910, accent, 0.30f), appear), a(DropCard.mix(0xFF0A0910, accent, 0.06f), appear));
		for (float[] b : bits) {
			float by = (float) ((b[1] - t / 1000.0 * b[2]) % 1.0);
			if (by < 0) by += 1;
			int bx = Math.round(-pw / 2f + 6 + b[0] * (pw - 12)), yy = Math.round(-ph / 2f + 6 + by * (ph - 12));
			int sz = (int) b[3];
			g.fill(bx - sz, yy - sz, bx + sz, yy + sz, a(accent, 0.10f * appear));
		}
		// story bars along the top
		int segW = (pw - 16 - (n - 1) * 2) / n;
		for (int i = 0; i < n; i++) {
			int x0 = -pw / 2 + 8 + i * (segW + 2);
			g.fill(x0, -ph / 2 + 6, x0 + segW, -ph / 2 + 8, a(0xFFFFFFFF, 0.18f * appear));
			float f = i < idx ? 1 : i > idx ? 0 : Math.min(1, in / (float) SLIDE);
			if (f > 0) g.fill(x0, -ph / 2 + 6, x0 + Math.max(1, Math.round(segW * f)), -ph / 2 + 8, a(0xFFFFFFFF, 0.85f * appear));
		}
		// the old slide slides out left while the new one comes in from the right
		if (prev != null && swap < 1) slide(g, font, prev, SLIDE, -swap * 60, (1 - swap) * appear, pw);
		slide(g, font, s, in, (1 - (float) DropCard.easeOutCubic(swap)) * 60, swap * appear, pw);
		centred(g, font, "SKYZEN · /sz wrapped to close", ph / 2f - 9, 0.5f, a(0xFF6E7486, appear));
		pose.popMatrix();
	}

	private static void slide(GuiGraphicsExtractor g, Font font, Slide s, long in, float dx, float alpha, int pw) {
		if (alpha < 0.03f) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(dx, 0);
		centred(g, font, s.title(), -38, 0.8f, a(s.accent(), alpha));
		String big = s.value() >= 0 ? s.fmt().apply(s.value() * DropCard.easeOutCubic(Math.min(1, in / 1100.0))) : s.big();
		float pop = (float) DropCard.easeOutBack(Math.min(1, in / 420.0), 1.8);
		float fit = Math.min(2.4f, (pw - 20) / (float) Math.max(1, font.width(big)));
		float bs = Math.max(0.1f, fit * (0.6f + 0.4f * pop));
		pose.pushMatrix();
		pose.translate(0, -10);
		pose.scale(bs, bs);
		g.centeredText(font, big, 0, -4, a(0xFFFFFFFF, alpha));
		pose.popMatrix();
		if (!s.caption().isEmpty()) {
			float ca = Math.max(0, Math.min(1, (in - 500) / 400f));
			float cs = Math.min(0.85f, (pw - 20) / (float) Math.max(1, font.width(s.caption())));
			centred(g, font, s.caption(), 20 + (1 - ca) * 6, cs, a(0xFFC9CFDC, alpha * ca));
		}
		pose.popMatrix();
	}

	private static void centred(GuiGraphicsExtractor g, Font font, String s, float y, float scale, int col) {
		DropCard.centred(g, font, s, y, scale, col);
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
