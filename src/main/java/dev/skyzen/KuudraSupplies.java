package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Kuudra supplies: which tentacles can grab you while you pick a supply up, and where's safe from them.
 * <p>
 * A tentacle is a column of magma cubes coming up out of the lava, with an invisible, nameless cube at the tip. It can
 * reach about 20 blocks from where it came up. While you're picking up a supply it only pulls you away if you're moving
 * or facing it (Hypixel wiki), so standing still with your back to it keeps you safe.
 * <p>
 * Skyzen draws each tentacle's reach on the ground near you, colours every supply green (no tentacle reaches it) or red,
 * marks the known safe spots, and while you're at a supply tells you to stand still or look away when you need to.
 */
public final class KuudraSupplies {
	/** How far a tentacle reaches from where it came up, and the height that reach is centred on. */
	static final double REACH = 20, REACH_Y = 67;
	/** Kuudra himself is a size-30 cube (about 15 blocks wide); tentacle cubes are much smaller. */
	static final double KUUDRA_WIDTH = 8;
	/** A tentacle this close to where you're looking counts as "facing" it. */
	static final double FACING_DEG = 75;
	/** How close to a supply's pickup point you are while picking it up. */
	static final double PICKUP_RANGE = 4;
	/** Spots no tentacle reaches (the ones Skyblocker marks): square, square, shop. */
	static final int[][] SAFE_SPOTS = {{-141, 77, -91}, {-141, 76, -90}, {-90, 77, -128}};
	static final int CLEAR_RGB = 0x55FF55, DANGER_RGB = 0xFF3030, NEAR_RGB = 0xFFAA00;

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

	/** A supply waiting to be picked up: where you stand to grab it, and whether a tentacle reaches it. */
	record Supply(double x, double y, double z, boolean inReach) {
	}

	static final Map<UUID, Tentacle> tentacles = new HashMap<>();
	static final List<Supply> supplyList = new ArrayList<>();
	/** Tentacles that can reach you right now. */
	static final List<Tentacle> reaching = new ArrayList<>();
	static boolean atSupply, moving, facing;
	private static double lastX = Double.NaN, lastZ = Double.NaN;
	private static long tickCount;
	private static String warned = "";
	static int warnings;

	private KuudraSupplies() {
	}

	/** The supply phase (from the start of a run until Elle has all her supplies). */
	static boolean phase() {
		return Kuudra.startAt > 0 && Kuudra.endAt == 0 && !Kuudra.splits.containsKey("Supplies") && Kuudra.running();
	}

	static boolean active() {
		Config c = Config.get();
		return (c.kuudraTentacles || c.kuudraPickup || c.kuudraSafeSpots) && phase();
	}

	static void tick(Minecraft mc) {
		tickCount++;
		if (tickCount % 2 != 0) return;
		if (mc.player == null || mc.level == null || !active()) {
			if (!tentacles.isEmpty() || !supplyList.isEmpty()) reset();
			return;
		}
		Config c = Config.get();
		scan(mc);
		double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
		moving = !Double.isNaN(lastX) && Math.hypot(px - lastX, pz - lastZ) > 0.06;
		lastX = px;
		lastZ = pz;
		reaching.clear();
		for (Tentacle t : tentacles.values()) if (!t.gone() && t.reaches(px, py, pz)) reaching.add(t);
		atSupply = false;
		for (Supply s : supplyList) if (Math.hypot(s.x() - px, s.z() - pz) <= PICKUP_RANGE && Math.abs(s.y() - py) < 6) atSupply = true;
		facing = false;
		for (Tentacle t : reaching) if (Math.abs(relativeYaw(mc, t.x, t.z)) < FACING_DEG) facing = true;

		if (tickCount % 4 == 0) draw(mc, c);
		guard(mc, c);
	}

	static void reset() {
		tentacles.clear();
		supplyList.clear();
		reaching.clear();
		atSupply = moving = facing = false;
		lastX = lastZ = Double.NaN;
		warned = "";
	}

	/** Finds tentacle tips and supply giants around you. */
	static void scan(Minecraft mc) {
		supplyList.clear();
		List<Entity> tips = new ArrayList<>();
		List<double[]> giants = new ArrayList<>();
		for (Entity e : mc.level.getEntitiesOfClass(Entity.class, mc.player.getBoundingBox().inflate(64))) {
			String type = typeName(e);
			if (type.equals("giant")) {
				// the supply hangs off the giant's hand: 4.5 blocks out at 115° round from where it faces (Skyblocker's numbers)
				if (e.getY() >= 67) continue;
				double a = Math.toRadians(e.getYRot() + 115);
				giants.add(new double[]{e.getX() + 4.5 * Math.cos(a), 75, e.getZ() + 4.5 * Math.sin(a)});
			} else if ((type.equals("magma_cube") || type.equals("slime")) && e.isInvisible() && e.getBbWidth() < KUUDRA_WIDTH && !named(e)) tips.add(e);
		}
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
			for (Tentacle t : tentacles.values()) if (!t.gone() && t.reaches(g[0], g[1], g[2])) reach = true;
			supplyList.add(new Supply(g[0], g[1], g[2], reach));
		}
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

	/** Reach edges on the ground near you, a marker on each tip, supplies in green or red, and the safe spots. */
	private static void draw(Minecraft mc, Config c) {
		double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
		if (c.kuudraTentacles) {
			for (Tentacle t : tentacles.values()) {
				if (t.gone()) continue;
				mc.level.addParticle(new DustParticleOptions(DANGER_RGB, 3.0f), t.x, t.y + 0.5, t.z, 0, 0, 0);
				// the edge of its reach at your height: a circle round where it came up
				double dy = py - REACH_Y;
				if (Math.abs(dy) >= REACH) continue;
				double r = Math.sqrt(REACH * REACH - dy * dy);
				int rgb = t.reaches(px, py, pz) ? DANGER_RGB : NEAR_RGB;
				int steps = (int) Math.ceil(2 * Math.PI * r / 1.2);
				for (int i = 0; i < steps; i++) {
					double a = 2 * Math.PI * i / steps, x = t.anchorX + r * Math.cos(a), z = t.anchorZ + r * Math.sin(a);
					if (Math.hypot(x - px, z - pz) > 14) continue;   // only the part of the edge near you
					mc.level.addParticle(new DustParticleOptions(rgb, 1.2f), x, py + 0.2, z, 0, 0, 0);
				}
			}
			for (Supply s : supplyList)
				for (int i = 0; i < 4; i++)
					mc.level.addParticle(new DustParticleOptions(s.inReach() ? DANGER_RGB : CLEAR_RGB, 2.0f), s.x(), s.y() + i * 0.8, s.z(), 0, 0, 0);
		}
		if (c.kuudraSafeSpots) {
			for (int[] s : SAFE_SPOTS) {
				if (Math.hypot(s[0] + 0.5 - px, s[2] + 0.5 - pz) > 30) continue;
				for (int i = 0; i < 3; i++) mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, s[0] + 0.5, s[1] + 1 + i * 0.7, s[2] + 0.5, 0, 0.05, 0);
			}
		}
	}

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

	/** Lines for the Kuudra box during the supply phase. */
	static List<Stonks.Line> hudLines() {
		List<Stonks.Line> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !active()) return out;
		Config c = Config.get();
		if (c.kuudraTentacles || c.kuudraPickup) {
			if (reaching.isEmpty()) out.add(new Stonks.Line("No tentacle can reach you", Stonks.GREEN));
			else {
				Tentacle t = nearest(mc, reaching);
				out.add(new Stonks.Line(reaching.size() + " tentacle" + (reaching.size() == 1 ? "" : "s") + " can reach you · " + arrow(mc, t.x, t.z)
						+ " " + Math.round(Math.hypot(t.x - mc.player.getX(), t.z - mc.player.getZ())) + "m", Stonks.RED));
			}
		}
		if (!supplyList.isEmpty()) {
			int clear = 0;
			Supply best = null;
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
			out.add(new Stonks.Line("Supplies: " + clear + " clear · " + (supplyList.size() - clear) + " in reach", clear > 0 ? Stonks.AQUA : Stonks.GOLD));
			if (best != null && bd > PICKUP_RANGE) out.add(new Stonks.Line("Clear supply " + arrow(mc, best.x(), best.z()) + " " + Math.round(bd) + "m", Stonks.GREEN));
		}
		if (c.kuudraSafeSpots && !reaching.isEmpty()) {
			int[] best = null;
			double bd = Double.MAX_VALUE;
			for (int[] s : SAFE_SPOTS) {
				double d = Math.hypot(s[0] + 0.5 - mc.player.getX(), s[2] + 0.5 - mc.player.getZ());
				if (d < bd) {
					bd = d;
					best = s;
				}
			}
			if (best != null && bd < 40) out.add(new Stonks.Line("Safe spot " + arrow(mc, best[0] + 0.5, best[2] + 0.5) + " " + Math.round(bd) + "m", Stonks.GREEN));
		}
		return out;
	}
}
