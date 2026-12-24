package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Item prices: lowest BIN, bazaar and NPC price on every item's tooltip, the value of the chest or backpack you have open
 * (press V), /sz price to look anything up, and /sz value for what your inventory is worth.
 */
public final class Values {
	private Values() {
	}

	static boolean wantsPrices() {
		Config c = Config.get();
		return c.priceTooltips || c.npcMarker || c.upgradeTips || c.shopValue || c.dropGuard || c.rareDrops != 0 || c.dropCards != 0 || c.wheelEnabled;
	}

	/** Adds price lines under an item's tooltip. */
	static void tooltip(ItemStack stack, List<Component> lines) {
		Config c = Config.get();
		if (!c.priceTooltips || stack == null || stack.isEmpty()) return;
		String id = Prices.key(stack);
		if (id.isEmpty()) return;
		Prices.keepFresh();
		if (!Prices.ready()) {
			lines.add(Component.literal("Prices loading…").withStyle(ChatFormatting.DARK_GRAY));
			return;
		}
		int n = Math.max(1, stack.getCount());
		boolean stackLine = c.tipStack && n > 1;
		double[] bz = Prices.bazaar(id);
		if (c.tipBazaar && bz != null && (bz[0] > 0 || bz[1] > 0)) {
			double buy = bz[1] > 0 ? bz[1] + 0.1 : 0, sell = bz[0];
			lines.add(Component.literal("Bazaar: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal("buy " + coins(buy) + " · sell " + coins(sell)).withStyle(ChatFormatting.YELLOW)));
			if (stackLine) lines.add(Component.literal("  ×" + n + ": buy " + coins(buy * n) + " · sell " + coins(sell * n)).withStyle(ChatFormatting.GRAY));
		}
		double bin = Prices.bin(id);
		if (c.tipBin && bin > 0 && bz == null) {
			lines.add(Component.literal("Lowest BIN: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(coins(bin)).withStyle(ChatFormatting.YELLOW)));
			if (stackLine) lines.add(Component.literal("  ×" + n + ": " + coins(bin * n)).withStyle(ChatFormatting.GRAY));
		}
		double npc = Prices.npc(id);
		if (c.tipNpc && npc > 0)
			lines.add(Component.literal("NPC sell: " + coins(npc) + (stackLine ? " (×" + n + ": " + coins(npc * n) + ")" : "")).withStyle(ChatFormatting.DARK_GRAY));
	}

	/** Coins with a decimal for small amounts (bazaar prices like 4.2). */
	static String coins(double v) {
		if (v > 0 && v < 100) return String.format(java.util.Locale.ROOT, v < 10 ? "%.1f" : "%.0f", v);
		return Flips.coins(v);
	}

	/** What one stack is worth: bazaar (per your "value items at" setting), else lowest BIN, else NPC. */
	static double worth(ItemStack st) {
		String id = Prices.key(st);
		return id.isEmpty() ? 0 : Prices.price(id) * st.getCount();
	}

	// ---------- the value key in menus ----------

	/** Values everything in the open chest/backpack/storage (not your own inventory) and says it in chat. */
	static void showMenu(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Prices.keepFresh();
		List<ItemStack> items = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
			items.add(slot.getItem());
		}
		String title = Stonks.clean(screen.getTitle().getString());
		report(title.isEmpty() ? "This menu" : title, items);
	}

	/** /sz value: your inventory and what you're wearing. */
	static void showInventory(FabricClientCommandSource src) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Prices.keepFresh();
		List<ItemStack> items = new ArrayList<>();
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st != null && !st.isEmpty()) items.add(st);
		}
		report("Your inventory", items);
	}

	private static void report(String what, List<ItemStack> items) {
		if (!Prices.ready()) {
			Trackers.chat(Component.literal("[SZ] Prices are still loading. Try again in a few seconds.").withStyle(ChatFormatting.GRAY));
			return;
		}
		Map<String, double[]> byId = new LinkedHashMap<>();   // id -> {count, coins}
		double total = 0;
		int counted = 0;
		for (ItemStack st : items) {
			String id = Prices.key(st);
			if (id.isEmpty()) continue;
			double v = Prices.price(id) * st.getCount();
			if (v <= 0) continue;
			double[] e = byId.computeIfAbsent(id, k -> new double[2]);
			e[0] += st.getCount();
			e[1] += v;
			total += v;
			counted += st.getCount();
		}
		if (byId.isEmpty()) {
			Trackers.chat(Component.literal("[SZ] " + what + ": nothing with a price.").withStyle(ChatFormatting.GRAY));
			return;
		}
		Trackers.chat(Component.literal("[SZ] " + what + " is worth ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(Flips.coins(total)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
				.append(Component.literal(" · " + Trackers.num(counted) + " item" + (counted == 1 ? "" : "s")).withStyle(ChatFormatting.GRAY)));
		List<Map.Entry<String, double[]>> top = new ArrayList<>(byId.entrySet());
		top.sort((a, b) -> Double.compare(b.getValue()[1], a.getValue()[1]));
		for (Map.Entry<String, double[]> e : top.subList(0, Math.min(6, top.size()))) {
			long n = Math.round(e.getValue()[0]);
			Trackers.chat(Component.literal("  " + Prices.name(e.getKey()) + (n > 1 ? " ×" + Trackers.num(n) : "") + "  ").withStyle(ChatFormatting.WHITE)
					.append(Component.literal(Flips.coins(e.getValue()[1])).withStyle(ChatFormatting.GOLD)));
		}
		if (top.size() > 6) Trackers.chat(Component.literal("  and " + (top.size() - 6) + " more").withStyle(ChatFormatting.DARK_GRAY));
	}

	// ---------- /sz price ----------

	static void lookup(FabricClientCommandSource src, String typed) {
		Prices.keepFresh();
		if (!Prices.ready()) {
			src.sendFeedback(Component.literal("[SZ] Prices are still loading. Try again in a few seconds.").withStyle(ChatFormatting.GRAY));
			return;
		}
		String id = Prices.search(typed);
		if (id == null) {
			src.sendFeedback(Component.literal("[SZ] No item called \"" + typed.trim() + "\".").withStyle(ChatFormatting.GRAY));
			return;
		}
		src.sendFeedback(Component.literal("[SZ] " + Prices.name(id)).withStyle(ChatFormatting.GOLD).append(Component.literal("  " + id).withStyle(ChatFormatting.DARK_GRAY)));
		double[] bz = Prices.bazaar(id);
		boolean any = false;
		if (bz != null && (bz[0] > 0 || bz[1] > 0)) {
			src.sendFeedback(Component.literal("  Bazaar: buy " + coins(bz[1] > 0 ? bz[1] + 0.1 : 0) + " · sell offer " + coins(bz[1]) + " · instant sell " + coins(bz[0])).withStyle(ChatFormatting.YELLOW));
			if (bz[0] > 0) src.sendFeedback(Component.literal("  ×64 instant sell " + Flips.coins(bz[0] * 64) + " · ×71,680 (a sack-full) " + Flips.coins(bz[0] * 71_680)).withStyle(ChatFormatting.GRAY));
			any = true;
		}
		double bin = Prices.bin(id);
		if (bin > 0) {
			src.sendFeedback(Component.literal("  Lowest BIN: " + Flips.coins(bin)).withStyle(ChatFormatting.YELLOW));
			any = true;
		}
		double npc = Prices.npc(id);
		if (npc > 0) {
			src.sendFeedback(Component.literal("  NPC sell: " + coins(npc)).withStyle(ChatFormatting.GRAY));
			any = true;
		}
		if (!any) src.sendFeedback(Component.literal("  No price for it right now (not on the bazaar or the auction house).").withStyle(ChatFormatting.GRAY));
	}
}
