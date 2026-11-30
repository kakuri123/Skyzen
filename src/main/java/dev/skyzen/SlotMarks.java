package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Colours drawn behind items in menus: accessories missing an enrichment (whole slot) or a recombobulator (bar on top),
 * items an NPC pays more for than the market (green bar underneath), and the best three buys in a Bits/Copper/Motes
 * shop (a gold, silver or bronze corner).
 */
public final class SlotMarks {
	/** Bazaar sell tax and the auction house fees, roughly. */
	static final double BZ_TAX = 0.0125, AH_FEES = 0.02;
	private static final double[] NONE = new double[0];
	/** Worked out once per stack every couple of seconds: menus redraw every frame. */
	private static final Map<ItemStack, double[]> NPC_CACHE = new WeakHashMap<>();
	private static long cacheAt;

	private SlotMarks() {
	}

	/** Called for every slot just before its item is drawn (from the menu screen mixin). */
	public static void draw(GuiGraphicsExtractor g, Slot slot) {
		if (slot == null || !slot.hasItem() || SkyzenClient.off()) return;
		try {
			ItemStack st = slot.getItem();
			int x = slot.x, y = slot.y;
			int fill = Gear.slotFill(st);
			if (fill != 0) g.fill(x, y, x + 16, y + 16, fill);
			int bar = Gear.slotBar(st);
			if (bar != 0) g.fill(x, y, x + 16, y + 2, bar);
			if (Config.get().npcMarker && npcBetter(st) != null) g.fill(x, y + 14, x + 16, y + 16, 0xE055FF55);
			int medal = ShopValue.medal(st);
			if (medal != 0) {
				g.fill(x, y, x + 6, y + 2, medal);
				g.fill(x, y, x + 2, y + 6, medal);
			}
		} catch (RuntimeException e) {
			SkyzenClient.LOGGER.debug("[Skyzen] Slot colour failed", e);
		}
	}

	/** {NPC price, what the market pays after tax, 1 if that's the bazaar} when an NPC pays clearly more, else null. */
	static double[] npcBetter(ItemStack st) {
		if (!Prices.ready() || st == null || st.isEmpty()) return null;
		long now = System.currentTimeMillis();
		if (now - cacheAt > 2000) {
			NPC_CACHE.clear();
			cacheAt = now;
		}
		double[] hit = NPC_CACHE.get(st);
		if (hit == null) {
			hit = work(st);
			NPC_CACHE.put(st, hit == null ? NONE : hit);
		}
		return hit == null || hit.length == 0 ? null : hit;
	}

	private static double[] work(ItemStack st) {
		String id = Prices.key(st);
		if (id.isEmpty()) return null;
		double npc = Prices.npc(id);
		if (npc <= 0) return null;
		double bz = Prices.topBuyOrder(id), market;
		boolean bazaar = Prices.bazaar(id) != null;
		if (bazaar) market = bz * (1 - BZ_TAX);
		else market = Prices.bin(id) * (1 - AH_FEES);
		if (market <= 0 || npc < market * 1.05) return null;
		return new double[]{npc, market, bazaar ? 1 : 0};
	}

	static void tooltip(ItemStack st, List<Component> lines) {
		if (!Config.get().npcMarker) return;
		double[] n = npcBetter(st);
		if (n == null) return;
		int count = Math.max(1, st.getCount());
		String where = n[2] == 1 ? "bazaar" : "auction house";
		lines.add(Component.literal("NPC pays more: " + Values.coins(n[0]) + " vs " + Values.coins(n[1]) + " on the " + where).withStyle(ChatFormatting.GREEN)
				.append(Component.literal(count > 1 ? " (+" + Flips.coins((n[0] - n[1]) * count) + " for this stack)" : "").withStyle(ChatFormatting.DARK_GREEN)));
	}
}
