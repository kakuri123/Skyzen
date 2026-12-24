package dev.skyzen;

import net.minecraft.ChatFormatting;

/**
 * Hypixel now draws its icons with its own resource pack: the ⏣ in front of your area, the ❤ after your health, the ✯ in
 * "Magic Find", the gem and mob-type icons in names are all private characters (U+E000 to U+F8FF) that mean nothing on
 * their own. This turns text from Hypixel back into plain text Skyzen can read: the icons it cares about become the old
 * symbols, the rest are dropped.
 */
public final class Glyphs {
	private Glyphs() {
	}

	private static char plain(char c) {
		return switch (c) {
			case '\uE067' -> '⏣';   // your area
			case '\uE020' -> 'ф';   // your area in the Rift
			case '\uE010' -> '❤';
			case '\uE008' -> '❈';
			case '\uE003' -> '✎';
			case '\uE01A' -> '✯';
			default -> 0;
		};
	}

	static boolean icon(char c) {
		return c >= '\uE000' && c <= '\uF8FF';
	}

	/** The text without colour codes or icons, with ordinary spaces. Null stays null. */
	static String clean(String s) {
		String t = ChatFormatting.stripFormatting(s);
		if (t == null) return null;
		boolean odd = false;
		for (int i = 0; i < t.length() && !odd; i++) odd = icon(t.charAt(i)) || t.charAt(i) == '\u00A0';
		if (!odd) return t;
		StringBuilder b = new StringBuilder(t.length());
		for (int i = 0; i < t.length(); i++) {
			char c = t.charAt(i);
			if (c == '\u00A0') c = ' ';
			if (!icon(c)) {
				b.append(c);
				continue;
			}
			char p = plain(c);
			if (p != 0) b.append(p);
			// a dropped icon takes the space after it along, so "DROP! ◆ Fine Citrine" doesn't end up with two spaces
			else if (i + 1 < t.length() && (t.charAt(i + 1) == ' ' || t.charAt(i + 1) == '\u00A0') && (b.length() == 0 || b.charAt(b.length() - 1) == ' ')) i++;
		}
		return b.toString();
	}
}
