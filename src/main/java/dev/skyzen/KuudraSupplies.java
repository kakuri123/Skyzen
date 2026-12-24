package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything Skyzen finds around you in Kuudra: supplies and fuel cells floating in the lava, the six piles you drop
 * supplies on and how far each is built, the tentacles that can grab you while you pick a supply up, and Kuudra himself.
 * <p>
 * A supply hangs off the hand of an invisible giant under the lava. A tentacle is a column of magma cubes with an
 * invisible, nameless cube at the tip; it reaches about 20 blocks from where it came up. While you pick a supply up it only
 * pulls you away if you move or face it (Hypixel wiki), so standing still with your back to it keeps you safe.
 */
public final class KuudraSupplies {
	/** How far a tentacle reaches from where it came up, and the height that reach is centred on. */
	static final double REACH = 20, REACH_Y = 67;
	/** Kuudra himself is a size-30 cube; tentacle cubes are much smaller. */
	static final int KUUDRA_SIZE = 20;
	/** A tentacle this close to where you're looking counts as "facing" it. */
	static final double FACING_DEG = 75;
	/** How close to a supply's pickup point you are while picking it up. */
	static final double PICKUP_RANGE = 4;
	/** Spots no tentacle reaches (the ones Skyblocker marks): square, square, shop. */
	static final int[][] SAFE_SPOTS = {{-141, 77, -91}, {-141, 76, -90}, {-90, 77, -128}};
	static final int CLEAR_RGB = 0x55FF55, DANGER_RGB = 0xFF4040, NEAR_RGB = 0xFFAA00, PILE_RGB = 0x55FFFF, FUEL_RGB = 0xFFAA00, BOSS_RGB = 0xFF55FF;
	static final Pattern PROGRESS = Pattern.compile("PROGRESS:\\s*(?:(\\d+)%|(COMPLETE))");
	static final Pattern BUILDING = Pattern.compile("Building Progress:?\\s*(\\d+)%(?:.*?\\((\\d+) Players? Helping\\))?");

	/** One of the six drop-off piles round the ballista. */
	static final class Pile {
		final String name;
		final double x, z;
		static final double Y = 78;
		boolean done;
		/** Build progress in percent, -1 before building starts. */
		int progress = -1;

		Pile(String name, double x, double z) {
			this.name = name;
			this.x = x;
			this.z = z;
		}
	}

	static final List<Pile> PILES = List.of(new Pile("Shop", -98, -113), new Pile("Triangle", -94, -106), new Pile("Equals", -106, -99),
			new Pile("Slash", -98, -99), new Pile("X Cannon", -110, -106), new Pile("X", -106, -113));

	/** One tentacle, tracked by its invisible tip. */
	static final class Tentacle {
		final UUID id;
		/** Where it came up: its reach is measured from here, even while it lunges at someone. */
		final double anchorX, anchorZ;
		double x, y, z;
		int sinking;
		long seenTick;

		Tentacle(UUID id, double x, double y, double z, long tick) {
			this.id = id;
			anchorX = x;
			anchorZ = z;
			this.x = x;
			this.y = y;
			this.z = z;
			seenTick = tick;
		}

		/** Going back down into the lava for a while: not a threat until it comes up again. */
		boolean gone() {
			return sinking >= 5;
		}

		boolean reaches(double px, double py, double pz) {
			double dx = px - anchorX, dz = pz - anchorZ, dy = py - REACH_Y;
			return dx * dx + dz * dz + dy * dy <= REACH * REACH;
		}
	}

	/** A supply (or fuel cell) waiting to be picked up: where you stand to grab it, and whether a tentacle reaches it. */
	record Supply(double x, double y, double z, boolean inReach) {
	}

	static final Map<UUID, Tentacle> tentacles = new HashMap<>();
	static final List<Supply> supplyList = new ArrayList<>();
	/** Tentacles that can reach you right now. */
	static final List<Tentacle> reaching = new ArrayList<>();
	static boolean atSupply, moving, facing;
	/** The ballista: percent built and how many are helping, -1 while there's nothing to read. */
	static int built = -1, helpers = -1;
	/** Kuudra's own cube while you can see it. */
	static LivingEntity boss;
	private static double bossX = Double.NaN, bossZ = Double.NaN;
	static int entitiesSeen;
	private static double lastX = Double.NaN, lastZ = Double.NaN;
	private static long tickCount;
	private static String warned = "";
	static int warnings;

	private KuudraSupplies() {
	}

	/** The supply phase (from the start of a run until Elle has all her supplies). */
	static boolean phase() {
		return Kuudra.running() && Kuudra.phaseName().equals("Supplies");
	}

	static void tick(Minecraft mc) {
		tickCount++;
		if (mc.player == null || mc.level == null || !Kuudra.inKuudra()) {
			if (!tentacles.isEmpty() || !supplyList.isEmpty() || boss != null) reset();
			return;
		}
		Config c = Config.get();
		if (tickCount % 2 == 0) {
			scan(mc);
			double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
			moving = !Double.isNaN(lastX) && Math.hypot(px - lastX, pz - lastZ) > 0.06;
			lastX = px;
			lastZ = pz;
			reaching.clear();
			if (phase()) for (Tentacle t : tentacles.values()) if (!t.gone() && t.reaches(px, py, pz)) reaching.add(t);
			atSupply = false;
			for (Supply s : supplyList) if (Math.hypot(s.x() - px, s.z() - pz) <= PICKUP_RANGE && Math.abs(s.y() - py) < 6) atSupply = true;
			facing = false;
			for (Tentacle t : reaching) if (Math.abs(relativeYaw(mc, t.x, t.z)) < FACING_DEG) facing = true;
			guard(mc, c);
			watchBoss(mc, c);
		}
		draw(mc, c);
	}

	static void reset() {
		tentacles.clear();
		supplyList.clear();
		reaching.clear();
		atSupply = moving = facing = false;
		lastX = lastZ = bossX = bossZ = Double.NaN;
		boss = null;
		built = helpers = -1;
		warned = "";
	}

	/** A new run: every pile is empty again. */
	static void newRun() {
		for (Pile p : PILES) {
			p.done = false;
			p.progress = -1;
		}
		built = helpers = -1;
		tentacles.clear();
	}

	static int pilesDone() {
		int n = 0;
		for (Pile p : PILES) if (p.done) n++;
		return n;
	}

	private static Pile pileAt(double x, double z) {
		Pile best = null;
		double bd = 3;
		for (Pile p : PILES) {
			double d = Math.hypot(p.x - x, p.z - z);
			if (d < bd) {
				bd = d;
				best = p;
			}
		}
		return best;
	}

	/** Goes through what's loaded round you: giants (supplies), armour stand signs (piles), cubes (tentacles, Kuudra). */
	static void scan(Minecraft mc) {
		supplyList.clear();
		List<Entity> tips = new ArrayList<>();
		List<double[]> giants = new ArrayList<>();
		LivingEntity cube = null;
		boolean building = false;
		entitiesSeen = 0;
		for (Entity e : mc.level.entitiesForRendering()) {
			entitiesSeen++;
			String type = typeName(e);
			switch (type) {
				case "giant" -> {
					// the supply hangs off the giant's hand: 4.5 blocks out at 115° round from where it faces (Skyblocker's numbers)
					if (e.getY() >= 67 || !(e instanceof LivingEntity g) || g.getMainHandItem().isEmpty()) continue;
					double a = Math.toRadians(e.getYRot() + 115);
					giants.add(new double[]{e.getX() + 4.5 * Math.cos(a), 75, e.getZ() + 4.5 * Math.sin(a)});
				}
				case "magma_cube", "slime" -> {
					if (e instanceof AbstractCubeMob k && k.getSize() >= KUUDRA_SIZE) {
						if (cube == null || e.getY() > cube.getY()) cube = k;
					} else if (e.isInvisible() && !named(e)) tips.add(e);
				}
				case "armor_stand" -> {
					if (!named(e)) continue;
					String s = Stonks.clean(e.getCustomName().getString());
					if (s.contains("SUPPLIES RECEIVED")) {
						Pile p = pileAt(e.getX(), e.getZ());
						if (p != null) p.done = true;
						continue;
					}
					Matcher m = PROGRESS.matcher(s);
					if (m.find()) {
						Pile p = pileAt(e.getX(), e.getZ());
						if (p != null) {
							p.done = true;
							p.progress = m.group(2) != null ? 100 : Integer.parseInt(m.group(1));
						}
						building = true;
						continue;
					}
					m = BUILDING.matcher(s);
					if (m.find()) {
						built = Integer.parseInt(m.group(1));
						helpers = m.group(2) == null ? -1 : Integer.parseInt(m.group(2));
						building = true;
					}
				}
				default -> {
				}
			}
		}
		boss = cube;
		for (Entity e : tips) {
			Tentacle t = tentacles.get(e.getUUID());
			if (t == null) {
				tentacles.put(e.getUUID(), new Tentacle(e.getUUID(), e.getX(), e.getY(), e.getZ(), tickCount));
				continue;
			}
			double dy = e.getY() - t.y;
			if (dy < -0.05) t.sinking++;
			else if (dy > 0.05) t.sinking = 0;
			t.x = e.getX();
			t.y = e.getY();
			t.z = e.getZ();
			t.seenTick = tickCount;
		}
		Iterator<Tentacle> it = tentacles.values().iterator();
		while (it.hasNext()) if (tickCount - it.next().seenTick > 40) it.remove();
		for (double[] g : giants) {
			boolean reach = false;
			if (phase()) for (Tentacle t : tentacles.values()) if (!t.gone() && t.reaches(g[0], g[1], g[2])) reach = true;
			supplyList.add(new Supply(g[0], g[1], g[2], reach));
		}
		Kuudra.seen(mc, !giants.isEmpty(), building);
	}

	private static boolean named(Entity e) {
		Component n = e.getCustomName();
		return n != null && !n.getString().isBlank();
	}

	static String typeName(Entity e) {
		String t = String.valueOf(e.getType()).toLowerCase(Locale.ROOT);
		int cut = Math.max(t.lastIndexOf('.'), Math.max(t.lastIndexOf(':'), t.lastIndexOf('/')));
		return t.substring(cut + 1);
	}

	/** -180..180: where a point is compared to where you're looking (positive = to your right). */
	static double relativeYaw(Minecraft mc, double x, double z) {
		double dx = x - mc.player.getX(), dz = z - mc.player.getZ();
		double target = Math.toDegrees(Math.atan2(-dx, dz));
		return ((target - mc.player.getYRot()) % 360 + 540) % 360 - 180;
	}

	static String arrow(Minecraft mc, double x, double z) {
		return Chests.ARROWS[Math.floorMod((int) Math.round(relativeYaw(mc, x, z) / 45), 8)];
	}

	/** AHEAD, RIGHT, BEHIND YOU or LEFT, from a relative yaw. */
	static String side(double rel) {
		return Math.abs(rel) <= 45 ? "AHEAD" : Math.abs(rel) >= 135 ? "BEHIND YOU" : rel > 0 ? "RIGHT" : "LEFT";
	}

	// ---------- markers ----------

	private static void draw(Minecraft mc, Config c) {
		double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
		boolean supplies = phase(), fuel = Kuudra.running() && Kuudra.splits.containsKey("Build");
		if (c.kuudraSupplies && (supplies || fuel || !Kuudra.running())) {   // while building there's nothing to fetch
			for (Supply s : supplyList) {
				double d = Math.hypot(s.x() - px, s.z() - pz);
				int rgb = fuel ? FUEL_RGB : s.inReach() ? DANGER_RGB : CLEAR_RGB;
				Marks.box(s.x() - 0.6, s.y() - 0.2, s.z() - 0.6, s.x() + 0.6, s.y() + 1, s.z() + 0.6, rgb, 3f, true);
				if (d > 6) Marks.beam(s.x(), s.y() + 1, s.z(), 40, rgb);   // not in your face while you're picking it up
				Marks.label((fuel ? "FUEL CELL " : s.inReach() ? "SUPPLY ⚠ " : "SUPPLY ") + Math.round(d) + "m", s.x(), s.y() + 2.2, s.z(), rgb);
			}
		}
		if (c.kuudraPiles && Kuudra.running()) {
			for (Pile p : PILES) {
				if (supplies && !p.done) {
					Marks.box(p.x - 1, Pile.Y, p.z - 1, p.x + 1, Pile.Y + 1, p.z + 1, PILE_RGB, 2.5f, true);
					Marks.label(p.name, p.x, Pile.Y + 2.4, p.z, PILE_RGB);
				} else if (p.progress >= 0 && p.progress < 100 && Kuudra.phaseName().equals("Build")) {
					int rgb = p.progress < 34 ? 0xFF5555 : p.progress < 67 ? 0xFFAA00 : 0xFFFF55;
					Marks.box(p.x - 1, Pile.Y, p.z - 1, p.x + 1, Pile.Y + 1, p.z + 1, rgb, 2.5f, true);
					Marks.label(p.progress + "%", p.x, Pile.Y + 2.4, p.z, rgb);
				}
			}
		}
		if (supplies && c.kuudraTentacles) {
			for (Tentacle t : tentacles.values()) {
				if (t.gone() || Math.hypot(t.x - px, t.z - pz) > 70) continue;
				boolean reach = t.reaches(px, py, pz);
				int rgb = reach ? DANGER_RGB : NEAR_RGB;
				Marks.box(t.x - 0.7, t.y, t.z - 0.7, t.x + 0.7, t.y + 1.4, t.z + 0.7, rgb, 3f, true);
				// the edge of its reach at your height: a circle round where it came up
				double dy = py - REACH_Y;
				if (Math.abs(dy) < REACH) Marks.ring(t.anchorX, py + 0.1, t.anchorZ, Math.sqrt(REACH * REACH - dy * dy), rgb, reach ? 4f : 2.5f, false);
			}
		}
		if (supplies && c.kuudraSafeSpots) {
			for (int[] s : SAFE_SPOTS) {
				double d = Math.hypot(s[0] + 0.5 - px, s[2] + 0.5 - pz);
				if (d > 45) continue;
				Marks.block(s[0], s[1], s[2], CLEAR_RGB, true);
				if (s != SAFE_SPOTS[1]) Marks.label("SAFE", s[0] + 0.5, s[1] + 2.4, s[2] + 0.5, CLEAR_RGB);
			}
		}
		if (c.kuudraBoss && boss != null && boss.isAlive() && Kuudra.running() && !supplies) {
			AABB b = boss.getBoundingBox();
			Marks.outline(b, BOSS_RGB, 3f, true);
			Marks.label("Kuudra " + bossHealth(), boss.getX(), b.maxY + 1.5, boss.getZ(), BOSS_RGB);
		}
	}

	// ---------- Kuudra himself ----------

	/** You're down in Kuudra's lair (the last phase of Infernal). */
	static boolean inLair(Minecraft mc) {
		return mc.player != null && mc.player.getY() < 10;
	}

	/** "63%", or "132M" of his 240M in the lair. */
	static String bossHealth() {
		if (boss == null) return "";
		float h = boss.getHealth();
		if (inLair(Minecraft.getInstance())) return Math.round(h / 100f) + "M";
		// Hypixel gives him 100,000, but Minecraft's own maximum is capped at 1,024: read the number behind it
		double max = boss.getAttributeBaseValue(Attributes.MAX_HEALTH);
		return Math.round(100 * h / Math.max(1, max >= h ? max : 100_000)) + "%";
	}

	/** In the lair Kuudra dives and comes up somewhere else: say which way to turn. */
	private static void watchBoss(Minecraft mc, Config c) {
		if (boss == null || !Kuudra.running() || !inLair(mc)) {
			bossX = bossZ = Double.NaN;
			return;
		}
		double x = boss.getX(), z = boss.getZ();
		if (!Double.isNaN(bossX) && Math.hypot(x - bossX, z - bossZ) < 12) return;
		bossX = x;
		bossZ = z;
		if (!c.kuudraDirection) return;
		String side = side(relativeYaw(mc, x, z));
		Catches.showTitle(side, "Kuudra " + arrow(mc, x, z) + " " + bossHealth(), 0xFF000000 | BOSS_RGB, 900);
	}

	// ---------- picking a supply up ----------

	/** While you're at a supply with a tentacle in reach: stand still and don't face it. */
	private static void guard(Minecraft mc, Config c) {
		if (!c.kuudraPickup) return;
		String state = !atSupply || reaching.isEmpty() ? "" : facing && moving ? "both" : facing ? "facing" : moving ? "moving" : "ok";
		if (state.isEmpty()) {
			warned = "";
			return;
		}
		Tentacle near = nearest(mc, reaching);
		String where = near == null ? "" : arrow(mc, near.x, near.z) + " " + Math.round(Math.hypot(near.x - mc.player.getX(), near.z - mc.player.getZ())) + "m";
		switch (state) {
			case "both" -> Catches.showTitle("STAND STILL", "and turn your back on the tentacle " + where, 0xFFFF5555, 600);
			case "facing" -> Catches.showTitle("LOOK AWAY", "Tentacle in front of you " + where + " · turn your back to it", 0xFFFF5555, 600);
			case "moving" -> Catches.showTitle("STAND STILL", "Moving lets the tentacle " + where + " pull you", 0xFFFFAA00, 600);
			default -> {
				if (tickCount % 20 == 0)
					mc.player.sendOverlayMessage(Component.literal("✔ Still, back to the tentacle: it can't pull you").withStyle(ChatFormatting.GREEN));
			}
		}
		if (!state.equals("ok") && !state.equals(warned)) {
			warnings++;
			if (c.kuudraSound && c.notifySound >= 0 && warned.isEmpty()) mc.execute(() -> Fishing.playAlert(c.notifySound));
		}
		warned = state.equals("ok") ? "" : state;
	}

	private static Tentacle nearest(Minecraft mc, List<Tentacle> l) {
		Tentacle best = null;
		double bd = Double.MAX_VALUE;
		for (Tentacle t : l) {
			double d = Math.hypot(t.x - mc.player.getX(), t.z - mc.player.getZ());
			if (d < bd) {
				bd = d;
				best = t;
			}
		}
		return best;
	}

	/** Lines for the Kuudra box: what matters in the phase you're in. */
	static List<Stonks.Line> hudLines() {
		List<Stonks.Line> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !Kuudra.running()) return out;
		Config c = Config.get();
		String phase = Kuudra.phaseName();
		if (phase.equals("Supplies")) {
			if (c.kuudraTentacles || c.kuudraPickup) {
				if (reaching.isEmpty()) out.add(new Stonks.Line("No tentacle can reach you", Stonks.GREEN));
				else {
					Tentacle t = nearest(mc, reaching);
					out.add(new Stonks.Line(reaching.size() + " tentacle" + (reaching.size() == 1 ? "" : "s") + " can reach you · " + arrow(mc, t.x, t.z)
							+ " " + Math.round(Math.hypot(t.x - mc.player.getX(), t.z - mc.player.getZ())) + "m", Stonks.RED));
				}
			}
			Supply best = null;
			int clear = 0;
			double bd = Double.MAX_VALUE;
			for (Supply s : supplyList) {
				if (s.inReach()) continue;
				clear++;
				double d = Math.hypot(s.x() - mc.player.getX(), s.z() - mc.player.getZ());
				if (d < bd) {
					bd = d;
					best = s;
				}
			}
			if (!supplyList.isEmpty()) out.add(new Stonks.Line("In the lava: " + clear + " clear · " + (supplyList.size() - clear) + " in reach", clear > 0 ? Stonks.AQUA : Stonks.GOLD));
			if (best != null && bd > PICKUP_RANGE) out.add(new Stonks.Line("Clear supply " + arrow(mc, best.x(), best.z()) + " " + Math.round(bd) + "m", Stonks.GREEN));
			return out;
		}
		if (phase.equals("Build")) {
			int pct = built;
			if (pct < 0) {
				int sum = 0;
				boolean any = false;
				for (Pile p : PILES)
					if (p.progress >= 0) {
						sum += p.progress;
						any = true;
					}
				if (any) pct = sum / PILES.size();
			}
			if (pct >= 0) out.add(new Stonks.Line("Ballista " + pct + "%" + (helpers >= 0 ? " · " + helpers + " helping" : ""), Stonks.AQUA));
			return out;
		}
		if (!supplyList.isEmpty()) {
			Supply best = null;
			double bd = Double.MAX_VALUE;
			for (Supply s : supplyList) {
				double d = Math.hypot(s.x() - mc.player.getX(), s.z() - mc.player.getZ());
				if (d < bd) {
					bd = d;
					best = s;
				}
			}
			out.add(new Stonks.Line("Fuel cell " + arrow(mc, best.x(), best.z()) + " " + Math.round(bd) + "m", Stonks.GOLD));
		}
		if (boss != null && boss.isAlive())
			out.add(new Stonks.Line("Kuudra " + bossHealth() + (inLair(mc) ? " " + arrow(mc, boss.getX(), boss.getZ()) : ""), Stonks.PINK));
		return out;
	}
}
