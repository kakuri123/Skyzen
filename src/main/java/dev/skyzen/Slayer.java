package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sven Packmaster tier 5: the boss ("Packmaster Soul") jumps into one of its four wolves (Howling, Warrior, Ranger,
 * Explosive). While it's inside one, Hypixel makes the boss's own wolf invisible and keeps it right on top of that wolf,
 * so the possessed wolf is the visible minion sitting where your invisible boss is. Killing that one makes the boss
 * "Vulnerable (5s)" with no "Protected (80%)". That wolf gets Minecraft's glowing outline (seen through walls) in your
 * colour. Worked out from a /sz record of a real fight.
 */
public final class Slayer {
	public static final String[] COLOURS = {"Red", "Gold", "Aqua", "Purple", "Green", "White"};
	static final int[] RGB = {0xFF3B3B, 0xFFAA00, 0x55FFFF, 0xC04BFF, 0x55FF55, 0xFFFFFF};

	/** Entity ids glowing right now, and their colour (rebuilt every few ticks; read every frame, so kept tiny). */
	private static int[] ids = new int[0];
	private static int[] cols = new int[0];
	private static int testId = -1;
	private static long testUntil;
	private static int ticks;
	/** The name tag of the wolf being highlighted, for /sz sven and the recorder. */
	static String possessed = "";

	private Slayer() {
	}

	/** Called for every entity every frame (from the glow mixins): 0 = leave it alone, otherwise the outline colour. */
	public static int glowColour(Entity e) {
		if (SkyzenClient.off()) return 0;
		if (testId >= 0) {
			if (System.currentTimeMillis() > testUntil) testId = -1;
			else if (e.getId() == testId) return colour();
		}
		int[] local = ids;
		for (int i = 0; i < local.length; i++) if (local[i] == e.getId()) return cols[i];
		int h = Highlights.colour(e);
		return h != 0 ? h : Routes.colour(e);
	}

	private static int colour() {
		return RGB[Math.floorMod(Config.get().svenColour, RGB.length)];
	}

	/** Your own Packmaster Soul is nearby (its "Kakuri18's SLAYER BOSS" tag), for /sz sven. */
	static boolean myBoss;
	/** The boss's own wolf for each soul name tag, remembered from while it was visible (tag id → wolf id). */
	private static final Map<Integer, Integer> bossOf = new HashMap<>();

	/** Every client tick. */
	static void tick(Minecraft mc) {
		if (++ticks % 2 != 0) return;
		Config c = Config.get();
		if (!c.svenHighlight || mc.player == null || mc.level == null) {
			clear();
			return;
		}
		var box = mc.player.getBoundingBox().inflate(48);
		List<ArmorStand> souls = new ArrayList<>(), minions = new ArrayList<>(), owners = new ArrayList<>();
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, box)) {
			if (s.getCustomName() == null) continue;
			String t = Stonks.clean(s.getCustomName().getString());
			if (t.contains("Packmaster Soul")) souls.add(s);
			else if (t.endsWith("'s SLAYER BOSS")) owners.add(s);
			else if (WOLF_TAG.matcher(t).find() && !DEAD.matcher(t).find()) minions.add(s);
		}
		List<Integer> found = new ArrayList<>();
		String name = "";
		boolean mine = false;
		Map<Integer, Integer> keep = new HashMap<>();
		if (!souls.isEmpty()) {
			String me = mc.player.getName().getString();
			List<Entity> wolves = new ArrayList<>();
			for (Entity e : mc.level.getEntitiesOfClass(Entity.class, box)) if (isWolf(e)) wolves.add(e);
			for (ArmorStand soul : souls) {
				boolean owned = owned(soul, owners, me);
				mine |= owned;
				Entity boss = bossWolf(soul, wolves, minions);
				if (boss != null) keep.put(soul.getId(), boss.getId());
				if (c.svenOnlyMine && !owned) continue;
				// While the soul is inside a wolf, Hypixel hides the boss's own wolf and keeps it right on top of that one.
				if (boss == null || !boss.isInvisible()) continue;
				Entity host = null;
				ArmorStand hostTag = null;
				double bd = 1.5 * 1.5;
				for (Entity w : wolves) {
					if (w == boss || w.isInvisible() || Math.abs(w.getY() - boss.getY()) > 1.5) continue;
					double d = flat(w, boss);
					if (d >= bd) continue;
					ArmorStand t = tagOver(w, minions);
					if (t == null) continue;   // not one of the four (or already down at 0/4M)
					bd = d;
					host = w;
					hostTag = t;
				}
				if (host == null) continue;
				found.add(host.getId());
				Matcher m = WOLF_TAG.matcher(Stonks.clean(hostTag.getCustomName().getString()));
				name = m.find() ? m.group(1) : "Wolf";
			}
		}
		bossOf.keySet().retainAll(keep.keySet());
		bossOf.putAll(keep);
		myBoss = mine;
		int[] newIds = new int[found.size()], newCols = new int[found.size()];
		for (int i = 0; i < found.size(); i++) {
			newIds[i] = found.get(i);
			newCols[i] = colour();
		}
		cols = newCols;
		ids = newIds;
		if (!name.equals(possessed)) {
			possessed = name;
			Recorder.note(name.isEmpty() ? "HIGHLIGHT none" : "HIGHLIGHT " + name);
			if (!name.isEmpty() && c.svenTitle) {
				Catches.showTitle(name.toUpperCase(Locale.ROOT), "has the soul · kill it first", 0xFF000000 | colour(), 1600);
				mc.execute(() -> Fishing.play(Fishing.soundIndex("XP ding"), Config.get().alertLoudness, 1.3f));
			}
		}
	}

	/** This soul has your "<you>'s SLAYER BOSS" tag with it. */
	static boolean owned(ArmorStand soul, List<ArmorStand> owners, String me) {
		if (me == null || me.isEmpty()) return true;
		String want = me.toLowerCase(Locale.ROOT) + "'s ";
		for (ArmorStand o : owners) {
			if (flat(o, soul) > 0.8 * 0.8 || Math.abs(o.getY() - soul.getY()) > 1) continue;
			if (Stonks.clean(o.getCustomName().getString()).toLowerCase(Locale.ROOT).startsWith(want)) return true;
		}
		return false;
	}

	/**
	 * The boss's own wolf: the one remembered for this tag if it's still around, otherwise the wolf right under the tag
	 * that isn't one of the four (they have their own tags). Only a visible one is remembered.
	 */
	static Entity bossWolf(ArmorStand soul, List<Entity> wolves, List<ArmorStand> minions) {
		Integer known = bossOf.get(soul.getId());
		if (known != null)
			for (Entity w : wolves) if (w.getId() == known && flat(w, soul) < 8 * 8) return w;
		Entity best = null, hidden = null;
		double bd = 1.0, hd = 1.0;
		for (Entity w : wolves) {
			double dy = soul.getY() - w.getY(), d = flat(w, soul);
			if (dy < 0.3 || dy > 4) continue;
			if (w.isInvisible()) {
				if (d < hd) {
					hd = d;
					hidden = w;
				}
			} else if (d < bd && tagOver(w, minions) == null) {
				bd = d;
				best = w;
			}
		}
		return best != null ? best : hidden;
	}

	/** The live minion name tag floating right over this wolf ("[Lv356] ☠ Warrior Wolf 3.4M/4M❤"), or null. */
	static ArmorStand tagOver(Entity w, List<ArmorStand> minions) {
		ArmorStand best = null;
		double bd = 0.8 * 0.8;
		for (ArmorStand m : minions) {
			double dy = m.getY() - w.getY(), d = flat(m, w);
			if (dy > 0.6 && dy < 2.2 && d < bd) {
				bd = d;
				best = m;
			}
		}
		return best;
	}

	/** Squared distance ignoring height. */
	private static double flat(Entity a, Entity b) {
		double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
		return dx * dx + dz * dz;
	}

	/** A downed wolf: "... Warrior Wolf 0/4M❤". */
	private static final Pattern DEAD = Pattern.compile("\\s0/");

	/** A wolf, going by its type's name ("entity.minecraft.wolf"), so it doesn't depend on what the WOLF field is called. */
	static boolean isWolf(Entity e) {
		String t = String.valueOf(e.getType()).toLowerCase(Locale.ROOT);
		int cut = Math.max(t.lastIndexOf('.'), Math.max(t.lastIndexOf(':'), t.lastIndexOf('/')));
		return t.substring(cut + 1).equals("wolf");
	}

	/** A Sven minion's tag: "[Lv353] ☠ Howling Wolf 0/4M❤" (any "<Word> Wolf"). */
	private static final Pattern WOLF_TAG = Pattern.compile("\\b([A-Z][a-z]+ Wolf)\\b");

	private static void clear() {
		if (ids.length > 0) {
			ids = new int[0];
			cols = new int[0];
		}
		possessed = "";
		myBoss = false;
		bossOf.clear();
	}

	/** Makes the nearest mob glow for 10 seconds, to check the glow works on your setup. */
	static String glowTest() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return "Join a world first.";
		Entity best = null;
		double bd = Double.MAX_VALUE;
		for (Entity e : mc.level.getEntitiesOfClass(Entity.class, mc.player.getBoundingBox().inflate(16))) {
			if (!(e instanceof LivingEntity) || e instanceof Player || e instanceof ArmorStand) continue;
			double d = e.distanceToSqr(mc.player);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		if (best == null) return "No mob within 16 blocks.";
		testId = best.getId();
		testUntil = System.currentTimeMillis() + 10_000;
		return "Glowing " + Stonks.clean(best.getName().getString()) + " for 10 seconds.";
	}

	// ---------- commands and settings ----------

	static void showStatus(FabricClientCommandSource src) {
		Config c = Config.get();
		src.sendFeedback(Component.literal("[SZ] Sven possession highlight: " + (c.svenHighlight ? "on" : "off")).withStyle(ChatFormatting.GOLD));
		src.sendFeedback(Component.literal("  Glows the wolf the Packmaster Soul has gone into (kill that one and the boss loses its 80% protection), in " + COLOURS[Math.floorMod(c.svenColour, COLOURS.length)].toLowerCase(Locale.ROOT) + ".").withStyle(ChatFormatting.YELLOW));
		src.sendFeedback(Component.literal("  Your boss: " + (myBoss ? "nearby" : "not nearby") + (c.svenOnlyMine ? " (only yours glow)" : " (anyone's glow)")).withStyle(ChatFormatting.GRAY));
		src.sendFeedback(Component.literal("  Possessed now: " + (possessed.isEmpty() ? "none (or the soul is flying)" : possessed)).withStyle(ChatFormatting.GRAY));
		src.sendFeedback(Component.literal("  /sz glow tests the glow on the nearest mob · /sz record saves a fight for me to look at").withStyle(ChatFormatting.DARK_GRAY));
	}

	static String possessedText() {
		return possessed.isEmpty() ? "None" : possessed;
	}

	/** For tests. */
	static int[] glowingIds() {
		return ids;
	}
}
