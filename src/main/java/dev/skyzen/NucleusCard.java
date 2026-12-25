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
 * gemstone in the Crystal Hollows. You hold the drill: {@link NucleusScreen} puts the card in the middle of the screen and
 * you scratch the seals off with the mouse, the middle one (your best find) last. It can also drill itself, at the side of
 * the screen. Underneath, a meter fills up towards what the run cost you. The loot is what Hypixel just gave you.
 */
public final class NucleusCard {
	static final String[] CHOICES = {"Scratch card", "Slot machine", "Take turns", "Nothing"};

	/**
	 * What came out of a run: item → how many, what the run cost, what the lot is worth, and your record before it.
	 * tell: says it in chat, held back until you've seen it for yourself.
	 */
	record Run(Map<String, Long> items, double cost, double value, double best, double average, long runs, String extra, boolean test, Runnable tell) {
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
	/** Drilling itself: how long before it starts, for each seal, before the last one and for the last one. */
	static final long FLY = 440, PER = 400, PAUSE = 420, LAST = 1100;
	/** Then: the total counting up, how long it stays, and sliding away. */
	static final long COUNT = 550, HOLD = 6500, OUT = 420;
	/** By hand: how much of a seal has to go before the rest falls off, and how long a card waits for you. */
	private static final float ENOUGH = 0.6f, ENOUGH_LAST = 0.75f;
	private static final long PATIENCE = 60_000;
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
	private static long beganAt, lastFrame;
	private static final boolean[][] drilled = new boolean[7][COLS * ROWS];
	/** Which squares of a seal's grid are inside the hexagon. */
	private static final boolean[] INSIDE = new boolean[COLS * ROWS];
	private static final int INSIDE_COUNT;

	static {
		int n = 0;
		for (int i = 0; i < INSIDE.length; i++) {
			INSIDE[i] = inside((i % COLS + 0.5f) * BLOCK - HEX_W / 2, (i / COLS + 0.5f) * BLOCK - HEX_H / 2);
			if (INSIDE[i]) n++;
		}
		INSIDE_COUNT = n;
	}

	/** Chips of crystal: x, y, speed x, speed y, life left, turn, spin, size, colour. */
	private static final List<float[]> chips = new ArrayList<>();
	/** When each seal came off (0: it's still on), when the last one did, and when the card started leaving. */
	private static final long[] openAt = new long[7];
	private static final boolean[] touched = new boolean[7];
	private static long finishedAt, leaveAt;
	private static boolean paid, finished;
	/** You're scratching this one yourself. */
	private static boolean byHand;
	/** You're holding the button down. */
	static boolean grinding;
	/** The seal it's drilling on its own (-1: none), and since when. */
	private static int autoSeal;
	private static long autoFrom;
	/** The tip of the drill on the card, the last time it bit into something, and the last time it hit the locked one. */
	private static float tipX, tipY;
	private static long bitAt, bumpAt, soundAt;
	/** When you first bit into this card, and how long you've been drilling the stone around the crystals (ms). */
	private static long firstBiteAt;
	private static float stoneMs;
	/** Where the card is on screen: it glides to where it should be. */
	private static float atX, atY, atScale, atTurn;
	/** Not while you're being hit. */
	private static long calmAt;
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
		if (Config.get().allOff) {
			r.tell().run();
			return;
		}
		int how = Math.floorMod(Config.get().nucleusShow, CHOICES.length);
		if (how == 2) how = (int) (r.runs() % 2 == 1 ? 0 : 1);
		if (how == 0) deal(r);
		else if (how == 1) SlotMachine.start(r.items(), r.cost(), r.value(), r.test(), r.tell());
		else r.tell().run();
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
		else r.tell().run();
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
		Trophies.tested();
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
		deal(new Run(items, Gamble.runCost(), Gamble.worth(items), 0, 0, 1, "", true, () -> {
		}));
	}

	private static void begin(Card k) {
		card = k;
		beganAt = lastFrame = System.currentTimeMillis();
		for (boolean[] b : drilled) Arrays.fill(b, false);
		Arrays.fill(openAt, 0);
		Arrays.fill(touched, false);
		chips.clear();
		paid = finished = grinding = false;
		finishedAt = leaveAt = bitAt = bumpAt = firstBiteAt = 0;
		stoneMs = 0;
		byHand = Config.get().nucleusByHand;
		autoSeal = -1;
		autoFrom = beganAt + FLY;
		atScale = 0;   // put in place by the first frame
		Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 0.6f);
	}

	/** Every tick: brings the card up for you once nothing else is open and nothing is hitting you. */
	static void tick(Minecraft mc) {
		if (card == null || !byHand || finishedAt > 0 || mc.player == null) return;
		long now = System.currentTimeMillis();
		if (mc.player.hurtTime > 0) calmAt = now + 2500;
		if (mc.gui.screen() instanceof NucleusScreen) return;
		if (now - beganAt > PATIENCE) drillItself();
		else if (mc.gui.screen() == null && now >= calmAt && now - beganAt > 250) mc.gui.setScreen(new NucleusScreen());
	}

	/** The drill does what's left on its own. */
	static void drillItself() {
		grinding = false;
		if (!byHand) return;
		byHand = false;
		autoSeal = -1;
		autoFrom = System.currentTimeMillis() + 300;
	}

	/** The card's screen has closed: slide away if it's all done, else carry on at the side by itself. */
	static void putAway() {
		if (card == null) return;
		if (finishedAt > 0) {
			if (leaveAt == 0) leaveAt = System.currentTimeMillis();
			grinding = false;
		} else drillItself();
	}

	/** Everything's off and counted, so a click can close it. */
	static boolean done() {
		return finishedAt > 0 && System.currentTimeMillis() - finishedAt > COUNT + 600;
	}

	/** What to do next, for the line under the card. */
	static String hint() {
		if (card == null) return "";
		if (finishedAt > 0) return done() ? "Click to put it away" : "";
		if (!byHand) return "";
		if (System.currentTimeMillis() - bumpAt < 1400) return "Not yet! The other six first";
		int left = 0;
		for (int i = 0; i < 6; i++) if (sealed(i)) left++;
		return left == 6 ? "Hold left click and scratch the crystals off" : left > 0 ? left + " to go, then the big one" : "Now the big one...";
	}

	/** Middle of a seal on screen, in GUI pixels (for the in-game tests). */
	static float[] sealAt(int i) {
		return new float[]{atX + x(i) * atScale, atY + y(i) * atScale, atScale};
	}

	static boolean sealed(int i) {
		return openAt[i] == 0;
	}

	/** The middle one can't be touched until the rest are open. */
	private static boolean locked(int i) {
		if (i != 6) return false;
		for (int j = 0; j < 6; j++) if (sealed(j)) return true;
		return false;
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

	/** Is this point (from a seal's middle) on the hexagon? */
	private static boolean inside(float dx, float dy) {
		return Math.abs(dx) <= R * 0.866f && Math.abs(dy) <= R - Math.abs(dx) * 0.577f;
	}

	// ---------- drilling ----------

	/** Grinds away what's within reach of a point on the card. Returns how much went. */
	private static int rub(int i, float px, float py, float reach, float squash) {
		boolean[] off = drilled[i];
		int gone = 0;
		float left = x(i) - HEX_W / 2, top = y(i) - HEX_H / 2;
		for (int r = 0; r < ROWS; r++) {
			float dy = top + (r + 0.5f) * BLOCK - py;
			if (dy * dy * squash >= reach) continue;
			for (int c = 0; c < COLS; c++) {
				float dx = left + (c + 0.5f) * BLOCK - px;
				if (off[r * COLS + c] || dx * dx + dy * dy * squash >= reach) continue;
				off[r * COLS + c] = true;
				if (INSIDE[r * COLS + c]) gone++;
			}
		}
		if (gone > 0) touched[i] = true;
		return gone;
	}

	private static float cleared(int i) {
		int n = 0;
		for (int b = 0; b < INSIDE.length; b++) if (INSIDE[b] && drilled[i][b]) n++;
		return n / (float) INSIDE_COUNT;
	}

	/** A seal falls off. */
	private static void open(int i, long now) {
		if (!sealed(i)) return;
		Arrays.fill(drilled[i], true);
		touched[i] = true;
		openAt[i] = now;
		int n = 0;
		for (int j = 0; j < 7; j++) if (!sealed(j)) n++;
		boolean good = card.finds().get(i).value() >= 1_000_000;
		Fishing.blip(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f + n * 0.09f, good ? 1f : 0.55f);
		for (int c = 0; c < (good ? 26 : 9); c++) chip(x(i), y(i), CRYSTAL_COLOURS[i], good ? 150 : 90);
		if (n == 7) finishedAt = now;
	}

	/** Drilling on its own: one seal after another, back and forth, the middle one slower. */
	private static void auto(long now) {
		if (finishedAt > 0 || now < autoFrom) return;
		if (autoSeal < 0) {
			for (int i = 6; i >= 0; i--) if (sealed(i)) autoSeal = i;
			if (autoSeal == 6) autoFrom += PAUSE;
			if (autoSeal < 0 || now < autoFrom) return;
		}
		int i = autoSeal;
		float p = Math.min(1, (now - autoFrom) / (float) takes(i)), rub = Math.min(1, p / 0.88f);
		double turns = i == 6 ? 6.5 : 4.5;
		int gone = 0;
		for (int step = 0; step <= 40; step++) {   // everywhere it has been so far, so a slow frame doesn't leave gaps
			float q = rub * step / 40f;
			tipX = x(i) + (float) Math.cos(q * turns * Math.PI) * 19;
			tipY = y(i) - HEX_H / 2 + 4 + q * (HEX_H - 8);
			gone += rub(i, tipX, tipY, 74, 1.5f);
		}
		if (gone > 0) bite(gone, i, now, p);
		if (p >= 1) {
			open(i, now);
			autoFrom += takes(i);
			autoSeal = -1;
		}
	}

	/** You, with the mouse (in the card's own units). */
	private static void hand(float mx, float my, long now, float dt) {
		float fromX = tipX, fromY = tipY;
		tipX = mx;
		tipY = my;
		if (!grinding || finishedAt > 0) return;
		int steps = Math.max(1, (int) Math.ceil(Math.hypot(mx - fromX, my - fromY) / 1.5)), gone = 0, on = -1;
		boolean bumped = false;
		for (int s = 0; s <= steps; s++) {   // all the way from where the mouse was, so a quick swipe doesn't skip
			float px = fromX + (mx - fromX) * s / steps, py = fromY + (my - fromY) * s / steps;
			for (int i = 0; i < 7; i++) {
				if (!sealed(i) || Math.abs(px - x(i)) > HEX_W / 2 + 8 || Math.abs(py - y(i)) > HEX_H / 2 + 8) continue;
				if (locked(i)) {
					bumped |= inside(px - x(i), py - y(i));
					continue;
				}
				int n = rub(i, px, py, 60, 1);
				if (n > 0) on = i;
				gone += n;
			}
		}
		if (gone > 0) {
			if (firstBiteAt == 0) firstBiteAt = now;
			bite(gone, on, now, on == 6 ? cleared(6) : 0);
		} else stone(mx, my, now, dt);
		for (int i = 0; i < 7; i++) if (sealed(i) && touched[i] && cleared(i) >= (i == 6 ? ENOUGH_LAST : ENOUGH)) open(i, now);
		if (bumped && gone == 0 && now - bumpAt > 450) {
			bumpAt = now;
			Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.5f, 0.7f);
			for (int n = 0; n < 4; n++) chip(mx, my, 0xFFFFFFFF, 70);
		}
	}

	/** Drilling the rock round the crystals. There's nothing in there. */
	private static void stone(float mx, float my, long now, float dt) {
		if (Math.abs(mx) > W / 2f - 3 || Math.abs(my) > H / 2f - 3) return;
		for (int i = 0; i < 7; i++) if (inside((mx - x(i)) * 0.9f, (my - y(i)) * 0.9f)) return;
		stoneMs += dt * 1000;
		bitAt = now;
		if (RNG.nextInt(3) == 0) chip(mx, my, 0xFF8A84A0, 60);
		if (now - soundAt > 90) {
			soundAt = now;
			Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.4f + RNG.nextFloat() * 0.1f, 0.35f);
		}
		if (stoneMs > 5000) Trophies.unlock("secret_edge");
	}

	/** The drill has bitten into seal i: chips and a noise. */
	private static void bite(int gone, int i, long now, float p) {
		bitAt = now;
		for (int n = 0; n < Math.min(5, gone); n++) chip(tipX, tipY, CRYSTAL_COLOURS[i], 70);
		if (now - soundAt < 62) return;
		soundAt = now;
		Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 0.55f + RNG.nextFloat() * 0.25f + (i == 6 ? p * 0.7f : 0), 0.3f);
	}

	// ---------- drawing ----------

	/** Over the game, at the side: while it drills itself, or waits for you to close whatever is open. */
	static void render(GuiGraphicsExtractor g, Font font) {
		if (card == null || Minecraft.getInstance().gui.screen() instanceof NucleusScreen) return;
		paint(g, font, g.guiWidth(), g.guiHeight(), false, 0, 0);
	}

	/** One frame. big: in the middle of the screen with the mouse on it, else at the side. */
	static void paint(GuiGraphicsExtractor g, Font font, int w, int h, boolean big, double mouseX, double mouseY) {
		Card k = card;
		if (k == null) return;
		long now = System.currentTimeMillis();
		float dt = Math.max(0, Math.min(0.1f, (now - lastFrame) / 1000f));
		lastFrame = now;
		if (finishedAt > 0 && leaveAt == 0 && !big && now - finishedAt > COUNT + HOLD) leaveAt = now;
		if (leaveAt > 0 && now - leaveAt > OUT) {
			card = null;
			Card next = queue.pollFirst();
			if (next != null) begin(next);
			return;
		}
		float side = Math.max(0.5f, Math.min(1.15f, Math.min((h - 16f) / (H + 8), w / 3.5f / W)));
		float toScale = big ? Math.max(0.5f, Math.min((h - 30f) / H, w * 0.7f / W)) : side, toX = big ? w / 2f : w - (W / 2f + 10) * side, toY = big ? (h - 18) / 2f : h / 2f, toTurn = big ? 0 : 1.6f;
		if (atScale == 0) {
			atX = w + W * side;
			atY = h / 2f;
			atScale = side;
			atTurn = 17;
		}
		float alpha = 1;
		if (leaveAt > 0) {
			float p = (now - leaveAt) / (float) OUT;
			toX = w + W * side;
			toTurn = 12;
			alpha = 1 - p * 0.7f;
		}
		float glide = 1 - (float) Math.exp(-dt * 11);
		atX += (toX - atX) * glide;
		atY += (toY - atY) * glide;
		atScale += (toScale - atScale) * glide;
		atTurn += (toTurn - atTurn) * glide;
		if (big && Math.abs(atTurn) < 0.05f && Math.abs(atScale - toScale) < 0.004f) {   // settled: dead straight, so the words are crisp
			atX = toX;
			atY = toY;
			atScale = toScale;
			atTurn = 0;
		}
		if (!byHand) auto(now);
		else if (big) {
			double turn = Math.toRadians(-atTurn), dx = (mouseX - atX) / atScale, dy = (mouseY - atY) / atScale;
			hand((float) (dx * Math.cos(turn) - dy * Math.sin(turn)), (float) (dx * Math.sin(turn) + dy * Math.cos(turn)), now, dt);
		}
		if (card == null) return;

		boolean biting = now - bitAt < 90;
		float x = atX, y = atY;
		if (biting && finishedAt == 0) {   // everything rattles while it drills, more on the last one
			float shake = (locked(6) ? 0.5f : 1.1f) * (big ? 1.2f : 1);
			x += (RNG.nextFloat() - 0.5f) * shake;
			y += (RNG.nextFloat() - 0.5f) * shake;
		}
		long after = finishedAt > 0 ? now - finishedAt : -1;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		if (atTurn != 0) pose.rotate((float) Math.toRadians(atTurn));
		pose.scale(atScale, atScale);
		if (k.jackpot() && after > 0) {
			float in = Math.min(1, after / 300f) * alpha;
			pose.pushMatrix();
			pose.rotate((float) (now % 16_000 / 16_000.0 * Math.PI * 2));
			TrophyCard.tex(g, LootWheel.RAYS, -190, -190, 380, 380, DropCard.a(DropCard.hue(now % 5000 / 5000f), 0.8f * in));
			pose.popMatrix();
			TrophyCard.tex(g, LootWheel.GLOW, -170, -170, 340, 340, DropCard.a(0xFFFFE9A8, 0.4f * in));
		}
		TrophyCard.tex(g, ui("ticket"), -W / 2f, -H / 2f, W, H, DropCard.a(0xFFFFFFFF, alpha));
		header(g, font, k, after, alpha);
		for (int i = 0; i < 7; i++) seal(g, font, k, i, now, alpha);
		if (finishedAt == 0 && (byHand ? big : autoSeal >= 0 && now >= autoFrom)) drill(g, biting);
		meter(g, font, k, now, after, alpha);
		if (!finished && finishedAt > 0) finish(k);
		if (!k.stamp().isEmpty() && after > COUNT) stamp(g, font, k, after - COUNT, alpha);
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

	private static void header(GuiGraphicsExtractor g, Font font, Card k, long after, float alpha) {
		// the stamp goes where the title was
		float title = k.stamp().isEmpty() ? 1 : 1 - Math.max(0, Math.min(1, (after - COUNT) / 90f));
		if (title > 0.02f) DropCard.centred(g, font, "GEODE SCRATCH", -H / 2f + 14, 1.2f, DropCard.a(0xFFF3E8FF, title * alpha));
		DropCard.centred(g, font, byHand && finishedAt == 0 && !(Minecraft.getInstance().gui.screen() instanceof NucleusScreen) && Minecraft.getInstance().gui.screen() != null ? "CLOSE THIS TO SCRATCH IT" : k.run().test() ? "TEST CARD" : "NUCLEUS RUN " + Trackers.num(k.run().runs()), -H / 2f + 30, 0.6f, DropCard.a(0xFFB9A6E8, alpha));
	}

	/** One hexagon: the find, its rim, and whatever's left of the crystal over it. */
	private static void seal(GuiGraphicsExtractor g, Font font, Card k, int i, long now, float alpha) {
		Find f = k.finds().get(i);
		float cx = x(i), cy = y(i);
		boolean clear = !sealed(i);
		TrophyCard.tex(g, ui("hex"), cx - HEX_W / 2, cy - HEX_H / 2, HEX_W, HEX_H, DropCard.a(0xFFFFFFFF, alpha));
		int worth = rim(f);
		var pose = g.pose();
		if (touched[i]) {
			long since = now - openAt[i];
			float pop = !clear ? 1 : 1 + 0.35f * (float) Math.max(0, 1 - since / 260.0);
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
		else crystal(g, i, cx, cy, now, touched[i], alpha);
		// the middle one hums once it's the only one left, and gives a little away if something good is under it
		if (i == 6 && !clear && !locked(6)) {
			float pulse = 0.5f + 0.5f * (float) Math.sin(now / 70.0);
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

	/** The drill, its tip where it's working. It only spins while it bites. */
	private static void drill(GuiGraphicsExtractor g, boolean biting) {
		g.nextStratum();
		float shake = biting ? 1 : 0;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(tipX + (RNG.nextFloat() - 0.5f) * shake, tipY + (RNG.nextFloat() - 0.5f) * shake);
		pose.rotate((float) Math.toRadians(-32 + (biting ? 5 * Math.sin(System.currentTimeMillis() / 45.0) : 0)));
		pose.scale(0.95f, 0.95f);
		int frame = biting || grinding ? (int) (System.currentTimeMillis() / 28 % 4) : 0;
		TrophyCard.tex(g, ui("drill"), -4, -20, 48, 40, frame / 4f, 0, 0.25f, 1, 0xFFFFFFFF);
		pose.popMatrix();
	}

	private static void chip(float x, float y, int col, float speed) {
		double a = RNG.nextDouble() * Math.PI * 2;
		float v = speed * (0.4f + RNG.nextFloat());
		chips.add(new float[]{x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v - speed * 0.6f, 0.6f + RNG.nextFloat() * 0.5f, RNG.nextFloat() * 6, (RNG.nextFloat() - 0.5f) * 16, 0.6f + RNG.nextFloat() * 0.8f, col & 0xFFFFFF});
	}

	/** What's been found so far; anything that didn't get a seal of its own joins in at the end. */
	private static double sofar(Card k, long now, long after) {
		double v = 0;
		for (int i = 0; i < 7; i++) if (!sealed(i)) v += k.finds().get(i).value() * DropCard.easeOutCubic(Math.min(1, (now - openAt[i]) / 260.0));
		if (after > 0) v += (k.run().value() - v) * DropCard.easeOutCubic(Math.min(1, after / (double) COUNT));
		return v;
	}

	/** The meter: what you've found, against what the run cost. */
	private static void meter(GuiGraphicsExtractor g, Font font, Card k, long now, long after, float alpha) {
		Run r = k.run();
		double got = sofar(k, now, after), full = Math.max(1, Math.max(r.cost() * 1.3, got * 1.04));   // only what's been found so far, so it doesn't give the end away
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
		if (after < COUNT * 0.6) return;
		float in = Math.min(1, (after - COUNT * 0.6f) / 250f) * alpha;
		if (r.cost() > 0) DropCard.centred(g, font, r.profit() >= 0 ? Stonks.signed(r.profit()) + " profit" : Flips.coins(-r.profit()) + " short", y + 15, 0.85f, DropCard.a(r.profit() >= 0 ? 0xFF7DFFB0 : 0xFFFF8A8A, in));
		String line = !k.rarest().isEmpty() ? k.rarest() : k.others() > 0 ? "and " + k.others() + " smaller thing" + (k.others() == 1 ? "" : "s") + (r.extra().isEmpty() ? "" : " · " + r.extra()) : r.extra();
		String avg = r.runs() > 1 && !r.test() ? "your average " + Stonks.signed(r.average()) : "";
		if (!line.isEmpty()) DropCard.centred(g, font, line, y + 24.5f, Math.min(0.55f, 138f / font.width(line)), DropCard.a(k.rarest().isEmpty() ? 0xFFB9A6E8 : 0xFFFFD34D, in));
		if (!avg.isEmpty()) DropCard.centred(g, font, avg, y + 30.5f, 0.55f, DropCard.a(0xFFB9A6E8, in));
	}

	private static void finish(Card k) {
		finished = true;
		k.run().tell().run();
		if (!k.run().test()) {
			Trophies.unlock("first_spin");
			if (k.jackpot()) Trophies.unlock("jackpot");
			if (byHand && firstBiteAt > 0) {
				Trophies.unlock("nu_hand");
				if (finishedAt - firstBiteAt < 8000) Trophies.unlock("nu_fast");
			}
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
