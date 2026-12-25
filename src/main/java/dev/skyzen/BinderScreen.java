package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The trophy binder (/sz binder): a leather ring binder with a page of nine pockets for every set of cards, your best
 * drops at the back and your totals inside the cover, bound in whichever leather you've picked. Pages turn, tabs jump to a set, and clicking a card takes it out
 * for a closer look. Cards you haven't seen yet develop when you first turn to them.
 */
public class BinderScreen extends Screen {
	/** The open binder, in its own units; everything is scaled to fit the window. */
	private static final int BW = 580, BH = 344, SPINE = 290, PW = 272, PH = 326, LEFT = 9, RIGHT = 299, TOP = 9;
	/** Pockets on a page. */
	private static final float PX = 12, PY = 27, STEP_X = 84, STEP_Y = 98.4f, CARD = 0.862f;
	/** Pages: inside the cover, one for every set, then three of best pulls. */
	private static final int SETS = Trophies.SETS.size();
	static final int PULLS = SETS + 1, PAGES = PULLS + 3, SPREADS = PAGES / 2;
	private static final long OPEN = 760, TURN = 430, ZOOM = 260;
	private static int lastSpread;

	/** What's in a pocket: a trophy, or one of your best drops (place in the list). */
	private record Slot(Trophies.Trophy trophy, Config.Pull pull, int page, int n) {
	}

	private final Screen parent;
	private final long openedAt = System.currentTimeMillis();
	private int spread, from;
	private long turnAt;
	/** Cards developing in front of you: ID → when they started. Cards that were new when you opened the binder. */
	private final Map<String, Long> developing = new HashMap<>();
	private final Set<String> fresh = new HashSet<>();
	private long nextDevelop;
	private Slot zoom;
	private long zoomAt, unzoomAt;
	private float scale = 1, ox, oy;
	private boolean thumped;
	/** When each spread was first turned to, for the ones in a hurry. */
	private final long[] turnedTo = new long[SPREADS];
	private int turns, typed;
	/** The visitor: where it is, since when, and until when. */
	private static final Random RNG = new Random();
	private float duckX, duckY;
	private long duckAt, duckGone;
	/** Bits of paper: x, y, speed x, speed y, life, turn, spin, colour. */
	private final List<float[]> paper = new ArrayList<>();
	private long partyUntil, lastFrame;
	/** The old cheat code. */
	private static final int[] CODE = {InputConstants.KEY_UP, InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_DOWN, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT,
			InputConstants.KEY_B, InputConstants.KEY_A};

	public BinderScreen(Screen parent) {
		this(parent, -1);
	}

	/** page: the page to open at, or -1 for the first one with a new card on it (or where you left off). */
	public BinderScreen(Screen parent, int page) {
		super(Component.literal("Skyzen binder"));
		this.parent = parent;
		int first = -1;
		for (Trophies.Trophy t : Trophies.ALL) {
			if (!Trophies.unseen(t)) continue;
			fresh.add(t.id());
			if (first < 0) first = t.set() + 1;
		}
		spread = from = Math.max(0, Math.min(SPREADS - 1, page >= 0 ? page / 2 : first >= 0 ? first / 2 : lastSpread));
		Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.9f);
		turnedTo[spread] = openedAt;
		if (SlayerTracker.spawnAt > 0) Trophies.unlock("secret_timing");
	}

	// ---------- where things are ----------

	private void fit() {
		scale = Math.max(0.3f, Math.min((width - 8) / (BW + 36f), (height - 6) / (BH + 24f)));
		ox = (width - BW * scale) / 2f;
		oy = Math.max(3, (height - (BH + 20) * scale) / 2f);
	}

	private static Slot slot(int page, int n) {
		if (page >= 1 && page <= SETS) return new Slot(Trophies.inSet(page - 1).get(n), null, page, n);
		if (page >= PULLS) {
			int i = (page - PULLS) * 9 + n;
			List<Config.Pull> p = Config.get().bestPulls;
			return i < p.size() ? new Slot(null, p.get(i), page, n) : null;
		}
		return null;
	}

	/** Centre of a pocket, from the page's top left corner. */
	private static float cx(int n) {
		return PX + (n % 3) * STEP_X + 40;
	}

	private static float cy(int n) {
		return PY + (n / 3) * STEP_Y + 46.5f;
	}

	private Slot slotAt(double mx, double my) {
		double x = (mx - ox) / scale, y = (my - oy) / scale;
		for (int side = 0; side < 2; side++) {
			int page = spread * 2 + side;
			double px = x - (side == 0 ? LEFT : RIGHT), py = y - TOP;
			for (int n = 0; n < 9 && page > 0; n++) if (Math.abs(px - cx(n)) <= 40 && Math.abs(py - cy(n)) <= 46.5) return slot(page, n);
		}
		return null;
	}

	/** For pictures: holds a page part way over (0 to 1), or -1. */
	float held = -1;

	private boolean turning(long now) {
		return held >= 0 || now - turnAt < TURN;
	}

	private boolean settled(long now) {
		return !turning(now) && now - openedAt > OPEN;
	}

	void go(int to) {
		to = Math.max(0, Math.min(SPREADS - 1, to));
		if (to == spread) return;
		from = spread;
		spread = lastSpread = to;
		turnAt = System.currentTimeMillis();
		Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 0.95f + (float) Math.random() * 0.2f, 0.9f);
		turnedTo[to] = turnAt;
		boolean all = true;
		for (long at : turnedTo) all &= at > 0 && turnAt - at <= 5000;
		if (all) Trophies.unlock("secret_flick");
		boolean met = Trophies.has("secret_duck");
		if (duckAt == 0 && RNG.nextInt(met ? 45 : Math.max(1, 26 - turns++ / 3)) == 0) duck();
	}

	/** Something yellow. */
	void duck() {
		duckAt = System.currentTimeMillis() + TURN + 250;
		duckGone = duckAt + 4500;
		duckX = (RNG.nextBoolean() ? LEFT : RIGHT) + 40 + RNG.nextFloat() * (PW - 80);
		duckY = TOP + 60 + RNG.nextFloat() * (PH - 110);
	}

	/** Middle of the duck on screen (for tests). */
	int[] duckAt() {
		return new int[]{Math.round(ox + duckX * scale), Math.round(oy + duckY * scale)};
	}

	private boolean onDuck(double mx, double my, long now) {
		return duckAt > 0 && now > duckAt && now < duckGone && zoom == null && Math.abs((mx - ox) / scale - duckX) < 22 && Math.abs((my - oy) / scale - duckY) < 20;
	}

	private void quack(long now) {
		duckGone = now;
		Fishing.blip(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1.9f, 1f);
		burst(duckX, duckY, 26, 0xFFFFD12A);
		Trophies.unlock("secret_duck");
	}

	/** Throws paper about. colour 0: every colour. */
	private void burst(float x, float y, int n, int colour) {
		for (int i = 0; i < n; i++) {
			double a = RNG.nextDouble() * Math.PI * 2;
			float v = 60 + RNG.nextFloat() * 150;
			paper.add(new float[]{x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v - 70, 1 + RNG.nextFloat(), RNG.nextFloat() * 6, (RNG.nextFloat() - 0.5f) * 14, colour == 0 ? DropCard.hue(RNG.nextFloat()) & 0xFFFFFF : colour & 0xFFFFFF});
		}
	}

	/** The duck and the bits of paper, over everything else on the pages. */
	private void visitors(GuiGraphicsExtractor g, long now, float dt) {
		var pose = g.pose();
		if (now < partyUntil && RNG.nextInt(3) == 0) burst(RNG.nextFloat() * BW, -10, 5, 0);
		if (duckAt > 0 && now > duckAt) {
			float in = (float) DropCard.easeOutBack(Math.min(1, (now - duckAt) / 320.0), 2), out = now > duckGone ? 1 - (now - duckGone) / 220f : 1;
			if (out <= 0) duckAt = 0;
			else {
				g.nextStratum();
				pose.pushMatrix();
				pose.translate(duckX, duckY + (float) Math.sin(now / 300.0) * 2);
				pose.rotate((float) Math.sin(now / 420.0) * 0.12f);
				pose.scale(in * out, in * out);
				TrophyCard.tex(g, TrophyCard.ui("duck"), -18, -16, 36, 32, 0xFFFFFFFF);
				pose.popMatrix();
			}
		}
		if (paper.isEmpty()) return;
		g.nextStratum();
		for (int i = paper.size() - 1; i >= 0; i--) {
			float[] p = paper.get(i);
			p[0] += p[2] * dt;
			p[1] += p[3] * dt;
			p[2] *= 1 - dt;
			p[3] += 190 * dt;
			p[4] -= dt * 0.8f;
			p[5] += p[6] * dt;
			if (p[4] <= 0) {
				paper.remove(i);
				continue;
			}
			pose.pushMatrix();
			pose.translate(p[0], p[1]);
			pose.rotate(p[5]);
			g.fill(-2, -1, 2, 2, DropCard.a(0xFF000000 | (int) p[7], Math.min(1, p[4] * 2)));
			pose.popMatrix();
		}
	}

	int spread() {
		return spread;
	}

	// ---------- drawing ----------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		long now = System.currentTimeMillis();
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		fit();
		g.fillGradient(0, 0, width, height, 0xB0100A1C, 0xD0060409);
		develop(now);
		float open = Math.min(1, (now - openedAt) / (float) OPEN);
		float slide = (float) DropCard.easeOutCubic(open);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(ox - SPINE / 2f * scale * (1 - slide), oy + (1 - (float) DropCard.easeOutCubic(Math.min(1, open * 2))) * 40);
		pose.scale(scale, scale);
		boolean still = settled(now);
		Slot hover = still && zoom == null ? slotAt(mouseX, mouseY) : null;
		if (open < 1) opening(g, open, now);
		else {
			if (!thumped) {
				thumped = true;
				Fishing.blip(SoundEvents.BOOK_PUT, 0.8f, 0.7f);
			}
			tabs(g, mouseX, mouseY);
			Covers.draw(g, "open", 0, 0, BW, BH, 0, 1, now);
			stackEdges(g);
			if (turning(now)) {
				float p = held >= 0 ? held : (now - turnAt) / (float) TURN;
				p = p < 0.5f ? 2 * p * p : 1 - 2 * (1 - p) * (1 - p);
				boolean on = spread > from;
				page(g, on ? from * 2 : spread * 2, LEFT, TOP, now, null);
				page(g, on ? spread * 2 + 1 : from * 2 + 1, RIGHT, TOP, now, null);
				g.nextStratum();
				double turn = Math.PI * (on ? p : 1 - p);
				int right = on ? from * 2 + 1 : spread * 2 + 1, left = on ? spread * 2 : from * 2;
				leaf(g, turn, now, () -> page(g, right, RIGHT - SPINE, 0, now, null), () -> page(g, left, LEFT - SPINE, 0, now, null), PW, PH);
			} else {
				page(g, spread * 2, LEFT, TOP, now, hover);
				page(g, spread * 2 + 1, RIGHT, TOP, now, hover);
			}
			g.nextStratum();
			rings(g);
			if (hover != null) {   // the card under the mouse lifts out of its pocket
				g.nextStratum();
				float x = (hover.page() % 2 == 0 ? LEFT : RIGHT) + cx(hover.n()), y = TOP + cy(hover.n());
				double hx = ((mouseX - ox) / scale - x) / 40;
				card(g, hover, x, y - 1.5f, CARD * 1.07f, now, false, (float) Math.max(-1, Math.min(1, hx)), 1);
			}
			if (zoom == null) footer(g, hover, mouseX, mouseY, now);
			visitors(g, now, dt);
		}
		pose.popMatrix();
		if (zoom != null) closeUp(g, mouseX, mouseY, now);
	}

	/** The cover swinging open. */
	private void opening(GuiGraphicsExtractor g, float p, long now) {
		float t = Math.max(0, Math.min(1, (p - 0.18f) / 0.82f));
		t = t * t * (3 - 2 * t);
		double turn = Math.PI * t;
		if (turn > Math.PI / 2) TrophyCard.tex(g, TrophyCard.ui("shadow"), SPINE - 300 * (float) -Math.cos(turn), -4, 300 * (float) -Math.cos(turn), BH + 12, 0x90FFFFFF);
		Covers.draw(g, "open", SPINE, 0, SPINE, BH, 0.5f, 0.5f, now);
		page(g, spread * 2 + 1, RIGHT, TOP, now, null);
		g.nextStratum();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0, -TOP);
		leaf(g, turn, now, () -> Covers.draw(g, "cover", 0, 0, SPINE, BH, 0, 1, now), () -> {
			Covers.draw(g, "open", -SPINE, 0, SPINE, BH, 0, 0.5f, now);
			page(g, spread * 2, LEFT - SPINE, TOP, now, null);
		}, SPINE, BH);
		pose.popMatrix();
	}

	/** Something hinged on the spine: turn is 0 lying on the right, pi lying on the left. */
	private void leaf(GuiGraphicsExtractor g, double turn, long now, Runnable right, Runnable left, int w, int h) {
		float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
		var pose = g.pose();
		boolean onRight = cos > 0;
		// its shadow on the page underneath
		int sw = Math.round((w + 9) * Math.min(1, Math.abs(cos) + 0.12f));
		if (sin > 0.05f) g.fill(onRight ? SPINE : SPINE - sw, TOP + 4, onRight ? SPINE + sw : SPINE, TOP + h - 2, DropCard.a(0xFF000000, 0.35f * sin));
		g.nextStratum();
		pose.pushMatrix();
		pose.translate(SPINE, TOP);
		pose.mul(new Matrix3x2f(Math.max(0.012f, Math.abs(cos)), (onRight ? -0.13f : 0.13f) * sin, 0, 1, 0, 0));
		(onRight ? right : left).run();
		g.nextStratum();
		// darker as it stands up
		int x0 = onRight ? 0 : -w - 9, x1 = onRight ? w + 9 : 0;
		g.fill(x0, 0, x1, h, DropCard.a(0xFF000000, (onRight ? 0.42f : 0.28f) * sin));
		pose.popMatrix();
	}

	/** The edges of the pages under the ones you're looking at. */
	private void stackEdges(GuiGraphicsExtractor g) {
		for (int i = 0; i < 3; i++) {
			if (spread > i) g.fill(LEFT - 4 + i, TOP + 20, LEFT - 3 + i, TOP + PH - 20, 0xFF4A4262 + i * 0x0A0A0A);
			if (SPREADS - 1 - spread > i) g.fill(RIGHT + PW + 3 - i, TOP + 20, RIGHT + PW + 4 - i, TOP + PH - 20, 0xFF4A4262 + i * 0x0A0A0A);
		}
	}

	private void rings(GuiGraphicsExtractor g) {
		for (int y : new int[]{44, 163, 282}) TrophyCard.tex(g, TrophyCard.ui("ring"), SPINE - 17, y, 34, 18, 0xFFFFFFFF);
	}

	private void page(GuiGraphicsExtractor g, int page, float x, float y, long now, Slot lifted) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		if (page == 0) {
			TrophyCard.tex(g, TrophyCard.ui("page_plain"), 0, 0, PW, PH, 0xFFFFFFFF);
			totals(g, now);
			pose.popMatrix();
			return;
		}
		TrophyCard.tex(g, TrophyCard.ui("page"), 0, 0, PW, PH, 0xFFFFFFFF);
		boolean pulls = page >= PULLS;
		int col = pulls ? 0xFFFFD34D : Trophies.SETS.get(page - 1).colour();
		String name = pulls ? "Best pulls" : Trophies.SETS.get(page - 1).name(), about = pulls ? "Your most valuable drops, dearest first" : Trophies.SETS.get(page - 1).about();
		g.fill(12, 6, 15, 18, col);
		TrophyCard.left(g, font, name, 19, 5.5f, 1.05f, 0xFFFFFFFF);
		TrophyCard.left(g, font, about, 19, 15.2f, 0.52f, 0xFF9A94B0);
		String right = pulls ? (page - PULLS) * 9 + 1 + " to " + (page - PULLS + 1) * 9 : Trophies.countIn(page - 1) + "/9";
		boolean full = !pulls && Trophies.countIn(page - 1) == 9;
		TrophyCard.right(g, font, full ? "★ " + right : right, PW - 12, 8.5f, 0.9f, full ? 0xFFFFD34D : col);
		for (int n = 0; n < 9; n++) {
			Slot s = slot(page, n);
			if (s == null) TrophyCard.mid(g, font, "#" + ((page - PULLS) * 9 + n + 1), cx(n), cy(n) - 5, 1.2f, 0xFF332D45);
			else if (!s.equals(lifted)) card(g, s, cx(n), cy(n), CARD, now, false, Float.NaN, 1);
		}
		pose.popMatrix();
	}

	private void card(GuiGraphicsExtractor g, Slot s, float x, float y, float size, long now, boolean big, float shine, float alpha) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(size, size);
		if (s.trophy() != null) {
			Trophies.Trophy t = s.trophy();
			boolean got = Trophies.has(t.id());
			Long at = developing.get(t.id());
			float dev = Trophies.unseen(t) ? at == null ? 0 : Math.min(1, (now - at) / (float) TrophyCard.DEVELOP) : at == null ? 1 : Math.min(1, (now - at) / (float) TrophyCard.DEVELOP);
			TrophyCard.draw(g, font, t, got, dev, alpha, now, big, shine);
			if (fresh.contains(t.id()) && !big) {
				pose.translate(-TrophyCard.W / 2f + 13, -TrophyCard.H / 2f + 4);
				pose.rotate((float) Math.toRadians(-14));
				g.fill(-14, -4, 14, 5, 0xFFE8344E);
				g.fill(-14, 5, 14, 6, 0xFF8A1428);
				TrophyCard.mid(g, font, "NEW", 0, -3, 0.9f, 0xFFFFFFFF);
			}
		} else DropCard.pocket(g, font, s.pull(), (s.page() - PULLS) * 9 + s.n() + 1, now, big, shine, alpha);
		pose.popMatrix();
	}

	/** Starts the next new card on the open pages developing, one after another. */
	private void develop(long now) {
		if (!settled(now) || now < nextDevelop) return;
		for (int page = spread * 2; page < spread * 2 + 2; page++) {
			if (page < 1 || page > SETS) continue;
			for (Trophies.Trophy t : Trophies.inSet(page - 1)) {
				if (!Trophies.unseen(t)) continue;
				fresh.add(t.id());
				developing.put(t.id(), now);
				Config.get().trophySeen.add(t.id());
				Config.save();
				nextDevelop = now + 340;
				Fishing.blip(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.9f + developing.size() % 8 * 0.1f, 0.35f);
				return;
			}
		}
	}

	// ---------- inside the cover ----------

	private void totals(GuiGraphicsExtractor g, long now) {
		String who = minecraft.getUser().getName();
		TrophyCard.mid(g, font, who + (who.endsWith("s") ? "'" : "'s") + " binder", PW / 2f, 17, 1.25f, 0xFFE9CF8A);
		int n = Trophies.count(), of = Trophies.ALL.size();
		TrophyCard.mid(g, font, n + " / " + of, PW / 2f, 34, 2.2f, 0xFFFFFFFF);
		TrophyCard.bar(g, 26, 56, PW - 52, 4, n / (float) of, Hud.accent(), 1);
		// how many of each tier
		for (int i = 0; i < Trophies.TIERS.length; i++) {
			int got = 0, all = 0;
			for (Trophies.Trophy t : Trophies.ALL) {
				if (t.tier() != i) continue;
				all++;
				if (Trophies.has(t.id())) got++;
			}
			float x = 31 + i * 42;
			TrophyCard.mid(g, font, got + "/" + all, x, 67, 0.85f, got > 0 ? Trophies.TIER_COLOURS[i] : 0xFF5F5975);
			TrophyCard.mid(g, font, Trophies.TIERS[i], x, 78, 0.6f, 0xFF9A94B0);
		}
		g.fill(22, 90, PW - 22, 91, 0xFF3A3450);
		// the newest card
		Trophies.Trophy last = null;
		long at = 0;
		for (Trophies.Trophy t : Trophies.ALL) {
			Long when = Config.get().trophies.get(t.id());
			if (when != null && when >= at) {
				at = when;
				last = t;
			}
		}
		if (last != null) {
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(68, 154);
			pose.scale(0.95f, 0.95f);
			pose.rotate((float) Math.toRadians(-4));
			TrophyCard.draw(g, font, last, true, 1, 1, now, false, Float.NaN);
			pose.popMatrix();
			TrophyCard.left(g, font, "Newest card", 124, 104, 0.65f, 0xFF9A94B0);
			float y = 113;
			for (String s : DropCard.wrap(font, last.name(), 130)) {
				TrophyCard.left(g, font, s, 124, y, 1, 0xFFFFFFFF);
				y += 10;
			}
			y += 2;
			for (String s : DropCard.wrap(font, last.how(), 132 / 0.65f)) {
				TrophyCard.left(g, font, s, 124, y, 0.65f, 0xFFB9B3CC);
				y += 7;
			}
			Trophies.Set set = Trophies.SETS.get(last.set());
			TrophyCard.left(g, font, set.name(), 124, y + 4, 0.65f, set.colour());
			TrophyCard.left(g, font, "Finishes pulled from packs", 124, 180, 0.65f, 0xFF9A94B0);
			for (int f = 1; f < Packs.FINISHES.length; f++) {
				TrophyCard.mid(g, font, String.valueOf(Packs.exactly(f)), 138 + (f - 1) * 34, 189, 0.95f, Packs.exactly(f) > 0 ? TrophyCard.tone(f, now) : 0xFF5F5975);
				TrophyCard.mid(g, font, f == 3 ? "Gold" : Packs.FINISHES[f], 138 + (f - 1) * 34, 199, 0.6f, 0xFF9A94B0);
			}
		} else TrophyCard.mid(g, font, "Your first card goes here. Go and get it!", PW / 2f, 148, 0.8f, 0xFF9A94B0);
		g.fill(22, 214, PW - 22, 215, 0xFF3A3450);
		// what's nearly done
		List<Trophies.Trophy> next = Trophies.nearly(3);
		TrophyCard.left(g, font, !next.isEmpty() ? "Nearly there" : n >= of ? "That's the lot. Every single one!" : "Nothing on the go yet", 24, 222, 0.65f, 0xFF9A94B0);
		for (int i = 0; i < next.size(); i++) {
			Trophies.Trophy t = next.get(i);
			Trophies.Progress p = t.now();
			if (p == null) continue;
			float y = 232 + i * 28;
			TrophyCard.tex(g, TrophyCard.art(t.id()), 24, y, 28, 21, 0xFF8A86A0);
			TrophyCard.left(g, font, t.name(), 57, y, 0.8f, 0xFFFFFFFF);
			TrophyCard.right(g, font, p.text(), PW - 24, y + 1, 0.6f, 0xFFB9B3CC);
			TrophyCard.left(g, font, t.how(), 57, y + 8, 0.6f, 0xFF9A94B0);
			TrophyCard.bar(g, 57, y + 16, PW - 81, 3, p.part(), Trophies.TIER_COLOURS[t.tier()], 1);
		}
	}

	// ---------- tabs and the strip underneath ----------

	/** Where a tab is: x, y, w, h in the binder's units. Tabs you've gone past hang off the left. */
	private int[] tab(int i) {
		int page = i + 1;
		boolean left = page < spread * 2 + 1 && page / 2 != spread || page == spread * 2;
		return new int[]{left ? -14 : BW - 6, 11 + i * 21, 20, 19};
	}

	private static int tabColour(int i) {
		return i < SETS ? Trophies.SETS.get(i).colour() : 0xFFFFD34D;
	}

	private void tabs(GuiGraphicsExtractor g, int mx, int my) {
		for (int i = 0; i <= SETS; i++) {
			int[] b = tab(i);
			boolean left = b[0] < 0, here = (i + 1) / 2 == spread || i == SETS && spread * 2 >= PULLS, over = zoom == null && in(b, mx, my);
			int col = tabColour(i), out = here || over ? 3 : 0, x = b[0] - (left ? out : -out);
			g.fill(x, b[1] + 1, x + b[2], b[1] + b[3] - 1, DropCard.mix(0xFF000000, col, here ? 1 : over ? 0.9f : 0.62f));
			g.fill(x + 1, b[1], x + b[2] - 1, b[1] + b[3], DropCard.mix(0xFF000000, col, here ? 1 : over ? 0.9f : 0.62f));
			g.fill(x + 1, b[1], x + b[2] - 1, b[1] + 1, DropCard.mix(col, 0xFFFFFFFF, 0.4f));
			String icon = i < SETS ? Trophies.SETS.get(i).name().toLowerCase(Locale.ROOT).replace(' ', '_').replace("'", "") : "pulls";
			TrophyCard.tex(g, TrophyCard.ui("tab_" + icon), x + (left ? 1 : 7), b[1] + 3.5f, 12, 12, 0xFFFFFFFF);
			boolean dot = false;
			if (i < SETS) for (Trophies.Trophy t : Trophies.inSet(i)) dot |= Trophies.unseen(t);
			if (dot) g.fill(left ? x + 1 : x + b[2] - 5, b[1] + 2, left ? x + 5 : x + b[2] - 1, b[1] + 6, 0xFFFF3B52);
		}
	}

	private boolean in(int[] b, double mx, double my) {
		double x = (mx - ox) / scale, y = (my - oy) / scale;
		return x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3];
	}

	private static final int[] BACK = {112, BH + 3, 18, 15}, ON = {BW - 130, BH + 3, 18, 15}, PACKS = {BW - 96, BH + 2, 90, 16};

	/** Where a cover's swatch is, under the first page. */
	private static int[] swatch(int i) {
		return new int[]{SPINE - Covers.ALL.size() * 8 + i * 16 + 22, BH + 4, 13, 12};
	}

	/** Middle of a swatch, and of the packs button, on screen (for tests). */
	int[] swatchAt(int i) {
		return middle(swatch(i));
	}

	int[] packsAt() {
		return middle(PACKS);
	}

	private int[] middle(int[] b) {
		return new int[]{Math.round(ox + (b[0] + b[2] / 2f) * scale), Math.round(oy + (b[1] + b[3] / 2f) * scale)};
	}

	/** The way to the card packs, glowing when there are some to open. */
	private void packsButton(GuiGraphicsExtractor g, int mx, int my, long now) {
		int n = Packs.left(), x = PACKS[0], y = PACKS[1];
		boolean over = in(PACKS, mx, my);
		if (n > 0) TrophyCard.tex(g, LootWheel.GLOW, x - 20, y - 14, 60, 44, DropCard.a(0xFFFF8AD8, 0.35f + 0.2f * (float) Math.sin(now / 350.0)));
		g.fill(x, y, x + PACKS[2], y + PACKS[3], over ? 0xFF4A3A70 : 0xFF2A2140);
		g.fill(x, y, x + PACKS[2], y + 1, over ? 0xFFB08CFF : 0xFF5A4A80);
		TrophyCard.tex(g, TrophyCard.ui(Config.get().goldPacks > 0 ? "pack_gold" : "pack"), x + 5, y - 2, 14, 19.6f, 0xFFFFFFFF);
		TrophyCard.fit(g, font, n == 0 ? "Card packs" : n + (n == 1 ? " pack" : " packs") + " to open", x + 55, y + 8, 0.8f, 66, n > 0 ? 0xFFFFFFFF : 0xFF9A94B0);
	}

	private void covers(GuiGraphicsExtractor g, int mx, int my, long now) {
		Covers.Cover using = Covers.now(), over = null;
		for (int i = 0; i < Covers.ALL.size(); i++) {
			Covers.Cover c = Covers.ALL.get(i);
			int[] b = swatch(i);
			boolean on = in(b, mx, my);
			if (on) over = c;
			g.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1] + b[3] + 1, c == using ? 0xFFFFE27A : on ? 0xFFB9B3CC : 0xFF1A1526);
			g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], c.open() ? c.tint(now) : 0xFF2A2638);
			if (!c.open()) TrophyCard.mid(g, font, "?", b[0] + 6.5f, b[1] + 2.5f, 0.85f, 0xFF6B6680);
		}
		String s = over == null ? "Cover" : over.name() + (over.open() ? "" : ": " + over.how());
		TrophyCard.right(g, font, s, swatch(0)[0] - 7, BH + 6.5f, 0.75f, over == null || over.open() ? 0xFFEDEAF6 : 0xFF9A94B0);
	}

	private void footer(GuiGraphicsExtractor g, Slot hover, int mx, int my, long now) {
		int y = BH + 6;
		if (hover != null) {
			String s;
			int col = 0xFFEDEAF6;
			if (hover.trophy() != null) {
				Trophies.Trophy t = hover.trophy();
				Trophies.Progress p = Trophies.has(t.id()) ? null : t.now();
				s = Trophies.name(t) + " · " + Trophies.how(t) + (Trophies.has(t.id()) ? " · " + TrophyCard.day(Config.get().trophies.get(t.id())) : p != null ? " · " + p.text() : "");
				if (Trophies.has(t.id())) col = Trophies.TIER_COLOURS[t.tier()];
			} else s = hover.pull().name + " · " + (hover.pull().value > 0 ? Flips.coins(hover.pull().value) : "no price") + " · " + DropCard.when(hover.pull());
			TrophyCard.mid(g, font, s, SPINE, y, Math.min(1, (BW - 20f) / font.width(s)), col);
			return;
		}
		if (spread > 0) TrophyCard.mid(g, font, "◀", BACK[0] + 9, y, 1, in(BACK, mx, my) ? 0xFFFFFFFF : 0xFF9A94B0);
		if (spread < SPREADS - 1) TrophyCard.mid(g, font, "▶", ON[0] + 9, y, 1, in(ON, mx, my) ? 0xFFFFFFFF : 0xFF9A94B0);
		packsButton(g, mx, my, now);
		if (spread == 0) covers(g, mx, my, now);
		else TrophyCard.mid(g, font, "Click a card for a closer look · scroll or arrow keys to turn pages", SPINE, y + 0.5f, 0.75f, 0xFF9A94B0);
	}

	// ---------- close up ----------

	private void closeUp(GuiGraphicsExtractor g, int mx, int my, long now) {
		float in = (float) DropCard.easeOutBack(Math.min(1, (now - zoomAt) / (double) ZOOM), 0.9);
		if (unzoomAt > 0) {
			in = 1 - (float) DropCard.easeOutCubic(Math.min(1, (now - unzoomAt) / (double) ZOOM));
			if (now - unzoomAt >= ZOOM) {
				zoom = null;
				unzoomAt = 0;
				return;
			}
		}
		float dim = Math.max(0, Math.min(1, in));
		g.nextStratum();
		g.fill(0, 0, width, height, DropCard.a(0xFF050309, 0.78f * dim));
		float home = Math.min((height - 58) / (float) TrophyCard.H, (width - 40) / (float) TrophyCard.W);
		float hx = width / 2f, hy = (height - 26) / 2f;
		float px = ox + ((zoom.page() % 2 == 0 ? LEFT : RIGHT) + cx(zoom.n())) * scale, py = oy + (TOP + cy(zoom.n())) * scale;
		float x = px + (hx - px) * in, y = py + (hy - py) * in, size = CARD * scale + (home - CARD * scale) * in;
		// it tilts towards the mouse, and the light moves with it
		float tx = (float) Math.max(-1, Math.min(1, (mx - hx) / (home * 60))), ty = (float) Math.max(-1, Math.min(1, (my - hy) / (home * 70)));
		int tier = zoom.trophy() != null ? zoom.trophy().tier() : DropCard.tier(zoom.pull());
		boolean got = zoom.trophy() == null || Trophies.has(zoom.trophy().id());
		int col = got ? Trophies.TIER_COLOURS[tier] : 0xFF6B6680, finish = zoom.trophy() != null && got ? Packs.finish(zoom.trophy().id()) : 0;
		if (finish > 0) {
			tier = Math.max(tier, 2);
			col = TrophyCard.tone(finish, now);
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(size, size);
		if (got) {
			TrophyCard.tex(g, LootWheel.GLOW, -100, -100, 200, 200, DropCard.a(col, 0.26f * dim));
			if (tier >= 2) {
				pose.pushMatrix();
				pose.rotate((float) (now % 24_000 / 24_000.0 * Math.PI * 2));
				TrophyCard.tex(g, LootWheel.RAYS, -105, -105, 210, 210, DropCard.a(col, 0.2f * dim));
				pose.popMatrix();
			}
		}
		pose.mul(new Matrix3x2f(1 - Math.abs(tx) * 0.035f * dim, ty * tx * 0.05f * dim, -tx * 0.035f * dim, 1 - Math.abs(ty) * 0.03f * dim, tx * -1.2f * dim, ty * -1.2f * dim));
		card(g, zoom, 0, 0, 1, now, true, got ? tx : Float.NaN, 1);
		if (zoom.trophy() != null && unzoomAt == 0) stare(g, zoom.trophy(), now, tx, ty);
		pose.popMatrix();
		if (dim < 0.5f) return;
		int words = DropCard.a(col, dim);
		String line = zoom.trophy() == null ? "Your #" + ((zoom.page() - PULLS) * 9 + zoom.n() + 1) + " drop · " + DropCard.when(zoom.pull())
				: got ? "Yours since " + TrophyCard.day(Config.get().trophies.get(zoom.trophy().id())) : "Not yours yet";
		g.centeredText(font, line, width / 2, height - 25, words);
		g.centeredText(font, "◀ ▶ next card · click or Esc to put it back", width / 2, height - 13, DropCard.a(0xFF8E88A6, dim));
	}

	/** Nothing to see here. */
	private void stare(GuiGraphicsExtractor g, Trophies.Trophy t, long now, float tx, float ty) {
		long looked = now - zoomAt;
		if (!eyeOpen && (stared || !Trophies.hidden(t))) return;
		if (eyeOpen && now - eyeAt > 1500) {
			eyeOpen = false;
			stared = true;
			return;
		}
		float open = eyeOpen ? now - eyeAt < 1100 ? 1 : Math.max(0, 1 - (now - eyeAt - 1100) / 160f) : Math.max(0, Math.min(1, (looked - 5000) / 8000f));
		if (open <= 0) return;
		open = open * open * (3 - 2 * open);
		g.nextStratum();
		g.fill(4 - TrophyCard.W / 2, 4 - TrophyCard.H / 2, 88 - TrophyCard.W / 2, 67 - TrophyCard.H / 2, DropCard.a(0xFF020104, Math.min(1, open * 1.6f)));
		float h = 34 * open;
		TrophyCard.tex(g, TrophyCard.ui("eye"), -30 + tx * 3, -18 - h / 2 + ty * 2, 60, h, 0xFFFFFFFF);
		if (!eyeOpen && looked >= 13_000) {
			eyeOpen = true;
			eyeAt = now;
			Fishing.blip(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f, 1f);
			Trophies.unlock("secret_eye");
		}
	}

	private boolean eyeOpen, stared;
	private long eyeAt;

	/** For tests: as if you'd been looking at the card for this long. */
	void looked(long ms) {
		zoomAt -= ms;
	}

	/** Takes a card out: page and pocket (also for tests). */
	void zoom(int page, int n) {
		Slot s = slot(page, n);
		if (s == null) return;
		zoom = s;
		stared = false;
		zoomAt = System.currentTimeMillis();
		unzoomAt = 0;
		Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 1.5f, 0.5f);
	}

	boolean zoomed() {
		return zoom != null && unzoomAt == 0;
	}

	/** The next card along (or back), turning the page underneath to match. */
	private void along(int by) {
		int page = zoom.page(), n = zoom.n();
		Slot to = null;
		for (int i = 0; i < PAGES * 9 && to == null; i++) {
			n += by;
			if (n < 0 || n > 8) {
				page = Math.floorMod(page - 1 + by, PAGES - 1) + 1;
				n = by > 0 ? 0 : 8;
			}
			to = slot(page, n);
		}
		if (to == null) return;
		if (page / 2 != spread) go(page / 2);
		zoom = to;
		zoomAt = System.currentTimeMillis() - ZOOM;
		Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 1.5f, 0.4f);
	}

	private void putBack() {
		unzoomAt = System.currentTimeMillis();
	}

	// ---------- mouse and keys ----------

	/** Middle of a pocket on screen (for tests), or null if its page isn't open. */
	int[] pocketAt(int page, int n) {
		if (page / 2 != spread) return null;
		return new int[]{Math.round(ox + ((page % 2 == 0 ? LEFT : RIGHT) + cx(n)) * scale), Math.round(oy + (TOP + cy(n)) * scale)};
	}

	int[] tabAt(int i) {
		int[] b = tab(i);
		return new int[]{Math.round(ox + (b[0] < 0 ? b[0] + 4 : b[0] + b[2] - 4) * scale), Math.round(oy + (b[1] + b[3] / 2f) * scale)};
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (zoom != null) {
			if (unzoomAt == 0) putBack();
			return true;
		}
		double mx = event.x(), my = event.y();
		if (onDuck(mx, my, System.currentTimeMillis())) {
			quack(System.currentTimeMillis());
			return true;
		}
		if (in(PACKS, mx, my)) {
			minecraft.gui.setScreen(new PackScreen(this));
			return true;
		}
		for (int i = 0; i < Covers.ALL.size() && spread == 0; i++) {
			if (!in(swatch(i), mx, my)) continue;
			Covers.pick(Covers.ALL.get(i));
			Fishing.blip(SoundEvents.BOOK_PUT, Covers.ALL.get(i).open() ? 1.2f : 0.6f, 0.7f);
			return true;
		}
		for (int i = 0; i <= SETS; i++) {
			if (in(tab(i), mx, my)) {
				go((i + 1) / 2);
				return true;
			}
		}
		if (in(BACK, mx, my)) {
			go(spread - 1);
			return true;
		}
		if (in(ON, mx, my)) {
			go(spread + 1);
			return true;
		}
		Slot s = settled(System.currentTimeMillis()) ? slotAt(mx, my) : null;
		if (s != null) {
			zoom(s.page(), s.n());
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double sideways, double up) {
		if (up == 0) return super.mouseScrolled(mouseX, mouseY, sideways, up);
		int by = up < 0 ? 1 : -1;
		if (zoomed()) along(by);
		else if (zoom == null && !turning(System.currentTimeMillis())) go(spread + by);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int k = event.key();
		typed = k == CODE[typed] ? typed + 1 : k == CODE[0] ? typed == 2 ? 2 : 1 : 0;
		if (typed == CODE.length) {
			typed = 0;
			partyUntil = System.currentTimeMillis() + 8000;
			for (int i = 0; i < 5; i++) burst(BW * (i + 0.5f) / 5, BH * 0.4f, 40, 0);
			Fishing.playAlert(Fishing.soundIndex("Fanfare"));
			Trophies.unlock("secret_code");
			return true;
		}
		if (k == InputConstants.KEY_P && zoom == null) {
			minecraft.gui.setScreen(new PackScreen(this));
			return true;
		}
		if (k == InputConstants.KEY_ESCAPE && zoom != null) {
			if (unzoomAt == 0) putBack();
			return true;
		}
		int by = k == InputConstants.KEY_RIGHT || k == InputConstants.KEY_D || k == InputConstants.KEY_PAGEDOWN ? 1 : k == InputConstants.KEY_LEFT || k == InputConstants.KEY_A || k == InputConstants.KEY_PAGEUP ? -1 : 0;
		if (by != 0) {
			if (zoomed()) along(by);
			else if (zoom == null) go(spread + by);
			return true;
		}
		if (k == InputConstants.KEY_HOME || k == InputConstants.KEY_END) {
			if (zoom == null) go(k == InputConstants.KEY_HOME ? 0 : SPREADS - 1);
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
		Fishing.blip(SoundEvents.BOOK_PUT, 0.9f, 0.8f);
		if (parent != null) minecraft.gui.setScreen(parent);
		else super.onClose();
	}

	/** /sz binder raids: the page a word means, or -1. */
	static int pageFor(String word) {
		String w = word.trim().toLowerCase(Locale.ROOT);
		if (w.isEmpty()) return -1;
		for (int i = 0; i < SETS; i++) if (Trophies.SETS.get(i).name().toLowerCase(Locale.ROOT).contains(w)) return i + 1;
		return w.startsWith("pull") || w.startsWith("best") || w.startsWith("drop") ? PULLS : w.startsWith("total") || w.startsWith("cover") ? 0 : -1;
	}

	/** Names for the command's suggestions. */
	static List<String> pageNames() {
		List<String> out = new ArrayList<>();
		for (Trophies.Set s : Trophies.SETS) out.add(s.name().toLowerCase(Locale.ROOT).replace("the ", ""));
		out.add("pulls");
		return out;
	}
}
