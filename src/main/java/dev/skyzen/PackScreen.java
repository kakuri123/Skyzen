package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Opening card packs (/sz packs). Drag across the top to rip a pack open: the light that comes out hints at what's inside.
 * Three cards rise out face down, and you turn them over one by one. Your daily jobs and the odds are at the sides.
 */
public class PackScreen extends Screen {
	/** Everything is laid out on 520 x 300 with (0, 0) in the middle. */
	private static final int VW = 520, VH = 300;
	/** The pack picture: 100 x 140, and the strip that comes off the top. */
	private static final float PW = 100, PH = 140, STRIP = 19, SIZE = 1.42f, PACK_Y = -12;
	private static final float CARD = 1.24f, APART = 134, CARDS_Y = -14;
	/** What it's doing: a pack to rip, the strip flying off, cards coming out, cards on the table, nothing left. */
	static final int SEALED = 0, TORN = 1, RISING = 2, CARDS = 3, EMPTY = 4;
	private static final long TEAR = 320, RISE = 900, FLIP = 340;
	/** How long a card trembles before it turns over, by finish. */
	private static final long[] TREMBLE = {0, 120, 620, 1100, 1700};
	private static final Random RNG = new Random();
	/** What's in the packs you've started but not finished ripping: plain and golden. */
	private static final List<List<Packs.Pull>> started = new ArrayList<>(List.of(List.of(), List.of()));

	private final Screen parent;
	private final boolean test;
	private final long openedAt = System.currentTimeMillis();
	private boolean golden;
	private int phase;
	private long phaseAt, lastFrame, soundAt;
	private List<Packs.Pull> pulls = List.of();
	/** When each card was told to turn over (0: it's face down), and whether it has landed. */
	private final long[] flipAt = new long[3];
	private final boolean[] shown = new boolean[3];
	private boolean madeOne;
	/** Ripping: how much is off (0 to 1), from which side, and whether you're holding it. */
	private float rip;
	private boolean fromLeft = true, holding, ripsItself;
	private float scale = 1, sides = 1, tiltX, tiltY;
	/** Foil and sparks: x, y, speed x, speed y, life, turn, spin, size, colour. */
	private final List<float[]> bits = new ArrayList<>();

	public PackScreen(Screen parent) {
		this(parent, false);
	}

	/** test: a made-up pack that isn't kept. */
	PackScreen(Screen parent, boolean test) {
		super(Component.literal("Skyzen card packs"));
		this.parent = parent;
		this.test = test;
		if (test) Trophies.tested();
		else Packs.settle();
		golden = Config.get().goldPacks > 0 && Config.get().packs == 0;
		fresh();
	}

	/** Puts the next pack on the table, if there is one. */
	private void fresh() {
		phaseAt = System.currentTimeMillis();
		rip = 0;
		holding = ripsItself = madeOne = false;
		pulls = List.of();
		for (int i = 0; i < 3; i++) {
			flipAt[i] = 0;
			shown[i] = false;
		}
		Config c = Config.get();
		if (golden && c.goldPacks == 0 || !golden && c.packs == 0) golden = c.goldPacks > 0;
		phase = test || Packs.left() > 0 ? SEALED : EMPTY;
	}

	/** Decides what's inside: once, when you first start ripping. */
	private void fill() {
		if (!pulls.isEmpty()) return;
		int which = golden ? 1 : 0;
		if (!test && !started.get(which).isEmpty()) pulls = started.get(which);
		else pulls = Packs.fill(golden, test);
		if (!test) started.set(which, pulls);
	}

	private int best() {
		int n = 0;
		for (Packs.Pull p : pulls) n = Math.max(n, p.finish());
		return n;
	}

	// ---------- for the in-game tests ----------

	int phase() {
		return phase;
	}

	List<Packs.Pull> pulls() {
		return pulls;
	}

	/** For pictures: puts these cards in the pack that's on the table. */
	void rig(List<Packs.Pull> with) {
		pulls = with;
	}

	/** A spot on the screen in window GUI pixels. */
	int[] at(float x, float y) {
		return new int[]{Math.round(width / 2f + x * scale), Math.round(height / 2f + y * scale)};
	}

	int[] ripAt(float p) {
		return at((p - 0.5f) * PW * SIZE, PACK_Y + (-PH / 2 + STRIP / 2) * SIZE);
	}

	int[] cardAt(int i) {
		return at(cardX(i), CARDS_Y);
	}

	int[] swapAt(int i) {
		return at(SIDE + 141, JOBS_Y + i * 54 + 9);
	}

	boolean shown(int i) {
		return shown[i];
	}

	// ---------- drawing ----------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		long now = System.currentTimeMillis();
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		scale = Math.max(0.4f, Math.min((width - 6f) / VW, (height - 6f) / VH));
		float mx = (mouseX - width / 2f) / scale, my = (mouseY - height / 2f) / scale;
		g.fillGradient(0, 0, width, height, 0xE0140B26, 0xF2050309);
		step(now, mx, my);
		sides += ((phase == SEALED && rip < 0.03f || phase == EMPTY ? 1 : 0) - sides) * (1 - (float) Math.exp(-dt * 9));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(width / 2f, height / 2f);
		pose.scale(scale, scale);
		// light behind everything
		int tone = phase == CARDS ? 0xFF5A3FA0 : golden ? 0xFFFFC93C : 0xFF9A5CFF;
		pose.pushMatrix();
		pose.translate(0, PACK_Y);
		pose.rotate((float) (now % 40_000 / 40_000.0 * Math.PI * 2));
		TrophyCard.tex(g, LootWheel.RAYS, -230, -230, 460, 460, DropCard.a(tone, phase == EMPTY ? 0.08f : 0.2f));
		pose.popMatrix();
		TrophyCard.tex(g, LootWheel.GLOW, -170, -170 + PACK_Y, 340, 340, DropCard.a(tone, phase == EMPTY ? 0.12f : 0.3f));
		if (sides > 0.02f) {
			odds(g, mx, my, now);
			jobs(g, mx, my, now);
		}
		if (phase == EMPTY) empty(g);
		else if (phase <= RISING) pack(g, mx, my, now, dt);
		if (phase >= RISING && phase != EMPTY) cards(g, mx, my, now);
		foil(g, dt);
		words(g, now);
		pose.popMatrix();
	}

	/** Moves things on: ripping, the strip, the cards. */
	private void step(long now, float mx, float my) {
		if (phase == SEALED) {
			if (ripsItself) {
				rip = Math.min(1, (now - phaseAt) / 380f);
				ripping(now, 5);
			} else if (holding) {
				float p = Math.max(0, Math.min(1, mx / (PW * SIZE) + 0.5f)), far = fromLeft ? p : 1 - p;
				if (far > rip) {
					rip = Math.min(far, rip + 0.25f);
					ripping(now, 3);
				}
			}
			if (rip >= 0.94f) {
				phase = TORN;
				phaseAt = now;
				holding = false;
				if (test) madeOne = false;
				else {
					madeOne = Packs.keep(pulls, golden);
					started.set(golden ? 1 : 0, List.of());
				}
				Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 0.6f, 1f);
				Fishing.blip(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f + best() * 0.2f, 0.8f);
			}
		} else if (phase == TORN && now - phaseAt > TEAR) {
			phase = RISING;
			phaseAt = now;
		} else if (phase == RISING && now - phaseAt > RISE) {
			phase = CARDS;
			phaseAt = now;
		} else if (phase == CARDS) for (int i = 0; i < pulls.size(); i++) {
			if (flipAt[i] == 0 || shown[i]) continue;
			int f = pulls.get(i).finish();
			long t = now - flipAt[i];
			if (t >= 0 && t < TREMBLE[f] && f >= 2 && now - soundAt > 90) {   // building up
				soundAt = now;
				Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f + 1.2f * t / TREMBLE[f], 0.5f);
			}
			if (t < TREMBLE[f] + FLIP / 2) continue;
			shown[i] = true;
			land(i, f);
		}
	}

	/** A card has turned over. */
	private void land(int i, int finish) {
		Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 1.4f, 0.8f);
		int col = Packs.COLOURS[finish];
		if (finish == 1) Fishing.blip(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 0.9f);
		else if (finish > 1) Fishing.playAlert(Fishing.soundIndex(finish == 2 ? "Level up" : "Fanfare"));
		int n = new int[]{0, 16, 46, 80, 130}[finish];
		for (int k = 0; k < n; k++) bit(cardX(i) + (RNG.nextFloat() - 0.5f) * 90, CARDS_Y + (RNG.nextFloat() - 0.5f) * 110, 90 + finish * 40, finish == 2 ? DropCard.hue(RNG.nextFloat()) : RNG.nextInt(3) == 0 ? 0xFFFFFFFF : col);
	}

	private void ripping(long now, int n) {
		fill();
		float x = ((fromLeft ? rip : 1 - rip) - 0.5f) * PW * SIZE, y = PACK_Y + (-PH / 2 + STRIP) * SIZE;
		int[] cols = golden ? new int[]{0xFFFFD34D, 0xFFFFF3B8, 0xFFC8861C} : new int[]{0xFF8A3AE0, 0xFFE0409A, 0xFFFFFFFF};
		for (int i = 0; i < n; i++) bit(x, y, 110, cols[RNG.nextInt(3)]);
		if (now - soundAt < 45) return;
		soundAt = now;
		Fishing.blip(SoundEvents.NOTE_BLOCK_SNARE.value(), 1.2f + rip * 0.7f, 0.28f);
	}

	/** The pack itself: tilting towards the mouse, its top coming off, light getting out. */
	private void pack(GuiGraphicsExtractor g, float mx, float my, long now, float dt) {
		var pose = g.pose();
		float in = (float) DropCard.easeOutBack(Math.min(1, (now - (phase == SEALED && !ripsItself ? phaseAt : openedAt)) / 360.0), 1.1);
		float follow = 1 - (float) Math.exp(-dt * 10);
		tiltX += (Math.max(-1, Math.min(1, mx / 160)) - tiltX) * follow;
		tiltY += (Math.max(-1, Math.min(1, my / 120)) - tiltY) * follow;
		float sink = phase == RISING ? Math.min(1, (now - phaseAt) / 420f) : 0;
		float alpha = 1 - sink, shake = holding || ripsItself ? 1.2f : 0;
		pose.pushMatrix();
		pose.translate((RNG.nextFloat() - 0.5f) * shake, PACK_Y + (1 - in) * 190 + sink * sink * 170 + (rip == 0 ? (float) Math.sin(now / 700.0) * 2.5f : 0) + (RNG.nextFloat() - 0.5f) * shake);
		pose.scale(SIZE, SIZE);
		pose.rotate((float) Math.toRadians(tiltX * 3));
		pose.mul(new org.joml.Matrix3x2f(1 - Math.abs(tiltX) * 0.04f, tiltY * tiltX * 0.03f, -tiltX * 0.03f, 1 - Math.abs(tiltY) * 0.02f, 0, 0));
		String art = golden ? "pack_gold" : "pack";
		float top = -PH / 2 + STRIP, edge = STRIP / PH, off = fromLeft ? -PW / 2 : PW / 2 - rip * PW;
		TrophyCard.tex(g, TrophyCard.ui("shadow"), -PW / 2 - 14, -PH / 2 - 8, PW + 28, PH + 26, DropCard.a(0xFFFFFFFF, 0.8f * alpha));
		if (rip > 0) {   // what's inside: card backs, and a glow that gives a little away
			int f = best();
			for (int i = 0; i < 2; i++) TrophyCard.tex(g, TrophyCard.ui("back"), -44 + i * 3, top - 3 - i * 2 - rip * 4, 86, 100, DropCard.a(0xFFFFFFFF, alpha));
			int glow = f >= 2 ? TrophyCard.tone(f, now * 3) : 0xFFFFF4D8;
			TrophyCard.tex(g, LootWheel.GLOW, off - 18, top - 34, rip * PW + 36, 62, DropCard.a(glow, (0.5f + 0.12f * f) * rip * alpha));
		}
		TrophyCard.tex(g, TrophyCard.ui(art), -PW / 2, top, PW, PH - STRIP, 0, edge, 1, 1 - edge, DropCard.a(0xFFFFFFFF, alpha));
		if (rip > 0) TrophyCard.bar(g, off, top - 0.6f, rip * PW, 1.4f, 0, 0, alpha);
		float left = 1 - rip;
		if (phase == SEALED && left > 0.01f) TrophyCard.tex(g, TrophyCard.ui(art), fromLeft ? -PW / 2 + rip * PW : -PW / 2, -PH / 2, left * PW, STRIP, fromLeft ? rip : 0, 0, left, edge, 0xFFFFFFFF);
		if (rip > 0 && phase <= TORN) {   // the torn bit, curling up from where it's still attached; then it flies off
			float t = phase == TORN ? (now - phaseAt) / (float) TEAR : 0, side = fromLeft ? 1 : -1;
			pose.pushMatrix();
			pose.translate((fromLeft ? -PW / 2 + rip * PW : PW / 2 - rip * PW) + side * t * 60, top - t * 80 + t * t * 60);
			pose.rotate((float) Math.toRadians(side * (12 + rip * 34 + t * 160)));
			TrophyCard.tex(g, TrophyCard.ui(art), fromLeft ? -rip * PW : 0, -STRIP, rip * PW, STRIP, fromLeft ? 0 : 1 - rip, 0, rip, edge, DropCard.a(0xFFFFFFFF, 1 - t));
			pose.popMatrix();
		}
		if (rip == 0 && in >= 1) {   // a glint running along where to rip
			float p = (now % 2200) / 1100f;
			if (p < 1) TrophyCard.tex(g, LootWheel.GLOW, -PW / 2 + p * PW - 14, top - 9, 28, 18, DropCard.a(0xFFFFFFFF, 0.9f * (float) Math.sin(p * Math.PI)));
		}
		pose.popMatrix();
	}

	private float cardX(int i) {
		return (i - (pulls.size() - 1) / 2f) * APART;
	}

	private int over(float mx, float my) {
		if (phase == CARDS) for (int i = 0; i < pulls.size(); i++) if (Math.abs(mx - cardX(i)) < TrophyCard.W * CARD / 2 && Math.abs(my - CARDS_Y) < TrophyCard.H * CARD / 2) return i;
		return -1;
	}

	private void cards(GuiGraphicsExtractor g, float mx, float my, long now) {
		var pose = g.pose();
		int hover = over(mx, my);
		for (int i = 0; i < pulls.size(); i++) {
			Packs.Pull p = pulls.get(i);
			int f = p.finish();
			float up = phase == RISING ? Math.max(0, Math.min(1, (now - phaseAt - i * 90) / 620f)) : 1;
			float ease = (float) DropCard.easeOutBack(up, 0.8);
			float x = cardX(i) * ease, y = PACK_Y + 20 + (CARDS_Y - PACK_Y - 20) * ease - (float) Math.sin(up * Math.PI) * 50, size = CARD * (0.9f + 0.1f * ease);
			long t = flipAt[i] == 0 ? -1 : now - flipAt[i];
			boolean trembling = t >= 0 && t < TREMBLE[f];
			float build = trembling ? t / (float) TREMBLE[f] : 0, turn = t < TREMBLE[f] || t < 0 ? 0 : Math.min(1, (t - TREMBLE[f]) / (float) FLIP);
			if (flipAt[i] == 0 && phase == CARDS) y += (float) Math.sin(now / 500.0 + i) * 1.6f;
			if (hover == i) y -= 3;
			if (trembling) {
				float by = 0.6f + build * f;
				x += (RNG.nextFloat() - 0.5f) * by * 2;
				y += (RNG.nextFloat() - 0.5f) * by * 2;
			}
			if (i > 0) g.nextStratum();
			pose.pushMatrix();
			pose.translate(x, y);
			// light: a hint under a good one that's still face down, all of it once it's over
			float lit = shown[i] ? 1 : trembling ? 0.3f + 0.7f * build : f >= 2 && up >= 1 ? 0.22f + 0.1f * (float) Math.sin(now / 240.0) : 0;
			if (f > 0 && lit > 0) {
				int col = TrophyCard.tone(f, now);
				TrophyCard.tex(g, LootWheel.GLOW, -105, -115, 210, 230, DropCard.a(col, (f == 1 ? 0.35f : 0.6f) * lit));
				if (f >= 2 && (shown[i] || trembling)) {
					pose.pushMatrix();
					pose.rotate((float) (now % 14_000 / 14_000.0 * Math.PI * 2) * (f == 4 ? -1 : 1));
					TrophyCard.tex(g, LootWheel.RAYS, -125, -125, 250, 250, DropCard.a(col, 0.5f * lit));
					pose.popMatrix();
				}
			}
			float grow = hover == i ? 1.04f : 1;
			if (shown[i]) grow *= 1 + 0.13f * Math.max(0, 1 - (now - flipAt[i] - TREMBLE[f] - FLIP / 2) / 260f);
			pose.scale(size * grow * Math.max(0.02f, Math.abs((float) Math.cos(turn * Math.PI))), size * grow);
			pose.rotate((float) Math.toRadians(phase == RISING ? (i - 1) * 9 * (float) Math.sin(up * Math.PI) : 0));
			if (turn < 0.5f) {
				TrophyCard.tex(g, TrophyCard.ui("shadow"), -TrophyCard.W / 2f - 12, -TrophyCard.H / 2f - 12, TrophyCard.W + 24, TrophyCard.H + 24, 0xB0FFFFFF);
				TrophyCard.tex(g, TrophyCard.ui("back"), -TrophyCard.W / 2f, -TrophyCard.H / 2f, TrophyCard.W, TrophyCard.H, 0xFFFFFFFF);
				if (trembling && f >= 2) TrophyCard.tex(g, LootWheel.GLOW, -60, -66, 120, 132, DropCard.a(TrophyCard.tone(f, now * 2), 0.8f * build * build));
			} else TrophyCard.draw(g, font, p.card(), true, 1, 1, now, true, hover == i ? Math.max(-1, Math.min(1, (mx - x) / 55)) : Float.NaN, f);
			pose.popMatrix();
			if (shown[i]) verdict(g, p, cardX(i), CARDS_Y + TrophyCard.H * CARD / 2 + 8, Math.min(1, (now - flipAt[i] - TREMBLE[f] - FLIP) / 200f), now);
		}
	}

	/** What a card meant for your binder. */
	private void verdict(GuiGraphicsExtractor g, Packs.Pull p, float x, float y, float alpha, long now) {
		if (alpha <= 0) return;
		int f = p.finish();
		String head = f == 0 ? "Plain" : Packs.FINISHES[f].toUpperCase(Locale.ROOT) + "!";
		TrophyCard.mid(g, font, head, x, y, f == 0 ? 0.9f : 1.25f, DropCard.a(f == 0 ? 0xFF9A94B0 : TrophyCard.tone(f, now), alpha));
		String s = test ? "test card, not kept" : !p.better() ? "you had one: spare" : p.before() == 0 ? "new in your binder" : "better than your " + Packs.FINISHES[p.before()] + " one";
		TrophyCard.mid(g, font, s, x, y + (f == 0 ? 10 : 13), 0.7f, DropCard.a(p.better() && !test ? 0xFF7DFFB0 : 0xFF8E88A6, alpha));
	}

	private boolean allShown() {
		if (phase != CARDS) return false;
		for (int i = 0; i < pulls.size(); i++) if (!shown[i]) return false;
		return true;
	}

	/** The line at the bottom. */
	private void words(GuiGraphicsExtractor g, long now) {
		String s, sub = "";
		if (phase == SEALED) s = rip > 0 && !ripsItself ? holding ? "Keep going..." : "Grab the top and pull it the rest of the way" : "Hold left click and rip across the top";
		else if (phase == CARDS && !allShown()) s = "Click a card to turn it over";
		else if (phase == CARDS) {
			int n = Packs.left();
			s = test ? "Click to put it away" : n > 0 ? "Click for the next pack (" + n + " left)" : "That was your last one. Click to put it away";
			if (!test) sub = madeOne ? "Ten spares: they've made you a new pack!" : "Spares: " + Config.get().spareCards + " of " + Packs.SPARES + " towards a free pack";
		} else s = "";
		if (phase == CARDS && flipAt[0] + flipAt[1] + flipAt[2] == 0) sub = "or Space for all of them";
		TrophyCard.mid(g, font, s, 0, VH / 2f - 30, 1, 0xFFF3E8FF);
		if (!sub.isEmpty()) TrophyCard.mid(g, font, sub, 0, VH / 2f - 18, 0.75f, madeOne ? 0xFFFFD34D : 0xFF9A94B0);
		else if (phase == SEALED && rip == 0) TrophyCard.mid(g, font, test ? "A test pack: nothing in it is kept" : "or press Space", 0, VH / 2f - 18, 0.75f, 0xFF8E88A6);
	}

	private void empty(GuiGraphicsExtractor g) {
		TrophyCard.tex(g, TrophyCard.ui("pack"), -PW / 2 * SIZE, PACK_Y - PH / 2 * SIZE, PW * SIZE, PH * SIZE, 0x24FFFFFF);
		TrophyCard.mid(g, font, "No packs left", 0, PACK_Y - 16, 1.2f, 0xFFEDEAF6);
		TrophyCard.mid(g, font, "Every new card gives you one,", 0, PACK_Y + 2, 0.75f, 0xFF9A94B0);
		TrophyCard.mid(g, font, "and so does every daily job.", 0, PACK_Y + 11, 0.75f, 0xFF9A94B0);
	}

	// ---------- the sides ----------

	private static final float LEFT = -254, SIDE = 104, JOBS_Y = -98;

	private int fade(int col) {
		return DropCard.a(col, sides);
	}

	private void box(GuiGraphicsExtractor g, float x, float y, float w, float h, int fill, int top) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		g.fill(0, 0, Math.round(w), Math.round(h), fade(fill));
		g.fill(0, 0, Math.round(w), 1, fade(top));
		pose.popMatrix();
	}

	private void odds(GuiGraphicsExtractor g, float mx, float my, long now) {
		Config c = Config.get();
		TrophyCard.left(g, font, "Card packs", LEFT, -132, 1.4f, fade(0xFFFFFFFF));
		TrophyCard.left(g, font, Trackers.num(c.packsOpened) + " opened so far", LEFT, -118, 0.7f, fade(0xFF9A94B0));
		for (int i = 0; i < 2; i++) {
			int n = i == 0 ? c.packs : c.goldPacks;
			boolean on = !test && n > 0 && golden == (i == 1), hover = n > 0 && pick(mx, my) == i;
			box(g, LEFT + i * 76, -106, 72, 40, on ? 0xFF3A2C5C : hover ? 0xFF2E2548 : 0xC01A1428, on ? i == 1 ? 0xFFFFD34D : 0xFFB08CFF : 0xFF3A3450);
			TrophyCard.tex(g, TrophyCard.ui(i == 0 ? "pack" : "pack_gold"), LEFT + i * 76 + 5, -103, 24, 33.6f, fade(n > 0 ? 0xFFFFFFFF : 0x60FFFFFF));
			TrophyCard.mid(g, font, "×" + n, LEFT + i * 76 + 50, -98, 1.2f, fade(n > 0 ? 0xFFFFFFFF : 0xFF6B6680));
			TrophyCard.mid(g, font, i == 0 ? "Normal" : "Golden", LEFT + i * 76 + 50, -83, 0.7f, fade(n > 0 ? i == 1 ? 0xFFFFD34D : 0xFFB9B3CC : 0xFF6B6680));
		}
		box(g, LEFT, -60, 148, 92, 0xC01A1428, 0xFF3A3450);
		TrophyCard.left(g, font, golden || test ? "In a golden pack, each card is" : "Each card has a chance to be", LEFT + 7, -54, 0.7f, fade(0xFF9A94B0));
		for (int f = 1; f < Packs.FINISHES.length; f++) {
			float y = -42 + (f - 1) * 13;
			TrophyCard.left(g, font, Packs.FINISHES[f], LEFT + 7, y, 0.9f, fade(TrophyCard.tone(f, now)));
			TrophyCard.left(g, font, f == 1 && (golden || test) ? "at least" : "1 in " + (golden || test ? Packs.ODDS[f] / Packs.BOOST : Packs.ODDS[f]), LEFT + 62, y + 0.5f, 0.75f, fade(0xFFEDEAF6));
			TrophyCard.right(g, font, Packs.have(f) + "/" + Trophies.ALL.size(), LEFT + 142, y + 0.5f, 0.75f, fade(0xFF8E88A6));
		}
		TrophyCard.left(g, font, "The last card is always Shiny or better.", LEFT + 7, 12, 0.62f, fade(0xFFB9B3CC));
		int pity = Math.max(1, Packs.PITY - c.packPity);
		TrophyCard.left(g, font, pity == 1 ? "The next pack has a Rainbow or better!" : "Rainbow or better within " + pity + " packs.", LEFT + 7, 21, 0.62f, fade(pity == 1 ? 0xFFFF8AD8 : 0xFFB9B3CC));
		box(g, LEFT, 38, 148, 32, 0xC01A1428, 0xFF3A3450);
		TrophyCard.left(g, font, "Spares", LEFT + 7, 44, 0.8f, fade(0xFFEDEAF6));
		TrophyCard.right(g, font, c.spareCards + " / " + Packs.SPARES, LEFT + 142, 44, 0.75f, fade(0xFF8E88A6));
		TrophyCard.bar(g, LEFT + 7, 54, 134, 3, c.spareCards / (float) Packs.SPARES, 0xFFB08CFF, sides);
		TrophyCard.left(g, font, "Ten you didn't need make another pack.", LEFT + 7, 60, 0.6f, fade(0xFF9A94B0));
	}

	private int pick(float mx, float my) {
		for (int i = 0; i < 2; i++) if (sides > 0.6f && mx >= LEFT + i * 76 && mx < LEFT + i * 76 + 72 && my >= -106 && my < -66) return i;
		return -1;
	}

	private int swapping(float mx, float my) {
		if (sides > 0.6f && Config.get().dailyJobs) for (int i = 0; i < Config.get().jobs.size(); i++) if (Math.abs(mx - SIDE - 141) < 8 && Math.abs(my - JOBS_Y - i * 54 - 9) < 8) return i;
		return -1;
	}

	private void jobs(GuiGraphicsExtractor g, float mx, float my, long now) {
		Config c = Config.get();
		TrophyCard.left(g, font, "Today's jobs", SIDE, -132, 1.4f, fade(0xFFFFFFFF));
		if (!c.dailyJobs) {
			TrophyCard.left(g, font, "They're switched off in the settings.", SIDE, -118, 0.7f, fade(0xFF9A94B0));
			return;
		}
		TrophyCard.left(g, font, "New ones in " + Jobs.newIn(LocalDateTime.now()), SIDE, -118, 0.7f, fade(0xFF9A94B0));
		int done = 0, swap = swapping(mx, my);
		for (int i = 0; i < c.jobs.size(); i++) {
			Config.Job j = c.jobs.get(i);
			Jobs.Kind k = Jobs.kind(j.kind);
			if (k == null) continue;
			if (j.done) done++;
			float y = JOBS_Y + i * 54;
			box(g, SIDE, y, 150, 49, j.done ? 0xC0163022 : 0xC01A1428, j.done ? 0xFF3FD08A : 0xFF3A3450);
			TrophyCard.tex(g, TrophyCard.art(k.art()), SIDE + 5, y + 6, 40, 30, fade(j.done ? 0xFFFFFFFF : 0xFFC8C2DA));
			List<String> say = DropCard.wrap(font, Jobs.text(j), 84 / 0.8f);
			for (int l = 0; l < Math.min(2, say.size()); l++) TrophyCard.left(g, font, say.get(l), SIDE + 50, y + 6 + l * 9, 0.8f, fade(0xFFFFFFFF));
			TrophyCard.left(g, font, j.done ? "Done · +1 pack" : Jobs.progress(j), SIDE + 50, y + 28, 0.7f, fade(j.done ? 0xFF7DFFB0 : 0xFFB9B3CC));
			TrophyCard.bar(g, SIDE + 5, y + 41, 140, 3, (float) (j.have / j.goal), j.done ? 0xFF3FD08A : 0xFFB08CFF, sides);
			if (!j.done && !j.swapped) TrophyCard.mid(g, font, "⟳", SIDE + 141, y + 5, 1, fade(swap == i ? 0xFFFFFFFF : 0xFF6B6680));
		}
		float y = JOBS_Y + 164;
		TrophyCard.tex(g, TrophyCard.ui("pack_gold"), SIDE + 2, y - 1, 14, 19.6f, fade(done == 3 ? 0xFFFFFFFF : 0x90FFFFFF));
		TrophyCard.left(g, font, swap >= 0 ? "Swap it for a different job (once)" : done == 3 ? "All three done: golden pack paid!" : "All three: a golden pack too", SIDE + 21, y + 5, 0.75f, fade(done == 3 ? 0xFFFFD34D : 0xFFB9B3CC));
	}

	// ---------- bits of foil ----------

	private void bit(float x, float y, float speed, int col) {
		if (bits.size() > 420) return;
		double a = RNG.nextDouble() * Math.PI * 2;
		float v = speed * (0.3f + RNG.nextFloat());
		bits.add(new float[]{x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v - speed * 0.7f, 0.7f + RNG.nextFloat() * 0.7f, RNG.nextFloat() * 6, (RNG.nextFloat() - 0.5f) * 18, 0.8f + RNG.nextFloat() * 1.3f, col & 0xFFFFFF});
	}

	private void foil(GuiGraphicsExtractor g, float dt) {
		if (bits.isEmpty()) return;
		var pose = g.pose();
		g.nextStratum();
		for (int i = bits.size() - 1; i >= 0; i--) {
			float[] c = bits.get(i);
			c[0] += c[2] * dt;
			c[1] += c[3] * dt;
			c[3] += 240 * dt;
			c[4] -= dt;
			c[5] += c[6] * dt;
			if (c[4] <= 0) {
				bits.remove(i);
				continue;
			}
			pose.pushMatrix();
			pose.translate(c[0], c[1]);
			pose.rotate(c[5]);
			pose.scale(c[7], c[7]);
			g.fill(-1, -1, 1, 1, DropCard.a(0xFF000000 | (int) c[8], Math.min(1, c[4] * 2.5f)));
			pose.popMatrix();
		}
	}

	// ---------- mouse and keys ----------

	/** Turns the next face-down card over (or all of them, one after another). */
	private void turnAll() {
		long at = System.currentTimeMillis();
		for (int i = 0; i < pulls.size(); i++) {
			if (flipAt[i] != 0) continue;
			flipAt[i] = at;
			at += 170 + TREMBLE[pulls.get(i).finish()];
		}
	}

	private void next() {
		if (test) onClose();
		else if (Packs.left() == 0) onClose();
		else {
			fresh();
			Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.7f);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubled);
		float mx = ((float) event.x() - width / 2f) / scale, my = ((float) event.y() - height / 2f) / scale;
		if (allShown()) {
			next();
			return true;
		}
		int card = over(mx, my);
		if (card >= 0) {
			if (flipAt[card] == 0) flipAt[card] = System.currentTimeMillis();
			return true;
		}
		int swap = swapping(mx, my), which = pick(mx, my);
		if (swap >= 0) {
			if (Jobs.swap(swap)) Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.8f);
			return true;
		}
		if (which >= 0 && !test && (which == 0 ? Config.get().packs : Config.get().goldPacks) > 0 && golden != (which == 1)) {
			golden = which == 1;
			fresh();
			Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.7f);
			return true;
		}
		float px = mx / (PW * SIZE) + 0.5f, py = (my - PACK_Y) / SIZE + PH / 2;
		if (phase == SEALED && !ripsItself && px > -0.15f && px < 1.15f && py > -14 && py < STRIP + 16) {   // anywhere near the top will do
			if (rip == 0) fromLeft = px < 0.5f;
			holding = true;
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		holding = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_SPACE) {
			if (phase == SEALED && !ripsItself) {
				ripsItself = true;
				fromLeft = true;
				phaseAt = System.currentTimeMillis();
			} else if (allShown()) next();
			else if (phase == CARDS) turnAll();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		if (parent != null) minecraft.gui.setScreen(parent);
		else super.onClose();
	}
}
