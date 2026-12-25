package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * How a trophy looks as a collectable card: a metal frame for its tier, its own little picture, its name. Silver and up
 * catch the light, diamond and promo cards are holographic. New ones develop like an instant photo.
 */
final class TrophyCard {
	/** Card size before scaling; the picture is 84 x 63 at (4, 4). */
	static final int W = 92, H = 107, PW = 84, PH = 63;
	/** How long a picture takes to develop. */
	static final long DEVELOP = 1700;
	static final String[] FRAMES = {"frame_bronze", "frame_silver", "frame_gold", "frame_diamond", "frame_promo", "frame_secret"};
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ROOT);

	private TrophyCard() {
	}

	static Identifier art(String id) {
		return Identifier.fromNamespaceAndPath("skyzen", "textures/gui/cards/" + id + ".png");
	}

	/** The same picture in grey, for the finishes that are one colour all over. */
	private static Identifier plain(String id) {
		return Identifier.fromNamespaceAndPath("skyzen", "textures/gui/cards/plain/" + id + ".png");
	}

	static Identifier ui(String name) {
		return Identifier.fromNamespaceAndPath("skyzen", "textures/gui/binder/" + name + ".png");
	}

	static String day(long at) {
		return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DAY);
	}

	/** A whole texture, stretched over (x, y, w, h). */
	static void tex(GuiGraphicsExtractor g, Identifier t, float x, float y, float w, float h, int colour) {
		tex(g, t, x, y, w, h, 0, 0, 1, 1, colour);
	}

	/** Part of a texture: from (u, v), us wide and vs high (0 to 1). */
	static void tex(GuiGraphicsExtractor g, Identifier t, float x, float y, float w, float h, float u, float v, float us, float vs, int colour) {
		if ((colour >>> 24) < 3 || w <= 0 || h <= 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(w / 256f, h / 256f);
		g.blit(RenderPipelines.GUI_TEXTURED, t, 0, 0, u * 256 / us, v * 256 / vs, 256, 256, Math.round(256 / us), Math.round(256 / vs), colour);
		pose.popMatrix();
	}

	/**
	 * One card, centred on (0, 0).
	 * dev: how far the picture has developed, 0 to 1. big: all the words (the note and close up), else just the name and
	 * tier. shine: where the light is, -1 to 1, or NaN to let it wander.
	 */
	static void draw(GuiGraphicsExtractor g, Font font, Trophies.Trophy t, boolean got, float dev, float alpha, long now, boolean big, float shine) {
		draw(g, font, t, got, dev, alpha, now, big, shine, got ? Packs.finish(t.id()) : 0);
	}

	/** finish: index into Packs.FINISHES. */
	static void draw(GuiGraphicsExtractor g, Font font, Trophies.Trophy t, boolean got, float dev, float alpha, long now, boolean big, float shine, int finish) {
		int col = Trophies.TIER_COLOURS[t.tier()];
		boolean secret = !got && t.tier() == Trophies.SECRET;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(-W / 2f, -H / 2f);
		tex(g, ui("shadow"), -12, -12, W + 24, H + 24, a(0xFFFFFFFF, 0.7f * alpha));
		g.fill(3, 3, W - 3, 68, a(0xFF0B0A12, alpha));
		if (secret) tex(g, ui("hidden"), 4, 4, PW, PH, a(0xFFFFFFFF, alpha));
		else if (finish >= 3) tex(g, plain(t.id()), 4, 4, PW, PH, a(finish == 3 ? 0xFFFFE070 : 0xFFB48CFF, alpha));
		else tex(g, art(t.id()), 4, 4, PW, PH, a(got ? 0xFFFFFFFF : 0xFF2A2640, alpha * (got ? 1 : 0.75f)));
		if (finish > 0) foil(g, finish, t.id().hashCode(), now, alpha * Math.max(0, dev * 2 - 1));
		if (got && dev < 1) film(g, t.id().hashCode(), dev, big ? 4 : 6, col, alpha);
		int metal = finish == 2 ? DropCard.mix(DropCard.hue((now + (t.id().hashCode() & 0xFFFF)) % 4000 / 4000f), 0xFFFFFFFF, 0.25f) : finish == 4 ? DropCard.mix(0xFF6A3AE0, 0xFFD0A8FF, 0.5f + 0.5f * (float) Math.sin(now / 420.0)) : 0xFFFFFFFF;
		tex(g, ui(!got ? "frame_locked" : finish == 3 ? "frame_gold" : finish > 0 && finish != 1 ? "frame_plain" : FRAMES[t.tier()]), 0, 0, W, H, a(metal, alpha));
		float words = got ? Math.max(0, Math.min(1, (dev - 0.55f) / 0.35f)) : 1;
		// name
		fit(g, font, Trophies.name(t), W / 2f, 74.6f, 0.72f, big ? 80 : 84, a(got ? 0xFFFFFFFF : 0xFF8B86A0, alpha * words));
		Trophies.Progress p = got ? null : t.now();
		if (big) {
			List<String> how = DropCard.wrap(font, Trophies.how(t), 80 / 0.5f);
			float y = how.size() > 1 ? 82.6f : 85.4f;
			for (int i = 0; i < Math.min(2, how.size()); i++) mid(g, font, how.get(i), W / 2f, y + i * 5.4f, 0.5f, a(got ? 0xFFD9D4E8 : 0xFFA9A3BE, alpha * words));
			if (p != null) bar(g, 7, 94.6f, W - 14, 2, p.part(), col, alpha);
			left(g, font, String.format(Locale.ROOT, "%03d/%03d", Trophies.ALL.indexOf(t) + 1, Trophies.ALL.size()), 6.5f, 98.2f, 0.42f, a(0xFF8E88A6, alpha * words));
			right(g, font, got ? tier(t, finish).toUpperCase(Locale.ROOT) : p != null ? p.text() : secret ? "SECRET" : "LOCKED", W - 6.5f, 98.2f, 0.42f, a(got ? finish > 0 ? tone(finish, now) : col : secret ? col : 0xFF8E88A6, alpha * words));
		} else if (got) {
			fit(g, font, tier(t, finish), W / 2f, 86.4f, 0.68f, 84, a(finish > 0 ? tone(finish, now) : col, alpha * words));
			mid(g, font, day(Config.get().trophies.getOrDefault(t.id(), now)), W / 2f, 93.2f, 0.68f, a(0xFF8E88A6, alpha * words));
		} else if (p != null) {
			mid(g, font, p.text(), W / 2f, 84, 0.68f, a(0xFFA9A3BE, alpha));
			bar(g, 9, 94, W - 18, 3, p.part(), col, alpha);
		} else mid(g, font, t.tier() == Trophies.PROMO ? "Special day" : Trophies.TIERS[t.tier()], W / 2f, 88, 0.68f, a(secret ? 0xFF3E9A74 : 0xFF6B6680, alpha));
		if (!got && !secret) mid(g, font, "?", W / 2f, 24, 2.6f, a(0x66FFFFFF, alpha));
		else if (got && dev >= 1) shine(g, finish == 1 || finish == 3 ? Math.max(2, t.tier()) : t.tier(), t.id().hashCode(), now, shine, alpha);
		pose.popMatrix();
	}

	private static String tier(Trophies.Trophy t, int finish) {
		return (finish > 0 ? Packs.FINISHES[finish] + " · " : "") + Trophies.TIERS[t.tier()];
	}

	/** A finish's colour; Rainbow's goes round. */
	static int tone(int finish, long now) {
		return finish == 2 ? DropCard.mix(DropCard.hue(now % 4000 / 4000f), 0xFFFFFFFF, 0.3f) : Packs.COLOURS[finish];
	}

	/** What a finish puts over the picture. */
	private static void foil(GuiGraphicsExtractor g, int finish, int seed, long now, float alpha) {
		if (alpha <= 0.02f) return;
		float t = (now + (seed & 0xFFFF)) % 60_000 / 60_000f, us = PW / 60f, vs = PH / 60f;
		switch (finish) {
			case 1 -> {   // sparkles drifting across, twinkling
				tex(g, ui("sparkle"), 4, 4, PW, PH, t * 4, t * 3, us, vs, a(0xFFFFFFFF, (0.62f + 0.38f * (float) Math.sin(now / 260.0)) * alpha));
				tex(g, ui("sparkle"), 4, 4, PW, PH, 0.5f - t * 3 + 3, t * 5, us, vs, a(0xFFCFE9FF, (0.62f - 0.38f * (float) Math.sin(now / 260.0)) * alpha));
			}
			case 2 -> {
				tex(g, ui("holo"), 4, 4, PW, PH, t * 20 % 1 * 0.5f, 0, 0.5f, 1, a(0xFFFFFFFF, 0.8f * alpha));
				tex(g, ui("sparkle"), 4, 4, PW, PH, t * 4, t * 3, us, vs, a(0xFFFFFFFF, 0.6f * alpha));
			}
			case 3 -> tex(g, ui("sparkle"), 4, 4, PW, PH, t * 3, t * 2, us, vs, a(0xFFFFF6C8, (0.45f + 0.3f * (float) Math.sin(now / 340.0)) * alpha));
			default -> {   // two layers of stars going past at different speeds
				tex(g, ui("stars"), 4, 4, PW, PH, t * 6, t * 2, us, vs, a(0xFFFFFFFF, alpha));
				tex(g, ui("stars"), 4, 4, PW, PH, t * 14, 0.3f + t * 5, us * 0.6f, vs * 0.6f, a(0xFFE0C0FF, 0.7f * alpha));
			}
		}
	}

	/** The light on a finished card, over a card drawn from (0, 0). */
	static void shine(GuiGraphicsExtractor g, int tier, int seed, long now, float at, float alpha) {
		boolean hand = !Float.isNaN(at);
		if (tier >= 3) {
			float off = hand ? 0.25f + at * 0.25f : ((now + (seed & 0xFFFF)) % 6000) / 6000f * 0.5f;
			tex(g, ui("holo"), 3, 3, W - 6, H - 6, off, 0, 0.5f, 1, a(0xFFFFFFFF, (hand ? 0.55f : 0.34f) * alpha));
		}
		if (tier == 0 && !hand) return;
		// a slanted band of light crossing the card every few seconds, or following your hand
		float p = hand ? 0.5f + at * 0.7f : ((now + (seed & 0x7FFF)) % (tier == 1 ? 7000 : 4200)) / 1100f;
		if (p < 0 || p > 1.2f) return;
		tex(g, ui("sheen"), 3, 3, W - 6, H - 6, 1 - p * 2, 0, 1, 1, a(0xFFFFFFFF, (tier == 0 ? 0.35f : 0.75f) * alpha));
	}

	/** An undeveloped photo clearing up, square by square, from the middle out. */
	private static void film(GuiGraphicsExtractor g, int seed, float dev, int cell, int col, float alpha) {
		int fog = DropCard.mix(0xFF4A4658, col, 0.18f);
		if (dev <= 0) {
			g.fill(4, 4, 4 + PW, 4 + PH, a(fog, alpha));
			return;
		}
		for (int y = 0; y < PH; y += cell) {
			for (int x = 0; x < PW; x += cell) {
				double dx = (x + cell / 2f - PW / 2f) / (PW / 2f), dy = (y + cell / 2f - PH / 2f) / (PH / 2f);
				int h = (x * 7349 + y * 9151 + seed) * 0x9E3779B1;
				float start = (float) Math.min(1, Math.sqrt(dx * dx + dy * dy) / 1.42) * 0.4f + ((h >>> 20) & 255) / 255f * 0.25f;
				float left = 1 - Math.max(0, Math.min(1, (dev - start) / 0.35f));
				if (left > 0.01f) g.fill(4 + x, 4 + y, 4 + Math.min(PW, x + cell), 4 + Math.min(PH, y + cell), a(left > 0.85f ? fog : DropCard.mix(col, fog, left), left * alpha));
			}
		}
	}

	static void bar(GuiGraphicsExtractor g, float x, float y, float w, float h, float part, int col, float alpha) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(w / 200f, h / 4f);
		g.fill(0, 0, 200, 4, a(0xFF000000, 0.55f * alpha));
		int n = Math.round(200 * Math.max(0, Math.min(1, part)));
		if (n > 0) {
			g.fill(0, 0, n, 4, a(col, alpha));
			g.fill(0, 0, n, 1, a(0xFFFFFFFF, 0.35f * alpha));
		}
		pose.popMatrix();
	}

	static void left(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		put(g, font, s, x, y, crisp(g, sc), col);
	}

	/** Text at exactly this size, starting on a whole pixel. */
	private static void put(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		if ((col >>> 24) < 4) return;   // the font draws almost invisible text as solid
		var pose = g.pose();
		pose.pushMatrix();
		if (pose.m01 == 0 && pose.m10 == 0 && pose.m00 > 0) {
			float px = Minecraft.getInstance().getWindow().getGuiScale();
			x = (Math.round((pose.m00 * x + pose.m20) * px) / px - pose.m20) / pose.m00;
			y = (Math.round((pose.m11 * y + pose.m21) * px) / px - pose.m21) / pose.m11;
		}
		pose.translate(x, y);
		pose.scale(sc, sc);
		g.text(font, s, 0, 0, col);
		pose.popMatrix();
	}

	/** The nearest size at which the font's pixels come out whole on your screen, if there's one close by. */
	private static float crisp(GuiGraphicsExtractor g, float sc) {
		var pose = g.pose();
		if (pose.m01 != 0 || pose.m10 != 0) return sc;   // turned or tilted: nothing lines up anyway
		float now = pose.m00 * sc * Minecraft.getInstance().getWindow().getGuiScale();
		float want = Math.max(1, Math.round(now)), by = want / Math.max(0.01f, now);
		return by >= 0.8f && by <= (want == 1 ? 1.55f : 1.2f) ? sc * by : sc;
	}

	/** A line centred on (x, y) that never gets wider than max: whole pixels if they fit, squeezed if they don't. */
	static void fit(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, float max, int col) {
		var pose = g.pose();
		int w = Math.max(1, font.width(s));
		float real = Math.min(sc, max / w);
		if (pose.m01 == 0 && pose.m10 == 0) {
			float px = pose.m00 * Minecraft.getInstance().getWindow().getGuiScale();
			int n = Math.max(1, Math.round(sc * px));
			while (n > 1 && n / px * w > max) n--;
			if (n / px * w <= max) real = n / px;
		}
		put(g, font, s, x - w * real / 2f, y - 4 * real, real, col);
	}

	static void mid(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		float real = crisp(g, sc);
		put(g, font, s, x - font.width(s) * real / 2f, y + 4 * (sc - real), real, col);
	}

	static void right(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		float real = crisp(g, sc);
		put(g, font, s, x - font.width(s) * real, y + 4 * (sc - real), real, col);
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
