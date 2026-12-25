package dev.skyzen;

import com.mojang.blaze3d.Blaze3D;

import java.net.URI;

/** The few things Minecraft 26.3 does differently from the other versions Skyzen is built for. */
final class Compat {
	private Compat() {
	}

	static void openUri(String url) {
		Blaze3D.openUri(URI.create(url));
	}
}
