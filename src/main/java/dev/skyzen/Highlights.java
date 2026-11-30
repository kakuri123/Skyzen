package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Mob highlighter: gives mobs you care about Minecraft's glowing outline (seen through walls), each group in its own
 * colour: your slayer boss, slayer minibosses, rare sea creatures, Diana's rare mobs and any names you add yourself.
 * Hypixel names mobs with floating name tags, so this finds the tag and outlines the mob standing under it.
 */
public final class Highlights {
	static final String[] GROUPS = {"Your slayer boss", "Slayer minibosses", "Rare sea creatures", "Diana rare mobs", "Your list"};
	static final Set<String> MINIBOSSES = Set.of("Revenant Sycophant", "Revenant Champion", "Deformed Revenant", "Atoned Champion", "Atoned Revenant",
			"Tarantula Vermin", "Tarantula Beast", "Mutant Tarantula", "Primordial Jockey", "Primordial Viscount", "Pack Enforcer", "Sven Follower",
			"Sven Alpha", "Follower Soul", "Voidling Devotee", "Voidling Radical", "Voidcrazed Maniac", "Flare Demon", "Kindleheart Demon", "Burningsoul Demon");
	static final List<String> DIANA = List.of("Minos Inquisitor", "Minos Champion", "King Minos", "Sphinx", "Manticore");

	private static int[] ids = new int[0];
	private static int[] cols = new int[0];
	private static List<String> seaNames = List.of();
	private static int ticks;
	/** How many mobs each group has outlined right now, for the settings window. */
	static final int[] counts = new int[GROUPS.length];

	private Highlights() {
	}

	/** Outline colour for this entity, 0 for none. Called every frame from the glow hook, so kept tiny. */
	static int colour(Entity e) {
		int[] local = ids;
		for (int i = 0; i < local.length; i++) if (local[i] == e.getId()) return cols[i];
		return 0;
	}

	static int rgb(int choice) {
		return Slayer.RGB[Math.floorMod(choice, Slayer.RGB.length)];
	}

	static void tick(Minecraft mc) {
		if (++ticks % 5 != 0) return;
		Config c = Config.get();
		boolean any = c.hlBoss || c.hlMiniboss || c.hlSea || c.hlDiana || (c.hlCustomOn && !c.hlCustom.isEmpty());
		java.util.Arrays.fill(counts, 0);
		if (!any || mc.player == null || mc.level == null) {
			ids = new int[0];
			cols = new int[0];
			return;
		}
		if (c.hlSea && seaNames.isEmpty()) seaNames = Catches.creatureNames(4);
		var box = mc.player.getBoundingBox().inflate(48);
		List<ArmorStand> tags = new ArrayList<>();
		List<LivingEntity> mobs = new ArrayList<>();
		for (Entity e : mc.level.getEntitiesOfClass(Entity.class, box)) {
			if (e instanceof ArmorStand a) {
				if (a.getCustomName() != null) tags.add(a);
			} else if (e instanceof LivingEntity l && e != mc.player && !e.isInvisible()) mobs.add(l);   // a hidden boss (T5 Sven inside a wolf) shouldn't glow
		}
		Map<Integer, Integer> found = new HashMap<>();
		List<ArmorStand> minibossFlags = new ArrayList<>();
		for (ArmorStand t : tags) {
			String name = Stonks.clean(t.getCustomName().getString());
			if (name.equals("SLAYER MINIBOSS") || name.equals("SLAYER MINI-BOSS")) minibossFlags.add(t);
		}
		for (ArmorStand t : tags) {
			String name = Stonks.clean(t.getCustomName().getString());
			int group = group(t, name, minibossFlags, c);
			if (group < 0) continue;
			LivingEntity mob = under(t, mobs);
			if (mob == null || found.containsKey(mob.getId())) continue;
			found.put(mob.getId(), rgb(colourFor(group, c)));
			counts[group]++;
		}
		int[] ni = new int[found.size()], nc = new int[found.size()];
		int i = 0;
		for (Map.Entry<Integer, Integer> e : found.entrySet()) {
			ni[i] = e.getKey();
			nc[i++] = e.getValue();
		}
		cols = nc;
		ids = ni;
	}

	/** Which group this name tag belongs to, or -1. */
	static int group(ArmorStand t, String name, List<ArmorStand> minibossFlags, Config c) {
		if (c.hlBoss && t.getId() == SlayerTracker.bossTagId) return 0;
		if (!name.contains("❤")) return -1;   // only mob tags (they show health)
		if (c.hlMiniboss) {
			for (String m : MINIBOSSES) if (name.contains(m)) return 1;
			for (ArmorStand f : minibossFlags) {
				double dx = f.getX() - t.getX(), dz = f.getZ() - t.getZ(), dy = f.getY() - t.getY();
				if (dx * dx + dz * dz < 0.36 && Math.abs(dy) < 1.2) return 1;
			}
		}
		if (c.hlSea) for (String s : seaNames) if (name.contains(s)) return 2;
		if (c.hlDiana) for (String s : DIANA) if (name.contains(s)) return 3;
		if (c.hlCustomOn) {
			String low = name.toLowerCase(Locale.ROOT);
			for (String s : c.hlCustom) if (!s.isBlank() && low.contains(s.toLowerCase(Locale.ROOT))) return 4;
		}
		return -1;
	}

	private static int colourFor(int group, Config c) {
		return switch (group) {
			case 0 -> c.hlBossColour;
			case 1 -> c.hlMinibossColour;
			case 2 -> c.hlSeaColour;
			case 3 -> c.hlDianaColour;
			default -> c.hlCustomColour;
		};
	}

	/** The mob a name tag floats over: the nearest one right below it (big mobs have their tag higher up). */
	static LivingEntity under(ArmorStand tag, List<LivingEntity> mobs) {
		LivingEntity best = null;
		double bd = 1.2 * 1.2;
		for (LivingEntity m : mobs) {
			double dx = tag.getX() - m.getX(), dz = tag.getZ() - m.getZ(), dy = tag.getY() - m.getY();
			double d = dx * dx + dz * dz;
			if (dy > -0.2 && dy < 5 && d < bd) {
				bd = d;
				best = m;
			}
		}
		return best;
	}

	// ---------- /sz highlight ----------

	static Component add(String name) {
		Config c = Config.get();
		String n = name.trim();
		if (n.isEmpty()) return Component.literal("[SZ] Give a name: /sz highlight add Thunder").withStyle(ChatFormatting.GRAY);
		for (String s : c.hlCustom) if (s.equalsIgnoreCase(n)) return Component.literal("[SZ] \"" + n + "\" is already on your list.").withStyle(ChatFormatting.GRAY);
		c.hlCustom.add(n);
		c.hlCustomOn = true;
		Config.save();
		return Component.literal("[SZ] Highlighting mobs named \"" + n + "\" (" + Slayer.COLOURS[Math.floorMod(c.hlCustomColour, Slayer.COLOURS.length)].toLowerCase(Locale.ROOT) + ").").withStyle(ChatFormatting.GREEN);
	}

	static Component remove(String name) {
		Config c = Config.get();
		boolean gone = c.hlCustom.removeIf(s -> s.equalsIgnoreCase(name.trim()));
		Config.save();
		return Component.literal(gone ? "[SZ] Stopped highlighting \"" + name.trim() + "\"." : "[SZ] \"" + name.trim() + "\" isn't on your list. /sz highlight lists it.").withStyle(gone ? ChatFormatting.GOLD : ChatFormatting.GRAY);
	}

	static void showList(FabricClientCommandSource src) {
		Config c = Config.get();
		src.sendFeedback(Component.literal("[SZ] Mob highlighter").withStyle(ChatFormatting.GOLD));
		boolean[] on = {c.hlBoss, c.hlMiniboss, c.hlSea, c.hlDiana, c.hlCustomOn};
		int[] col = {c.hlBossColour, c.hlMinibossColour, c.hlSeaColour, c.hlDianaColour, c.hlCustomColour};
		for (int i = 0; i < GROUPS.length; i++)
			src.sendFeedback(Component.literal("  " + GROUPS[i] + ": " + (on[i] ? Slayer.COLOURS[Math.floorMod(col[i], Slayer.COLOURS.length)].toLowerCase(Locale.ROOT) + " · " + counts[i] + " outlined now" : "off"))
					.withStyle(on[i] ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
		src.sendFeedback(Component.literal("  Your list: " + (c.hlCustom.isEmpty() ? "empty" : String.join(", ", c.hlCustom))).withStyle(ChatFormatting.GRAY));
		src.sendFeedback(Component.literal("  /sz highlight add <name> · /sz highlight remove <name> · /sz highlight clear").withStyle(ChatFormatting.DARK_GRAY));
	}

	static String listText() {
		List<String> l = Config.get().hlCustom;
		return l.isEmpty() ? "Empty" : l.size() + ": " + String.join(", ", l);
	}

	static int total() {
		int n = 0;
		for (int x : counts) n += x;
		return n;
	}
}
