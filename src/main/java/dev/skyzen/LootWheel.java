package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dragon loot wheel. When a dragon you helped kill goes down, a roulette wheel spins on screen and stops on what you
 * actually got: your drop is read from the name tags Hypixel floats over your loot (or from what you pick up). Loot takes
 * 10 to 30 seconds to turn up, so until it does the wheel waits, small and slow, in the corner; it never guesses.
 * The wheel is only for show; the drop was already decided by Hypixel.
 */
public final class LootWheel {
	public static final String[] POSITIONS = {"Middle", "Top", "Left side", "Right side"};
	/** How long a spin takes: the least time it spins freely, the slow-down (shortest, longest) and how long the result stays up. */
	public static final String[] SPEEDS = {"Quick", "Normal", "Long"};
	private static final long[] MIN_SPIN = {500, 1000, 2500}, SLOW_MIN = {1100, 2000, 3600}, SLOW_MAX = {1900, 3800, 6000}, SHOW = {4500, 6000, 8000};
	static final String[] TYPES = {"Superior", "Strong", "Wise", "Unstable", "Young", "Old", "Protector"};

	// segment kinds
	/** RARE is a drop that isn't on the wheel: it lands on one of the rare drops' slots and shows what it really is. */
	static final int CHEST = 0, HELM = 1, LEGS = 2, BOOTS = 3, AOTD = 4, PET = 5, FRAGS = 6, RARE = 7,
			CLAW = 8, HORN = 9, SCALE = 10, DYE = 11, SCROLL = 12;
	private static final int[] WHEEL = {CHEST, FRAGS, HELM, CLAW, FRAGS, AOTD, HORN, FRAGS, PET, SCALE, FRAGS, LEGS, DYE, FRAGS, BOOTS, SCROLL};
	private static final double SEG = 360.0 / WHEEL.length;
	/** Wheel parts are drawn this many times finer than a GUI pixel (fill only takes whole numbers). */
	private static final int Q = 4;
	private static final int R = 64;

	/** What you got. tier: 0 meh, 1 good, 2 jackpot. */
	record Result(int kind, String name, String id, int weight, int tier, int priority) {
	}

	/** A bit of confetti: where it starts, how fast it goes, how long it lasts. */
	private record Spark(double ox, double oy, double vx, double vy, double life, int color, int w, int h) {
	}

	private static final Pattern DOWN = Pattern.compile("^\\s*([A-Z]+) DRAGON DOWN!\\s*$");
	private static final Pattern FIRST = Pattern.compile("^\\s*1st Damager - .+ - ([\\d,.]+)\\s*$");
	private static final Pattern YOURS = Pattern.compile("^\\s*Your Damage: ([\\d,.]+)(?: \\(NEW RECORD!\\))? \\(Position #(\\d+)\\)\\s*$");
	private static final Pattern ARMOR = Pattern.compile("^(Superior|Strong|Wise|Unstable|Young|Old|Protector|Holy) Dragon (Helmet|Chestplate|Leggings|Boots)$");
	private static final Pattern ARMOR_ID = Pattern.compile("^(SUPERIOR|STRONG|WISE|UNSTABLE|YOUNG|OLD|PROTECTOR|HOLY)_DRAGON_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)$");
	private static final Pattern DRAGON_ID = Pattern.compile("^(SUPERIOR|STRONG|WISE|UNSTABLE|YOUNG|OLD|PROTECTOR|HOLY)_(?:DRAGON_|FRAGMENT)");
	/** A dropped pet is level 1 ("[Lvl 1] Ender Dragon"): someone's levelled pet walking past isn't loot. */
	private static final Pattern PET_NAME = Pattern.compile("^(?:\\[Lvl 1] )?Ender Dragon$");
	private static final Random RNG = new Random();

	// the fight that just ended
	private static String downType = "";
	private static long downAt;
	private static double firstDamage;
	private static final Set<UUID> old = new HashSet<>();
	/** When fragments from this kill were first seen (on the ground or picked up): the rest of the loot comes with them. */
	static long fragsSeenAt;
	/** Until when new loot on the ground is hidden, and the entities hidden right now (items and their name tags). */
	static long hideUntil;
	static final Set<Integer> hiddenIds = new HashSet<>();
	private static int hideTicks;

	// the wheel
	static int phase;            // 0 hidden, 1 spinning, 2 slowing down, 3 stopped
	static String type = "";
	static boolean test;
	static double weight = -1;
	static int place, eyes;
	/** After landing on Fragments: keep looking until then, and spin again if the real drop turns up. */
	private static long lateUntil;
	/** This spin is a second go because the drop turned up late. */
	static boolean late;
	static double angle, omega;
	private static long startAt, lastFrame, minStopAt, giveUpAt;
	/** Nothing seen after this long: shrink into the corner and wait there. */
	static final long WAIT_AFTER = 4500;
	/** The next egg comes about a minute after a dragon dies; loot you haven't seen by then isn't coming. */
	static final long GIVE_UP = 65_000;
	/** When the wheel last got a push (it spins fast from there), and how far into its small waiting shape it is (0 to 1). */
	private static long spinAt;
	static double idle;
	/** Dragon armour turned in at the altar gives fragments too: gains right after that aren't loot. */
	private static long sacrificeAt;
	private static Object killLevel;
	/** When the dragon died: loot has to have turned up after that (give or take a couple of seconds). */
	private static long killAt;
	static Result pending, result;
	static int target = -1;
	private static double stopFrom, stopDelta;
	private static long stopStart, stopDur, stoppedAt, hideAt;
	private static int lastSeg = -1, scanTicks;
	private static long kickAt, lastClickAt;
	private static final List<Spark> sparks = new ArrayList<>();

	private LootWheel() {
	}

	// ---------- spotting a kill ----------

	/** Every chat message, without colours. Called after Gamble has seen it (so it knows your eyes). */
	static void onChat(String clean) {
		if (!Config.get().wheelEnabled) return;
		String t = clean.strip();
		long now = System.currentTimeMillis();
		if (t.startsWith("SACRIFICE!") || t.startsWith("BONUS LOOT!")) {
			sacrificeAt = now;
			return;
		}
		Matcher m = DOWN.matcher(t);
		if (m.matches()) {
			downType = cap(m.group(1));
			downAt = now;
			firstDamage = 0;
			fragsSeenAt = 0;
			snapshotStands();
			hiddenIds.clear();
			hideUntil = now + 120_000;
			return;
		}
		if (downType.isEmpty() || now - downAt > 10_000) return;
		m = FIRST.matcher(t);
		if (m.matches()) {
			firstDamage = number(m.group(1));
			return;
		}
		m = YOURS.matcher(t);
		if (m.matches()) {
			double dmg = number(m.group(1));
			int pos = Integer.parseInt(m.group(2));
			int e = Gamble.eyesFor(downAt);
			String ty = downType;
			downType = "";
			if (dmg <= 0 && e == 0) return;   // you weren't in this one
			double ratio = firstDamage > 0 ? Math.min(1, dmg / firstDamage) : (pos == 1 ? 1 : 0);
			double w = placeWeight(dmg <= 0 ? -1 : pos) + 100 * (e + ratio);
			start(ty, w, pos, e, null);
		}
	}

	/** Hypixel's loot weight for your damage position (from SkyHanni's dragon tracker). */
	static int placeWeight(int place) {
		return switch (place) {
			case -1 -> 10;
			case 1 -> 200;
			case 2 -> 175;
			case 3 -> 150;
			case 4 -> 125;
			case 5 -> 110;
			case 6, 7, 8 -> 100;
			case 9, 10 -> 90;
			case 11, 12 -> 80;
			default -> 70;
		};
	}

	/**
	 * Things that were already lying around for a while before the kill (old loot from an earlier dragon) don't count.
	 * Anything that turned up in the last few seconds does, in case your loot appeared just before the chat message.
	 */
	private static void snapshotStands() {
		old.clear();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		var box = mc.player.getBoundingBox().inflate(200);
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, box)) if (s.tickCount > 100) old.add(s.getUUID());
		for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, box)) if (e.tickCount > 100) old.add(e.getUUID());
	}

	/** Starts the wheel. forced: the result for a test spin (null = wait for the real loot). */
	static void start(String dragon, double w, int pos, int e, Result forced) {
		long now = System.currentTimeMillis();
		type = dragon;
		weight = w;
		place = pos;
		eyes = e;
		test = forced != null;
		killAt = test ? now : (downAt > 0 && now - downAt < 20_000 ? downAt : now);
		phase = 1;
		startAt = lastFrame = spinAt = now;
		idle = 0;
		killLevel = Minecraft.getInstance().level;
		omega = 720;
		angle = RNG.nextDouble() * 360;
		pending = forced;
		result = null;
		realStack = null;
		target = -1;
		lastSeg = -1;
		scanTicks = 0;
		lateUntil = 0;
		late = false;
		sparks.clear();
		hideAt = Long.MAX_VALUE / 4;
		int sp = speed();
		minStopAt = now + (test ? MIN_SPIN[sp] + RNG.nextInt(700) : MIN_SPIN[sp]);
		giveUpAt = killAt + GIVE_UP;
	}

	/** Every client tick. */
	static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		boolean waiting = phase == 1 && !test;   // keep looking until it starts slowing down: a better drop can still turn up
		boolean watchingLate = phase != 1 && now < lateUntil;   // landed on Fragments: keep an eye out for a while
		if ((waiting || watchingLate) && ++scanTicks % 5 == 0) scan(mc);
		if (now < hideUntil && Config.get().hideDragonLoot && ++hideTicks % 4 == 0) hideScan(mc);
		else if (now >= hideUntil && !hiddenIds.isEmpty()) hiddenIds.clear();
		if (phase != 1) return;
		// fragments drop together with the rest of your loot: a few seconds after them with nothing else, it's fragments
		if (pending == null && !test && fragsSeenAt > 0 && now - fragsSeenAt >= 4000) spotted(frags(), null, now);
		// no loot at all by the time the next egg is up, or you left: put the wheel away without making something up
		if (pending == null && !test && (now >= giveUpAt || mc.level != killLevel)) hideAt = Math.min(hideAt, now);
		if (pending != null && now >= minStopAt) beginStop(pending, now);
	}

	/**
	 * Looks for your loot: items that turned up on the ground since the dragon died. An item's SkyBlock ID says what it
	 * is; if it has none, the name tag Hypixel floats right over it does. A name tag on its own (another player's Ender
	 * Dragon pet walking past, an NPC, a hologram) never counts: there has to be a dropped item under it.
	 */
	private static void scan(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		var box = mc.player.getBoundingBox().inflate(200);
		long newTicks = (System.currentTimeMillis() - killAt) / 50 + 60;   // spawned since the kill, with 3 s to spare
		List<ArmorStand> tags = new ArrayList<>();
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, box))
			if (!old.contains(s.getUUID()) && s.getCustomName() != null && s.tickCount <= newTicks) tags.add(s);
		List<ItemEntity> items = new ArrayList<>();
		for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, box))
			if (!old.contains(e.getUUID()) && e.tickCount <= newTicks) items.add(e);
		Result best = null;
		ItemStack bestStack = null;
		for (ItemEntity e : items) {
			ItemStack st = e.getItem();
			String id = Prices.key(st);
			ArmorStand tag = tagOver(tags, e);
			if (isFrag(id, st, tag)) {
				if (id.isEmpty() || mine(id)) sawFrags();
				continue;
			}
			Result r = read(id, st, tag);
			if (r != null && mine(r.id()) && (best == null || r.priority() > best.priority())) {
				best = r;
				bestStack = id.isEmpty() ? null : st.copy();
			}
		}
		// a loot name tag without its item: tags load from further away, and they bounce about. Only an Ender Dragon has to
		// have loot by it, since that could be somebody's pet walking past.
		if (best == null) {
			for (ArmorStand s : tags) {
				Component n = s.getCustomName();
				if (fragName(n)) {
					if (mine(Drops.snake(Stonks.clean(n.getString()).replaceAll("^\\d+x ", "")))) sawFrags();
					continue;
				}
				Result r = fromName(n);
				if (r == null || !mine(r.id()) || r.kind() == PET && !nearLoot(s, items)) continue;
				if (best == null || r.priority() > best.priority()) best = r;
			}
		}
		if (best != null) found(best, bestStack);
	}

	/**
	 * Armour and fragments have to be this dragon's own: anything else is left over from another fight, a sacrifice or
	 * something you crafted. The Protector dragon drops Holy Dragon loot.
	 */
	static boolean mine(String id) {
		Matcher m = DRAGON_ID.matcher(id);
		if (!m.find() || type.isEmpty()) return true;
		String t = type.toUpperCase(Locale.ROOT);
		return m.group(1).equals(t) || lootType().equals(m.group(1));
	}

	/** Whose loot this dragon drops, as in item IDs. */
	static String lootType() {
		String t = type.toUpperCase(Locale.ROOT);
		return t.equals("PROTECTOR") ? "HOLY" : t;
	}

	/** What a dropped item is: its SkyBlock ID, else its own name, else the tag floating over it. */
	static Result read(String id, ItemStack st, ArmorStand tag) {
		Result r = id.isEmpty() ? null : fromId(id);
		if (r == null) r = fromName(st.getHoverName());
		if (r == null && tag != null) r = fromName(tag.getCustomName());
		if (r == null && !id.isEmpty() && !filler(id) && tag != null) r = unknown(id, st);
		return r;
	}

	private static boolean isFrag(String id, ItemStack st, ArmorStand tag) {
		return id.endsWith("_FRAGMENT") || fragName(st.getHoverName()) || (id.isEmpty() && tag != null && fragName(tag.getCustomName()));
	}

	static boolean fragName(Component c) {
		return c != null && Stonks.clean(c.getString()).contains("Dragon Fragment");
	}

	private static void sawFrags() {
		if (fragsSeenAt == 0) fragsSeenAt = System.currentTimeMillis();
	}

	private static boolean nearLoot(ArmorStand s, List<ItemEntity> items) {
		for (ItemEntity e : items) if (Math.abs(s.getX() - e.getX()) < 6 && Math.abs(s.getZ() - e.getZ()) < 6 && Math.abs(s.getY() - e.getY()) < 6) return true;
		return false;
	}

	/**
	 * Hides loot on the ground until you pick it up, so the wheel gets to tell you: every item that turned up since
	 * the dragon died, and the name tags floating over them.
	 */
	private static void hideScan(Minecraft mc) {
		if (mc.player == null || mc.level == null || downAt == 0) return;
		var box = mc.player.getBoundingBox().inflate(200);
		long newTicks = (System.currentTimeMillis() - downAt) / 50 + 60;
		List<ItemEntity> items = new ArrayList<>();
		for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, box)) {
			if (old.contains(e.getUUID()) || e.tickCount > newTicks) continue;
			items.add(e);
			hiddenIds.add(e.getId());
		}
		if (items.isEmpty()) return;
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, box)) {
			if (old.contains(s.getUUID()) || s.getCustomName() == null || s.tickCount > newTicks || Routes.isMarker(s.getId())) continue;
			boolean lootName = fromName(s.getCustomName()) != null || fragName(s.getCustomName());
			for (ItemEntity e : items) {
				double dx = Math.abs(s.getX() - e.getX()), dz = Math.abs(s.getZ() - e.getZ()), dy = s.getY() - e.getY();
				boolean over = dx < 2.5 && dz < 2.5 && dy > -1 && dy < 4;
				boolean drifted = lootName && dx < 6 && dz < 6 && Math.abs(dy) < 6;
				if (over || drifted) {
					hiddenIds.add(s.getId());
					break;
				}
			}
		}
	}

	/** True for loot (or its name tag) that's hidden until you pick it up. */
	public static boolean hidden(net.minecraft.world.entity.Entity e) {
		return !hiddenIds.isEmpty() && System.currentTimeMillis() < hideUntil && Config.get().hideDragonLoot && !SkyzenClient.off() && hiddenIds.contains(e.getId());
	}

	static int speed() {
		return Math.floorMod(Config.get().wheelSpeed, SPEEDS.length);
	}

	/** Fragments and pearls are what everyone gets; they're not "the drop". */
	private static boolean filler(String id) {
		return id.endsWith("_FRAGMENT") || id.equals("ENDER_PEARL") || id.equals("ENCHANTED_ENDER_PEARL");
	}

	/** The loot name tag just above this item (Hypixel floats one over each of your drops), or null. */
	private static ArmorStand tagOver(List<ArmorStand> tags, ItemEntity e) {
		for (ArmorStand s : tags)
			if (Math.abs(s.getX() - e.getX()) < 2 && Math.abs(s.getZ() - e.getZ()) < 2 && s.getY() - e.getY() > -1 && s.getY() - e.getY() < 3.5) return s;
		return null;
	}

	/** A drop Skyzen doesn't have on the wheel: it lands on ??? and shows its name. */
	private static Result unknown(String id, ItemStack st) {
		double v = Prices.price(id);
		String name = Stonks.clean(st.getHoverName().getString()).strip();
		return new Result(RARE, name.isEmpty() ? id : name, id, 0, v >= 20_000_000 ? 2 : v >= 1_000_000 ? 1 : 0, 40);
	}

	/**
	 * Your drop was spotted: stop on it. If the wheel already settled on Fragments and the real drop shows up after
	 * all (you picked it up), the wheel just glides round to the right slice; it doesn't spin again.
	 */
	private static void found(Result r, ItemStack stack) {
		long now = System.currentTimeMillis();
		if (phase == 1) {
			// still spinning freely: take it, or swap to it if it's better than what we had
			if (pending == null || r.priority() > pending.priority()) spotted(r, stack, now);
		} else if (now < lateUntil && r.kind() != FRAGS) correct(r, stack, now);
	}

	/** Your drop is known: a wheel that was waiting in the corner comes back and gets a proper spin first. */
	private static void spotted(Result r, ItemStack stack, long now) {
		if (pending == null && now - spinAt > WAIT_AFTER) {
			spinAt = now;
			minStopAt = now + Math.max(900, MIN_SPIN[speed()]);
		}
		pending = r;
		realStack = stack;
	}

	/** Glides the wheel from Fragments onto the real drop, without another spin. */
	static void correct(Result r, ItemStack stack, long now) {
		lateUntil = 0;
		late = true;
		result = r;
		realStack = stack;
		resultIconFor = null;
		int want = r.kind();
		double best = Double.MAX_VALUE;
		for (int i = 0; i < WHEEL.length; i++) {
			if (WHEEL[i] != want && !(want == RARE && rareSlot(WHEEL[i]))) continue;
			double delta = mod(-(i * SEG + SEG / 2) - angle, 360);
			if (delta < best) {
				best = delta;
				target = i;
			}
		}
		stopFrom = angle;
		stopDelta = best;
		stopDur = 900;
		stopStart = now;
		phase = 2;
		hideAt = Long.MAX_VALUE / 4;
		sparks.clear();
	}

	/** An item you picked up (or that went into your sacks): a backup in case nothing was seen on the ground. */
	static void onGain(String id) {
		if (test || !mine(id) || System.currentTimeMillis() - sacrificeAt < 4000) return;
		boolean waiting = phase == 1;
		boolean watchingLate = phase != 1 && System.currentTimeMillis() < lateUntil;
		if (!waiting && !watchingLate) return;
		if (id.endsWith("_FRAGMENT")) {
			if (waiting) sawFrags();
			return;
		}
		Result r = fromId(id);
		if (r == null) return;
		ItemStack stack = null;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			var inv = mc.player.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				if (id.equals(Prices.key(st))) {
					stack = st.copy();
					break;
				}
			}
		}
		found(r, stack);
	}

	// ---------- what the drop is ----------

	static Result fromName(Component name) {
		String s = Stonks.clean(name.getString()).strip().replaceAll(" x\\d+$", "").replaceAll("^\\d+x ", "");
		Matcher m = ARMOR.matcher(s);
		if (m.matches()) return armor(m.group(1), m.group(2));
		if (s.equals("Aspect of the Dragons")) return aotd();
		if (PET_NAME.matcher(s).matches()) return pet(petRarity(name));
		return switch (s) {
			case "Dragon Claw" -> new Result(CLAW, "Dragon Claw", "DRAGON_CLAW", 451, 2, 89);
			case "Dragon Horn" -> new Result(HORN, "Dragon Horn", "DRAGON_HORN", 452, 2, 90);
			case "Dragon Scale" -> new Result(SCALE, "Dragon Scale", "DRAGON_SCALE", 295, 1, 77);
			case "Pearlescent Dye" -> new Result(DYE, "Pearlescent Dye", "DYE_PEARLESCENT", 0, 2, 100);
			case "Travel Scroll to Dragon's Nest" -> new Result(SCROLL, "Travel Scroll to Dragon's Nest", "DRAGON_NEST_TRAVEL_SCROLL", 250, 0, 50);
			default -> null;
		};
	}

	static Result fromId(String id) {
		Matcher m = ARMOR_ID.matcher(id);
		if (m.matches()) return armor(cap(m.group(1)), cap(m.group(2)));
		return switch (id) {
			case "ASPECT_OF_THE_DRAGON" -> aotd();
			case "LVL_1_LEGENDARY_ENDER_DRAGON", "ENDER_DRAGON;4" -> pet("Legendary");
			case "LVL_1_EPIC_ENDER_DRAGON", "ENDER_DRAGON;3" -> pet("Epic");
			case "DRAGON_CLAW" -> new Result(CLAW, "Dragon Claw", id, 451, 2, 89);
			case "DRAGON_HORN" -> new Result(HORN, "Dragon Horn", id, 452, 2, 90);
			case "DRAGON_SCALE" -> new Result(SCALE, "Dragon Scale", id, 295, 1, 77);
			case "DYE_PEARLESCENT" -> new Result(DYE, "Pearlescent Dye", id, 0, 2, 100);
			case "DRAGON_NEST_TRAVEL_SCROLL" -> new Result(SCROLL, "Travel Scroll to Dragon's Nest", id, 250, 0, 50);
			default -> null;
		};
	}

	private static Result armor(String dragon, String piece) {
		int kind = switch (piece) {
			case "Chestplate" -> CHEST;
			case "Helmet" -> HELM;
			case "Leggings" -> LEGS;
			default -> BOOTS;
		};
		int[] weights = {410, 295, 360, 290};
		int[] prio = {80, 78, 79, 76};
		String id = dragon.toUpperCase(Locale.ROOT) + "_DRAGON_" + piece.toUpperCase(Locale.ROOT);
		return new Result(kind, dragon + " Dragon " + piece, id, weights[kind], dragon.equals("Superior") ? 2 : 1, prio[kind]);
	}

	private static Result aotd() {
		return new Result(AOTD, "Aspect of the Dragons", "ASPECT_OF_THE_DRAGON", 450, 2, 87);
	}

	private static Result pet(String rarity) {
		String id = rarity == null ? "" : "LVL_1_" + rarity.toUpperCase(Locale.ROOT) + "_ENDER_DRAGON";
		return new Result(PET, "Ender Dragon Pet" + (rarity == null ? "" : " (" + rarity + ")"), id, 450, 2, 88);
	}

	private static Result frags() {
		return new Result(FRAGS, (type.isEmpty() ? "Dragon" : cap(lootType()) + " Dragon") + " Fragments", lootType() + "_FRAGMENT", 0, 0, 0);
	}

	/** Legendary (gold name) or Epic (purple name), from the name tag's colour. */
	private static String petRarity(Component name) {
		String raw = name.getString();
		if (raw.contains("§6")) return "Legendary";
		if (raw.contains("§5")) return "Epic";
		int col = colour(name, 0);
		if (col == 0xFFAA00) return "Legendary";
		if (col == 0xAA00AA) return "Epic";
		return null;
	}

	private static int colour(Component c, int depth) {
		if (c == null || depth > 4) return -1;
		TextColor tc = c.getStyle().getColor();
		if (tc != null) return tc.getValue();
		for (Component sib : c.getSiblings()) {
			int v = colour(sib, depth + 1);
			if (v >= 0) return v;
		}
		return -1;
	}

	// ---------- spinning ----------

	/** Picks where to stop and slows the wheel down onto it. */
	private static void beginStop(Result r, long now) {
		result = r;
		if (!test && (r.kind() == PET || rareSlot(r.kind()))) Trophies.unlock("wheel_rare");
		int want = r.kind();
		double best = Double.MAX_VALUE;
		double offset = (RNG.nextDouble() - 0.5) * 0.7 * SEG;
		double speed = Math.max(120, omega);
		int sp = speed();
		double minDelta = speed * (SLOW_MIN[sp] / 1000.0) / 4;    // ease-out quart starts at 4 x (distance / time)
		for (int i = 0; i < WHEEL.length; i++) {
			if (WHEEL[i] != want && !(want == RARE && rareSlot(WHEEL[i]))) continue;
			double under = i * SEG + SEG / 2 + offset;           // wheel angle that should end up under the pointer
			double delta = mod(-under - angle, 360);
			while (delta < minDelta) delta += 360;
			if (delta < best) {
				best = delta;
				target = i;
			}
		}
		stopFrom = angle;
		stopDelta = best;
		stopDur = (long) Math.max(SLOW_MIN[sp], Math.min(SLOW_MAX[sp], 4 * best / speed * 1000));
		stopStart = now;
		phase = 2;
	}

	private static void landed(long now) {
		phase = 3;
		stoppedAt = now;
		if (!test && result != null) log(result);
		hideAt = now + SHOW[speed()];
		if (!test && result != null && result.kind() == FRAGS) lateUntil = Math.max(now + 20_000, killAt + 90_000);
		int tier = result == null ? 0 : result.tier();
		int c = accent(WHEEL[Math.max(0, target)]);
		int[] palette = {0xFFFFD34D, 0xFFFFFFFF, c, lighten(c, 0.4f), 0xFFFF8A1E};
		int n = tier == 2 ? 60 : tier == 1 ? 26 : 0;
		for (int i = 0; i < n; i++) confetti(0, -R - 12, -90 + (RNG.nextDouble() - 0.5) * 140, palette);
		if (tier == 2) for (int i = 0; i < 16; i++) {   // and from both ends of the card
			confetti(-60, R + 24, -160 + RNG.nextDouble() * 60, palette);
			confetti(60, R + 24, -80 + RNG.nextDouble() * 60, palette);
		}
		if (tier == 2) Fishing.playAlert(Fishing.soundIndex("Fanfare"));
		else if (tier == 1) Fishing.playAlert(Fishing.soundIndex("Level up"));
		else Fishing.playAlert(Fishing.soundIndex("Soft chime"));
	}

	/** Notes the fight in /sz dragons (a correction replaces the Fragments it first landed on). */
	static void log(Result r) {
		Config c = Config.get();
		Config.DragonFight last = c.dragonLog.isEmpty() ? null : c.dragonLog.get(c.dragonLog.size() - 1);
		if (last != null && last.at == killAt) {
			c.dragonDrops.merge(last.drop, -1, Integer::sum);
			c.dragonDrops.remove(last.drop, 0);
		} else {
			last = new Config.DragonFight();
			last.at = killAt;
			c.dragonLog.add(last);
			while (c.dragonLog.size() > 50) c.dragonLog.remove(0);
		}
		last.type = type;
		last.drop = r.name();
		last.place = place;
		last.eyes = eyes;
		last.weight = weight;
		last.value = r.id().isEmpty() ? 0 : Prices.price(r.id());
		c.dragonDrops.merge(r.name(), 1, Integer::sum);
		Config.save();
	}

	/** /sz dragons */
	static void showLog(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource src) {
		Config c = Config.get();
		if (c.dragonLog.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No dragon fights logged yet. The loot wheel logs each one you're in.").withStyle(net.minecraft.ChatFormatting.GOLD));
			return;
		}
		int total = 0;
		for (int n : c.dragonDrops.values()) total += n;
		src.sendFeedback(Component.literal("[SZ] Dragon fights: " + total + " logged").withStyle(net.minecraft.ChatFormatting.GOLD));
		StringBuilder drops = new StringBuilder();
		c.dragonDrops.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
				.forEach(e -> drops.append(drops.length() == 0 ? "" : " · ").append(e.getKey().replace(" Dragon Fragments", " frags")).append(" ×").append(e.getValue()));
		src.sendFeedback(Component.literal("  " + drops).withStyle(net.minecraft.ChatFormatting.YELLOW));
		long now = System.currentTimeMillis();
		for (int i = c.dragonLog.size() - 1; i >= Math.max(0, c.dragonLog.size() - 8); i--) {
			Config.DragonFight f = c.dragonLog.get(i);
			String line = "  " + Skills.duration(now - f.at) + " ago · " + f.type + (f.place > 0 ? " · #" + f.place : "") + (f.eyes > 0 ? " · " + f.eyes + " eye" + (f.eyes == 1 ? "" : "s") : "")
					+ (f.weight >= 0 ? " · weight " + Math.round(f.weight) : "") + " → " + f.drop + (f.value > 0 ? " (" + Flips.coins(f.value) + ")" : "");
			src.sendFeedback(Component.literal(line).withStyle(net.minecraft.ChatFormatting.GRAY));
		}
	}

	private static void confetti(double x, double y, double deg, int[] palette) {
		double rad = Math.toRadians(deg), sp = 70 + RNG.nextDouble() * 90;
		boolean wide = RNG.nextBoolean();
		sparks.add(new Spark(x, y, Math.cos(rad) * sp, Math.sin(rad) * sp, 1.1 + RNG.nextDouble() * 0.8, palette[RNG.nextInt(palette.length)], wide ? 3 : 2, wide ? 2 : 3));
	}

	/** Per-frame movement, the ticking sound, then drawing. Called from the HUD every frame. */
	static void render(GuiGraphicsExtractor g, Font font) {
		if (phase == 0) return;
		long now = System.currentTimeMillis();
		double dt = Math.max(0, Math.min(0.1, (now - lastFrame) / 1000.0));
		lastFrame = now;
		if (phase == 1) {
			if (now > hideAt + 600) {
				phase = 0;
				return;
			}
			double t = (now - spinAt) / 1000.0;
			omega = 210 + (720 - 210) * Math.exp(-t / 1.1);
			if (waiting(now)) omega = Math.max(40, omega * (1 - idle));
			angle += omega * dt;
		} else if (phase == 2) {
			double u = Math.min(1, (now - stopStart) / (double) stopDur);
			angle = stopFrom + stopDelta * (1 - Math.pow(1 - u, 4));
			omega = 4 * stopDelta * Math.pow(1 - u, 3) / (stopDur / 1000.0);
			if (u >= 1) landed(now);
		} else if (now > hideAt + 600) {
			phase = 0;
			return;
		}
		idle += ((phase == 1 && waiting(now) ? 1 : 0) - idle) * Math.min(1, dt * 7);
		int seg = (int) Math.floor(mod(-angle, 360) / SEG);
		if (seg != lastSeg) {
			if (lastSeg >= 0) {
				kickAt = now;
				if (Config.get().wheelTicks && idle < 0.5 && now - lastClickAt > 35) {
					lastClickAt = now;
					Fishing.blip(SoundEvents.NOTE_BLOCK_HAT.value(), 1.7f + RNG.nextFloat() * 0.2f, 0.35f);
				}
			}
			lastSeg = seg;
		}
		draw(g, font, now);
	}

	// ---------- drawing ----------

	/** The item Hypixel actually dropped for you (off the ground or from your inventory), so it looks exactly like yours. */
	static ItemStack realStack;
	private static ItemStack[] icons;
	private static String iconsFor = "";

	/**
	 * The wheel's pictures, drawn the way Hypixel draws them: the dragon's own helmet head and dyed armour, the Ender
	 * Dragon pet's head, and (with Hypixel's resource pack loaded, as it is on the server) its models for the Aspect of the
	 * Dragons and the fragments. The ??? slice gets a gold question mark instead of an item.
	 */
	private static ItemStack icon(int kind) {
		if (icons == null || !iconsFor.equals(type)) {
			iconsFor = type;
			String t = type.isEmpty() ? "STRONG" : lootType();
			icons = new ItemStack[]{
					SkyItems.dragonArmour(t, "Chestplate"),
					SkyItems.dragonArmour(t, "Helmet"),
					SkyItems.dragonArmour(t, "Leggings"),
					SkyItems.dragonArmour(t, "Boots"),
					SkyItems.modelled(Items.DIAMOND_SWORD, "ASPECT_OF_THE_DRAGON", "item/uncategorized/aspect_of_the_dragon"),
					SkyItems.enderDragonPet("LEGENDARY"),
					SkyItems.modelled(Items.PAPER, t + "_FRAGMENT", "item/uncategorized/" + t.toLowerCase(Locale.ROOT) + "_dragon_fragment"),
					null,
					rareIcon("DRAGON_CLAW"), rareIcon("DRAGON_HORN"), rareIcon("DRAGON_SCALE"), rareIcon("DYE_PEARLESCENT"), rareIcon("DRAGON_NEST_TRAVEL_SCROLL")};
		}
		return icons[kind];
	}

	private static ItemStack resultIcon;
	private static Result resultIconFor;

	/** What to draw for your drop: the real item if we saw it, otherwise how Hypixel draws it. Null means the "?" medallion. */
	static ItemStack iconFor(Result r) {
		if (realStack != null && !realStack.isEmpty()) return realStack;
		if (r != resultIconFor) {
			resultIconFor = r;
			Matcher m = ARMOR_ID.matcher(r.id());
			if (m.matches()) resultIcon = SkyItems.dragonArmour(m.group(1), m.group(2));
			else resultIcon = switch (r.kind()) {
				case PET -> SkyItems.enderDragonPet(r.id().contains("EPIC") ? "EPIC" : "LEGENDARY");
				case RARE -> null;   // not one we know: the gold question mark, unless the real item was seen
				default -> icon(r.kind());
			};
		}
		return resultIcon;
	}

	/**
	 * A rare drop as Hypixel draws it. The reforge stones use Hypixel's models (loaded on the server); without them they'd
	 * all be plain paper, so they fall back to a look-alike: a bone for the claw, a goat horn for the horn, a phantom
	 * membrane for the scale.
	 */
	private static ItemStack rareIcon(String id) {
		return switch (id) {
			case "DRAGON_CLAW" -> SkyItems.modelled(Items.BONE, id, "item/reforge_stones/dragon_claw");
			case "DRAGON_HORN" -> SkyItems.modelled(Items.GOAT_HORN, id, "item/reforge_stones/dragon_horn");
			case "DRAGON_SCALE" -> SkyItems.modelled(Items.PHANTOM_MEMBRANE, id, "item/reforge_stones/dragon_scale");
			case "DYE_PEARLESCENT" -> SkyItems.head(SkyItems.PEARLESCENT_DYE, id, null);
			default -> SkyItems.tagged(Items.MAP, id, null);
		};
	}

	static boolean rareSlot(int kind) {
		return kind >= CLAW && kind <= SCROLL;
	}

	/** An item, or for null the gold "?" medallion, centred on (0, 0). */
	private static void drawIcon(GuiGraphicsExtractor g, Font font, ItemStack st, float alpha) {
		if (st != null) {
			g.item(st, -8, -8);
			return;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.scale(1f / Q, 1f / Q);
		disc(g, 8 * Q, a(0xFF3A2C10, alpha), 15);
		disc(g, 7 * Q, a(0xFFE9C46A, alpha), 15);
		disc(g, 5 * Q + 2, a(0xFF8A5A12, alpha), 15);
		pose.popMatrix();
		pose.pushMatrix();
		pose.scale(1.15f, 1.15f);
		g.centeredText(font, "?", 0, -4, a(0xFFFFF3C4, alpha));
		pose.popMatrix();
	}

	/** Spinning with nothing seen for a while: the small waiting wheel. */
	static boolean waiting(long now) {
		return pending == null && !test && now - spinAt > WAIT_AFTER;
	}

	private static void draw(GuiGraphicsExtractor g, Font font, long now) {
		Config c = Config.get();
		int w = g.guiWidth(), h = g.guiHeight();
		double appear = Math.min(1, (now - startAt) / 320.0);
		float alpha = (float) Math.min(1, appear * 1.8);
		if (now > hideAt) alpha *= Math.max(0, 1 - (now - hideAt) / 600f);
		if (alpha < 0.04f) return;   // Minecraft would draw nearly-invisible text fully solid
		float fit = (h - 10) / (2f * R + 114);
		float scale = Math.min(Math.max(0.5f, Math.min(1.6f, c.wheelSize / 100f)), fit) * (float) (0.85 + 0.15 * easeOutBack(appear));
		float half = (R + 30) * scale, top = (R + 60) * scale;
		float cx = w / 2f, cy = h / 2f;
		switch (Math.floorMod(c.wheelPosition, POSITIONS.length)) {
			case 1 -> cy = top + 4;
			case 2 -> cx = half + 6;
			case 3 -> cx = w - half - 6;
			default -> {
			}
		}
		if (idle > 0.01) {   // waiting: small, bottom right, out of the way
			float k = (float) idle, small = Math.min(scale, 0.42f * fit + 0.02f);
			float sx = w - (R + 34) * small - 4, sy = h - (R + 34) * small - 4;
			cx += (sx - cx) * k;
			cy += (sy - cy) * k;
			scale += (small - scale) * k;
		}
		int dragon = dragonColour(type);
		long since = phase == 3 ? now - stoppedAt : 0;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);

		header(g, font, dragon, alpha);

		// a dark backdrop so the wheel reads on any sky, a soft glow in the dragon's colour, and light rays once a good
		// drop lands (soft textures, so the edges are smooth)
		float pulse = phase == 3 ? 1f : 0.75f + 0.25f * (float) Math.sin(now / 160.0);
		texture(g, GLOW, 128, R + 46, 0, a(0x000000, 0.42f * alpha));
		texture(g, GLOW, 128, R + 34, 0, a(dragon, 0.55f * alpha * pulse));
		if (phase == 3 && result != null && result.tier() >= 1) {
			float grow = (float) Math.min(1, since / 450.0);
			texture(g, RAYS, 256, R + 14 + 46 * grow, (float) (since / 45.0), a(accent(WHEEL[Math.max(0, target)]), (result.tier() == 2 ? 0.85f : 0.55f) * alpha));
		}
		// drop shadow, then the gold rim
		pose.pushMatrix();
		pose.translate(2, 3);
		texture(g, GLOW, 128, R + 15, 0, a(0x000000, 0.55f * alpha));
		pose.popMatrix();
		pose.pushMatrix();
		pose.scale(1f / Q, 1f / Q);
		disc(g, (R + 10) * Q, a(0xFF0B0D12, alpha), 3.75);
		disc(g, (R + 9) * Q, a(0xFF94691F, alpha), 3.75);
		disc(g, (R + 7) * Q, a(0xFFF5DB97, alpha), 3.75);
		disc(g, (R + 4) * Q, a(0xFFC9A04A, alpha), 3.75);
		disc(g, R * Q, a(0xFF0B0D12, alpha), 3.75);
		pose.popMatrix();

		// the wheel itself (turns). Slices take turns in two deep shades of the dragon's colour, and each has a band
		// along its edge in the colour of what it holds, so the colour sits on the rim instead of filling the wheel.
		pose.pushMatrix();
		pose.rotate((float) Math.toRadians(angle));
		pose.scale(1f / Q, 1f / Q);
		int shadeA = mix(0xFF1A1E29, dragon, 0.20f), shadeB = mix(0xFF11141C, dragon, 0.10f);
		for (int i = 0; i < WHEEL.length; i++) {
			boolean dim = phase == 3 && i != target;
			int base = i % 2 == 0 ? shadeA : shadeB, band = accent(WHEEL[i]);
			if (dim) {
				base = mix(base, 0xFF0B0D12, 0.45f);
				band = mix(band, 0xFF151821, 0.65f);
			}
			ring(g, 16 * Q, (R - 7) * Q, i * SEG, (i + 1) * SEG, a(darken(base, 0.7f), alpha), a(base, alpha), 2.5);
			ring(g, (R - 7) * Q, (R - 1) * Q, i * SEG, (i + 1) * SEG, a(darken(band, 0.6f), alpha), a(band, alpha), 2.5);
			// a thin highlight just inside the band
			ring(g, (R - 8) * Q, (R - 7) * Q, i * SEG, (i + 1) * SEG, a(0xFFFFFFFF, (dim ? 0.04f : 0.12f) * alpha), a(0xFFFFFFFF, (dim ? 0.04f : 0.12f) * alpha), 2.5);
		}
		if (phase == 3 && target >= 0) {   // the winning slice lights up in its own colour and pops out
			int band = accent(WHEEL[target]);
			int col = lighten(mix(shadeA, band, 0.45f), 0.06f + 0.06f * (float) Math.sin(since / 150.0));
			ring(g, 16 * Q, (R - 6) * Q, target * SEG, (target + 1) * SEG, a(darken(col, 0.65f), alpha), a(col, alpha), 2.5);
			ring(g, (R - 6) * Q, (R + 2) * Q, target * SEG, (target + 1) * SEG, a(band, alpha), a(lighten(band, 0.35f), alpha), 2.5);
		}
		pose.pushMatrix();   // dividers, turning a step at a time
		for (int i = 0; i < WHEEL.length; i++) {
			boolean edge = phase == 3 && (i == target || i == Math.floorMod(target + 1, WHEEL.length));
			g.fill(-3, -(edge ? R + 2 : R - 1) * Q, 3, -16 * Q, edge ? a(0xFFFFF3C4, 0.9f * alpha) : a(0xFF07080C, 0.85f * alpha));
			pose.rotate((float) Math.toRadians(SEG));
		}
		pose.popMatrix();
		pose.popMatrix();

		// gold pegs the pointer clicks on (turn with the wheel), then item icons kept upright
		pose.pushMatrix();
		pose.scale(1f / Q, 1f / Q);
		float pegR = (R - 3) * Q;
		for (int i = 0; i < WHEEL.length; i++) {
			double rad = Math.toRadians(angle + i * SEG);
			int x = Math.round((float) Math.sin(rad) * pegR), y = Math.round((float) -Math.cos(rad) * pegR);
			g.fill(x - 7, y - 7, x + 7, y + 7, a(0xFF0B0D12, alpha));
			g.fill(x - 5, y - 5, x + 5, y + 5, a(0xFFE9C46A, alpha));
			g.fill(x - 5, y - 5, x, y, a(0xFFFFF6D8, alpha));
		}
		pose.popMatrix();
		for (int i = 0; i < WHEEL.length; i++) {
			double rad = Math.toRadians(angle + i * SEG + SEG / 2);
			boolean win = phase == 3 && i == target;
			float r = R * (win ? 0.66f : 0.64f);
			float s = phase != 3 ? 0.84f : win ? 1.2f + 0.08f * (float) Math.sin(since / 150.0) : 0.7f;
			pose.pushMatrix();
			pose.translate((float) Math.sin(rad) * r, (float) -Math.cos(rad) * r);
			pose.scale(s, s);
			// a soft shadow behind each picture so it stands out on its coloured slice
			pose.pushMatrix();
			pose.scale(1f / Q, 1f / Q);
			disc(g, 9 * Q, a(0x000000, (win ? 0.42f : 0.28f) * alpha), 15);
			pose.popMatrix();
			drawIcon(g, font, win && result != null ? iconFor(result) : icon(WHEEL[i]), alpha);
			pose.popMatrix();
		}

		// hub with a gem in the dragon's colour
		pose.pushMatrix();
		pose.scale(1f / Q, 1f / Q);
		disc(g, 16 * Q, a(0xFFE0B856, alpha), 15);
		disc(g, 13 * Q, a(0xFF151924, alpha), 15);
		disc(g, 8 * Q, a(darken(dragon, 0.55f), alpha), 20);
		disc(g, 6 * Q, a(dragon, alpha), 22.5);
		disc(g, 3 * Q, a(lighten(dragon, 0.5f), alpha), 30);
		g.fill(-4 * Q, -5 * Q, -2 * Q, -3 * Q, a(0xFFFFFFFF, 0.8f * alpha));

		// light bulbs on the rim: they chase while it spins, flash when it lands
		int chase = (int) Math.floor(angle / 18);
		float bulbR = (R + 5.5f) * Q;
		int warm = phase == 3 && result != null && result.tier() == 2 ? 0xFFFFD34D : 0xFFFFE9A8;
		for (int i = 0; i < 20; i++) {
			boolean lit;
			if (phase == 3) lit = since < 1800 ? (since / 150) % 2 == 0 : Math.floorMod(i + (int) (since / 450), 2) == 0;
			else lit = Math.floorMod(i + chase, 3) == 0;
			double rad = Math.toRadians(i * 18);
			int x = Math.round((float) Math.sin(rad) * bulbR), y = Math.round((float) -Math.cos(rad) * bulbR);
			if (lit) g.fill(x - 11, y - 11, x + 11, y + 11, a(warm, 0.33f * alpha));
			g.fill(x - 6, y - 6, x + 6, y + 6, a(0xFF3A2C10, alpha));
			g.fill(x - 4, y - 4, x + 4, y + 4, a(lit ? 0xFFFFF7D6 : 0xFF7A6228, alpha));
		}
		pose.popMatrix();

		// pointer: flicks as each peg passes, wobbles to a stop at the end
		double kick = phase == 3 ? 14 * Math.exp(-since / 220.0) * Math.cos(since / 38.0)
				: 22 * Math.exp(-(now - kickAt) / 70.0) * Math.min(1, omega / 400);
		pose.pushMatrix();
		pose.translate(0, -R - 12);
		pose.rotate((float) Math.toRadians(-kick));
		pose.scale(1f / Q, 1f / Q);
		int len = 19 * Q, base = 8 * Q;
		for (int y = -Q; y <= len + Q; y += Q) {
			int hw = (int) Math.round(base * (1 - Math.min(1, Math.max(0, y) / (double) len))) + 5;
			g.fill(-hw, y, hw, y + Q, a(0xFF0B0D12, alpha));
		}
		for (int y = 0; y <= len; y += Q) {
			int hw = (int) Math.round(base * (1 - y / (double) len));
			int col = mix(0xFFFFFFFF, 0xFFE9C46A, (float) y / len);
			g.fill(-hw, y, 0, y + Q, a(col, alpha));
			g.fill(0, y, Math.max(1, hw), y + Q, a(darken(col, 0.86f), alpha));
		}
		disc(g, 6 * Q, a(0xFF0B0D12, alpha), 22.5);
		disc(g, 4 * Q + 2, a(dragon, alpha), 22.5);
		g.fill(-2 * Q, -2 * Q - 2, -Q, -Q - 2, a(0xFFFFFFFF, 0.85f * alpha));
		pose.popMatrix();

		if (phase == 3 && result != null) banner(g, font, since, alpha);
		if (idle > 0.5) centred(g, font, "Waiting for your loot" + ".".repeat((int) (now / 500 % 4)), R + 16, 1.6f, a(0xFFC9CED8, (float) (idle * 2 - 1) * alpha));

		// confetti
		if (phase == 3) {
			double t = since / 1000.0;
			for (Spark s : sparks) {
				if (t > s.life()) continue;
				double x = s.ox() + s.vx() * t, y = s.oy() + s.vy() * t + 85 * t * t;
				boolean flip = ((int) (t * 12 + s.vx())) % 2 == 0;
				int ww = flip ? s.w() : s.h(), hh = flip ? s.h() : s.w();
				g.fill((int) x, (int) y, (int) x + ww, (int) y + hh, a(s.color(), alpha * (float) (1 - Math.pow(t / s.life(), 2))));
			}
		}
		pose.popMatrix();
	}

	/** "DRAGON LOOT", the dragon's name, and your damage, eyes and weight. */
	private static void header(GuiGraphicsExtractor g, Font font, int dragon, float alpha) {
		String label = "D R A G O N   L O O T" + (test ? "   ·   T E S T" : "");
		String title = type.isEmpty() ? "Dragon" : type + " Dragon";
		int tw = Math.round(font.width(title) * 1.35f), lw = Math.round(font.width(label) * 0.62f);
		int pw = Math.max(tw + 40, lw + 24), top = -R - 58, ph = 25;
		// a plaque with a line in the dragon's colour along the top
		Hud.panel(g, -pw / 2, top, pw, ph, 0.82f * alpha, 0x1C2030, 0x0E1118);
		g.fill(-pw / 2 + 1, top, pw / 2 - 1, top + 1, a(dragon, 0.95f * alpha));
		g.fill(-pw / 2 + 1, top + 1, pw / 2 - 1, top + 2, a(dragon, 0.25f * alpha));
		centred(g, font, label, top + 4, 0.62f, a(0xFF8A90A0, alpha));
		centred(g, font, title, top + 11, 1.35f, a(lighten(dragon, 0.08f), alpha));
		diamond(g, -tw / 2 - 9, top + 16, a(dragon, alpha));
		diamond(g, tw / 2 + 9, top + 16, a(dragon, alpha));
		if (!test && place > 0) {
			String sub = "#" + place + " damage  ·  " + eyes + " eye" + (eyes == 1 ? "" : "s") + (weight >= 0 ? "  ·  weight " + Math.round(weight) : "");
			int sw = Math.round(font.width(sub) * 0.7f) + 12;
			Hud.panel(g, -sw / 2, -R - 31, sw, 10, 0.75f * alpha, 0x1C2030, 0x10131C);
			centred(g, font, sub, -R - 29, 0.7f, a(0xFFC9CED8, alpha));
		}
	}

	static final Identifier GLOW = Identifier.fromNamespaceAndPath("skyzen", "textures/gui/wheel_glow.png");
	static final Identifier RAYS = Identifier.fromNamespaceAndPath("skyzen", "textures/gui/wheel_rays.png");

	/** One of the wheel's soft textures, tinted, centred on (0, 0) with the given radius, turned by deg degrees. */
	private static void texture(GuiGraphicsExtractor g, Identifier tex, int size, float radius, float deg, int colour) {
		if ((colour >>> 24) < 3) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.rotate((float) Math.toRadians(deg));
		pose.scale(2 * radius / size, 2 * radius / size);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, -size / 2, -size / 2, 0, 0, size, size, size, size, colour);
		pose.popMatrix();
	}

	/** A small diamond (a turned square) centred on (x, y). */
	private static void diamond(GuiGraphicsExtractor g, float x, float y, int col) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate((float) Math.toRadians(45));
		g.fill(-2, -2, 2, 2, col);
		pose.popMatrix();
	}

	/** The card under the wheel: item icon, what you got and what it's worth. */
	private static void banner(GuiGraphicsExtractor g, Font font, long since, float alpha) {
		var pose = g.pose();
		int tier = result.tier();
		String caption = late ? "ACTUALLY..." : tier == 2 ? "JACKPOT!" : tier == 1 ? "NICE DROP" : "YOUR DROP";
		int capCol = tier == 2 ? 0xFFFFD34D : tier == 1 ? 0xFF8EE06E : 0xFFAEB4C2;
		String name = result.name(), value = valueLine(result);
		int textW = Math.max(Math.round(font.width(name) * 1.3f), Math.max(Math.round(font.width(value) * 0.85f), Math.round(font.width(caption) * 0.7f)));
		int bw = textW + 40, bh = value.isEmpty() ? 28 : 36;
		int col = result.kind() == FRAGS ? 0xFF9AA0AE : textColour(result);
		double pop = easeOutBack(Math.min(1, since / 260.0));
		pose.pushMatrix();
		pose.translate(0, R + 16 + bh / 2f);
		pose.scale((float) pop, (float) pop);
		pose.translate(0, -bh / 2f);
		int x0 = -bw / 2;
		if (tier >= 1) g.fill(x0 - 2, -2, x0 + bw + 2, bh + 2, a(col, 0.25f * alpha));
		Hud.panel(g, x0, 0, bw, bh, 0.9f * alpha, 0x1C2030, 0x10131C);
		g.fill(x0 + 1, 0, x0 + bw - 1, 1, a(col, alpha));
		g.fill(x0 + 1, bh - 1, x0 + bw - 1, bh, a(darken(col, 0.55f), alpha));
		pose.pushMatrix();
		pose.translate(x0 + 15, bh / 2f);
		pose.scale(1.25f, 1.25f);
		drawIcon(g, font, iconFor(result), alpha);
		pose.popMatrix();
		int tx = x0 + 29;
		left(g, font, caption, tx, 4, 0.7f, a(capCol, alpha));
		left(g, font, name, tx, 11, 1.3f, a(col, alpha));
		if (!value.isEmpty()) left(g, font, value, tx, 25, 0.85f, a(0xFFFFD34D, alpha));
		if (tier == 2) {   // a shine sweeping across
			int band = (int) ((since / 5) % (bw + 70)) - 35;
			for (int y = 1; y < bh - 1; y++) {
				int bx = x0 + band - y / 2;
				int l = Math.max(x0 + 1, bx), r = Math.min(x0 + bw - 1, bx + 9);
				if (r > l) g.fill(l, y, r, y + 1, a(0xFFFFFFFF, 0.13f * alpha));
			}
		}
		pose.popMatrix();
	}

	private static void centred(GuiGraphicsExtractor g, Font font, String s, float y, float scale, int col) {
		g.pose().pushMatrix();
		g.pose().translate(0, y);
		g.pose().scale(scale, scale);
		g.centeredText(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static void left(GuiGraphicsExtractor g, Font font, String s, float x, float y, float scale, int col) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	/**
	 * A filled circle of radius r (1/Q pixels) from bars through the middle, each turned stepDeg from the last. Each
	 * bar covers two opposite slices, so a circle costs 180 / stepDeg shapes.
	 */
	static void disc(GuiGraphicsExtractor g, int r, int col, double stepDeg) {
		var pose = g.pose();
		int n = (int) Math.ceil(180 / stepDeg);
		int hw = (int) Math.ceil(r * Math.tan(Math.toRadians(90.0 / n))) + 1;
		pose.pushMatrix();
		float turn = (float) Math.toRadians(180.0 / n);
		for (int i = 0; i < n; i++) {
			g.fill(-hw, -r, hw, r, col);
			pose.rotate(turn);
		}
		pose.popMatrix();
	}

	/**
	 * A ring slice from r0 to r1 (in 1/Q pixels) between two angles (degrees clockwise from the top), as thin turned bars.
	 * A see-through ring is drawn in thin bands: neighbouring bars overlap a little, and over a thick band those overlaps
	 * would show up as darker spokes.
	 */
	private static void ring(GuiGraphicsExtractor g, int r0, int r1, double a0, double a1, int inner, int outer, double stepDeg) {
		boolean seeThrough = (inner >>> 24) < 0xFF || (outer >>> 24) < 0xFF;
		int band = 4 * Q;
		if (seeThrough && r1 - r0 > band) {
			int n = (int) Math.ceil((r1 - r0) / (double) band);
			for (int k = 0; k < n; k++) {
				int s0 = r0 + (r1 - r0) * k / n, s1 = r0 + (r1 - r0) * (k + 1) / n;
				float t0 = (float) k / n, t1 = (float) (k + 1) / n;
				ringBand(g, s0, s1, a0, a1, mixA(inner, outer, t0), mixA(inner, outer, t1), stepDeg);
			}
			return;
		}
		ringBand(g, r0, r1, a0, a1, inner, outer, stepDeg);
	}

	private static void ringBand(GuiGraphicsExtractor g, int r0, int r1, double a0, double a1, int inner, int outer, double stepDeg) {
		double span = a1 - a0;
		int n = Math.max(1, (int) Math.ceil(span / stepDeg));
		double step = span / n;
		boolean seeThrough = (inner >>> 24) < 0xFF || (outer >>> 24) < 0xFF;
		int hw = (int) Math.ceil(r1 * Math.tan(Math.toRadians(step / 2))) + (seeThrough ? 0 : 1);
		g.pose().pushMatrix();
		g.pose().rotate((float) Math.toRadians(a0 + step / 2));
		float turn = (float) Math.toRadians(step);
		for (int i = 0; i < n; i++) {
			g.fillGradient(-hw, -r1, hw, -r0, outer, inner);
			g.pose().rotate(turn);
		}
		g.pose().popMatrix();
	}

	/** Mixes two colours including their alpha. */
	private static int mixA(int c1, int c2, float t) {
		int a1 = c1 >>> 24, a2 = c2 >>> 24;
		int al = Math.round(a1 + (a2 - a1) * t);
		return (al << 24) | (mix(c1, c2, t) & 0xFFFFFF);
	}

	private static String valueLine(Result r) {
		if (r.kind() == FRAGS) {
			if (weight < 0) return "";
			int frags = (int) Math.floor(Math.max(0, weight) / 22);
			return frags > 0 ? "about " + frags + " fragments" : "";
		}
		double v = r.id().isEmpty() ? 0 : Prices.price(r.id());
		return v > 0 ? "worth about " + Flips.coins(v) : "";
	}

	private static int textColour(Result r) {
		if (r.kind() == RARE || r.kind() == DYE) return hue((System.currentTimeMillis() % 3000) / 3000f);
		if (r.kind() == PET) return r.id().contains("EPIC") ? 0xFFD27BFF : 0xFFFFC23D;   // the pet's rarity colour
		return lighten(colourOf(r.kind()), 0.15f);
	}

	// ---------- colours ----------

	static int dragonColour(String t) {
		return switch (t) {
			case "Superior" -> 0xFFFFB020;
			case "Strong" -> 0xFFE5484D;
			case "Wise" -> 0xFF4FD1E0;
			case "Unstable" -> 0xFF9B5DE5;
			case "Young" -> 0xFFE8EEF5;
			case "Old" -> 0xFFD9B26A;
			case "Protector" -> 0xFF8E99A8;
			case "Holy" -> 0xFFFFF0A0;
			default -> 0xFFCCCCCC;
		};
	}

	/** The colour of the band on each slice's edge (and of the slice when it wins). */
	private static int accent(int kind) {
		return switch (kind) {
			case FRAGS -> 0xFF6E7486;
			case AOTD -> 0xFFFFAA00;
			case PET -> 0xFFFF5FA2;
			default -> colourOf(kind);
		};
	}

	private static int colourOf(int kind) {
		int d = dragonColour(type);
		return switch (kind) {
			case CHEST -> d;
			case LEGS -> darken(d, 0.86f);
			case HELM -> lighten(d, 0.12f);
			case BOOTS -> darken(d, 0.74f);
			case AOTD -> 0xFFFF9F1C;
			case PET -> 0xFFFF5FA2;
			case CLAW -> 0xFF4FB8F0;
			case HORN -> 0xFFA77BFF;
			case SCALE -> 0xFF3FCF96;
			case SCROLL -> 0xFFB8A27A;
			case DYE, RARE -> hue((System.currentTimeMillis() % 3000) / 3000f);   // pearlescent shimmer
			default -> mix(0xFF1D2130, d, 0.16f);
		};
	}

	private static int mix(int c1, int c2, float t) {
		t = Math.max(0, Math.min(1, t));
		int r = Math.round(((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * t);
		int g = Math.round(((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * t);
		int b = Math.round((c1 & 255) + ((c2 & 255) - (c1 & 255)) * t);
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	private static int a(int col, float alpha) {
		return Hud.alpha(col, ((col >>> 24) == 0 ? 1f : (col >>> 24) / 255f) * Math.max(0, Math.min(1, alpha)));
	}

	private static int darken(int c, float f) {
		return 0xFF000000 | (Math.round(((c >> 16) & 255) * f) << 16) | (Math.round(((c >> 8) & 255) * f) << 8) | Math.round((c & 255) * f);
	}

	private static int lighten(int c, float f) {
		f = Math.max(0, Math.min(1, f));
		int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
		return 0xFF000000 | (Math.round(r + (255 - r) * f) << 16) | (Math.round(gg + (255 - gg) * f) << 8) | Math.round(b + (255 - b) * f);
	}

	private static int hue(float h) {
		float s = 0.65f, v = 1f;
		int i = (int) Math.floor(h * 6);
		float f = h * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
		float r, gg, b;
		switch (i % 6) {
			case 0 -> { r = v; gg = t; b = p; }
			case 1 -> { r = q; gg = v; b = p; }
			case 2 -> { r = p; gg = v; b = t; }
			case 3 -> { r = p; gg = q; b = v; }
			case 4 -> { r = t; gg = p; b = v; }
			default -> { r = v; gg = p; b = q; }
		}
		return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(gg * 255) << 8) | Math.round(b * 255);
	}

	// ---------- small helpers ----------

	private static double easeOutBack(double x) {
		double c1 = 1.70158, c3 = c1 + 1;
		return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
	}

	private static double mod(double v, double m) {
		double r = v % m;
		return r < 0 ? r + m : r;
	}

	private static double number(String s) {
		try {
			return Double.parseDouble(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static String cap(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT);
	}

	/** Which segment the pointer is over (for tests). */
	static int underPointer() {
		return (int) Math.floor(mod(-angle, 360) / SEG);
	}

	static int kindAt(int seg) {
		return WHEEL[Math.floorMod(seg, WHEEL.length)];
	}

	/** A test spin: a random dragon (or the one named) and a random drop. */
	static void test(String dragon) {
		Trophies.tested();
		String t = dragon == null || dragon.isBlank() ? TYPES[RNG.nextInt(TYPES.length)] : cap(dragon.strip());
		boolean known = false;
		for (String x : TYPES) known |= x.equals(t);
		if (!known) t = "Strong";
		type = t;
		double roll = RNG.nextDouble();
		Result r;
		if (roll < 0.42) r = frags();
		else if (roll < 0.80) r = armor(t.equals("Protector") ? "Holy" : t, new String[]{"Helmet", "Chestplate", "Leggings", "Boots"}[RNG.nextInt(4)]);
		else if (roll < 0.88) r = aotd();
		else if (roll < 0.95) r = pet(RNG.nextBoolean() ? "Epic" : "Legendary");
		else r = fromId(new String[]{"DRAGON_CLAW", "DRAGON_HORN", "DRAGON_SCALE", "DYE_PEARLESCENT", "DRAGON_NEST_TRAVEL_SCROLL"}[RNG.nextInt(5)]);
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() != null) mc.gui.setScreen(null);
		start(t, -1, 0, 0, r);
	}
}
