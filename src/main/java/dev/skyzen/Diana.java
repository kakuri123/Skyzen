package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Diana's Mythological Ritual: your burrow pace, every chain you have on the go, how long since each rare mob, how lucky
 * that makes you, and what it all paid. It doesn't point at burrows (other mods do that well); it keeps score. Every
 * so many burrows the score comes as a scratch card. It can also fill in your past from Minecraft's own log files.
 */
public final class Diana {
	private static final Pattern DIG = Pattern.compile("^You (?:dug out a Griffin Burrow|finished the Griffin burrow chain)! \\((\\d+)/(\\d+)\\)");
	private static final Pattern MOB = Pattern.compile("^(?:Oi|Uh oh|Woah|Danger|Good Grief|Yikes|Oh)! You dug out (?:an? )?([A-Z][A-Za-z ]+)!");
	private static final Pattern COINS = Pattern.compile("^Wow! You dug out ([\\d,]+) coins!");
	private static final Pattern SHARE = Pattern.compile("^LOOT SHARE!? You received loot for assisting \\w+!");
	private static final Pattern SHARDS = Pattern.compile("^(?:CHARM! You charmed .+ and|LOOT SHARE! You) received (an?|\\d+) ((?:Minos Hunter|Siamese Lynx|Stranded Nymph|Cretan Bull|Harpy|Gaia Construct|Minotaur|Minos Champion|Minos Inquisitor|Sphinx|Manticore|King Minos) Shard)s?");
	/** What the ritual drops besides plain mob loot. */
	static final Set<String> LOOT = Set.of("Griffin Feather", "Braided Griffin Feather", "Mythos Fragment", "Hilt of Revelations", "Crochet Tiger Plushie", "Antique Remedies", "Cretan Urn",
			"Washed-up Souvenir", "Dwarf Turtle Shelmet", "Daedalus Stick", "Minos Relic", "Brain Food", "Chimera I", "Fateful Stinger", "Fabled Stinger", "Manti-core", "Crown of Greed",
			"Shimmering Wool", "Mythological Dye");
	/** The mobs worth counting towards, and their spawn weight with a Mythic Griffin (Hypixel's October 2025 patch notes). */
	record Rare(String name, String brief, int weight, int colour) {
	}

	static final List<Rare> RARES = List.of(new Rare("Minos Inquisitor", "Inquisitor", 75, 0xFFFFAA00), new Rare("Sphinx", "Sphinx", 75, 0xFFFFD98A),
			new Rare("Manticore", "Manticore", 15, 0xFFFF77FF), new Rare("King Minos", "King Minos", 15, 0xFFFF77FF));
	/** All the weights together: 1,000 + 1,000 + 800 + 800 + 600 + 600 + 400 + 400 + 75 + 75 + 15 + 15. */
	static final double WEIGHTS = 5780;
	static final String[] CARD_CHOICES = {"Off", "Every 50 burrows", "Every 100 burrows", "Every 250 burrows"};
	static final int[] CARD_EVERY = {0, 50, 100, 250};
	private static final long WINDOW = 10 * 60_000, IDLE = 2 * 60_000;
	/** SkyBlock's first moment, and how long a year is. Mayors change on Late Spring 27th. */
	private static final long EPOCH = 1_560_275_700_000L, YEAR = 446_400_000L, TERM_OFFSET = 88 * 1_200_000L;

	/** Reads burrow lines into a set of totals. The game has one, and reading old logs uses its own. */
	static final class Reader {
		final Config.DianaData d;
		final Deque<Long> recent = new ArrayDeque<>();
		/** Chains on the go: {burrows dug, out of, when}. */
		final List<long[]> chains = new ArrayList<>();
		long lastAt, streakAt;

		Reader(Config.DianaData d) {
			this.d = d;
		}

		/** Burrows an hour over the last 10 minutes, or 0 until there's a minute to go on. */
		double pace(long now) {
			while (!recent.isEmpty() && now - recent.peekFirst() > WINDOW) recent.removeFirst();
			long span = Math.min(WINDOW, now - streakAt);
			return recent.isEmpty() || span < 60_000 ? 0 : recent.size() * 3_600_000.0 / span;
		}

		/** True if the line was the ritual's. */
		boolean read(String t, long now) {
			Matcher m = DIG.matcher(t);
			if (m.find()) {
				dig(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), now);
				return true;
			}
			m = MOB.matcher(t);
			if (m.find()) {
				String mob = m.group(1);
				roll(now);
				for (Config.DianaStats s : sets()) {
					s.mobs++;
					s.mobCounts.merge(mob, 1L, Long::sum);
				}
				for (Rare r : RARES) d.since.merge(r.name(), 1L, Long::sum);
				if (d.since.containsKey(mob)) d.since.put(mob, 0L);
				return true;
			}
			m = COINS.matcher(t);
			if (m.find()) {
				double n = Double.parseDouble(m.group(1).replace(",", ""));
				roll(now);
				for (Config.DianaStats s : sets()) s.coins += n;
				return true;
			}
			m = SHARDS.matcher(t);
			if (m.find()) {
				drop(m.group(2), m.group(1).startsWith("a") ? 1 : Long.parseLong(m.group(1)), now);
				return true;
			}
			if (SHARE.matcher(t).find()) {
				if (now - lastAt > 5 * 60_000) return false;   // loot share from something else
				for (Config.DianaStats s : sets()) s.shares++;
				return true;
			}
			Drops.Drop dr = t.contains("DROP!") ? Drops.parse(t) : null;
			if (dr != null && LOOT.contains(dr.name())) {
				drop(dr.name(), dr.count(), now);
				return true;
			}
			return false;
		}

		private List<Config.DianaStats> sets() {
			return List.of(d.total, d.event, d.card);
		}

		private void drop(String name, long n, long now) {
			roll(now);
			for (Config.DianaStats s : sets()) s.drops.merge(name, n, Long::sum);
		}

		private void dig(int k, int of, long now) {
			roll(now);
			long gap = now - lastAt;
			boolean idle = gap > IDLE || gap < 0;
			if (idle) {
				streakAt = now;
				recent.clear();
			}
			lastAt = now;
			recent.addLast(now);
			for (Config.DianaStats s : sets()) {
				s.burrows++;
				if (!idle) s.activeMs += gap;
				if (k >= of) s.chains++;
			}
			double p = pace(now);
			if (now - streakAt >= WINDOW && p > d.bestPace) d.bestPace = p;
			// which chain was that? the one that was one short; the longest-waiting if there are two
			chains.removeIf(c -> now - c[2] > WINDOW || now < c[2]);
			long[] mine = null;
			for (long[] c : chains) if (c[0] == k - 1 && c[1] == of && (mine == null || c[2] < mine[2])) mine = c;
			if (mine == null) chains.add(mine = new long[3]);
			mine[0] = k;
			mine[1] = of;
			mine[2] = now;
			if (k >= of) chains.remove(mine);
		}

		/** A new Diana means a new event: the last one goes in the archive. */
		private void roll(long now) {
			long id = term(now);
			if (d.event.id == id) return;
			if (d.event.burrows > 0) {
				d.past.add(d.event);
				while (d.past.size() > 24) d.past.remove(0);
			}
			d.event = new Config.DianaStats();
			d.event.id = id;
		}
	}

	private static Reader live;
	private static boolean dirty;
	private static int ticks;
	/** Reading old logs right now, and how that went. */
	static volatile boolean importing;
	static volatile String importNote = "";
	/** Burrows dug since the game started. */
	static long sessionBurrows;

	private Diana() {
	}

	static Reader live() {
		Config.DianaData d = Config.get().diana;
		if (live == null || live.d != d) live = new Reader(d);
		return live;
	}

	/** Which mayor's term a moment is in. */
	static long term(long now) {
		return Math.floorDiv(now - EPOCH - TERM_OFFSET, YEAR);
	}

	/** When the term that moment is in ends. */
	static long termEnd(long now) {
		return EPOCH + TERM_OFFSET + (term(now) + 1) * YEAR;
	}

	static void onChat(String t) {
		if (!Config.get().dianaOn) return;
		Reader r = live();
		long before = r.d.total.burrows;
		if (!r.read(t, System.currentTimeMillis())) return;
		dirty = true;
		if (r.d.total.burrows > before) {
			sessionBurrows++;
			if (before == 0 && r.d.cardNo == 0)
				Trackers.chat(Component.literal("[SZ] Counting your burrows. /sz diana import fills in your past events from the logs Minecraft kept.").withStyle(ChatFormatting.GOLD));
			int every = CARD_EVERY[Math.floorMod(Config.get().dianaCards, CARD_EVERY.length)];
			if (every > 0 && r.d.card.burrows >= every) {
				Config.DianaStats c = r.d.card;
				r.d.card = new Config.DianaStats();
				Trackers.whenPriced(() -> ScratchCard.deal(c, false));
			}
		} else if (t.contains("King Minos!") || t.contains("Manticore!")) Trophies.unlock("diana_mythic");
	}

	static void tick() {
		if (dirty && ++ticks % 600 == 0) {
			dirty = false;
			Config.save();
		}
	}

	// ---------- sums ----------

	/** Chance per mob, with your Tracking counted. */
	static double chance(Rare r) {
		return Math.min(1, r.weight() / WEIGHTS * (1 + Config.get().dianaTracking / 100.0));
	}

	/** How many players in a hundred would have dug one up by now (0 to 1). */
	static double byNow(Rare r, long since) {
		return 1 - Math.pow(1 - chance(r), since);
	}

	static double expected(Config.DianaStats s) {
		double e = 0;
		for (Rare r : RARES) e += s.mobs * chance(r);
		return e;
	}

	static long rares(Config.DianaStats s) {
		long n = 0;
		for (Rare r : RARES) n += s.mobCounts.getOrDefault(r.name(), 0L);
		return n;
	}

	/** Share of players who'd have had fewer rare mobs from this many digs (half of those with exactly as many count too). */
	static double luck(Config.DianaStats s) {
		double e = expected(s);
		if (e <= 0) return 0.5;
		long got = rares(s);
		if (e > 200) return 0.5 * (1 + erf((got - e) / Math.sqrt(2 * e)));   // close enough to a bell curve by then
		double p = Math.exp(-e), below = 0;
		for (long k = 0; k < got; k++) {
			below += p;
			p *= e / (k + 1);
		}
		return Math.min(1, below + p / 2);
	}

	private static double erf(double x) {
		double t = 1 / (1 + 0.3275911 * Math.abs(x));
		double y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x);
		return x < 0 ? -y : y;
	}

	private static String share(double p) {
		return Math.min(99, Math.round(p * 100)) + "%";
	}

	static String luckText(Config.DianaStats s) {
		if (s.mobs < 50) return "too early to tell";
		double l = luck(s);
		return l >= 0.5 ? "luckier than " + share(l) + " of players" : "unluckier than " + share(1 - l) + " of players";
	}

	static double worth(String drop, long n) {
		Drops.Drop d = new Drops.Drop("", drop, 1, "");
		return Math.max(0, Drops.value(d, 4)) * n;
	}

	/** Coins dug up plus everything it dropped, at today's prices. */
	static double value(Config.DianaStats s) {
		double v = s.coins;
		for (Map.Entry<String, Long> e : s.drops.entrySet()) v += worth(e.getKey(), e.getValue());
		return v;
	}

	static double perHour(double n, Config.DianaStats s) {
		return s.activeMs < 60_000 ? 0 : n * 3_600_000.0 / s.activeMs;
	}

	// ---------- the box ----------

	static boolean visible() {
		Config c = Config.get();
		return c.dianaOn && c.dianaBox.enabled && System.currentTimeMillis() - live().lastAt < 3 * 60_000;
	}

	static String bar(double share) {
		int n = (int) Math.round(Math.max(0, Math.min(1, share)) * 8);
		return "■".repeat(n) + "□".repeat(8 - n);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		if (preview) {
			out.add(new Stonks.Line("Diana · 512/h · best 582", Stonks.GOLD));
			out.add(new Stonks.Line("Chains 8/10 · 4/10 · 3/10", Stonks.WHITE));
			out.add(new Stonks.Line("Inquisitor  43 ■■■■■□□□", 0xFFFFAA00));
			out.add(new Stonks.Line("Sphinx  12 ■■□□□□□□", 0xFFFFD98A));
			out.add(new Stonks.Line("Manticore  155 ■■■■□□□□", 0xFFFF77FF));
			out.add(new Stonks.Line("King Minos  310 ■■■■■■□□", 0xFFFF77FF));
			out.add(new Stonks.Line("Made 12.4M · 5.1M/h", Stonks.GREEN));
			out.add(new Stonks.Line("Scratch card in 37", Stonks.GRAY));
			return out;
		}
		Config c = Config.get();
		Reader r = live();
		long now = System.currentTimeMillis();
		double p = r.pace(now);
		out.add(new Stonks.Line("Diana" + (p > 0 ? " · " + Math.round(p) + "/h" : "") + (r.d.bestPace > 0 ? " · best " + Math.round(r.d.bestPace) : ""), Stonks.GOLD));
		if (!r.chains.isEmpty()) {
			List<long[]> l = new ArrayList<>(r.chains);
			l.sort((a, b) -> Long.compare(b[0], a[0]));
			StringBuilder b = new StringBuilder("Chains ");
			for (int i = 0; i < Math.min(4, l.size()); i++) b.append(i > 0 ? " · " : "").append(l.get(i)[0]).append('/').append(l.get(i)[1]);
			out.add(new Stonks.Line(b.toString(), Stonks.WHITE));
		}
		for (Rare q : RARES) {
			long since = r.d.since.getOrDefault(q.name(), 0L);
			out.add(new Stonks.Line(q.brief() + "  " + since + " " + bar(byNow(q, since)), q.colour()));
		}
		double v = value(r.d.event);
		if (v > 0) out.add(new Stonks.Line("Made " + Flips.coins(v) + (r.d.event.activeMs > 60_000 ? " · " + Flips.coins(perHour(v, r.d.event)) + "/h" : ""), Stonks.GREEN));
		int every = CARD_EVERY[Math.floorMod(c.dianaCards, CARD_EVERY.length)];
		if (every > 0) out.add(new Stonks.Line("Scratch card in " + Math.max(1, every - r.d.card.burrows), Stonks.GRAY));
		return out;
	}

	static String text() {
		Config.DianaStats e = Config.get().diana.event;
		return e.burrows == 0 ? "no burrows yet" : Trackers.num(e.burrows) + " burrows · " + Flips.coins(value(e));
	}

	// ---------- /sz diana ----------

	static void show(FabricClientCommandSource src) {
		Config.DianaData d = Config.get().diana;
		long now = System.currentTimeMillis();
		if (d.total.burrows == 0) {
			src.sendFeedback(Component.literal("[SZ] No burrows counted yet. /sz diana import reads your old Minecraft logs and fills in your past events.").withStyle(ChatFormatting.GOLD));
			return;
		}
		boolean on = d.event.id == term(now);
		src.sendFeedback(Component.literal("[SZ] Diana · " + (on ? "this event" + " (this mayor's term ends in " + Skills.duration(termEnd(now) - now) + ")" : "your last event")).withStyle(ChatFormatting.GOLD));
		part(src, d.event);
		if (d.total.burrows > d.event.burrows) {
			src.sendFeedback(Component.literal("  All events (" + (d.past.size() + 1) + ")").withStyle(ChatFormatting.GOLD));
			part(src, d.total);
		}
		StringBuilder rec = new StringBuilder();
		if (d.bestPace > 0) rec.append("best 10 minutes ").append(Math.round(d.bestPace)).append("/h");
		if (d.bestCard > 0) rec.append(rec.isEmpty() ? "" : " · ").append("best scratch card ").append(Flips.coins(d.bestCard));
		if (!rec.isEmpty()) line(src, "Records: " + rec, ChatFormatting.AQUA);
	}

	private static void part(FabricClientCommandSource src, Config.DianaStats s) {
		line(src, Trackers.num(s.burrows) + " burrows" + (s.activeMs > 60_000 ? " · " + Math.round(perHour(s.burrows, s)) + "/h" : "") + " · " + Trackers.num(s.chains) + " chains · " + Trackers.num(s.mobs) + " mobs"
				+ (s.shares > 0 ? " · " + Trackers.num(s.shares) + " loot shares" : ""), ChatFormatting.WHITE);
		StringBuilder b = new StringBuilder();
		for (Rare r : RARES) b.append(b.isEmpty() ? "" : " · ").append(r.brief()).append(' ').append(s.mobCounts.getOrDefault(r.name(), 0L)).append(String.format(java.util.Locale.ROOT, " (%.1f expected)", s.mobs * chance(r)));
		line(src, b.toString(), ChatFormatting.YELLOW);
		line(src, "Rare mob luck: " + luckText(s), s.mobs < 50 ? ChatFormatting.GRAY : luck(s) >= 0.5 ? ChatFormatting.GREEN : ChatFormatting.RED);
		double v = value(s);
		List<Map.Entry<String, Long>> l = new ArrayList<>(s.drops.entrySet());
		l.sort((x, y) -> Double.compare(worth(y.getKey(), y.getValue()), worth(x.getKey(), x.getValue())));
		StringBuilder m = new StringBuilder("Made " + Flips.coins(v) + (s.activeMs > 60_000 ? " (" + Flips.coins(perHour(v, s)) + "/h)" : "") + ": coins " + Flips.coins(s.coins));
		for (int i = 0; i < Math.min(5, l.size()); i++) {
			double w = worth(l.get(i).getKey(), l.get(i).getValue());
			m.append(" · ").append(l.get(i).getKey()).append(" ×").append(Trackers.num(l.get(i).getValue())).append(w > 0 ? " " + Flips.coins(w) : "");
		}
		line(src, m.toString(), ChatFormatting.GREEN);
	}

	private static void line(FabricClientCommandSource src, String s, ChatFormatting col) {
		src.sendFeedback(Component.literal("  " + s).withStyle(col));
	}

	// ---------- filling in the past ----------

	private static final Pattern LOG_NAME = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})-(\\d+)\\.log(?:\\.gz)?$");
	private static final Pattern LOG_LINE = Pattern.compile("^\\[(\\d\\d):(\\d\\d):(\\d\\d)] \\[[^]]*]: (?:\\[[^]]*] )?\\[CHAT] (.*)$");

	/** Reads every log Minecraft kept, in order, and replaces the totals with what they say. Only reads; nothing leaves the PC. */
	static String startImport() {
		if (importing) return "Already reading your logs.";
		importing = true;
		importNote = "reading…";
		Path dir = FabricLoader.getInstance().getGameDir().resolve("logs");
		CompletableFuture.supplyAsync(() -> readLogs(dir)).whenComplete((d, e) -> Minecraft.getInstance().execute(() -> {
			importing = false;
			if (e != null || d == null || d.total.burrows == 0) {
				importNote = e != null ? "couldn't read them" : "no burrows in them";
				Trackers.chat(Component.literal("[SZ] " + (e != null ? "Couldn't read your logs." : "No Diana burrows in the logs this profile has kept.")).withStyle(ChatFormatting.RED));
				return;
			}
			finish(d);
			importNote = Trackers.num(d.total.burrows) + " burrows found";
			Trackers.chat(Component.literal("[SZ] Read your old logs: " + Trackers.num(d.total.burrows) + " burrows over " + (d.past.size() + 1) + " Diana event" + (d.past.isEmpty() ? "" : "s") + ". /sz diana shows them.").withStyle(ChatFormatting.GOLD));
		}));
		return "Reading your old Minecraft logs. This can take a minute; you can keep playing.";
	}

	/** Swaps the read totals in, keeping what logs don't know about: your cards, and a better pace. */
	static void finish(Config.DianaData d) {
		Config c = Config.get();
		Config.DianaData old = c.diana;
		if (old.total.burrows > d.total.burrows) {   // the logs go back less far than Skyzen's own count: keep that
			old.bestPace = Math.max(old.bestPace, d.bestPace);
			return;
		}
		d.card = old.card;
		d.cardNo = old.cardNo;
		d.bestCard = old.bestCard;
		d.cardValues = old.cardValues;
		d.bestPace = Math.max(old.bestPace, d.bestPace);
		Reader was = live();
		c.diana = d;
		Reader r = live();
		r.lastAt = was.lastAt;
		r.streakAt = was.streakAt;
		r.recent.addAll(was.recent);
		r.chains.addAll(was.chains);
		Config.save();
	}

	static Config.DianaData readLogs(Path dir) {
		Config.DianaData d = new Config.DianaData();
		Reader r = new Reader(d);
		List<Path> files = new ArrayList<>();
		try (Stream<Path> l = Files.list(dir)) {
			l.filter(p -> LOG_NAME.matcher(p.getFileName().toString()).matches()).forEach(files::add);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
		files.sort((a, b) -> {
			Matcher x = LOG_NAME.matcher(a.getFileName().toString()), y = LOG_NAME.matcher(b.getFileName().toString());
			if (!x.matches() || !y.matches()) return 0;
			int c = x.group(1).compareTo(y.group(1));
			return c != 0 ? c : Integer.compare(Integer.parseInt(x.group(2)), Integer.parseInt(y.group(2)));
		});
		for (Path p : files) {
			Matcher m = LOG_NAME.matcher(p.getFileName().toString());
			if (m.matches()) readLog(r, p, LocalDate.parse(m.group(1)));
		}
		Path latest = dir.resolve("latest.log");
		if (Files.exists(latest)) readLog(r, latest, LocalDate.now());
		d.card = new Config.DianaStats();
		return d;
	}

	private static void readLog(Reader r, Path p, LocalDate day) {
		try (InputStream raw = Files.newInputStream(p); InputStream in = p.toString().endsWith(".gz") ? new GZIPInputStream(raw) : raw;
				BufferedReader b = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE)))) {
			ZoneId zone = ZoneId.systemDefault();
			int lastHour = -1;
			for (String s; (s = b.readLine()) != null; ) {
				if (!s.contains("[CHAT]") || !(s.contains("dug out") || s.contains("burrow chain") || s.contains("DROP!") || s.contains("Shard") || s.contains("LOOT SHARE"))) continue;
				Matcher m = LOG_LINE.matcher(s);
				if (!m.matches()) continue;
				int h = Integer.parseInt(m.group(1));
				if (lastHour > h + 12) day = day.plusDays(1);   // past midnight in the same file
				lastHour = h;
				long at = day.atTime(LocalTime.of(h, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)))).atZone(zone).toInstant().toEpochMilli();
				String t = Glyphs.clean(m.group(4).replaceAll("§.", ""));
				r.read(t.strip(), at);
			}
		} catch (Exception e) {
			SkyzenClient.LOGGER.warn("[Skyzen] Could not read {}: {}", p.getFileName(), e.toString());
		}
	}

	/** /sz diana reset confirm */
	static void reset() {
		Config.get().diana = new Config.DianaData();
		Config.save();
	}
}
