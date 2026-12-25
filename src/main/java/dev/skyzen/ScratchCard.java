package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Diana scratch cards. After every so many burrows a ticket slides in with nine silver squares, and a coin scratches them
 * off one by one: what those burrows dug up, which rare mobs came, and at the bottom what the whole lot was worth. The
 * prize is real, it's what you just made. A card that beats every one before it gets a gold stamp.
 */
public final class ScratchCard {
	/** One square: a picture, how many, what it is, and what that was worth. */
	record Square(ItemStack icon, String count, String name, double value, int colour) {
	}

	private record Card(List<Square> squares, double total, long serial, long burrows, String stamp, int stampColour, String line, boolean test) {
	}

	static final int W = 150, H = 196, CELL_W = 42, CELL_H = 38, GAP = 3, BLOCK = 3;
	private static final int COLS = CELL_W / BLOCK, ROWS = (CELL_H + BLOCK - 1) / BLOCK;
	static final long FLY = 420, PER = 430, STAMP = 500, HOLD = 6000, OUT = 420;
	private static final Random RNG = new Random();
	private static Card card;
	private static final Deque<Card> queue = new ArrayDeque<>();
	private static long startAt, lastFrame;
	private static final boolean[][] scratched = new boolean[9][COLS * ROWS];
	/** Silver dust: x, y, speed x, speed y, life left. */
	private static final List<float[]> dust = new ArrayList<>();
	private static int sounded = -1;
	private static boolean stamped;
	static int sessionCards;

	private ScratchCard() {
	}

	static boolean busy() {
		return card != null;
	}

	static double total() {
		return card == null ? -1 : card.total();
	}

	static int squares() {
		return card == null ? 0 : card.squares().size();
	}

	private static Square thing(Item fallback, String id, long n, String name, double value, int colour) {
		ItemStack st = !id.isEmpty() && SkyItems.pictured(id) ? SkyItems.forId(id) : new ItemStack(fallback);
		return new Square(st, n > 0 ? "×" + Trackers.num(n) : "", name, value, colour);
	}

	private static Item mobIcon(String mob) {
		return switch (mob) {
			case "Minos Inquisitor" -> Items.GOLDEN_SWORD;
			case "King Minos" -> Items.GOLDEN_HELMET;
			case "Manticore" -> Items.SPIDER_EYE;
			case "Sphinx" -> Items.CHISELED_SANDSTONE;
			case "Minos Champion" -> Items.IRON_SWORD;
			case "Minotaur" -> Items.GOLDEN_AXE;
			case "Gaia Construct" -> Items.IRON_BLOCK;
			case "Harpy" -> Items.PHANTOM_MEMBRANE;
			case "Cretan Bull" -> Items.LEATHER;
			case "Stranded Nymph" -> Items.HEART_OF_THE_SEA;
			case "Siamese Lynxes", "Siamese Lynx" -> Items.STRING;
			default -> Items.BOW;
		};
	}

	private static Item dropIcon(String name) {
		if (name.endsWith(" Shard")) return Items.PRISMARINE_SHARD;
		return switch (name) {
			case "Griffin Feather", "Braided Griffin Feather" -> Items.FEATHER;
			case "Mythos Fragment" -> Items.GOLD_NUGGET;
			case "Chimera I" -> Items.ENCHANTED_BOOK;
			case "Daedalus Stick" -> Items.STICK;
			case "Minos Relic" -> Items.TOTEM_OF_UNDYING;
			case "Crown of Greed" -> Items.GOLDEN_HELMET;
			case "Shimmering Wool" -> Items.GOLDEN_APPLE;
			case "Cretan Urn" -> Items.DECORATED_POT;
			case "Dwarf Turtle Shelmet" -> Items.TURTLE_HELMET;
			case "Antique Remedies" -> Items.POTION;
			case "Hilt of Revelations" -> Items.GOLDEN_SWORD;
			case "Mythological Dye" -> Items.GLOWSTONE_DUST;
			default -> Items.BUNDLE;
		};
	}

	/** The nine squares for a stretch of digging: treasure and drops by worth, rare mobs, then the common ones. */
	static List<Square> squares(Config.DianaStats s) {
		List<Square> best = new ArrayList<>(), rest = new ArrayList<>();
		best.add(thing(Items.GOLD_INGOT, "", 0, "Coins", s.coins, 0xFFFFD34D));
		for (Diana.Rare r : Diana.RARES) {
			long n = s.mobCounts.getOrDefault(r.name(), 0L);
			if (n > 0) best.add(thing(mobIcon(r.name()), "", n, r.brief(), 0, r.colour()));
		}
		List<Map.Entry<String, Long>> drops = new ArrayList<>(s.drops.entrySet());
		drops.sort((a, b) -> Double.compare(Diana.worth(b.getKey(), b.getValue()), Diana.worth(a.getKey(), a.getValue())));
		for (Map.Entry<String, Long> e : drops) {
			Drops.Drop d = new Drops.Drop("", e.getKey(), 1, "");
			double v = Diana.worth(e.getKey(), e.getValue());
			best.add(thing(dropIcon(e.getKey()), Drops.id(d, 4), e.getValue(), e.getKey(), v, v >= 1_000_000 ? 0xFFFF77FF : v >= 100_000 ? 0xFF55FFFF : 0xFFE8EAF0));
		}
		for (String mob : new String[]{"Minos Champion", "Minotaur", "Gaia Construct", "Harpy", "Cretan Bull", "Stranded Nymph", "Siamese Lynxes", "Minos Hunter"}) {
			long n = s.mobCounts.getOrDefault(mob, 0L);
			if (n > 0) rest.add(thing(mobIcon(mob), "", n, mob.replace("Minos ", "").replace(" Construct", "").replace("Siamese ", "").replace("Stranded ", ""), 0, 0xFFB9BECB));
		}
		if (s.chains > 0) rest.add(0, thing(Items.IRON_CHAIN, "", s.chains, "Chains", 0, 0xFF8EE06E));
		List<Square> out = new ArrayList<>(best.subList(0, Math.min(9, best.size())));
		for (Square q : rest) if (out.size() < 9) out.add(q);
		while (out.size() < 9) out.add(new Square(new ItemStack(Items.DIRT), "", "Just dirt", 0, 0xFF8A7A66));
		return out;
	}

	/** Prints a card for what was dug since the last one. */
	static void deal(Config.DianaStats s, boolean test) {
		Config.DianaData d = Config.get().diana;
		List<Square> q = squares(s);
		// shuffled, but the best one is scratched last
		Collections.shuffle(q, RNG);
		int top = 0;
		for (int i = 1; i < q.size(); i++) if (q.get(i).value() > q.get(top).value()) top = i;
		Collections.swap(q, top, q.size() - 1);
		double total = Diana.value(s);
		long serial = d.cardNo + 1;
		String stamp = "", line = "";
		int col = 0xFFFFD34D;
		double sum = 0;
		for (double v : d.cardValues) sum += v;
		double avg = d.cardValues.isEmpty() ? 0 : sum / d.cardValues.size();
		if (!d.cardValues.isEmpty()) {
			if (total > d.bestCard) stamp = "BEST CARD YET";
			else if (total >= avg * 1.5) stamp = "BIG WIN";
			else if (total < avg * 0.5) {
				stamp = "TRY AGAIN";
				col = 0xFF8A90A0;
			}
			line = "your average " + Flips.coins(avg);
		} else line = "your first card";
		if (!test) {
			d.cardNo = serial;
			d.cardValues.add(total);
			while (d.cardValues.size() > 50) d.cardValues.remove(0);
			d.bestCard = Math.max(d.bestCard, total);
			d.total.cards++;
			d.event.cards++;
			sessionCards++;
			Trophies.unlock("diana_card");
			if (total >= 10_000_000) Trophies.unlock("diana_card_big");
			Config.save();
		}
		Card k = new Card(q, total, serial, s.burrows, stamp, col, line, test);
		if (card == null) begin(k);
		else if (queue.size() < 3) queue.addLast(k);
	}

	/** /sz diana card: a made-up one. */
	static void test() {
		Trophies.tested();
		Config.DianaStats s = new Config.DianaStats();
		s.burrows = 100;
		s.chains = 10;
		s.mobs = 66;
		s.coins = 60_000 + RNG.nextInt(40) * 25_000;
		String[] mobs = {"Minos Hunter", "Siamese Lynxes", "Stranded Nymph", "Cretan Bull", "Harpy", "Gaia Construct", "Minotaur", "Minos Champion"};
		int[] many = {11, 11, 9, 9, 7, 7, 5, 4};
		for (int i = 0; i < mobs.length; i++) s.mobCounts.put(mobs[i], (long) many[i]);
		s.mobCounts.put("Minos Inquisitor", 1L + RNG.nextInt(3));
		if (RNG.nextInt(3) == 0) s.mobCounts.put("King Minos", 1L);
		s.drops.put("Griffin Feather", 12L + RNG.nextInt(8));
		s.drops.put("Mythos Fragment", 2L);
		s.drops.put(RNG.nextBoolean() ? "Daedalus Stick" : "Chimera I", 1L);
		s.drops.put("Hilt of Revelations", 2L);
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() != null) mc.gui.setScreen(null);
		deal(s, true);
	}

	private static void begin(Card k) {
		card = k;
		startAt = lastFrame = System.currentTimeMillis();
		for (boolean[] b : scratched) java.util.Arrays.fill(b, false);
		dust.clear();
		sounded = -1;
		stamped = false;
		Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.9f, 0.5f);
	}

	// ---------- drawing ----------

	/** Left edge and top of square i, on the card. */
	private static int cellX(int i) {
		return -(3 * CELL_W + 2 * GAP) / 2 + (i % 3) * (CELL_W + GAP);
	}

	private static int cellY(int i) {
		return -H / 2 + 36 + (i / 3) * (CELL_H + GAP);
	}

	static void render(GuiGraphicsExtractor g, Font font) {
		Card k = card;
		if (k == null) return;
		long now = System.currentTimeMillis(), t = now - startAt;
		float dt = Math.max(0, Math.min(0.1f, (now - lastFrame) / 1000f));
		lastFrame = now;
		long done = FLY + 9 * PER, gone = done + STAMP + HOLD;
		if (t > gone + OUT) {
			card = null;
			Card next = queue.pollFirst();
			if (next != null) begin(next);
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		float scale = Math.max(0.5f, Math.min(1.15f, Math.min((h - 24f) / (H + 14), w / 3.6f / W)));
		float x = w - (W / 2f + 12) * scale, y = h / 2f, rot = -2.5f, alpha = 1;
		if (t < FLY) {
			float p = (float) DropCard.easeOutBack(t / (double) FLY, 1.2);
			x += (1 - p) * (W * scale + 40);
			rot = -2.5f - (1 - p) * 14;
		} else if (t > gone) {
			float p = (t - gone) / (float) OUT;
			x += p * p * (W * scale + 50);
			rot -= p * 10;
			alpha = 1 - p * 0.7f;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate((float) Math.toRadians(rot));
		pose.scale(scale, scale);
		paper(g, font, k, alpha);
		int at = t < FLY ? -1 : (int) Math.min(9, (t - FLY) / PER);
		for (int i = 0; i < 9; i++) square(g, font, k.squares().get(i), i, now, at > i, alpha);
		if (at >= 0 && at < 9) scratch(g, at, (t - FLY - at * PER) / (float) PER, dt);
		prize(g, font, k, t - FLY, alpha);
		if (!k.stamp().isEmpty() && t > done) stamp(g, font, k, t - done, alpha);
		for (int i = dust.size() - 1; i >= 0; i--) {
			float[] s = dust.get(i);
			s[0] += s[2] * dt;
			s[1] += s[3] * dt;
			s[3] += 220 * dt;
			s[4] -= dt * 1.6f;
			if (s[4] <= 0) {
				dust.remove(i);
				continue;
			}
			int px = Math.round(s[0]), py = Math.round(s[1]);
			g.fill(px, py, px + 1, py + 1, DropCard.a(i % 3 == 0 ? 0xFFFFFFFF : 0xFFB4BAC8, s[4] * alpha));
		}
		pose.popMatrix();
	}

	/** The ticket: deep blue-green, a Greek key border in gold, holes punched down both sides. */
	private static void paper(GuiGraphicsExtractor g, Font font, Card k, float alpha) {
		int x0 = -W / 2, y0 = -H / 2, x1 = W / 2, y1 = H / 2;
		g.fill(x0 + 3, y0 + 4, x1 + 4, y1 + 4, DropCard.a(0xFF000000, 0.35f * alpha));
		g.fillGradient(x0, y0, x1, y1, DropCard.a(0xFF12483F, alpha), DropCard.a(0xFF0A2430, alpha));
		int gold = DropCard.a(0xFFE9C46A, alpha), dim = DropCard.a(0xFF9A7B34, alpha);
		// perforated sides
		for (int y = y0 + 4; y < y1 - 3; y += 7) {
			g.fill(x0, y, x0 + 2, y + 3, DropCard.a(0xFF05090C, 0.75f * alpha));
			g.fill(x1 - 2, y, x1, y + 3, DropCard.a(0xFF05090C, 0.75f * alpha));
		}
		key(g, x0 + 5, y0 + 4, W - 10, gold, false);
		key(g, x0 + 5, y1 - 9, W - 10, gold, true);
		g.fill(x0 + 4, y0 + 4, x0 + 5, y1 - 4, dim);
		g.fill(x1 - 5, y0 + 4, x1 - 4, y1 - 4, dim);
		DropCard.centred(g, font, "MYTHOS SCRATCH", y0 + 13, 1.15f, DropCard.a(0xFFFFE9A8, alpha));
		DropCard.centred(g, font, (k.test() ? "TEST CARD" : "No. " + String.format(java.util.Locale.ROOT, "%04d", k.serial())) + "  ·  " + k.burrows() + " BURROWS", y0 + 25, 0.6f, DropCard.a(0xFF9FC9BC, alpha));
	}

	/** A band of Greek key pattern, 5 high. */
	private static void key(GuiGraphicsExtractor g, int x, int y, int w, int col, boolean flip) {
		int n = w / 7, pad = (w - n * 7) / 2;
		x += pad;
		for (int i = 0; i < n; i++) {
			int a = x + i * 7;
			int t = flip ? y + 4 : y, b = flip ? y : y + 4, mid = y + 2;
			g.fill(a, t, a + 6, t + 1, col);
			g.fill(a, Math.min(t, b), a + 1, Math.max(t, b) + 1, col);
			g.fill(a + 5, Math.min(t, mid), a + 6, Math.max(t, mid) + 1, col);
			g.fill(a + 2, mid, a + 6, mid + 1, col);
			g.fill(a, b, a + 7, b + 1, col);
		}
	}

	private static void square(GuiGraphicsExtractor g, Font font, Square q, int i, long now, boolean clear, float alpha) {
		int x = cellX(i), y = cellY(i);
		g.fill(x - 1, y - 1, x + CELL_W + 1, y + CELL_H + 1, DropCard.a(0xFF061218, alpha));
		g.fillGradient(x, y, x + CELL_W, y + CELL_H, DropCard.a(0xFFF4EAD0, alpha), DropCard.a(0xFFDCCBA0, alpha));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + CELL_W / 2f, y + 13);
		pose.scale(1.15f, 1.15f);
		g.item(q.icon(), -8, -8);
		pose.popMatrix();
		int ink = 0xFF3A2A12;
		if (!q.count().isEmpty()) text(g, font, q.count(), x + CELL_W - 2, y + 2, 0.6f, DropCard.a(ink, alpha), 1);
		String name = q.name();
		float s = Math.min(0.6f, (CELL_W - 3) / (float) Math.max(1, font.width(name)));
		text(g, font, name, x + CELL_W / 2f, y + 24, s, DropCard.a(ink, alpha), 0);
		if (q.value() > 0) text(g, font, Flips.coins(q.value()), x + CELL_W / 2f, y + 31, 0.6f, DropCard.a(0xFF1E6B34, alpha), 0);
		if (clear) return;
		// what's left of the silver, a row of blocks at a time
		boolean[] off = scratched[i];
		for (int r = 0; r < ROWS; r++) {
			for (int c = 0; c < COLS; ) {
				if (off[r * COLS + c]) {
					c++;
					continue;
				}
				int from = c;
				while (c < COLS && !off[r * COLS + c]) c++;
				int shade = 0xA0 + ((r * 5 + i * 11) % 7) * 4;
				g.fill(x + from * BLOCK, y + r * BLOCK, x + c * BLOCK, Math.min(y + CELL_H, y + (r + 1) * BLOCK), DropCard.a(0xFF000000 | shade << 16 | shade + 5 << 8 | shade + 16, alpha));
			}
		}
		// a glint crossing the silver, and a star stamped on whatever hasn't been touched
		int gx = (int) ((now / 9 + i * 31) % (CELL_W * 4));
		for (int r = 0; r < ROWS; r++) {
			int c = (gx - r * 2) / BLOCK;
			if (gx - r * 2 >= 0 && c < COLS && !off[r * COLS + c]) g.fill(x + c * BLOCK, y + r * BLOCK, x + (c + 1) * BLOCK, Math.min(y + CELL_H, y + (r + 1) * BLOCK), DropCard.a(0xFFFFFFFF, 0.35f * alpha));
		}
		if (!off[(ROWS / 2) * COLS + COLS / 2]) {
			pose.pushMatrix();
			pose.translate(x + CELL_W / 2f, y + CELL_H / 2f);
			int ch = DropCard.a(0xFF7C8496, alpha);
			g.fill(-6, -1, 7, 1, ch);
			g.fill(-1, -6, 1, 7, ch);
			pose.rotate((float) Math.toRadians(45));
			g.fill(-4, -1, 5, 1, ch);
			g.fill(-1, -4, 1, 5, ch);
			pose.popMatrix();
		}
	}

	/** The coin going back and forth over square i (p from 0 to 1), taking the silver with it. */
	private static void scratch(GuiGraphicsExtractor g, int i, float p, float dt) {
		int x = cellX(i), y = cellY(i);
		float rub = Math.min(1, p / 0.86f);
		boolean[] off = scratched[i];
		int gone = 0;
		float cx = 0, cy = 0;
		for (int step = 0; step <= 24; step++) {   // everywhere it has been so far, so a slow frame doesn't leave gaps
			float q = rub * step / 24f;
			double sweep = q * 4.5 * Math.PI;
			cx = x + CELL_W / 2f + (float) Math.cos(sweep) * (CELL_W / 2f - 3);
			cy = y + 2 + q * (CELL_H - 4);
			for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
				float dx = x + c * BLOCK + 1.5f - cx, dy = y + r * BLOCK + 1.5f - cy;
				if (dx * dx + dy * dy * 1.6f < 80 && !off[r * COLS + c]) {
					off[r * COLS + c] = true;
					gone++;
				}
			}
		}
		if (p > 0.86f) java.util.Arrays.fill(off, true);
		for (int n = 0; n < Math.min(6, gone); n++) dust.add(new float[]{cx, cy, (RNG.nextFloat() - 0.5f) * 90, -30 - RNG.nextFloat() * 60, 0.7f + RNG.nextFloat() * 0.4f});
		int beat = i * 4 + (int) (p * 4);
		if (beat != sounded) {
			sounded = beat;
			Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 1.3f + RNG.nextFloat() * 0.5f, 0.28f);
		}
		// the coin
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate((float) Math.toRadians(20 + 25 * Math.cos(rub * 4.5 * Math.PI)));
		pose.scale(1.2f, 1.2f);
		pose.scale(0.25f, 0.25f);
		LootWheel.disc(g, 28, 0xFF6B4A12, 15);
		LootWheel.disc(g, 25, 0xFFF2C14E, 15);
		LootWheel.disc(g, 19, 0xFFB9781C, 18);
		LootWheel.disc(g, 17, 0xFFE3A93A, 18);
		g.fill(-3, -10, 3, 10, 0xFFFFF1B0);
		g.fill(-10, -3, 10, 3, 0xFFFFF1B0);
		pose.popMatrix();
	}

	/** The prize box: counts up as each square is uncovered. */
	private static void prize(GuiGraphicsExtractor g, Font font, Card k, long t, float alpha) {
		int y = H / 2 - 38;
		g.fill(-W / 2 + 12, y, W / 2 - 12, y + 26, DropCard.a(0xFF061218, alpha));
		g.fill(-W / 2 + 13, y + 1, W / 2 - 13, y + 25, DropCard.a(0xFF0E2B33, alpha));
		double sofar = 0;
		int shown = (int) Math.max(0, Math.min(9, t / PER));
		for (int i = 0; i < shown; i++) sofar += k.squares().get(i).value();
		boolean all = shown >= 9;
		if (all) {
			// anything that didn't get a square of its own joins in at the end
			double p = DropCard.easeOutCubic(Math.min(1, (t - 9 * PER) / (double) STAMP));
			sofar += (k.total() - sofar) * p;
			if (!stamped && t - 9 * PER > 60) {
				stamped = true;
				boolean win = k.stamp().startsWith("B");
				Fishing.playAlert(Fishing.soundIndex(win ? "Fanfare" : "Amethyst"));
			}
		}
		DropCard.centred(g, font, "PRIZE", y + 3, 0.55f, DropCard.a(0xFF9FC9BC, alpha));
		DropCard.centred(g, font, Flips.coins(sofar), y + 8, 1.35f, DropCard.a(all ? 0xFFFFD34D : 0xFFF4EAD0, alpha));
		if (all) DropCard.centred(g, font, k.line(), y + 19, 0.5f, DropCard.a(0xFF9FC9BC, alpha));
	}

	/** A rubber stamp slapped on the top corner, clear of the prizes. */
	private static void stamp(GuiGraphicsExtractor g, Font font, Card k, long t, float alpha) {
		if (t < 260) return;
		float p = Math.min(1, (t - 260) / 170f), s = 1.05f + (1 - p) * 2.4f;
		int w = font.width(k.stamp()) / 2 + 5;
		int col = DropCard.a(k.stampColour() == 0xFF8A90A0 ? 0xFF5D6472 : 0xFFC4302B, Math.min(1, p * 1.4f) * 0.92f * alpha);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(W / 2f - w - 1, -H / 2f + 21);
		pose.rotate((float) Math.toRadians(-8));
		pose.scale(s, s);
		g.fill(-w, -8, w, 9, DropCard.a(0xFFF4EAD0, 0.86f * p * alpha));
		g.outline(-w, -8, 2 * w, 17, col);
		g.outline(-w + 1, -7, 2 * w - 2, 15, col);
		// (drawn without a shadow, like ink)
		g.text(font, k.stamp(), -font.width(k.stamp()) / 2, -3, col, false);
		pose.popMatrix();
	}

	/** side: -1 from the left, 0 centred, 1 from the right. */
	private static void text(GuiGraphicsExtractor g, Font font, String s, float x, float y, float scale, int col, int side) {
		float w = font.width(s) * scale;
		g.pose().pushMatrix();
		g.pose().translate(side == 0 ? x - w / 2 : side > 0 ? x - w : x, y);
		g.pose().scale(scale, scale);
		g.text(font, s, 0, 0, col, false);
		g.pose().popMatrix();
	}
}
