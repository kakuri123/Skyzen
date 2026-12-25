package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Nucleus scratch cards. After a Crystal Nucleus run a cracked geode slides in with seven crystal seals, one for each
 * gemstone in the Crystal Hollows, and a drill grinds them off: the smaller things first, your best one in the middle
 * last. Underneath, a meter fills up towards what the run cost you. The loot is what Hypixel just gave you.
 */
public final class NucleusCard {
	static final String[] CHOICES = {"Scratch card", "Slot machine", "Take turns", "Nothing"};

	/** What came out of a run: item → how many, what the run cost, what the lot is worth, and your record before it. */
	record Run(Map<String, Long> items, double cost, double value, double best, double average, long runs, String extra, boolean test) {
		double profit() {
			return value - cost;
		}
	}

	/** What's under a seal. */
	record Find(String id, String name, long count, double value) {
	}

	private record Card(Run run, List<Find> finds, int others, String rarest, boolean jackpot, String stamp, int stampColour) {
	}

	static final int W = 172, H = 250;
	private static final float R = 27, HEX_W = 50, HEX_H = 58, STEP_X = 48.77f, STEP_Y = 42.5f, MID = -17.5f;
	/** Where the seals are, clockwise from the top left, the middle one last; and which crystal each is made of. */
	private static final float[][] AT = {{-0.5f, -1}, {0.5f, -1}, {1, 0}, {0.5f, 1}, {-0.5f, 1}, {-1, 0}, {0, 0}};
	static final String[] CRYSTALS = {"Jade", "Amber", "Topaz", "Sapphire", "Amethyst", "Ruby", "Jasper"};
	private static final int[] CRYSTAL_COLOURS = {0xFF3FE07A, 0xFFFF9D2E, 0xFFFFE23C, 0xFF3FB4FF, 0xFFB05CFF, 0xFFFF3F5E, 0xFFFF5FC0};
	private static final float BLOCK = 2.5f;
	private static final int COLS = Math.round(HEX_W / BLOCK), ROWS = Math.round(HEX_H / BLOCK) + 1;
	static final long FLY = 440, PER = 400, PAUSE = 420, LAST = 1100, COUNT = 550, HOLD = 6500, OUT = 420;
	private static final Random RNG = new Random();

	/** Weights in the loot bundle's drop table (out of 307,212, rolled about 17 times), from the Hypixel SkyBlock wiki. */
	private static final Map<String, Integer> WEIGHTS = new LinkedHashMap<>();
	private static final double ALL_WEIGHTS = 307_212, ROLLS = 17;

	static {
		WEIGHTS.put("FLAWLESS_JASPER_GEM", 5);
		for (String gem : new String[]{"RUBY", "AMETHYST", "JADE", "AMBER", "SAPPHIRE", "TOPAZ"}) WEIGHTS.put("FLAWLESS_" + gem + "_GEM", 15);
		WEIGHTS.put("DIVAN_ALLOY", 17);
		WEIGHTS.put("QUICK_CLAW", 50);
		WEIGHTS.put("RECALL_POTION", 250);
		WEIGHTS.put("WISHING_COMPASS", 500);
		WEIGHTS.put("PRECIOUS_PEARL", 500);
		WEIGHTS.put("CLAW_FOSSIL", 500);
		WEIGHTS.put("GEMSTONE_MIXTURE", 700);
		WEIGHTS.put("ENCHANTMENT_FORTUNE_4", 700);
	}

	private static Card card;
	private static final Deque<Card> queue = new ArrayDeque<>();
	private static long startAt, lastFrame;
	private static final boolean[][] drilled = new boolean[7][COLS * ROWS];
	/** Chips of crystal: x, y, speed x, speed y, life left, turn, spin, size, colour. */
	private static final List<float[]> chips = new ArrayList<>();
	private static final boolean[] opened = new boolean[7];
	private static boolean paid, finished;
	private static int beat;
	/** Real cards this session, and how many were jackpots. */
	static int sessionCards, sessionJackpots;

	private NucleusCard() {
	}

	static boolean busy() {
		return card != null;
	}

	static List<Find> finds() {
		return card == null ? List.of() : card.finds();
	}

	static double total() {
		return card == null ? -1 : card.run().value();
	}

	private static Identifier ui(String name) {
		return Identifier.fromNamespaceAndPath("skyzen", "textures/gui/nucleus/" + name + ".png");
	}

	// ---------- working the card out ----------

	/** A Divan run's loot is in: shows it the way you've picked in the settings. */
	static void reveal(Run r) {
		if (r.items().isEmpty()) return;
		int how = Math.floorMod(Config.get().nucleusShow, CHOICES.length);
		if (how == 2) how = (int) (r.runs() % 2 == 1 ? 0 : 1);
		if (how == 0) deal(r);
		else if (how == 1) SlotMachine.start(r.items(), r.cost(), r.value(), r.test());
	}

	/** The same rule as the slot machine: a big profit, one really valuable thing, or an Alloy. */
	static boolean jackpot(Run r) {
		if (r.profit() >= SlotMachine.JACKPOT_PROFIT || r.items().containsKey("DIVAN_ALLOY")) return true;
		for (Map.Entry<String, Long> e : r.items().entrySet()) if (Prices.price(e.getKey()) * e.getValue() >= SlotMachine.JACKPOT_ITEM) return true;
		return false;
	}

	/** One run in how many has at least one of these, or 0 if we don't know. */
	static long oneIn(String id) {
		Integer w = WEIGHTS.get(id);
		return w == null ? 0 : Math.round(1 / (1 - Math.pow(1 - w / ALL_WEIGHTS, ROLLS)));
	}

	static void deal(Run r) {
		List<Find> all = new ArrayList<>();
		for (Map.Entry<String, Long> e : r.items().entrySet()) {
			boolean unknown = e.getKey().startsWith("?");
			all.add(new Find(unknown ? "" : e.getKey(), unknown ? e.getKey().substring(1) : name(e.getKey()), e.getValue(), unknown ? 0 : Prices.price(e.getKey()) * e.getValue()));
		}
		// what matters most: worth, but something rare never gets left off the card
		all.sort((a, b) -> Double.compare(b.value() + (oneIn(b.id()) > 0 ? 10_000_000 : 0), a.value() + (oneIn(a.id()) > 0 ? 10_000_000 : 0)));
		List<Find> top = new ArrayList<>(all.subList(0, Math.min(7, all.size())));
		int others = all.size() - top.size();
		top.sort((a, b) -> Double.compare(a.value(), b.value()));
		while (top.size() < 7) top.add(0, new Find("", "Just rock", 0, 0));
		String rarest = "";
		long odds = 0;
		for (Find f : all) if (oneIn(f.id()) > odds) {
			odds = oneIn(f.id());
			rarest = f.name() + ": 1 in " + Trackers.num(odds) + " runs";
		}
		boolean jackpot = jackpot(r);
		String stamp = "";
		int col = 0xFFC4302B;
		if (jackpot) stamp = "JACKPOT";
		else if (r.runs() > 1 && r.profit() > r.best() && r.profit() > 0) stamp = "BEST RUN YET";
		else if (r.profit() > 0) stamp = "PAID OFF";
		else if (r.cost() > 0 && r.value() < r.cost() * 0.35) {
			stamp = "ROCK BOTTOM";
			col = 0xFF5D6472;
		}
		if (jackpot || r.profit() > 0) col = 0xFF1E8A4A;
		if (!r.test()) {
			sessionCards++;
			if (jackpot) sessionJackpots++;
		}
		Card k = new Card(r, top, others, rarest, jackpot, stamp, col);
		if (card == null) begin(k);
		else if (queue.size() < 3) queue.addLast(k);
	}

	private static String name(String id) {
		if (id.startsWith("ENCHANTMENT_")) {
			String s = Gamble.pretty(id.substring(12));
			int cut = s.lastIndexOf(' ');
			String[] roman = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
			try {
				return s.substring(0, cut) + " " + roman[Integer.parseInt(s.substring(cut + 1))];
			} catch (RuntimeException e) {
				return s;
			}
		}
		if (id.equals("DIVAN_ALLOY")) return "Divan's Alloy";
		return Gamble.pretty(id).replace(" Gem", "").replace("Pickonimbus", "Pickonimbus 2000");
	}

	private static ItemStack icon(Find f) {
		if (f.count() == 0) return new ItemStack(net.minecraft.world.item.Items.COBBLESTONE);
		if (f.id().startsWith("ENCHANTMENT_") || f.name().matches(".* [IVX]+$")) return new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK);
		return SkyItems.forId(f.id());
	}

	/** /sz nucleus: a made-up run, a jackpot now and then. */
	static void test() {
		Map<String, Long> items = new LinkedHashMap<>();
		for (String gem : CRYSTALS) {
			String g = gem.toUpperCase(Locale.ROOT);
			items.put("FINE_" + g + "_GEM", 1L);
			items.put("FLAWED_" + g + "_GEM", 6L * (1 + RNG.nextInt(9)));
		}
		String[] often = {"DIVAN_FRAGMENT", "PICKONIMBUS", "TREASURITE", "PREHISTORIC_EGG", "OIL_BARREL", "BOB_OMB"}, seldom = {"JADERALD", "GEMSTONE_MIXTURE", "RECALL_POTION", "QUICK_CLAW", "FLAWLESS_JADE_GEM", "DIVAN_ALLOY"};
		for (String id : often) if (RNG.nextInt(2) == 0) items.put(id, id.equals("TREASURITE") ? 5L : 1L);
		if (RNG.nextInt(2) == 0) items.put(seldom[RNG.nextInt(seldom.length)], 1L);
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() != null) mc.gui.setScreen(null);
		deal(new Run(items, Gamble.runCost(), Gamble.worth(items), 0, 0, 1, "", true));
	}

	private static void begin(Card k) {
		card = k;
		startAt = lastFrame = System.currentTimeMillis();
		for (boolean[] b : drilled) Arrays.fill(b, false);
		Arrays.fill(opened, false);
		chips.clear();
		paid = finished = false;
		beat = -1;
		Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 0.6f);
	}

	// ---------- drawing ----------

	/** When the drill starts on seal i, and how long it takes. */
	private static long starts(int i) {
		return FLY + i * PER + (i == 6 ? PAUSE : 0);
	}

	private static long takes(int i) {
		return i == 6 ? LAST : PER;
	}

	private static float x(int i) {
		return AT[i][0] * STEP_X;
	}

	private static float y(int i) {
		return MID + AT[i][1] * STEP_Y;
	}

	private static final long DONE = FLY + 6 * PER + PAUSE + LAST;

	static void render(GuiGraphicsExtractor g, Font font) {
		Card k = card;
		if (k == null) return;
		long now = System.currentTimeMillis(), t = now - startAt;
		float dt = Math.max(0, Math.min(0.1f, (now - lastFrame) / 1000f));
		lastFrame = now;
		long gone = DONE + COUNT + HOLD;
		if (t > gone + OUT) {
			card = null;
			Card next = queue.pollFirst();
			if (next != null) begin(next);
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		float scale = Math.max(0.5f, Math.min(1.15f, Math.min((h - 16f) / (H + 8), w / 3.5f / W)));
		float x = w - (W / 2f + 10) * scale, y = h / 2f, rot = 1.6f, alpha = 1;
		if (t < FLY) {
			float p = (float) DropCard.easeOutBack(t / (double) FLY, 1.2);
			x += (1 - p) * (W * scale + 40);
			rot += (1 - p) * 16;
		} else if (t > gone) {
			float p = (t - gone) / (float) OUT;
			x += p * p * (W * scale + 50);
			rot += p * 10;
			alpha = 1 - p * 0.7f;
		}
		int at = -1;   // which seal the drill is on
		for (int i = 0; i < 7; i++) if (t >= starts(i) && t < starts(i) + takes(i)) at = i;
		if (at >= 0) {   // everything rattles while it drills, more on the last one
			float shake = at == 6 ? 1.1f : 0.5f;
			x += (RNG.nextFloat() - 0.5f) * shake;
			y += (RNG.nextFloat() - 0.5f) * shake;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate((float) Math.toRadians(rot));
		pose.scale(scale, scale);
		if (k.jackpot() && t > DONE) {
			float in = Math.min(1, (t - DONE) / 300f) * alpha;
			pose.pushMatrix();
			pose.rotate((float) (now % 16_000 / 16_000.0 * Math.PI * 2));
			TrophyCard.tex(g, LootWheel.RAYS, -190, -190, 380, 380, DropCard.a(DropCard.hue(now % 5000 / 5000f), 0.8f * in));
			pose.popMatrix();
			TrophyCard.tex(g, LootWheel.GLOW, -170, -170, 340, 340, DropCard.a(0xFFFFE9A8, 0.4f * in));
		}
		TrophyCard.tex(g, ui("ticket"), -W / 2f, -H / 2f, W, H, DropCard.a(0xFFFFFFFF, alpha));
		header(g, font, k, t, alpha);
		for (int i = 0; i < 7; i++) seal(g, font, k, i, now, t, alpha);
		if (at >= 0) drill(g, k, at, (t - starts(at)) / (float) takes(at));
		meter(g, font, k, t, alpha);
		if (!finished && t >= DONE) finish(k);
		if (!k.stamp().isEmpty() && t > DONE + COUNT) stamp(g, font, k, t - DONE - COUNT, alpha);
		g.nextStratum();
		for (int i = chips.size() - 1; i >= 0; i--) {
			float[] c = chips.get(i);
			c[0] += c[2] * dt;
			c[1] += c[3] * dt;
			c[3] += 260 * dt;
			c[4] -= dt * 1.5f;
			c[5] += c[6] * dt;
			if (c[4] <= 0) {
				chips.remove(i);
				continue;
			}
			pose.pushMatrix();
			pose.translate(c[0], c[1]);
			pose.rotate(c[5]);
			pose.scale(c[7], c[7]);
			int col = 0xFF000000 | (int) c[8];
			g.fill(-1, -1, 1, 1, DropCard.a(col, Math.min(1, c[4] * 2) * alpha));
			g.fill(-1, -1, 0, 0, DropCard.a(0xFFFFFFFF, 0.6f * Math.min(1, c[4] * 2) * alpha));
			pose.popMatrix();
		}
		pose.popMatrix();
	}

	private static void header(GuiGraphicsExtractor g, Font font, Card k, long t, float alpha) {
		// the stamp goes where the title was
		float title = k.stamp().isEmpty() ? 1 : 1 - Math.max(0, Math.min(1, (t - DONE - COUNT) / 90f));
		if (title > 0.02f) DropCard.centred(g, font, "GEODE SCRATCH", -H / 2f + 14, 1.2f, DropCard.a(0xFFF3E8FF, title * alpha));
		DropCard.centred(g, font, k.run().test() ? "TEST CARD" : "NUCLEUS RUN " + Trackers.num(k.run().runs()), -H / 2f + 30, 0.6f, DropCard.a(0xFFB9A6E8, alpha));
	}

	/** One hexagon: the find, its rim, and whatever's left of the crystal over it. */
	private static void seal(GuiGraphicsExtractor g, Font font, Card k, int i, long now, long t, float alpha) {
		Find f = k.finds().get(i);
		float cx = x(i), cy = y(i);
		boolean touched = t >= starts(i), clear = t >= starts(i) + takes(i);
		TrophyCard.tex(g, ui("hex"), cx - HEX_W / 2, cy - HEX_H / 2, HEX_W, HEX_H, DropCard.a(0xFFFFFFFF, alpha));
		int worth = rim(f);
		var pose = g.pose();
		if (touched) {
			long since = t - starts(i) - takes(i);
			float pop = since < 0 ? 1 : 1 + 0.35f * (float) Math.max(0, 1 - since / 260.0);
			if (clear && f.value() >= 1_000_000) TrophyCard.tex(g, LootWheel.GLOW, cx - 26, cy - 34, 52, 52, DropCard.a(worth, 0.5f * alpha));
			pose.pushMatrix();
			pose.translate(cx, cy - 9);
			pose.scale(1.25f * pop, 1.25f * pop);
			String gem = SkyItems.bareGem(f.id());
			int which = Arrays.asList(CRYSTALS).indexOf(gem.isEmpty() ? "" : gem.charAt(0) + gem.substring(1).toLowerCase(Locale.ROOT));
			if (which >= 0) {   // no picture from Hypixel: our own cut gem in the right colour, bigger the better it is
				float s = f.id().startsWith("FLAWLESS") ? 0.32f : f.id().startsWith("FINE") ? 0.27f : 0.21f;
				TrophyCard.tex(g, ui("seal"), -HEX_W / 2 * s, -HEX_H / 2 * s, HEX_W * s, HEX_H * s, DropCard.a(CRYSTAL_COLOURS[which], alpha));
				TrophyCard.tex(g, ui("glint"), -HEX_W / 2 * s, -HEX_H / 2 * s, HEX_W * s, HEX_H * s, DropCard.a(0xFFFFFFFF, alpha));
			} else g.item(icon(f), -8, -8);
			pose.popMatrix();
			g.nextStratum();
			if (f.count() > 1) TrophyCard.right(g, font, "×" + Trackers.num(f.count()), cx + 17, cy - 1, 0.6f, DropCard.a(0xFFFFFFFF, alpha));
			List<String> name = DropCard.wrap(font, f.name(), 82);
			for (int l = 0; l < Math.min(2, name.size()); l++) {
				float s = Math.min(0.5f, 40f / Math.max(1, font.width(name.get(l))));
				TrophyCard.mid(g, font, name.get(l), cx, cy + (name.size() > 1 ? 4.6f + l * 5 : 6.4f), s, DropCard.a(f.count() == 0 ? 0xFF8C86A4 : 0xFFEDE6FF, alpha));
			}
			if (f.value() > 0) TrophyCard.mid(g, font, Flips.coins(f.value()), cx, cy + 15.2f, 0.55f, DropCard.a(0xFFFFD34D, alpha));
		}
		if (clear) TrophyCard.tex(g, ui("rim"), cx - 37, cy - 41, 74, 82, DropCard.a(worth, (f.value() >= 1_000_000 ? 0.8f + 0.2f * (float) Math.sin(now / 200.0) : 0.55f) * alpha));
		else crystal(g, i, cx, cy, now, touched, alpha);
		// the middle one hums before it opens, and gives a little away if something good is under it
		if (i == 6 && !clear && t > starts(6) - PAUSE) {
			float pulse = 0.5f + 0.5f * (float) Math.sin((t - starts(6)) / 70.0);
			int col = f.value() >= SlotMachine.JACKPOT_ITEM || k.jackpot() ? DropCard.hue(now % 900 / 900f) : f.value() >= 1_000_000 ? worth : 0xFFFFFFFF;
			TrophyCard.tex(g, ui("rim"), cx - 37, cy - 41, 74, 82, DropCard.a(col, (0.45f + 0.55f * pulse) * alpha));
		}
	}

	private static int rim(Find f) {
		return f.value() >= SlotMachine.JACKPOT_ITEM ? 0xFFFF77FF : f.value() >= 1_000_000 ? 0xFFFFC93C : f.value() >= 100_000 ? 0xFF55D0FF : f.count() == 0 ? 0xFF5B5570 : 0xFF8FA0C8;
	}

	/** The crystal over a hexagon, minus the bits that have been drilled away. */
	private static void crystal(GuiGraphicsExtractor g, int i, float cx, float cy, long now, boolean touched, float alpha) {
		float x0 = cx - HEX_W / 2, y0 = cy - HEX_H / 2;
		int col = DropCard.a(CRYSTAL_COLOURS[i], alpha);
		if (!touched) {
			TrophyCard.tex(g, ui("seal"), x0, y0, HEX_W, HEX_H, col);
			float glint = 0.55f + 0.45f * (float) Math.sin(now / 420.0 + i * 1.7);
			TrophyCard.tex(g, ui("glint"), x0, y0, HEX_W, HEX_H, DropCard.a(0xFFFFFFFF, glint * alpha));
			return;
		}
		boolean[] off = drilled[i];
		for (int r = 0; r < ROWS; r++) {
			float top = r * BLOCK, tall = Math.min(BLOCK, HEX_H - top);
			if (tall <= 0) break;
			for (int c = 0; c < COLS; ) {
				if (off[r * COLS + c]) {
					c++;
					continue;
				}
				int from = c;
				while (c < COLS && !off[r * COLS + c]) c++;
				float wide = (c - from) * BLOCK;
				TrophyCard.tex(g, ui("seal"), x0 + from * BLOCK, y0 + top, wide, tall, from * BLOCK / HEX_W, top / HEX_H, wide / HEX_W, tall / HEX_H, col);
			}
		}
	}

	/** The drill grinding seal i away (p from 0 to 1). */
	private static void drill(GuiGraphicsExtractor g, Card k, int i, float p) {
		float cx = x(i), cy = y(i), rub = Math.min(1, p / 0.88f), px = 0, py = 0;
		double turns = i == 6 ? 6.5 : 4.5;
		boolean[] off = drilled[i];
		int gone = 0;
		for (int step = 0; step <= 40; step++) {   // everywhere it has been so far, so a slow frame doesn't leave gaps
			float q = rub * step / 40f;
			double sweep = q * turns * Math.PI;
			px = cx + (float) Math.cos(sweep) * 19;
			py = cy - HEX_H / 2 + 4 + q * (HEX_H - 8);
			for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
				float dx = cx - HEX_W / 2 + (c + 0.5f) * BLOCK - px, dy = cy - HEX_H / 2 + (r + 0.5f) * BLOCK - py;
				if (dx * dx + dy * dy * 1.5f < 74 && !off[r * COLS + c]) {
					off[r * COLS + c] = true;
					gone++;
				}
			}
		}
		if (p > 0.88f) Arrays.fill(off, true);
		for (int n = 0; n < Math.min(5, gone); n++) chip(px, py, CRYSTAL_COLOURS[i], 70);
		int tick = i * 100 + (int) (p * (i == 6 ? 14 : 6));
		if (tick != beat) {
			beat = tick;
			Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.55f + RNG.nextFloat() * 0.25f + (i == 6 ? p * 0.7f : 0), 0.3f);
		}
		g.nextStratum();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(px + (RNG.nextFloat() - 0.5f), py + (RNG.nextFloat() - 0.5f));
		pose.rotate((float) Math.toRadians(-32 + 6 * Math.cos(rub * turns * Math.PI)));
		pose.scale(0.95f, 0.95f);
		int frame = (int) (System.currentTimeMillis() / 28 % 4);
		TrophyCard.tex(g, ui("drill"), -4, -20, 48, 40, frame / 4f, 0, 0.25f, 1, 0xFFFFFFFF);
		pose.popMatrix();
	}

	private static void chip(float x, float y, int col, float speed) {
		double a = RNG.nextDouble() * Math.PI * 2;
		float v = speed * (0.4f + RNG.nextFloat());
		chips.add(new float[]{x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v - speed * 0.6f, 0.6f + RNG.nextFloat() * 0.5f, RNG.nextFloat() * 6, (RNG.nextFloat() - 0.5f) * 16, 0.6f + RNG.nextFloat() * 0.8f, col & 0xFFFFFF});
	}

	/** What's been found so far; anything that didn't get a seal of its own joins in at the end. */
	private static double sofar(Card k, long t) {
		double v = 0;
		for (int i = 0; i < 7; i++) {
			if (t < starts(i) + takes(i)) continue;
			v += k.finds().get(i).value() * DropCard.easeOutCubic(Math.min(1, (t - starts(i) - takes(i)) / 260.0));
			if (!opened[i]) {
				opened[i] = true;
				boolean good = k.finds().get(i).value() >= 1_000_000;
				Fishing.blip(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f + i * 0.09f, good ? 1f : 0.55f);
				for (int n = 0; n < (good ? 26 : 8); n++) chip(x(i), y(i), CRYSTAL_COLOURS[i], good ? 150 : 90);
			}
		}
		if (t > DONE) v += (k.run().value() - v) * DropCard.easeOutCubic(Math.min(1, (t - DONE) / (double) COUNT));
		return v;
	}

	/** The meter: what you've found, against what the run cost. */
	private static void meter(GuiGraphicsExtractor g, Font font, Card k, long t, float alpha) {
		Run r = k.run();
		double got = sofar(k, t), full = Math.max(1, Math.max(r.cost() * 1.3, got * 1.04));   // only what's been found so far, so it doesn't give the end away
		boolean over = r.cost() > 0 && got >= r.cost();
		if (over && !paid) {
			paid = true;
			Fishing.blip(SoundEvents.NOTE_BLOCK_BELL.value(), 1.6f, 0.8f);
		}
		float top = H / 2f - 63;
		DropCard.centred(g, font, Flips.coins(got), top, 1.5f, DropCard.a(over || r.cost() <= 0 ? 0xFF7DFFB0 : 0xFFFFE9A8, alpha));
		float x0 = -60, wide = 120, y = top + 16;
		TrophyCard.bar(g, x0, y, wide, 5, (float) (got / full), over ? 0xFF3FE07A : 0xFFB98CFF, alpha);
		if (r.cost() > 0) {
			float notch = x0 + wide * (float) (r.cost() / full);
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(notch, y);
			g.fill(-1, -2, 1, 7, DropCard.a(0xFFFFFFFF, alpha));
			pose.popMatrix();
			String s = "run cost " + Flips.coins(r.cost());
			float half = font.width(s) * 0.275f;
			TrophyCard.mid(g, font, s, Math.max(x0 + half, Math.min(-x0 - half, notch)), y + 8, 0.55f, DropCard.a(0xFFB9A6E8, alpha));
		}
		if (t < DONE + COUNT * 0.6) return;
		float in = Math.min(1, (t - DONE - COUNT * 0.6f) / 250f) * alpha;
		if (r.cost() > 0) DropCard.centred(g, font, r.profit() >= 0 ? Stonks.signed(r.profit()) + " profit" : Flips.coins(-r.profit()) + " short", y + 15, 0.85f, DropCard.a(r.profit() >= 0 ? 0xFF7DFFB0 : 0xFFFF8A8A, in));
		String line = !k.rarest().isEmpty() ? k.rarest() : k.others() > 0 ? "and " + k.others() + " smaller thing" + (k.others() == 1 ? "" : "s") + (r.extra().isEmpty() ? "" : " · " + r.extra()) : r.extra();
		String avg = r.runs() > 1 && !r.test() ? "your average " + Stonks.signed(r.average()) : "";
		if (!line.isEmpty()) DropCard.centred(g, font, line, y + 24.5f, Math.min(0.55f, 138f / font.width(line)), DropCard.a(k.rarest().isEmpty() ? 0xFFB9A6E8 : 0xFFFFD34D, in));
		if (!avg.isEmpty()) DropCard.centred(g, font, avg, y + 30.5f, 0.55f, DropCard.a(0xFFB9A6E8, in));
	}

	private static void finish(Card k) {
		finished = true;
		if (!k.run().test()) {
			Trophies.unlock("first_spin");
			if (k.jackpot()) Trophies.unlock("jackpot");
		}
		if (k.jackpot()) for (int i = 0; i < 7; i++) for (int n = 0; n < 14; n++) chip(x(i), y(i), CRYSTAL_COLOURS[i], 260);
		Fishing.playAlert(Fishing.soundIndex(k.jackpot() ? "Fanfare" : k.run().profit() > 0 ? "Level up" : "Soft chime"));
	}

	/** A rubber stamp slapped where the title was. */
	private static void stamp(GuiGraphicsExtractor g, Font font, Card k, long t, float alpha) {
		float p = Math.min(1, t / 170f), s = 1.15f + (1 - p) * 2.4f;
		int half = font.width(k.stamp()) / 2 + 5, col = DropCard.a(k.stampColour(), Math.min(1, p * 1.4f) * 0.95f * alpha);
		g.nextStratum();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0, -H / 2f + 16.8f);
		pose.rotate((float) Math.toRadians(-4));
		pose.scale(s, s);
		g.fill(-half, -8, half, 9, DropCard.a(0xFFF4EAD0, 0.93f * p * alpha));
		g.outline(-half, -8, 2 * half, 17, col);
		g.outline(-half + 1, -7, 2 * half - 2, 15, col);
		g.text(font, k.stamp(), -font.width(k.stamp()) / 2, -3, col, false);
		pose.popMatrix();
	}
}
