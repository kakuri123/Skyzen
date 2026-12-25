package dev.skyzen;

import net.minecraft.util.Util;

/** The few things Minecraft 26.2 does differently from the other versions Skyzen is built for. */
final class Compat {
	private Compat() {
	}

	static void openUri(String url) {
		Util.getPlatform().openUri(url);
	}
}
