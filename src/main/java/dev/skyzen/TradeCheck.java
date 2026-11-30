package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Trade chat price check: when someone in chat is selling or buying an item and names a price ("selling hyperion 900m",
 * "lf terminator 1.2b"), Skyzen puts the real price under it: the lowest BIN (or bazaar price) and how far over or under
 * it their price is. Handy when people in the hub try to sell you something at double.
 */
public final class TradeCheck {
	/** "900m", "1.2b", "350k", "12,500,000". */
	static final Pattern PRICE = Pattern.compile("(?i)(?<![\\w.])(\\d+(?:[.,]\\d+)?)\\s*(k|m|mil|b|bil)\\b|(?<![\\w.,])(\\d{1,3}(?:,\\d{3}){2,})(?![\\w,])");
	static final Pattern TRADE = Pattern.compile("(?i)\\b(?:sell|selling|buy|buying|lf|lbin|lowball|lb|offer|offers|price|worth|c/o|co|wts|wtb|trade|trading)\\b|(?<!\\w)[sb]>");
	/** Items worth looking at (name, ID), longest names first, made once prices load. */
	private static List<String[]> names = List.of();
	private static long namesAt, lastAt;

	private TradeCheck() {
	}

	/** Every chat line (clean). Only player messages that look like a trade. */
	static void onChat(String clean) {
		if (!Config.get().tradeCheck || !Prices.ready() || clean.startsWith("[SZ]")) return;
		String text;
		Matcher m = Waypoints.CHANNEL.matcher(clean);
		if (m.matches()) text = m.group(3);
		else {
			m = Waypoints.PUBLIC.matcher(clean);
			if (!m.matches()) return;
			text = m.group(2);
		}
		Component line = check(text);
		if (line == null) return;
		long now = System.currentTimeMillis();
		if (now - lastAt < 1500) return;
		lastAt = now;
		Trackers.chat(line);
	}

	/** The price line for a message, or null if it isn't a trade with an item and a price. */
	static Component check(String text) {
		if (!TRADE.matcher(text).find()) return null;
		Matcher pm = PRICE.matcher(text);
		if (!pm.find()) return null;
		double asked = pm.group(3) != null ? Double.parseDouble(pm.group(3).replace(",", "")) : number(pm.group(1), pm.group(2));
		String[] item = findItem(text);
		if (item == null) return null;
		double value = value(item[1]);
		if (value < Config.get().tradeMinValue) return null;
		String what = Prices.bazaar(item[1]) != null ? "bazaar" : "lowest BIN";
		double diff = asked > 0 ? (asked - value) / value : 0;
		String verdict = asked <= 0 ? "" : Math.abs(diff) < 0.03 ? " · about right" : " · asking " + Flips.coins(asked) + " (" + Math.round(Math.abs(diff) * 100) + "% " + (diff > 0 ? "over" : "under") + ")";
		ChatFormatting col = asked <= 0 || Math.abs(diff) < 0.03 ? ChatFormatting.GRAY : diff > 0.15 ? ChatFormatting.RED : diff < -0.15 ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
		return Component.literal("[SZ] ↳ ").withStyle(ChatFormatting.DARK_GRAY)
				.append(Component.literal(Prices.name(item[1]) + ": " + what + " " + Flips.coins(value)).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(verdict).withStyle(col));
	}

	private static double number(String n, String unit) {
		double v = Double.parseDouble(n.replace(",", "."));
		return switch (unit.toLowerCase(Locale.ROOT)) {
			case "k" -> v * 1e3;
			case "m", "mil" -> v * 1e6;
			case "b", "bil" -> v * 1e9;
			default -> v;
		};
	}

	/** What one is worth: lowest BIN, else the bazaar buy price. */
	static double value(String id) {
		double bin = Prices.bin(id);
		if (bin > 0) return bin;
		double[] bz = Prices.bazaar(id);
		return bz != null ? Math.max(bz[0], bz[1]) : 0;
	}

	/** The longest item name in the message (whole words). */
	static String[] findItem(String text) {
		long now = System.currentTimeMillis();
		if (names.isEmpty() || now - namesAt > 10 * 60_000) build();
		String msg = " " + Prices.norm(text) + " ";
		for (String[] n : names) if (msg.contains(" " + n[0] + " ")) return n;
		return null;
	}

	private static void build() {
		List<String[]> out = new ArrayList<>();
		for (Map.Entry<String, String> e : Prices.namesForSearch().entrySet()) {
			String name = e.getKey();
			if (name.length() < 4 || name.split(" ").length > 6) continue;
			if (value(e.getValue()) < 100_000) continue;
			out.add(new String[]{name, e.getValue()});
		}
		out.sort((a, b) -> Integer.compare(b[0].length(), a[0].length()));
		names = out;
		namesAt = System.currentTimeMillis();
	}

	/** For tests. */
	static void reset() {
		names = List.of();
		lastAt = 0;
	}
}
