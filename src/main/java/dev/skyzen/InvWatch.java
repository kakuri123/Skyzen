package dev.skyzen;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Inventory watch: warns once when your inventory fills up (new drops start going to your stash instead) and keeps a
 * reminder of what's in your stash until you pick it up.
 */
public final class InvWatch {
	/** "You have 3 items stashed away!" · "You have 1,204 materials stashed away!" */
	static final Pattern STASH = Pattern.compile("^You have ([\\d,]+) (item|material)s? stashed away!*$");
	/** Picking it up: "You picked up 3 items from your item stash!" and the like. */
	static final Pattern PICKED = Pattern.compile("^(?:You picked up .*stash.*|Your (?:item|material) stash is (?:now )?empty.*)$");
	static final long STASH_FORGET = 15 * 60_000;

	static int free = -1;
	static boolean full;
	private static long fullSince, notFullSince;
	private static boolean warned;
	static int stashItems, stashMaterials;
	static long stashAt;
	private static int ticks;
	/** The clock (tests swap it). */
	static java.util.function.LongSupplier clock = System::currentTimeMillis;

	private InvWatch() {
	}

	static void tick(Minecraft mc) {
		if (++ticks % 10 != 0 || mc.player == null) return;
		long now = clock.getAsLong();
		var inv = mc.player.getInventory();
		int empty = 0, n = Math.min(36, inv.getContainerSize());
		for (int i = 0; i < n; i++) {
			ItemStack st = inv.getItem(i);
			if (st == null || st.isEmpty()) empty++;
		}
		free = empty;
		boolean nowFull = empty == 0;
		if (nowFull && !full) fullSince = now;
		if (!nowFull && full) notFullSince = now;
		full = nowFull;
		Config c = Config.get();
		// warn once each time it fills up; it has to have had room for 10 seconds before it warns again, so shuffling
		// stacks around doesn't set it off over and over
		if (full && !warned && now - fullSince >= 1000) {
			warned = true;
			if (c.invFullWarn) {
				Catches.showTitle("INVENTORY FULL", "New drops go to your stash", 0xFFFF5555, 2500);
				if (c.notifySound >= 0) mc.execute(() -> Fishing.playAlert(c.notifySound));
			}
		}
		if (!full && warned && now - notFullSince > 10_000) warned = false;
		if (stashAt > 0 && now - stashAt > STASH_FORGET) stashItems = stashMaterials = 0;
	}

	/** Chat line (clean text). */
	static void onChat(String clean) {
		String t = clean.strip();
		Matcher m = STASH.matcher(t);
		if (m.matches()) {
			int n = Integer.parseInt(m.group(1).replace(",", ""));
			if (m.group(2).equals("item")) stashItems = n;
			else stashMaterials = n;
			stashAt = clock.getAsLong();
			return;
		}
		if (PICKED.matcher(t).matches()) {
			stashItems = stashMaterials = 0;
			stashAt = 0;
		}
	}

	static boolean visible() {
		Config c = Config.get();
		return c.invBox.enabled && (full || (free >= 0 && free <= 2) || stashItems + stashMaterials > 0);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Inventory", Stonks.GOLD));
		if (preview && !full && (free < 0 || free > 2) && stashItems <= 0 && stashMaterials <= 0) {   // nothing to say right now: an example
			out.add(new Stonks.Line("FULL · drops go to your stash", Stonks.RED));
			out.add(new Stonks.Line("Stash: 12 items · /pickupstash", Stonks.AQUA));
			return out;
		}
		if (full) out.add(new Stonks.Line("FULL · drops go to your stash", Stonks.RED));
		else if (free >= 0 && free <= 2) out.add(new Stonks.Line(free + " slot" + (free == 1 ? "" : "s") + " free", Stonks.GOLD));
		if (stashItems > 0) out.add(new Stonks.Line("Stash: " + Trackers.num(stashItems) + " item" + (stashItems == 1 ? "" : "s") + " · /pickupstash", Stonks.AQUA));
		if (stashMaterials > 0) out.add(new Stonks.Line("Stash: " + Trackers.num(stashMaterials) + " material" + (stashMaterials == 1 ? "" : "s") + " · /pickupstash", Stonks.AQUA));
		return out;
	}
}
