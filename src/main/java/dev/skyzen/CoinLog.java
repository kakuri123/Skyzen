package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Where did my coins go?" Every time your purse changes, Skyzen looks at what just happened in chat (a bazaar buy, an
 * auction sale, a slayer quest, an NPC sale, the bank...) and writes it down with the reason. /sz coins shows where your
 * money came from and went this session, and the coin box shows the last few changes as they happen.
 */
public final class CoinLog {
	record Entry(long at, long delta, String reason) {
	}

	/**
	 * A chat line that explains a purse change, the reason it gives ($1 = what the line names, if any), and which way it
	 * moves coins: -1 only explains money going out, 1 only money coming in, 0 either.
	 */
	private record Rule(Pattern pattern, String reason, int sign) {
	}

	private static final List<Rule> RULES = List.of(
			new Rule(Pattern.compile("^\\[Bazaar] Bought [\\d,]+x (.+?) for [\\d,.]+ coins!"), "Bazaar buy: $1", -1),
			new Rule(Pattern.compile("^\\[Bazaar] Sold [\\d,]+x (.+?) for [\\d,.]+ coins!"), "Bazaar sell: $1", 1),
			new Rule(Pattern.compile("^\\[Bazaar] Buy Order Setup! [\\d,]+x (.+?) for"), "Bazaar buy order: $1", -1),
			new Rule(Pattern.compile("^\\[Bazaar] Sell Offer Setup!"), "Bazaar sell offer", 0),
			new Rule(Pattern.compile("^\\[Bazaar] Claimed [\\d,.]+ coins from selling [\\d,]+x (.+?) at"), "Bazaar sell offer: $1", 1),
			new Rule(Pattern.compile("^\\[Bazaar] Claimed"), "Bazaar claim", 0),
			new Rule(Pattern.compile("^\\[Bazaar] Cancelled!"), "Bazaar refund", 1),
			new Rule(Pattern.compile("^\\[Bazaar] Order Flipped!"), "Bazaar flip", 0),
			new Rule(Pattern.compile("^You purchased (.+?) for [\\d,]+ coins!"), "Auction buy: $1", -1),
			new Rule(Pattern.compile("^You collected [\\d,]+ coins from selling (.+?) to .+ in an auction!"), "Auction sale: $1", 1),
			new Rule(Pattern.compile("^(?:BIN )?Auction started for (.+?)!"), "Auction fee: $1", -1),
			new Rule(Pattern.compile("^Bid of [\\d,]+ coins placed for (.+?)!"), "Auction bid: $1", -1),
			new Rule(Pattern.compile("^You claimed .*coins? back"), "Auction refund", 1),
			new Rule(Pattern.compile("SLAYER QUEST STARTED!"), "Slayer quests", -1),
			new Rule(Pattern.compile("^You sold (.+?)(?: x[\\d,]+)? for [\\d,.]+ Coins?!"), "NPC sell: $1", 1),
			new Rule(Pattern.compile("^You bought (?:back )?(.+?)(?: x[\\d,]+)? for [\\d,.]+ Coins?!"), "NPC buy: $1", -1),
			new Rule(Pattern.compile("(?i)^(?:You have )?(?:deposited|withdrawn|withdrew)"), "Bank", 0),
			new Rule(Pattern.compile("(?i)^(?:Depositing|Withdrawing) coins"), "Bank", 0),
			new Rule(Pattern.compile("(?i)coins? as interest"), "Bank interest", 1),
			new Rule(Pattern.compile("^You (?:paid|spent) [\\d,.]+ coins? (?:to|on|for) (.+?)[.!]"), "Paid: $1", -1),
			new Rule(Pattern.compile("^You (?:received|earned|got) [\\d,.]+ coins?"), "Rewards", 1),
			new Rule(Pattern.compile("(?i)Archfiend Dice"), "Archfiend Dice", 0),
			new Rule(Pattern.compile("(?i)^Trade completed"), "Trade", 0),
			new Rule(Pattern.compile("(?i)Dark Auction"), "Dark Auction", 0),
			new Rule(Pattern.compile("(?i)^(?:You )?(?:upgraded|reforged|recombobulated)"), "Upgrades", -1));

	static final Deque<Entry> entries = new ArrayDeque<>();
	/** Reason → {net coins, times}. */
	static final Map<String, long[]> totals = new LinkedHashMap<>();
	/** Recent chat (time, line) to explain the next purse change. */
	private static final Deque<Object[]> recent = new ArrayDeque<>();
	static long sessionStart;

	private CoinLog() {
	}

	/** Every chat line (clean). */
	static void onChat(String line) {
		if (line.isBlank() || line.startsWith("[SZ]")) return;
		recent.addLast(new Object[]{System.currentTimeMillis(), line});
		while (recent.size() > 12) recent.removeFirst();
	}

	/** The purse changed by this much (from the sidebar). */
	static void onPurse(long delta) {
		if (delta == 0 || !Config.get().coinLog) return;
		long now = System.currentTimeMillis();
		if (sessionStart == 0) sessionStart = now;
		String reason = reason(delta, now);
		Entry last = entries.peekLast();
		// a few changes in a row for the same thing (mob coins, a stack of bazaar fills) become one line
		if (last != null && last.reason().equals(reason) && now - last.at() < (reason.equals("Mob coins") ? 60_000 : 4000)) {
			entries.removeLast();
			entries.addLast(new Entry(now, last.delta() + delta, reason));
		} else entries.addLast(new Entry(now, delta, reason));
		while (entries.size() > 200) entries.removeFirst();
		long[] t = totals.computeIfAbsent(group(reason), k -> new long[2]);
		t[0] += delta;
		t[1]++;
	}

	/** Why the purse just moved: the newest chat line in the last few seconds that explains it. */
	static String reason(long delta, long now) {
		List<Object[]> lines = new ArrayList<>(recent);
		for (int i = lines.size() - 1; i >= 0; i--) {
			long at = (Long) lines.get(i)[0];
			if (now - at > 5000) break;
			String line = (String) lines.get(i)[1];
			for (Rule r : RULES) {
				if (r.sign() != 0 && Long.signum(delta) != r.sign()) continue;
				Matcher m = r.pattern().matcher(line);
				if (!m.find()) continue;
				recent.remove(lines.get(i));   // one line explains one change
				return m.groupCount() >= 1 && m.group(1) != null ? r.reason().replace("$1", shorten(m.group(1))) : r.reason();
			}
		}
		if (delta == -666_666 || delta == -6_666_666) return "Archfiend Dice";
		if (delta > 0 && delta < 20_000) return "Mob coins";
		return delta > 0 ? "Other (in)" : "Other (out)";
	}

	/** The category for the totals: "Bazaar buy: Enchanted Diamond" counts under "Bazaar buy". */
	static String group(String reason) {
		int i = reason.indexOf(':');
		return i > 0 ? reason.substring(0, i) : reason;
	}

	private static String shorten(String s) {
		String t = Stonks.clean(s);
		return t.length() > 24 ? t.substring(0, 23) + "…" : t;
	}

	static boolean visible() {
		return Config.get().coinBox.enabled && Config.get().coinLog && !entries.isEmpty() && System.currentTimeMillis() - entries.peekLast().at() < 5 * 60_000;
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		if (entries.isEmpty()) {
			out.add(new Stonks.Line("Coins", Stonks.GOLD));
			if (preview) {
				out.add(new Stonks.Line("+12.4M this session", Stonks.GREEN));
				out.add(new Stonks.Line("+48M Auction sale: Hyperion · 1m", Stonks.GREEN));
				out.add(new Stonks.Line("-1.2M Bazaar buy: Enchanted… · 3m", Stonks.RED));
				out.add(new Stonks.Line("-75k Slayer quests · 4m", Stonks.RED));
			}
			return out;
		}
		long net = 0;
		for (long[] t : totals.values()) net += t[0];
		out.add(new Stonks.Line("Coins", Stonks.GOLD));
		out.add(new Stonks.Line(Stonks.signed(net) + " this session", net >= 0 ? Stonks.GREEN : Stonks.RED));
		List<Entry> l = new ArrayList<>(entries);
		long now = System.currentTimeMillis();
		for (int i = l.size() - 1, shown = 0; i >= 0 && shown < 4; i--, shown++) {
			Entry e = l.get(i);
			out.add(new Stonks.Line(Stonks.signed(e.delta()) + " " + e.reason() + " · " + age(now - e.at()), e.delta() >= 0 ? Stonks.GREEN : Stonks.RED));
		}
		return out;
	}

	private static String age(long ms) {
		long s = ms / 1000;
		return s < 60 ? s + "s" : s < 3600 ? (s / 60) + "m" : (s / 3600) + "h";
	}

	static void show(FabricClientCommandSource src) {
		if (totals.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No purse changes yet this session (Skyzen reads your purse from the sidebar).").withStyle(ChatFormatting.GRAY));
			return;
		}
		long in = 0, out = 0;
		for (long[] t : totals.values()) {
			if (t[0] > 0) in += t[0];
			else out += t[0];
		}
		src.sendFeedback(Component.literal("[SZ] Where your coins went this session: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(Stonks.signed(in + out)).withStyle(in + out >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED))
				.append(Component.literal(" (in " + Flips.coins(in) + ", out " + Flips.coins(-out) + ")").withStyle(ChatFormatting.GRAY)));
		List<Map.Entry<String, long[]>> rows = new ArrayList<>(totals.entrySet());
		rows.sort((a, b) -> Long.compare(Math.abs(b.getValue()[0]), Math.abs(a.getValue()[0])));
		for (Map.Entry<String, long[]> e : rows.subList(0, Math.min(12, rows.size())))
			src.sendFeedback(Component.literal("  " + Stonks.signed(e.getValue()[0]) + "  " + e.getKey() + " (" + e.getValue()[1] + "×)").withStyle(e.getValue()[0] >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
		src.sendFeedback(Component.literal("  Latest:").withStyle(ChatFormatting.YELLOW));
		List<Entry> l = new ArrayList<>(entries);
		long now = System.currentTimeMillis();
		for (int i = l.size() - 1, n = 0; i >= 0 && n < 8; i--, n++)
			src.sendFeedback(Component.literal("    " + Stonks.signed(l.get(i).delta()) + " " + l.get(i).reason() + " · " + age(now - l.get(i).at()) + " ago").withStyle(ChatFormatting.GRAY));
	}

	static String text() {
		long net = 0;
		for (long[] t : totals.values()) net += t[0];
		return totals.isEmpty() ? "Nothing yet" : Stonks.signed(net) + " · " + totals.size() + " kinds";
	}
}
