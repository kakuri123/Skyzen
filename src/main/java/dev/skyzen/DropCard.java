package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * Drop cards: a big drop is dealt to you as a trading card. It flies in face down, hovers while it charges up in the
 * drop's rarity colour, then flips over to show the item, what it's worth, your Magic Find and how many you've found.
 * Drops worth 1M+ come out as foil cards, 10M+ as holographic ones with a rainbow sheen. Every card gets a serial
 * number, so your 100th card is No. 0100.
 */
public final class DropCard {
	static final String[] MIN_CHOICES = {"Off", "Every drop", "250k+", "1M+", "5M+"};
	static final double[] MIN = {Double.MAX_VALUE, 0, 250_000, 1_000_000, 5_000_000};
	static final double FOIL = 1_000_000, HOLO = 10_000_000;
	static final int W = 92, H = 128;
	static final long FLY = 380, CHARGE = 560, FLIP = 380, SHOW_FOR = 7000, OUT = 420;
	private static final Random RNG = new Random();

	record Card(String kind, String name, String id, long count, double value, String mf, int rarity, int nth, long serial, boolean test) {
	}

	private static Card card;
	private static long startAt, lastFrame;
	private static boolean flipped;
	private static final Deque<Card> queue = new ArrayDeque<>();
	/** Sparks from the flip: x, y, speed x, speed y, life left (0-1), colour. */
	private static final List<float[]> sparks = new ArrayList<>();

	private DropCard() {
	}

	// ---------- finding drops ----------

	/** Every chat line: the formatted message (for the item's colour) and its clean text. */
	static void onChat(Component message, String line) {
		if (mode() == 0) return;
		Drops.Drop d = Drops.parse(line);
		if (d == null) return;
		int rarity = Drops.rarity(message, d);
		long seen = System.currentTimeMillis();
		Trackers.whenPriced(() -> {
			if (System.currentTimeMillis() - seen > 30_000) return;   // prices took too long: too late for a card
			deal(d, rarity, false);
		});
	}

	/** True when this drop is getting a card, so the plain rare-drop title can stay out of its way. */
	static boolean claims(Drops.Drop d, int rarity) {
		return mode() != 0 && Drops.rare(d, rarity, MIN[mode()]);
	}

	private static int mode() {
		Config c = Config.get();
		return c.allOff ? 0 : Math.floorMod(c.dropCards, MIN_CHOICES.length);
	}

	/** A card is on screen or waiting. */
	static boolean busy() {
		return card != null;
	}

	static boolean big(String kind) {
		return Drops.big(kind);
	}

	/** Makes the card if the drop is worth enough (or can't be priced but is one of the very rare kinds). */
	static void deal(Drops.Drop d, int rarity, boolean test) {
		if (!test && !claims(d, rarity)) return;
		String kind = d.kind(), name = d.name(), mf = d.mf(), id = Drops.id(d, rarity);
		long count = d.count();
		double value = Math.max(0, Drops.value(d, rarity));
		Config c = Config.get();
		int nth = 1;
		long serial = c.dropCardSerial + 1;
		if (!test) {
			nth = c.dropCardCounts.merge(name, 1, Integer::sum);
			c.dropCardSerial = serial;
			c.dropCardValue += value;
			if (value > c.dropCardBest) {
				c.dropCardBest = value;
				c.dropCardBestName = name;
			}
			remember(d, id, value, rarity, nth, serial);
			sessionCards++;
			sessionValue += value;
			if (value > sessionBest) {
				sessionBest = value;
				sessionBestName = name;
			}
			Config.save();
			Trophies.unlock("card_first");
			if (value >= HOLO) Trophies.unlock("card_holo");
			if (big(kind)) Trophies.unlock("crazy");
		}
		Card k = new Card(kind, name, id, count, value, mf, rarity, nth, serial, test);
		synchronized (queue) {
			if (card == null) begin(k);
			else if (queue.size() < 4) queue.addLast(k);
		}
	}

	static final int PULLS_KEPT = 27;

	/** Keeps the drop for the back of the binder if it's one of your best. */
	private static void remember(Drops.Drop d, String id, double value, int rarity, int nth, long serial) {
		List<Config.Pull> best = Config.get().bestPulls;
		if (best.size() >= PULLS_KEPT && value <= best.get(best.size() - 1).value) return;
		Config.Pull p = new Config.Pull();
		p.name = d.name();
		p.id = id;
		p.kind = d.kind();
		p.mf = d.mf();
		p.value = value;
		p.count = d.count();
		p.rarity = rarity;
		p.nth = nth;
		p.serial = serial;
		p.at = System.currentTimeMillis();
		List<Config.Pull> next = new ArrayList<>(best);
		next.add(p);
		next.sort((a, b) -> Double.compare(b.value, a.value));
		while (next.size() > PULLS_KEPT) next.remove(next.size() - 1);
		Config.get().bestPulls = next;
	}

	/** The metal a drop's card gets in the binder: holo, foil, silver or bronze. */
	static int tier(Config.Pull p) {
		return p.value >= HOLO ? 3 : p.value >= FOIL ? 2 : p.value >= 250_000 ? 1 : 0;
	}

	static String when(Config.Pull p) {
		return p.at > 0 ? TrophyCard.day(p.at) : "before the binder";
	}

	/** One of your best drops as a binder card, centred on (0, 0), the same size as a trophy card. */
	static void pocket(GuiGraphicsExtractor g, Font font, Config.Pull p, int rank, long now, boolean big, float shine, float alpha) {
		int tier = tier(p), metal = Trophies.TIER_COLOURS[tier], col = Catches.RARITY_COLORS[Math.max(0, Math.min(5, p.rarity))];
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(-TrophyCard.W / 2f, -TrophyCard.H / 2f);
		TrophyCard.tex(g, TrophyCard.ui("shadow"), -12, -12, TrophyCard.W + 24, TrophyCard.H + 24, a(0xFFFFFFFF, 0.7f * alpha));
		g.fillGradient(3, 3, TrophyCard.W - 3, 68, a(mix(0xFF0B0A12, col, 0.18f), alpha), a(mix(0xFF0B0A12, col, 0.5f), alpha));
		pose.pushMatrix();
		pose.translate(46, 35);
		if (tier >= 2) {
			pose.pushMatrix();
			pose.rotate((float) (now % 30_000 / 30_000.0 * Math.PI * 2));
			TrophyCard.tex(g, LootWheel.RAYS, -31, -31, 62, 62, a(mix(col, 0xFFFFFFFF, 0.4f), 0.4f * alpha));
			pose.popMatrix();
		}
		TrophyCard.tex(g, LootWheel.GLOW, -31, -31, 62, 62, a(mix(col, 0xFFFFFFFF, 0.25f), 0.7f * alpha));
		pose.translate(0, big ? (float) Math.sin(now / 500.0) * 1.2f : 0);
		pose.scale(2.5f, 2.5f);
		if (p.id.isEmpty()) {   // from before drops were kept: look the item up by name once prices are in
			String id = Prices.idForName(p.name);
			if (id != null) p.id = id;
		}
		g.item(icon(p.kind, p.name, p.id, p.rarity), -8, -8);
		pose.popMatrix();
		g.nextStratum();
		if (p.count > 1) TrophyCard.right(g, font, "x" + p.count, 85, 58, 0.8f, a(0xFFFFFFFF, alpha));
		TrophyCard.tex(g, TrophyCard.ui(TrophyCard.FRAMES[tier]), 0, 0, TrophyCard.W, TrophyCard.H, a(0xFFFFFFFF, alpha));
		TrophyCard.left(g, font, "#" + rank, 7, 7, 0.75f, a(rank <= 3 ? 0xFFFFD34D : 0xFFD9D4E8, alpha));
		TrophyCard.fit(g, font, p.name, 46, 74.6f, 0.72f, big ? 80 : 84, a(mix(col, 0xFFFFFFFF, 0.25f), alpha));
		String worth = p.value > 0 ? Flips.coins(p.value) : "no price";
		if (big) {
			TrophyCard.mid(g, font, worth, 46, 82.4f, 0.85f, a(0xFFFFD34D, alpha));
			String more = (p.nth > 0 ? ordinal(p.nth) + " found" : "") + (p.mf.isEmpty() ? "" : (p.nth > 0 ? " · " : "") + p.mf + " Magic Find");
			if (!more.isEmpty()) TrophyCard.mid(g, font, more, 46, 91, 0.46f, a(0xFFD9D4E8, alpha));
			if (p.serial > 0) TrophyCard.left(g, font, String.format(Locale.ROOT, "No. %04d", p.serial), 6.5f, 98.2f, 0.42f, a(0xFF8E88A6, alpha));
			TrophyCard.right(g, font, p.kind.isEmpty() ? tier == 3 ? "HOLO" : tier == 2 ? "FOIL" : "" : p.kind + " DROP", 85.5f, 98.2f, 0.42f, a(metal, alpha));
		} else {
			TrophyCard.mid(g, font, worth, 46, 83.4f, 0.72f, a(0xFFFFD34D, alpha));
			TrophyCard.mid(g, font, when(p), 46, 93.2f, p.at > 0 ? 0.68f : 0.6f, a(0xFF8E88A6, alpha));
		}
		TrophyCard.shine(g, tier, p.name.hashCode() + rank * 977, now, shine, alpha);
		pose.popMatrix();
	}

	static int sessionCards;
	static double sessionValue, sessionBest;
	static String sessionBestName = "";

	private static void begin(Card k) {
		card = k;
		startAt = lastFrame = System.currentTimeMillis();
		flipped = false;
		sparks.clear();
		Minecraft.getInstance().execute(() -> Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8f, 0.5f));
	}

	/** /sz card: deals a test card (a holo one if prices have loaded). */
	static void test() {
		Trophies.tested();
		String[][] pool = {{"CRAZY RARE", "Overflux Capacitor", "4"}, {"VERY RARE", "Judgement Core", "5"}, {"RARE", "Summoning Eye", "3"}, {"PET", "Ender Dragon", "4"}};
		String[] p = pool[RNG.nextInt(pool.length)];
		deal(new Drops.Drop(p[0], p[1], 1, "+" + (120 + RNG.nextInt(200)) + "%"), Integer.parseInt(p[2]), true);
	}

	/** Rarity from the colour Hypixel gives the item's name, or a guess from the kind of drop. */
	static int rarityOf(Component message, String name, String kind) {
		int fallback = big(kind) ? 5 : kind.contains("VERY") ? 3 : kind.contains("PET") ? 4 : 2;
		if (message == null) return fallback;
		String want = name.replaceAll("^[^A-Za-z0-9]+", "");
		String probe = want.length() > 4 ? want.substring(0, 4) : want;
		try {
			Optional<Integer> found = message.visit((style, text) -> {
				if (style.getColor() == null || text.contains("DROP!") || !text.contains(probe)) return Optional.empty();
				int rgb = style.getColor().getValue() & 0xFFFFFF;
				for (int i = 0; i < Catches.RARITY_COLORS.length; i++) if ((Catches.RARITY_COLORS[i] & 0xFFFFFF) == rgb) return Optional.of(i);
				if (rgb == 0xFF5555 || rgb == 0xAA0000) return Optional.of(5);   // special and very special: as bright as mythic
				return Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			return found.orElse(fallback);
		} catch (RuntimeException e) {
			return fallback;
		}
	}

	// ---------- drawing ----------

	static void render(GuiGraphicsExtractor g, Font font) {
		Card k = card;
		if (k == null) return;
		long now = System.currentTimeMillis(), t = now - startAt;
		float dt = Math.max(0, Math.min(0.1f, (now - lastFrame) / 1000f));
		lastFrame = now;
		if (t > SHOW_FOR + OUT) {
			synchronized (queue) {
				card = null;
				Card next = queue.pollFirst();
				if (next != null) begin(next);
			}
			return;
		}
		long flipAt = FLY + CHARGE;
		if (!flipped && t >= flipAt + FLIP / 2) {
			flipped = true;
			burst(k);
			Fishing.blip(SoundEvents.NOTE_BLOCK_CHIME.value(), k.value() >= HOLO ? 1.6f : 1.3f, 0.8f);
			if (k.value() >= FOIL || big(k.kind())) Fishing.playAlert(Fishing.soundIndex(k.value() >= HOLO ? "Fanfare" : "Amethyst"));
		}
		// charge-up ticks while it hovers face down
		if (t > FLY && t < flipAt && (t / 110) != ((t - (long) (dt * 1000)) / 110)) Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2f + (t - FLY) / (float) CHARGE, 0.25f);

		int w = g.guiWidth(), h = g.guiHeight();
		float scale = Math.max(0.6f, Math.min(1.25f, Math.min((h - 20) / (float) (H + 30), w / 4f / W)));
		float homeX = w - (W / 2f + 14) * scale, homeY = h / 2f - 10;
		float x = homeX, y = homeY, rot = 0, alpha = 1;
		if (t < FLY) {
			float p = (float) easeOutCubic(t / (double) FLY);
			x = homeX + (1 - p) * (W * scale + 40);
			y = homeY - (1 - p) * 30;
			rot = (1 - p) * 25;
		} else if (t > SHOW_FOR) {
			float p = (t - SHOW_FOR) / (float) OUT;
			x = homeX + p * p * (W * scale + 60);
			alpha = 1 - p;
		}
		// hover bob while waiting, a shake as it charges
		if (t >= FLY && t < flipAt) {
			float p = (t - FLY) / (float) CHARGE;
			y += (float) Math.sin(t / 90.0) * 1.5f;
			x += (float) Math.sin(t / 23.0) * p * p * 2f;
		} else if (t >= flipAt + FLIP) y += (float) Math.sin((t - flipAt) / 600.0) * 1.2f;

		// the flip: squash sideways, swap faces half way
		float sx = 1;
		boolean front = t >= flipAt + FLIP / 2;
		if (t >= flipAt && t < flipAt + FLIP) sx = (float) Math.abs(Math.cos(Math.PI * (t - flipAt) / FLIP));

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		if (rot != 0) pose.rotate((float) Math.toRadians(rot));
		// glow behind the card while it charges and just after the flip
		int col = rarityColour(k);
		float glow = t < FLY ? 0 : t < flipAt ? (t - FLY) / (float) CHARGE : Math.max(0, 1 - (t - flipAt - FLIP / 2f) / 900f);
		if (glow > 0.02f && rot == 0) {
			for (int i = 4; i >= 1; i--) {
				int pad = i * 3;
				g.fill(-W / 2 - pad, -H / 2 - pad, W / 2 + pad, H / 2 + pad, a(col, glow * alpha * 0.09f));
			}
		}
		pose.pushMatrix();
		pose.scale(Math.max(0.02f, sx), 1);
		if (front) front(g, font, k, t - flipAt - FLIP / 2, alpha);
		else back(g, font, k, t, alpha);
		// the card's edge, seen side on in the middle of the flip
		if (sx < 0.25f) g.fill(-1, -H / 2, 1, H / 2, a(0xFFFFFFFF, alpha * (1 - sx * 4)));
		pose.popMatrix();
		pose.popMatrix();

		// sparks fly in screen space so the card's scale doesn't squash them
		for (int i = sparks.size() - 1; i >= 0; i--) {
			float[] s = sparks.get(i);
			s[0] += s[2] * dt;
			s[1] += s[3] * dt;
			s[3] += 160 * dt;
			s[4] -= dt * 1.1f;
			if (s[4] <= 0) {
				sparks.remove(i);
				continue;
			}
			int px = Math.round(homeX + s[0] * scale), py = Math.round(homeY + s[1] * scale);
			int size = s[4] > 0.6f ? 2 : 1;
			g.fill(px - size, py - size, px + size, py + size, a((int) s[5], s[4] * alpha));
		}
	}

	private static void burst(Card k) {
		int n = k.value() >= HOLO ? 48 : k.value() >= FOIL || big(k.kind()) ? 30 : 14;
		int col = rarityColour(k);
		for (int i = 0; i < n; i++) {
			double ang = RNG.nextDouble() * Math.PI * 2, sp = 60 + RNG.nextDouble() * 120;
			int c = k.value() >= HOLO ? hue(RNG.nextFloat()) : RNG.nextInt(3) == 0 ? 0xFFFFFFFF : col;
			sparks.add(new float[]{(float) (Math.cos(ang) * 20), (float) (Math.sin(ang) * 26), (float) (Math.cos(ang) * sp), (float) (Math.sin(ang) * sp - 60), 0.8f + RNG.nextFloat() * 0.4f, c});
		}
	}

	/** Face down: a lattice of diamonds, a crest in the middle, edged in the drop's colour. */
	private static void back(GuiGraphicsExtractor g, Font font, Card k, long t, float alpha) {
		int col = rarityColour(k);
		int x0 = -W / 2, y0 = -H / 2, x1 = W / 2, y1 = H / 2;
		g.fill(x0, y0, x1, y1, a(0xFF0B0A12, alpha));
		g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, a(col, alpha));
		g.fillGradient(x0 + 3, y0 + 3, x1 - 3, y1 - 3, a(0xFF2A1748, alpha), a(0xFF120A22, alpha));
		// lattice
		for (int gy = y0 + 8; gy < y1 - 6; gy += 8) {
			for (int gx = x0 + 8 + ((gy / 8) % 2 == 0 ? 0 : 4); gx < x1 - 6; gx += 8) {
				g.fill(gx - 1, gy, gx + 1, gy + 1, a(0xFF4A2E7A, alpha));
				g.fill(gx, gy - 1, gx + 1, gy + 2, a(0xFF4A2E7A, alpha));
			}
		}
		// the crest: a diamond that pulses faster as the flip gets closer
		float charge = Math.max(0, Math.min(1, (t - FLY) / (float) CHARGE));
		float pulse = 0.55f + 0.45f * (float) Math.sin(t / (140.0 - 90 * charge));
		var pose = g.pose();
		pose.pushMatrix();
		pose.rotate((float) Math.toRadians(45));
		g.fill(-17, -17, 17, 17, a(0xFF0B0A12, alpha));
		g.fill(-15, -15, 15, 15, a(mix(0xFF3B1F66, col, 0.25f + 0.6f * charge * pulse), alpha));
		g.fill(-11, -11, 11, 11, a(0xFF1E1038, alpha));
		pose.popMatrix();
		centred(g, font, "SZ", -3, 1.1f, a(mix(0xFFE9C46A, 0xFFFFFFFF, charge * pulse), alpha));
		centred(g, font, "S K Y Z E N", y1 - 14, 0.5f, a(0xFF8E7BB8, alpha));
	}

	/** Face up: banner, item art, name, worth, Magic Find, how many you've found, serial number. */
	private static void front(GuiGraphicsExtractor g, Font font, Card k, long since, float alpha) {
		int col = rarityColour(k);
		boolean holo = k.value() >= HOLO, foil = holo || k.value() >= FOIL;
		int x0 = -W / 2, y0 = -H / 2, x1 = W / 2, y1 = H / 2;
		int frame = holo ? hue((since % 4000) / 4000f) : col;
		g.fill(x0, y0, x1, y1, a(0xFF0B0A12, alpha));
		g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, a(frame, alpha));
		g.fill(x0 + 3, y0 + 3, x1 - 3, y1 - 3, a(0xFF0B0A12, alpha));
		g.fillGradient(x0 + 4, y0 + 4, x1 - 4, y1 - 4, a(mix(0xFF141826, col, 0.28f), alpha), a(0xFF0C0E16, alpha));

		// banner with the kind of drop
		g.fill(x0 + 6, y0 + 6, x1 - 6, y0 + 18, a(mix(0xFF000000, col, 0.55f), alpha));
		g.fill(x0 + 6, y0 + 17, x1 - 6, y0 + 18, a(col, alpha));
		String banner = k.kind() + " DROP";
		float bs = Math.min(0.75f, (W - 16) / (float) Math.max(1, font.width(banner)));
		centred(g, font, banner, y0 + 12 - 4 * bs, bs, a(0xFFFFFFFF, alpha));

		// art window: a soft glow in the drop's colour, the item floating in it
		int ax0 = x0 + 8, ay0 = y0 + 22, ax1 = x1 - 8, ay1 = y0 + 72;
		g.fill(ax0 - 1, ay0 - 1, ax1 + 1, ay1 + 1, a(mix(0xFF000000, col, 0.6f), alpha));
		g.fillGradient(ax0, ay0, ax1, ay1, a(0xFF07080D, alpha), a(mix(0xFF07080D, col, 0.25f), alpha));
		for (int i = 0; i < 5; i++) {
			int r = 22 - i * 4;
			g.fill(-r, (ay0 + ay1) / 2 - r * 3 / 4, r, (ay0 + ay1) / 2 + r * 3 / 4, a(col, 0.06f * alpha));
		}
		// slow light rays turning behind the item on foil and holo cards
		if (foil) {
			var pose = g.pose();
			for (int i = 0; i < 6; i++) {
				pose.pushMatrix();
				pose.translate(0, (ay0 + ay1) / 2f);
				pose.rotate((float) (since / 1800.0 + i * Math.PI / 6));
				g.fill(-1, -20, 1, 20, a(holo ? hue(i / 6f + since / 5000f) : 0xFFFFF1B0, 0.10f * alpha));
				pose.popMatrix();
			}
		}
		float pop = (float) Math.min(1, since / 260.0);
		float bob = (float) Math.sin(since / 450.0) * 1.5f;
		float is = 2.4f * (float) easeOutBack(pop, 2.2);
		if (is > 0.05f) {
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(0, (ay0 + ay1) / 2f + bob);
			pose.scale(is, is);
			g.item(icon(k), -8, -8);
			pose.popMatrix();
		}
		if (k.count() > 1) g.text(font, "x" + k.count(), ax1 - 4 - font.width("x" + k.count()), ay1 - 10, a(0xFFFFFFFF, alpha));

		// name, up to two lines
		List<String> lines = wrap(font, k.name(), (W - 12) / 0.8f);
		float ny = ay1 + 5;
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			String s = lines.get(i) + (i == 1 && lines.size() > 2 ? "…" : "");
			centred(g, font, s, ny + i * 8, 0.8f, a(col, alpha));
		}
		float sy = ny + Math.min(2, lines.size()) * 8 + 2;
		g.fill(x0 + 8, Math.round(sy), x1 - 8, Math.round(sy) + 1, a(mix(0xFF000000, col, 0.5f), alpha));
		sy += 4;
		stat(g, font, "Worth", k.value() > 0 ? Flips.coins(k.value()) : "no price", sy, 0xFFFFD34D, alpha);
		if (!k.mf().isEmpty()) stat(g, font, "Magic Find", k.mf(), sy += 7, 0xFF55FFFF, alpha);
		stat(g, font, "Found", k.test() ? "test" : ordinal(k.nth()), sy + 7, 0xFFE6DDF5, alpha);

		// footer: serial number, finish
		String serial = String.format(Locale.ROOT, "No. %04d", k.serial());
		small(g, font, serial, x0 + 7, y1 - 9, a(0xFF7C8396, alpha), false);
		String finish = holo ? "HOLO" : foil ? "FOIL" : Catches.RARITIES[k.rarity()];
		small(g, font, finish, x1 - 7, y1 - 9, a(holo ? hue((since % 2000) / 2000f) : foil ? 0xFFE9C46A : col, alpha), true);

		// a sheen sweeping across: every card once, foil and holo cards keep shining
		long period = holo ? 1700 : 2600;
		long ph = since % period;
		if (since < period || foil) sheen(g, ph / (float) period, holo, alpha);
	}

	/** A slanted band of light moving across the card, built from short rows so it stays inside the card. */
	private static void sheen(GuiGraphicsExtractor g, float p, boolean holo, float alpha) {
		int x0 = -W / 2 + 4, x1 = W / 2 - 4, y0 = -H / 2 + 4, y1 = H / 2 - 4;
		float centre = x0 - 40 + p * (W + 80);
		for (int y = y0; y < y1; y += 4) {
			float cx = centre + (y - y0) * 0.35f;
			for (int s = -3; s <= 3; s++) {
				int bx0 = Math.round(cx + s * 3), bx1 = bx0 + 3;
				if (bx1 <= x0 || bx0 >= x1) continue;
				float strength = (1 - Math.abs(s) / 4f) * (holo ? 0.22f : 0.16f);
				int c = holo ? hue((y - y0) / (float) (y1 - y0) + p) : 0xFFFFFFFF;
				g.fill(Math.max(x0, bx0), y, Math.min(x1, bx1), Math.min(y1, y + 4), a(c, strength * alpha));
			}
		}
	}

	private static void stat(GuiGraphicsExtractor g, Font font, String label, String value, float y, int col, float alpha) {
		small(g, font, label, -W / 2 + 9, y, a(0xFF9AA0B4, alpha), false);
		small(g, font, value, W / 2 - 9, y, a(col, alpha), true);
	}

	private static void small(GuiGraphicsExtractor g, Font font, String s, float x, float y, int col, boolean right) {
		float sc = 0.6f;
		g.pose().pushMatrix();
		g.pose().translate(right ? x - font.width(s) * sc : x, y);
		g.pose().scale(sc, sc);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static ItemStack icon(Card k) {
		return icon(k.kind(), k.name(), k.id(), k.rarity());
	}

	private static ItemStack icon(String kind, String name, String id, int rarity) {
		if ((kind.contains("PET") || name.endsWith(" Pet")) && (id.isEmpty() || id.startsWith("LVL_"))) {
			if (name.toUpperCase(Locale.ROOT).contains("ENDER DRAGON")) return SkyItems.enderDragonPet(Catches.RARITIES[Math.max(0, Math.min(5, rarity))]);
			return new ItemStack(Items.BONE);
		}
		return id.isEmpty() ? new ItemStack(Items.PAPER) : SkyItems.forId(id);
	}

	static int rarityColour(Card k) {
		return Catches.RARITY_COLORS[Math.max(0, Math.min(5, k.rarity()))];
	}

	static List<String> wrap(Font font, String s, float max) {
		List<String> out = new ArrayList<>();
		StringBuilder cur = new StringBuilder();
		for (String word : s.split(" ")) {
			String next = cur.isEmpty() ? word : cur + " " + word;
			if (font.width(next) > max && !cur.isEmpty()) {
				out.add(cur.toString());
				cur = new StringBuilder(word);
			} else cur = new StringBuilder(next);
		}
		if (!cur.isEmpty()) out.add(cur.toString());
		return out;
	}

	static String ordinal(int n) {
		int m100 = n % 100, m10 = n % 10;
		String suf = m100 >= 11 && m100 <= 13 ? "th" : m10 == 1 ? "st" : m10 == 2 ? "nd" : m10 == 3 ? "rd" : "th";
		return n + suf;
	}

	static void centred(GuiGraphicsExtractor g, Font font, String s, float y, float scale, int col) {
		g.pose().pushMatrix();
		g.pose().translate(0, y);
		g.pose().scale(scale, scale);
		g.centeredText(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	static int a(int col, float alpha) {
		return Hud.alpha(col, ((col >>> 24) == 0 ? 1f : (col >>> 24) / 255f) * Math.max(0, Math.min(1, alpha)));
	}

	static int mix(int c1, int c2, float f) {
		f = Math.max(0, Math.min(1, f));
		int r = Math.round(((c1 >> 16) & 255) * (1 - f) + ((c2 >> 16) & 255) * f);
		int gg = Math.round(((c1 >> 8) & 255) * (1 - f) + ((c2 >> 8) & 255) * f);
		int b = Math.round((c1 & 255) * (1 - f) + (c2 & 255) * f);
		return 0xFF000000 | (r << 16) | (gg << 8) | b;
	}

	/** A bright colour round the colour wheel (h from 0 to 1, wraps). */
	static int hue(float h) {
		h -= (float) Math.floor(h);
		float s = 0.55f;
		int i = (int) Math.floor(h * 6);
		float f = h * 6 - i, p = 1 - s, q = 1 - f * s, t = 1 - (1 - f) * s;
		float r, gg, b;
		switch (i % 6) {
			case 0 -> { r = 1; gg = t; b = p; }
			case 1 -> { r = q; gg = 1; b = p; }
			case 2 -> { r = p; gg = 1; b = t; }
			case 3 -> { r = p; gg = q; b = 1; }
			case 4 -> { r = t; gg = p; b = 1; }
			default -> { r = 1; gg = p; b = q; }
		}
		return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(gg * 255) << 8) | Math.round(b * 255);
	}

	static double easeOutCubic(double x) {
		return 1 - Math.pow(1 - Math.max(0, Math.min(1, x)), 3);
	}

	static double easeOutBack(double x, double c1) {
		double c3 = c1 + 1;
		return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
	}
}
