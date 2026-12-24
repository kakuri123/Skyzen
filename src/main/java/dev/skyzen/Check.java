package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** /sz check: what Skyzen can read from the game right now, so a feature that does nothing can be explained. */
public final class Check {
	/** Chat lines read, and how many of those another mod had hidden or redrawn first. */
	static long lines, rescued;

	private Check() {
	}

	static void show(Consumer<Component> out) {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		out.accept(Component.literal("[SZ] Skyzen " + SkyzenClient.VERSION + (Updates.available() ? " (" + Updates.latest + " is out)" : "")).withStyle(ChatFormatting.GOLD));
		if (c.allOff) line(out, false, "Everything", "turned off in the settings");
		line(out, !Hypixel.island.isEmpty(), "Island", Hypixel.island.isEmpty() ? "not in the tab list" : Hypixel.island);
		line(out, !Hypixel.subArea.isEmpty(), "Area", Hypixel.subArea.isEmpty() ? "not on the sidebar" : Hypixel.subArea);
		line(out, Hypixel.purse >= 0, "Purse", Hypixel.purse >= 0 ? Trackers.num(Hypixel.purse) : "not on the sidebar");
		line(out, lines > 0, "Chat", Trackers.num(lines) + " lines read" + (rescued > 0 ? ", " + Trackers.num(rescued) + " of them hidden by other mods" : ""));
		line(out, Prices.ready(), "Prices", Prices.ready() ? "loaded" : "not loaded yet");
		if (mc.level != null && Kuudra.inKuudra()) line(out, true, "Kuudra", Kuudra.status() + " · " + KuudraSupplies.entitiesSeen + " things loaded nearby");
	}

	private static void line(Consumer<Component> out, boolean ok, String what, String value) {
		out.accept(Component.literal(ok ? "  ✔ " : "  ✘ ").withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED)
				.append(Component.literal(what + ": ").withStyle(ChatFormatting.GRAY)).append(Component.literal(value).withStyle(ChatFormatting.WHITE)));
	}
}
