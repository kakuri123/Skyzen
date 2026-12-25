package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Drop guard: pressing Q on something worth more than your limit (in your hand or in your inventory) does nothing the
 * first time and says what it's worth; press Q again within 3 seconds to really drop it.
 */
public final class DropGuard {
	static final String[] LIMIT_CHOICES = {"100k+", "1M+", "10M+", "100M+"};
	static final double[] LIMITS = {100_000, 1_000_000, 10_000_000, 100_000_000};
	static final long WINDOW = 3000;
	private static String armedId = "";
	private static long armedAt;
	static int saved;

	private DropGuard() {
	}

	/** From the Q key with an item in your hand. False keeps it. */
	public static boolean allowHandDrop(ItemStack st, boolean wholeStack) {
		return allow(st, wholeStack, System.currentTimeMillis());
	}

	static boolean allow(ItemStack st, boolean wholeStack, long now) {
		Config c = Config.get();
		if (!c.dropGuard || c.allOff || st == null || st.isEmpty()) return true;
		String id = Prices.key(st);
		if (id.isEmpty()) return true;
		double each = Prices.price(id), worth = each * (wholeStack ? st.getCount() : 1);
		if (worth < LIMITS[Math.floorMod(c.dropGuardLimit, LIMITS.length)]) return true;
		if (id.equals(armedId) && now - armedAt < WINDOW) {
			armedId = "";
			return true;
		}
		armedId = id;
		armedAt = now;
		saved++;
		Trophies.unlock("mo_guard");
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Kept " + Stonks.clean(st.getHoverName().getString()) + " (worth " + Flips.coins(worth) + ") · press Q again to drop it")
				.withStyle(ChatFormatting.GOLD));
		return false;
	}
}
