package dev.skyzen;

import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel says "RARE DROP!" for potatoes. This reads every wording of those lines, works out what the item is worth, and
 * decides whether it's actually rare: it has to be worth enough (you choose how much). Something that can't be priced only
 * counts when Hypixel calls it CRAZY RARE, INSANE or RNGESUS, or when it's a pet.
 */
public final class Drops {
	/**
	 * "RARE DROP! Volta (+245% ✯ Magic Find)", "VERY RARE DROP! (4x Hamster Wheel) (+180% ✯ Magic Find)", "RARE DROP! You dug
	 * out a Griffin Feather!", "CRAZY RARE DROP! You dropped 2x Compacted Moonflower!", "RARE DROP! Enchanted Book (Chimera I)",
	 * "RARE DROP! Mantid Claw (+350)", "PET DROP! Ender Dragon".
	 */
	private static final Pattern LINE = Pattern.compile("^(?!.*: )((?:[A-Z]+ )*?[A-Z]+) DROP!\\s+(.+?)\\s*$");
	private static final Pattern BONUS = Pattern.compile("\\s*\\(\\+([\\d,.]+)(%?)[^()]*\\)$");
	/** The "(2)" some chat mods put behind a repeated line. */
	private static final Pattern REPEAT = Pattern.compile("\\s+\\(\\d+\\)$");
	private static final Pattern YOU = Pattern.compile("^You (?:dug out|dropped|found|got|caught)(?: an?)? ");
	private static final Pattern COUNT = Pattern.compile("^([\\d,]+)x (.+)$");
	private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+)\\)$");
	private static final Pattern ROMAN = Pattern.compile("^(.+) (X|IX|IV|V?I{0,3})$");
	static final String[] MIN_CHOICES = {"Every drop", "100k+", "250k+", "1M+", "5M+", "10M+"};
	static final double[] MIN = {0, 100_000, 250_000, 1_000_000, 5_000_000, 10_000_000};

	/** One drop line: Hypixel's wording ("VERY RARE"), the item, how many, and your Magic Find ("+245%", or empty). */
	record Drop(String kind, String name, long count, String mf) {
		boolean big() {
			return Drops.big(kind);
		}

		boolean pet() {
			return kind.contains("PET") || name.endsWith(" Pet");
		}
	}

	private Drops() {
	}

	static boolean big(String kind) {
		return kind.contains("CRAZY") || kind.contains("INSANE") || kind.contains("RNGESUS");
	}

	/** Reads a chat line (clean text), or null if it isn't a drop. */
	static Drop parse(String line) {
		Matcher m = LINE.matcher(line);
		if (!m.matches()) return null;
		String kind = m.group(1).trim(), s = REPEAT.matcher(m.group(2)).replaceFirst("").trim(), mf = "";
		if (kind.equals("FLOOR")) return null;   // "FLOOR DROP! You found Fig Log x465 on the ground!"
		Matcher b = BONUS.matcher(s);
		if (b.find()) {
			if (!b.group(2).isEmpty()) mf = "+" + b.group(1) + "%";
			s = s.substring(0, b.start()).trim();
		}
		s = YOU.matcher(s).replaceFirst("");
		if (s.endsWith("!")) s = s.substring(0, s.length() - 1).trim();
		if (s.startsWith("(") && s.endsWith(")")) s = s.substring(1, s.length() - 1).trim();
		long n = 1;
		Matcher c = COUNT.matcher(s);
		if (c.matches()) {
			n = Long.parseLong(c.group(1).replace(",", ""));
			s = c.group(2);
		}
		s = s.replaceFirst("^[^\\p{L}\\p{N}]+", "").trim();
		Matcher book = BOOK.matcher(s);
		if (book.matches()) s = book.group(1);
		return s.isEmpty() ? null : new Drop(kind, s, n, mf);
	}

	/** SkyBlock ID (or price key) for a drop's name, "" if there's nothing to price it with. */
	static String id(Drop d, int rarity) {
		String id = Prices.idForName(d.name());
		if (id != null) return id;
		String n = d.name();
		if (d.pet()) return "LVL_1_" + Catches.RARITIES[Math.max(0, Math.min(5, rarity))] + "_" + snake(n.replaceFirst(" Pet$", ""));
		Matcher r = ROMAN.matcher(n);
		if (r.matches() && !r.group(2).isEmpty()) {
			String base = snake(r.group(1));
			int lvl = roman(r.group(2));
			for (String p : new String[]{"ENCHANTMENT_", "ENCHANTMENT_ULTIMATE_"}) if (Prices.price(p + base + "_" + lvl) > 0) return p + base + "_" + lvl;
		}
		if (n.endsWith(" Shard")) {
			String shard = "SHARD_" + snake(n.substring(0, n.length() - 6));
			if (Prices.price(shard) > 0) return shard;
		}
		return "";
	}

	static String snake(String s) {
		return s.toUpperCase(Locale.ROOT).replace("'", "").replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
	}

	static int roman(String s) {
		return switch (s) {
			case "I" -> 1;
			case "II" -> 2;
			case "III" -> 3;
			case "IV" -> 4;
			case "V" -> 5;
			case "VI" -> 6;
			case "VII" -> 7;
			case "VIII" -> 8;
			case "IX" -> 9;
			case "X" -> 10;
			default -> 0;
		};
	}

	/** What the whole drop is worth, or -1 when nobody's selling one. */
	static double value(Drop d, int rarity) {
		String id = id(d, rarity);
		double p = id.isEmpty() ? 0 : Prices.price(id);
		return p > 0 ? p * d.count() : -1;
	}

	/** Worth telling you about: the whole drop is worth at least min, or it can't be priced but is clearly special. */
	static boolean rare(Drop d, int rarity, double min) {
		if (min <= 0) return true;
		double v = value(d, rarity);
		return v >= 0 ? v >= min : d.big() || d.pet() && rarity >= 4;
	}

	/** Rarity of a drop from the colour of its name in the message. */
	static int rarity(Component message, Drop d) {
		return DropCard.rarityOf(message, d.name(), d.kind());
	}

	/** This slayer can drop it and it's not something you get every few bosses. */
	static boolean onMeter(Map<String, Long> need, Config.RngInfo info, Drop d) {
		Double odds = info == null ? null : info.odds.get(d.name());
		if (odds != null) return odds <= 5;
		if (need == null) return false;
		String id = Prices.idForName(d.name());
		Long v = id == null ? null : need.get(id);
		if (v == null) v = need.get(snake(d.name()));
		Matcher r = ROMAN.matcher(d.name());
		if (v == null && r.matches() && !r.group(2).isEmpty()) v = need.get(snake(r.group(1)) + ";" + roman(r.group(2)));
		return v != null && v >= 7000;
	}
}
