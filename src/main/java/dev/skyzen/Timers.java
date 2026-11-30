package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your own timers and alarms, shown on screen and saved across restarts.
 * A timer counts down ("10m"), an alarm goes off at a time of day ("18:30"). Either can repeat.
 * When one finishes: a big title, a sound, a chat line, and the second-screen alert page.
 */
public final class Timers {
	private static final Pattern PART = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(d|h|m|s)");
	private static final Pattern CLOCK = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$");
	static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
	/** Finished one-off timers stay on screen as "done" for this long. */
	private static final long DONE_SHOW = 10_000;
	/** Recently finished timers (name, when), for the HUD. */
	private record Done(String name, long at) {
	}

	private static final List<Done> done = new ArrayList<>();
	/** Lengths for the quick timer button in the settings window. */
	public static final String[] QUICK_CHOICES = {"5 min", "10 min", "15 min", "30 min", "1 hour", "2 hours"};
	static final int[] QUICK_MINUTES = {5, 10, 15, 30, 60, 120};
	private static boolean checkedAway;
	private static int ticks;

	private Timers() {
	}

	static List<Config.Timer> list() {
		return Config.get().timers;
	}

	// ---------- making timers ----------

	/** Parses "10m", "1h30m", "90s", "1.5h", "2d", "1:30:00" (h:m:s), "5:00" (m:s) or a plain number (minutes). -1 if it isn't one. */
	static long parseDuration(String s) {
		String t = s.trim().toLowerCase(Locale.ROOT).replace(" ", "");
		if (t.isEmpty()) return -1;
		if (t.matches("\\d+(\\.\\d+)?")) return Math.round(Double.parseDouble(t) * 60_000);
		if (t.matches("\\d+:\\d{1,2}(:\\d{1,2})?")) {
			String[] p = t.split(":");
			long a = Long.parseLong(p[0]), b = Long.parseLong(p[1]);
			return p.length == 3 ? ((a * 60 + b) * 60 + Long.parseLong(p[2])) * 1000 : (a * 60 + b) * 1000;
		}
		Matcher m = PART.matcher(t);
		long ms = 0;
		int used = 0;
		while (m.find()) {
			double v = Double.parseDouble(m.group(1));
			ms += Math.round(v * switch (m.group(2)) {
				case "d" -> 86_400_000L;
				case "h" -> 3_600_000L;
				case "m" -> 60_000L;
				default -> 1000L;
			});
			used += m.group().length();
		}
		return used == t.length() && ms > 0 ? ms : -1;
	}

	/** Parses "18:30", "6:30pm", "6pm", "06:05". null if it isn't a time. */
	static LocalTime parseClock(String s) {
		Matcher m = CLOCK.matcher(s.trim().toLowerCase(Locale.ROOT));
		if (!m.matches()) return null;
		int h = Integer.parseInt(m.group(1)), min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
		String ampm = m.group(3);
		if (ampm == null && m.group(2) == null) return null;   // "18" alone is more likely a number of minutes
		if (ampm != null) {
			if (h < 1 || h > 12) return null;
			h = h % 12 + (ampm.equals("pm") ? 12 : 0);
		}
		if (h > 23 || min > 59) return null;
		return LocalTime.of(h, min);
	}

	/** The next time the clock shows t (today if it's still ahead, else tomorrow). */
	static long nextAt(LocalTime t, long now) {
		ZoneId zone = ZoneId.systemDefault();
		LocalDateTime when = LocalDate.now(zone).atTime(t);
		long at = when.atZone(zone).toInstant().toEpochMilli();
		if (at <= now) at = when.plusDays(1).atZone(zone).toInstant().toEpochMilli();
		return at;
	}

	static Config.Timer addTimer(String name, long ms, boolean repeat) {
		Config.Timer t = new Config.Timer();
		t.name = name.isBlank() ? "Timer " + Skills.duration(ms) : name.strip();
		t.endsAt = System.currentTimeMillis() + ms;
		t.repeatMs = repeat ? ms : 0;
		list().add(t);
		Config.save();
		return t;
	}

	static Config.Timer addAlarm(String name, LocalTime at, boolean daily) {
		Config.Timer t = new Config.Timer();
		t.name = name.isBlank() ? "Alarm " + at.format(HM) : name.strip();
		t.endsAt = nextAt(at, System.currentTimeMillis());
		t.daily = daily;
		t.hour = at.getHour();
		t.minute = at.getMinute();
		list().add(t);
		Config.save();
		return t;
	}

	/**
	 * Everything after "/sz timer" or "/sz alarm". Returns the reply to show.
	 * timer: "10m Cake", "repeat 20m Bits", "1h30m".  alarm: "18:30 Jacob", "daily 6pm Dark Auction".
	 */
	static Component command(String kind, String args) {
		String a = args == null ? "" : args.strip();
		boolean repeat = false;
		String lower = a.toLowerCase(Locale.ROOT);
		for (String word : new String[]{"repeat ", "every ", "daily "}) {
			if (lower.startsWith(word)) {
				repeat = true;
				a = a.substring(word.length()).strip();
				break;
			}
		}
		String first = a.contains(" ") ? a.substring(0, a.indexOf(' ')) : a;
		String rest = a.contains(" ") ? a.substring(a.indexOf(' ') + 1).strip() : "";
		if (kind.equals("alarm")) {
			// allow "6:30 pm" (time split by a space)
			if (rest.toLowerCase(Locale.ROOT).matches("^(am|pm)\\b.*")) {
				first = first + rest.substring(0, 2);
				rest = rest.substring(2).strip();
			}
			LocalTime t = parseClock(first);
			if (t == null) return Component.literal("[SZ] That isn't a time. Try /sz alarm 18:30 Jacob or /sz alarm 6pm Dark Auction").withStyle(ChatFormatting.RED);
			Config.Timer made = addAlarm(rest, t, repeat);
			return Component.literal("[SZ] Alarm set: " + made.name + " at " + t.format(HM) + (repeat ? " every day" : "") + " (in " + Skills.duration(made.endsAt - System.currentTimeMillis()) + ")").withStyle(ChatFormatting.GOLD);
		}
		long ms = parseDuration(first);
		if (ms <= 0) {
			// maybe they typed a time: "/sz timer 18:30"
			LocalTime t = parseClock(first);
			if (t != null) return command("alarm", (repeat ? "daily " : "") + a);
			return Component.literal("[SZ] That isn't a time. Try /sz timer 10m Cake, /sz timer 1h30m or /sz timer repeat 20m Bits").withStyle(ChatFormatting.RED);
		}
		if (ms < 5000) return Component.literal("[SZ] Timers need to be at least 5 seconds.").withStyle(ChatFormatting.RED);
		Config.Timer made = addTimer(rest, ms, repeat);
		return Component.literal("[SZ] Timer set: " + made.name + " in " + Skills.duration(ms) + (repeat ? ", repeating" : "")).withStyle(ChatFormatting.GOLD);
	}

	/** Removes timer number n (as /sz timers lists them) or by name. */
	static Component remove(String which) {
		List<Config.Timer> l = sorted();
		Config.Timer hit = null;
		try {
			int n = Integer.parseInt(which.trim());
			if (n >= 1 && n <= l.size()) hit = l.get(n - 1);
		} catch (NumberFormatException e) {
			for (Config.Timer t : l) if (t.name.equalsIgnoreCase(which.trim())) hit = t;
		}
		if (hit == null) return Component.literal("[SZ] No timer " + which + ". /sz timers lists them.").withStyle(ChatFormatting.RED);
		list().remove(hit);
		Config.save();
		return Component.literal("[SZ] Removed " + hit.name + ".").withStyle(ChatFormatting.GOLD);
	}

	/** For the settings window: the n-th soonest timer, or null. */
	static Config.Timer slot(int n) {
		List<Config.Timer> l = sorted();
		return n < l.size() ? l.get(n) : null;
	}

	static void removeTimer(Config.Timer t) {
		if (t != null && list().remove(t)) Config.save();
	}

	/** "Cake · 12:04 left" for the settings window. */
	static String describe(Config.Timer t) {
		if (t == null) return "Empty";
		long left = t.endsAt - System.currentTimeMillis();
		return t.name + " · " + (t.hour >= 0 && left > 3_600_000 ? "at " + java.time.Instant.ofEpochMilli(t.endsAt).atZone(ZoneId.systemDefault()).toLocalTime().format(HM) : clock(left) + " left")
				+ (t.daily || t.repeatMs > 0 ? " · repeats" : "");
	}

	static void quick() {
		int mins = QUICK_MINUTES[Math.floorMod(Config.get().timerQuick, QUICK_MINUTES.length)];
		addTimer("", mins * 60_000L, false);
	}

	static void clear() {
		list().clear();
		done.clear();
		Config.save();
	}

	static List<Config.Timer> sorted() {
		List<Config.Timer> l = new ArrayList<>(list());
		l.sort(Comparator.comparingLong(t -> t.endsAt));
		return l;
	}

	// ---------- going off ----------

	static void tick() {
		if (++ticks % 5 != 0) return;
		long now = System.currentTimeMillis();
		if (!checkedAway) {
			checkedAway = true;
			awayReport(now);
		}
		boolean changed = false;
		for (Iterator<Config.Timer> it = list().iterator(); it.hasNext(); ) {
			Config.Timer t = it.next();
			if (t.endsAt > now) continue;
			fire(t, now);
			changed = true;
			if (!reschedule(t, now)) it.remove();
		}
		done.removeIf(d -> now - d.at() > DONE_SHOW);
		if (changed) Config.save();
	}

	/** Moves a repeating timer or daily alarm to its next time. Returns false if it was a one-off. */
	private static boolean reschedule(Config.Timer t, long now) {
		if (t.daily && t.hour >= 0) {
			t.endsAt = nextAt(LocalTime.of(t.hour, t.minute), now);
			return true;
		}
		if (t.repeatMs > 0) {
			while (t.endsAt <= now) t.endsAt += t.repeatMs;
			return true;
		}
		return false;
	}

	private static void fire(Config.Timer t, long now) {
		Config c = Config.get();
		done.add(new Done(t.name, now));
		String detail = t.daily ? "Alarm · same time tomorrow" : t.repeatMs > 0 ? "Timer · again in " + Skills.duration(t.repeatMs) : t.hour >= 0 ? "Alarm" : "Timer done";
		Catches.showTitle(t.name, detail, 0xFFFFAA00, 4000);
		if (c.timerAlertPage) Catches.addEvent("timer", t.name, detail, 4);
		if (c.timerSound >= 0) net.minecraft.client.Minecraft.getInstance().execute(() -> Fishing.playAlert(c.timerSound));
		Trackers.chat(Component.literal("[SZ] ⏰ " + t.name).withStyle(ChatFormatting.GOLD)
				.append(Component.literal(" · " + detail).withStyle(ChatFormatting.GRAY)));
	}

	/** Timers that finished while the game was closed. */
	private static void awayReport(long now) {
		List<String> missed = new ArrayList<>();
		for (Iterator<Config.Timer> it = list().iterator(); it.hasNext(); ) {
			Config.Timer t = it.next();
			if (t.endsAt > now) continue;
			missed.add(t.name + " (" + java.time.Instant.ofEpochMilli(t.endsAt).atZone(ZoneId.systemDefault()).toLocalTime().format(HM) + ")");
			if (!reschedule(t, now)) it.remove();
		}
		if (missed.isEmpty()) return;
		Config.save();
		Trackers.chat(Component.literal("[SZ] Finished while you were away: " + String.join(", ", missed)).withStyle(ChatFormatting.GOLD));
	}

	// ---------- HUD ----------

	static boolean visible() {
		return !list().isEmpty() || !done.isEmpty();
	}

	/** 9:41, 1:02:05 */
	static String clock(long ms) {
		long s = Math.max(0, (ms + 999) / 1000);
		long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
		return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%d:%02d", m, sec);
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Timers", Stonks.GOLD));
		long now = System.currentTimeMillis();
		if (preview && list().isEmpty() && done.isEmpty()) {
			out.add(new Stonks.Line("Cake  12:04", Stonks.WHITE));
			out.add(new Stonks.Line("Jacob's contest  18:30 (in 1:15:00)", Stonks.WHITE));
			out.add(new Stonks.Line("God Potion  0:42", Stonks.GOLD));
			return out;
		}
		for (Done d : done) {
			boolean blink = ((now - d.at()) / 500) % 2 == 0;
			out.add(new Stonks.Line(d.name() + "  DONE", blink ? Stonks.GREEN : Stonks.WHITE));
		}
		for (Config.Timer t : sorted()) {
			long left = t.endsAt - now;
			String when = t.hour >= 0 && left > 3_600_000
					? java.time.Instant.ofEpochMilli(t.endsAt).atZone(ZoneId.systemDefault()).toLocalTime().format(HM) + " (in " + Skills.duration(left) + ")"
					: clock(left);
			String rep = t.daily ? " ↻" : t.repeatMs > 0 ? " ↻" : "";
			out.add(new Stonks.Line(t.name + "  " + when + rep, left < 60_000 ? Stonks.GOLD : Stonks.WHITE));
		}
		return out;
	}

	// ---------- /sz timers ----------

	static void showList(FabricClientCommandSource src) {
		List<Config.Timer> l = sorted();
		src.sendFeedback(Component.literal("[SZ] Timers").withStyle(ChatFormatting.GOLD));
		if (l.isEmpty()) src.sendFeedback(Component.literal("  None. /sz timer 10m Cake · /sz alarm 18:30 Jacob · /sz timer repeat 20m Bits").withStyle(ChatFormatting.GRAY));
		long now = System.currentTimeMillis();
		for (int i = 0; i < l.size(); i++) {
			Config.Timer t = l.get(i);
			String at = java.time.Instant.ofEpochMilli(t.endsAt).atZone(ZoneId.systemDefault()).toLocalTime().format(HM);
			src.sendFeedback(Component.literal("  " + (i + 1) + ". " + t.name + ": ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal("in " + clock(t.endsAt - now) + " (" + at + ")" + (t.daily ? ", every day" : t.repeatMs > 0 ? ", every " + Skills.duration(t.repeatMs) : "")).withStyle(ChatFormatting.WHITE)));
		}
		if (!l.isEmpty()) src.sendFeedback(Component.literal("  /sz timer remove <number> · /sz timer clear").withStyle(ChatFormatting.DARK_GRAY));
	}
}
