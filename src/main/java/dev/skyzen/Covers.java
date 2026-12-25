package dev.skyzen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** The leather your binder is bound in. New colours unlock as you collect cards; you pick one on the first page. */
final class Covers {
	private static final int ALL_SECRETS = -1, EVERYTHING = -2;

	/** need: how many cards unlock it, or one of the special ones above. */
	record Cover(String id, String name, int colour, int need) {
		boolean open() {
			if (need == ALL_SECRETS) return Trophies.countIn(Trophies.SETS.size() - 1) == 9;
			return need == EVERYTHING ? Trophies.has("all") : Trophies.count() >= need;
		}

		String how() {
			return need == ALL_SECRETS ? "find every secret card" : need == EVERYTHING ? "get Completionist" : need + " cards";
		}

		/** What to tint the grey hide with (it's drawn at two thirds brightness). */
		int tint(long now) {
			int c = id.equals("prism") ? DropCard.mix(DropCard.hue(now % 24_000 / 24_000f), 0xFF202020, 0.35f) : colour;
			int out = 0xFF000000;
			for (int s = 0; s <= 16; s += 8) out |= Math.min(255, (c >> s & 255) * 3 / 2) << s;
			return out;
		}
	}

	static final List<Cover> ALL = List.of(
			new Cover("royal", "Royal purple", 0xFF43245F, 0),
			new Cover("crimson", "Crimson", 0xFF7A1626, 15),
			new Cover("forest", "Forest", 0xFF1F4F30, 30),
			new Cover("ocean", "Ocean", 0xFF17466E, 45),
			new Cover("midnight", "Midnight", 0xFF1A1C2C, 60),
			new Cover("rose", "Rose", 0xFFA24E6C, 75),
			new Cover("ivory", "Ivory", 0xFFA89A78, 90),
			new Cover("gold", "Solid gold", 0xFFB07E22, 105),
			new Cover("void", "Void", 0xFF100820, ALL_SECRETS),
			new Cover("prism", "Prism", 0xFFFF7AC8, EVERYTHING));

	private Covers() {
	}

	/** The one you're using. */
	static Cover now() {
		for (Cover c : ALL) if (c.id().equals(Config.get().binderCover) && c.open()) return c;
		return ALL.get(0);
	}

	static void pick(Cover c) {
		if (!c.open()) return;
		Config.get().binderCover = c.id();
		Config.save();
	}

	/** Part of a piece of leather ("open" or "cover") with its stitching and metal on top. */
	static void draw(GuiGraphicsExtractor g, String what, float x, float y, float w, float h, float u, float us, long now) {
		Cover c = now();
		TrophyCard.tex(g, TrophyCard.ui(what + "_hide"), x, y, w, h, u, 0, us, 1, c.tint(now));
		if (c.id().equals("void")) {   // looking out into space
			float far = now % 90_000 / 90_000f;
			TrophyCard.tex(g, TrophyCard.ui("stars"), x, y, w, h, far, far * 0.5f, w / 90, h / 90, 0xD0FFFFFF);
			TrophyCard.tex(g, TrophyCard.ui("stars"), x, y, w, h, 1 - far * 2 % 1, 0.4f, w / 150, h / 150, 0x90FFFFFF);
		}
		TrophyCard.tex(g, TrophyCard.ui(what), x, y, w, h, u, 0, us, 1, 0xFFFFFFFF);
	}
}
