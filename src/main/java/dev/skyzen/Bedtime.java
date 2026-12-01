package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bedtime reminder: "/sz bedtime 1h" or "/sz bedtime 01:30". When it's time, a little night sky slides in with how long
 * you've played, then your Session Wrapped plays. If you're still on 15 minutes later you get one more nudge.
 */
public final class Bedtime {
	static final Pattern IN = Pattern.compile("^(?:(\\d+)h)?\\s*(?:(\\d+)m?)?$");
	static final Pattern AT = Pattern.compile("^(\\d{1,2})[:.](\\d{2})$");
	static final long CARD_FOR = 7000, NUDGE_AFTER = 15 * 60_000;
	static long at, nudgeAt, shownAt;
	private static final Random RNG = new Random(7);
	private static final float[][] stars = new float[26][3];

	private Bedtime() {
	}

	/** /sz bedtime <when>: "30m", "1h", "1h30m", "90", "23:30", "1:30" or "off". Returns what to say. */
	static String set(String when, long now) {
		String w = when == null ? "" : when.strip().toLowerCase(Locale.ROOT);
		if (w.isEmpty()) return at > 0 ? "Bedtime reminder at " + clock(at) + " (" + Skills.duration(at - now) + " from now). /sz bedtime off cancels it." : "No bedtime reminder. Try /sz bedtime 1h or /sz bedtime 01:30.";
		if (w.equals("off") || w.equals("cancel")) {
			at = nudgeAt = 0;
			return "Bedtime reminder off.";
		}
		Matcher m = AT.matcher(w);
		if (m.matches()) {
			int hh = Integer.parseInt(m.group(1)), mm = Integer.parseInt(m.group(2));
			if (hh > 23 || mm > 59) return "That's not a time. Try 23:30 or 1:30.";
			LocalDateTime nowT = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), ZoneId.systemDefault());
			LocalDateTime target = nowT.toLocalDate().atTime(LocalTime.of(hh, mm));
			if (!target.isAfter(nowT)) target = target.plusDays(1);
			at = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
		} else {
			m = IN.matcher(w);
			if (!m.matches() || (m.group(1) == null && m.group(2) == null)) return "Try /sz bedtime 30m, 1h, 1h30m or a time like 01:30.";
			long mins = (m.group(1) == null ? 0 : Long.parseLong(m.group(1)) * 60) + (m.group(2) == null ? 0 : Long.parseLong(m.group(2)));
			if (mins <= 0 || mins > 24 * 60) return "Pick something between 1 minute and 24 hours.";
			at = now + mins * 60_000;
		}
		nudgeAt = 0;
		return "Bedtime reminder at " + clock(at) + " (" + Skills.duration(at - now) + " from now). Sleep well later!";
	}

	static String clock(long ms) {
		return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT));
	}

	/** Every tick. */
	static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (at > 0 && now >= at) {
			at = 0;
			nudgeAt = now + NUDGE_AFTER;
			fire(now);
		}
		if (nudgeAt > 0 && now >= nudgeAt) {
			nudgeAt = 0;
			Fishing.playAlert(Fishing.soundIndex("Soft chime"));
			Trackers.chat(Component.literal("[SZ] Still up? It's " + clock(now) + ". Your bed misses you ☾").withStyle(ChatFormatting.LIGHT_PURPLE));
		}
	}

	static void fire(long now) {
		shownAt = now;
		for (float[] s : stars) {
			s[0] = RNG.nextFloat();
			s[1] = RNG.nextFloat();
			s[2] = RNG.nextFloat() * 6.28f;
		}
		Fishing.playAlert(Fishing.soundIndex("Soft chime"));
		Trackers.chat(Component.literal("[SZ] It's bedtime! You've played " + Skills.duration(now - Session.STARTED) + " this session. Here's how it went:").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	static void render(GuiGraphicsExtractor g, Font font) {
		if (shownAt == 0) return;
		long t = System.currentTimeMillis() - shownAt;
		if (t > CARD_FOR + 500) {
			shownAt = 0;
			if (!Wrapped.showing()) Wrapped.toggle();   // then the session, as slides
			return;
		}
		float alpha = t < 400 ? t / 400f : t > CARD_FOR ? 1 - (t - CARD_FOR) / 500f : 1;
		int w = g.guiWidth(), pw = 190, ph = 74;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(w / 2f - pw / 2f, 18 - (1 - Math.min(1, t / 400f)) * 20);
		g.fillGradient(0, 0, pw, ph, a(0xFF141A3A, alpha), a(0xFF07091A, alpha));
		g.fill(0, 0, pw, 1, a(0xFF8E9BFF, alpha));
		g.fill(0, ph - 1, pw, ph, a(0xFF2A2F66, alpha));
		// twinkling stars
		for (float[] s : stars) {
			float tw = 0.4f + 0.6f * (float) Math.abs(Math.sin(t / 500.0 + s[2]));
			int sx = 4 + Math.round(s[0] * (pw - 8)), sy = 3 + Math.round(s[1] * (ph - 6));
			if (sx > 8 && sx < 52 && sy > 8 && sy < 62) continue;   // not over the moon
			g.fill(sx, sy, sx + 1, sy + 1, a(0xFFFFFFFF, tw * alpha));
		}
		// the moon: a pale disc with a bite taken out of it
		moon(g, 30, 36, 16, alpha);
		String me = Minecraft.getInstance().player == null ? "" : ", " + Minecraft.getInstance().player.getName().getString();
		small(g, font, "BEDTIME", 58, 12, 1.4f, a(0xFFE9ECFF, alpha));
		small(g, font, "You've played " + Skills.duration(System.currentTimeMillis() - Session.STARTED), 58, 30, 0.8f, a(0xFFB9C2FF, alpha));
		small(g, font, "Sleep well" + me + " ♥", 58, 42, 0.8f, a(0xFFB9C2FF, alpha));
		small(g, font, "Your Session Wrapped is next…", 58, 58, 0.6f, a(0xFF7C86C8, alpha));
		pose.popMatrix();
	}

	private static void moon(GuiGraphicsExtractor g, int cx, int cy, int r, float alpha) {
		for (int y = -r; y <= r; y++) {
			int half = (int) Math.round(Math.sqrt(r * r - y * y));
			// the shadow circle, shifted up and right, cuts the crescent
			int sy = y + 5, sr = r - 1;
			int shadowHalf = sy * sy <= sr * sr ? (int) Math.round(Math.sqrt(sr * sr - sy * sy)) : -1;
			int x0 = cx - half, x1 = cx + half + 1;
			if (shadowHalf < 0) {
				g.fill(x0, cy + y, x1, cy + y + 1, a(0xFFFFF4C2, alpha));
				continue;
			}
			int s0 = cx + 6 - shadowHalf, s1 = cx + 6 + shadowHalf + 1;
			if (s0 > x0) g.fill(x0, cy + y, Math.min(s0, x1), cy + y + 1, a(0xFFFFF4C2, alpha));
			if (s1 < x1) g.fill(Math.max(s1, x0), cy + y, x1, cy + y + 1, a(0xFFFFF4C2, alpha));
		}
	}

	private static void small(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(sc, sc);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
