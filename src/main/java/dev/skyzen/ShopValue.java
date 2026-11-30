package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Currency shops (Bits, Copper, Motes, Pelts, North Stars): what each item would sell for in coins per point you spend,
 * with the three best buys in the open shop marked gold, silver and bronze.
 */
public final class ShopValue {
	/** "4,000 Bits", "35 Copper", "1.5k Motes" (the line under "Cost"). */
	static final Pattern COST = Pattern.compile("^([\\d,]+(?:\\.\\d+)?)([kKmM]?) (Bits|Copper|Motes|Pelts|North Stars)$");
	static final Pattern COUNT_SUFFIX = Pattern.compile("^(.+?) x(\\d+)$");
	static final int[] MEDALS = {0xFFFFD700, 0xFFD0D8E0, 0xFFCD7F32};

	/** One priced item in the open shop. */
	record Offer(String name, String id, double coins, double cost, String currency, int rank, int of) {
		double perPoint() {
			return coins / cost;
		}
	}

	private static Map<ItemStack, Offer> offers = new IdentityHashMap<>();
	private static Object screen;
	private static int ticks;

	private ShopValue() {
	}

	/** Re-reads the open shop about once a second. */
	static void tick(Minecraft mc) {
		if (++ticks % 20 != 0 && mc.gui.screen() == screen) return;
		screen = mc.gui.screen();
		if (!Config.get().shopValue || mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) {
			if (!offers.isEmpty()) offers = new IdentityHashMap<>();
			return;
		}
		List<ItemStack> stacks = new ArrayList<>();
		for (Slot slot : s.getMenu().slots) if (slot.container != mc.player.getInventory() && slot.hasItem()) stacks.add(slot.getItem());
		offers = rank(stacks);
	}

	/** Prices every shop item and ranks them by coins per point (within each currency). */
	static Map<ItemStack, Offer> rank(List<ItemStack> stacks) {
		List<ItemStack> keys = new ArrayList<>();
		List<Offer> raw = new ArrayList<>();
		for (ItemStack st : stacks) {
			Offer o = price(st);
			if (o == null) continue;
			keys.add(st);
			raw.add(o);
		}
		Map<ItemStack, Offer> out = new IdentityHashMap<>();
		for (int i = 0; i < raw.size(); i++) {
			Offer o = raw.get(i);
			int better = 0, same = 0;
			for (Offer p : raw) {
				if (!p.currency().equals(o.currency())) continue;
				same++;
				if (p.perPoint() > o.perPoint()) better++;
			}
			out.put(keys.get(i), new Offer(o.name(), o.id(), o.coins(), o.cost(), o.currency(), better + 1, same));
		}
		return out;
	}

	/** What one shop item is worth and costs, or null if it isn't for sale in a currency we know or has no price. */
	static Offer price(ItemStack st) {
		if (st == null || st.isEmpty()) return null;
		List<String> lore = Stonks.lore(st);
		double cost = 0;
		String currency = null;
		for (int i = 0; i < lore.size(); i++) {
			if (!lore.get(i).strip().equals("Cost")) continue;
			for (int j = i + 1; j < lore.size() && !lore.get(j).isBlank(); j++) {
				Matcher m = COST.matcher(lore.get(j).strip());
				if (m.matches()) {
					cost = Double.parseDouble(m.group(1).replace(",", "")) * switch (m.group(2).toLowerCase(Locale.ROOT)) {
						case "k" -> 1_000;
						case "m" -> 1_000_000;
						default -> 1;
					};
					currency = m.group(3);
				} else if (lore.get(j).toLowerCase(Locale.ROOT).contains("coins")) return null;   // costs coins as well: not a clean comparison
			}
			break;
		}
		if (currency == null || cost <= 0) return null;
		String name = Stonks.clean(st.getHoverName().getString());
		int count = Math.max(1, st.getCount());
		Matcher cm = COUNT_SUFFIX.matcher(name);
		if (cm.matches()) {   // "Kismet Feather x2"
			name = cm.group(1);
			count = Math.max(count, Integer.parseInt(cm.group(2)));
		}
		String id = Prices.key(st);
		if (id.isEmpty() || Prices.price(id) <= 0) {
			String byName = Prices.idForName(name);
			if (byName != null) id = byName;
		}
		double each = Prices.price(id);
		if (each <= 0) return null;
		return new Offer(name, id, each * count, cost, currency, 0, 0);
	}

	/** Medal colour for a slot in the open shop (best three buys), or 0. */
	static int medal(ItemStack st) {
		Offer o = offers.get(st);
		if (o == null || o.rank() > 3 || o.of() < 2) return 0;
		return MEDALS[o.rank() - 1];
	}

	static void tooltip(ItemStack st, List<Component> lines) {
		if (!Config.get().shopValue || !Prices.ready()) return;
		Offer o = offers.get(st);
		if (o == null) o = price(st);
		if (o == null) return;
		String unit = o.currency().endsWith("s") ? o.currency().substring(0, o.currency().length() - 1) : o.currency();
		lines.add(Component.literal("≈ " + Values.coins(o.perPoint()) + " coins per " + unit).withStyle(ChatFormatting.GOLD)
				.append(Component.literal(" · sells for " + Flips.coins(o.coins())).withStyle(ChatFormatting.GRAY)));
		if (o.of() > 1)
			lines.add(Component.literal(o.rank() == 1 ? "Best buy in this shop" : "#" + o.rank() + " of " + o.of() + " here").withStyle(o.rank() <= 3 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
	}
}
