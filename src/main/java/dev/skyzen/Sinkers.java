package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.regex.Pattern;

/**
 * Icy Sinker counter. Frozen Steve (Jerry's Workshop) drops an Icy Sinker 4% of the time. Counts your Frozen Steves,
 * counts each sinker (from the drop message, or when one turns up in your inventory right after a Frozen Steve) and
 * can put the count in party chat.
 */
public final class Sinkers {
	static final String ID = "ICY_SINKER";
	static final String STEVE = "Frozen Steve fell into the pond long ago, never to resurface...until now!";
	/** "RARE DROP! Icy Sinker (+180% ✯ Magic Find)". Player messages have a colon, so they never match. */
	static final Pattern DROP = Pattern.compile("^(?!.*:)[A-Z][A-Z ]*? DROP!\\s+(?:\\d+x )?Icy Sinker\\b.*$");
	public static final String[] PARTY_CHOICES = {"Off", "Click to send", "Automatically"};

	static int sessionSinkers, sessionSteves;
	/** Frozen Steves it took for the last sinker, for the party message. */
	static int lastTook = -1;
	static long lastSteveAt;
	/** "Double Hook!" just now: the next sea creature message is two of them. */
	private static long doubleHookAt;
	// one sinker can show up twice (drop message, then the pickup): these stop it counting twice
	private static int waitingPickup, countedFromPickup;
	private static long dropAt, pickupAt;

	private Sinkers() {
	}

	static boolean enabled() {
		return Config.get().sinkerCounter;
	}

	/** Every chat message, without colours. True if it was one of ours. */
	static boolean onChat(String clean) {
		if (!enabled()) return false;
		String t = clean.strip();
		long now = System.currentTimeMillis();
		if (t.startsWith("Double Hook!")) {
			doubleHookAt = now;
			return false;
		}
		if (Catches.isCreatureMessage(t) && !t.equals(STEVE)) {
			doubleHookAt = 0;   // that double hook was something else
			return false;
		}
		if (t.equals(STEVE)) {
			int n = now - doubleHookAt < 2000 ? 2 : 1;
			doubleHookAt = 0;
			Config c = Config.get();
			c.sinkerSteves += n;
			c.sinkerSteveTotal += n;
			sessionSteves += n;
			lastSteveAt = now;
			Config.save();
			return true;
		}
		if (t.contains("Icy Sinker") && DROP.matcher(t).matches()) {
			if (countedFromPickup > 0 && now - pickupAt < 10_000) {
				countedFromPickup--;   // already counted when it landed in your inventory
				return true;
			}
			waitingPickup++;
			dropAt = now;
			got();
			return true;
		}
		return false;
	}

	/** n Icy Sinkers turned up in your inventory (outside menus). */
	static void onGain(String id, int n) {
		if (!enabled() || !ID.equals(id)) return;
		long now = System.currentTimeMillis();
		for (int i = 0; i < n; i++) {
			if (waitingPickup > 0 && now - dropAt < 120_000) {
				waitingPickup--;     // the one from the drop message
			} else if (now - lastSteveAt < 180_000) {
				countedFromPickup++; // no drop message: count it now
				pickupAt = now;
				got();
			}
			// otherwise you just moved one around or picked one back up
		}
	}

	/** A new sinker. */
	private static void got() {
		Config c = Config.get();
		c.sinkerTotal++;
		sessionSinkers++;
		lastTook = c.sinkerSteves;
		c.sinkerSteves = 0;
		Config.save();
		String text = partyText();
		MutableComponent msg = Component.literal("[SZ] " + text).withStyle(ChatFormatting.AQUA);
		int mode = Math.floorMod(c.sinkerParty, PARTY_CHOICES.length);
		if (mode == 1) {
			msg.append(Component.literal(" [Send to party]").withStyle(style -> style
					.withColor(ChatFormatting.GREEN)
					.withBold(true)
					.withClickEvent(new ClickEvent.RunCommand("/sz sinkers pc"))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Puts this in party chat")))));
		}
		Trackers.chat(msg);
		if (mode == 2) sendToParty();
	}

	/** "Icy Sinker #6! Took 31 Frozen Steves · 3 this session" */
	static String partyText() {
		Config c = Config.get();
		StringBuilder sb = new StringBuilder("Icy Sinker #").append(c.sinkerTotal).append('!');
		if (lastTook > 0) sb.append(" Took ").append(lastTook).append(" Frozen Steve").append(lastTook == 1 ? "" : "s");
		if (sessionSinkers > 0) sb.append(lastTook > 0 ? ", " : " ").append(sessionSinkers).append(" this session");
		return sb.toString();
	}

	/** Puts the count in party chat (Hypixel says "You are not in a party" if you aren't in one). */
	static void sendToParty() {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		String text;
		if (c.sinkerTotal == 0) text = "Icy Sinkers: none yet, " + c.sinkerSteves + " Frozen Steve" + (c.sinkerSteves == 1 ? "" : "s") + " so far";
		else if (c.sinkerSteves == 0 && lastTook >= 0) text = partyText();   // one just dropped
		else text = "Icy Sinkers: " + c.sinkerTotal + (sessionSinkers > 0 ? " (" + sessionSinkers + " this session)" : "") + ", "
				+ c.sinkerSteves + " Frozen Steve" + (c.sinkerSteves == 1 ? "" : "s") + " since the last one";
		mc.execute(() -> {
			if (mc.player != null) mc.player.connection.sendCommand("pc " + text);
		});
	}

	static void showSummary(FabricClientCommandSource src) {
		Config c = Config.get();
		src.sendFeedback(Component.literal("[SZ] Icy Sinkers").withStyle(ChatFormatting.AQUA));
		src.sendFeedback(Component.literal("  Total: ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal(c.sinkerTotal + " · this session " + sessionSinkers).withStyle(ChatFormatting.WHITE)));
		src.sendFeedback(Component.literal("  Frozen Steves since the last one: ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal(c.sinkerSteves + " · this session " + sessionSteves + " · counted " + c.sinkerSteveTotal).withStyle(ChatFormatting.WHITE)));
		src.sendFeedback(Component.literal("  It drops from 4% of Frozen Steves (Jerry's Workshop). /sz sinkers pc puts it in party chat, /sz sinkers set <n> fixes the total, /sz sinkers reset clears the Steve count.")
				.withStyle(ChatFormatting.DARK_GRAY));
	}

	/** Sets the total, for sinkers you had before. */
	static void setTotal(int n) {
		Config.get().sinkerTotal = Math.max(0, n);
		Config.save();
	}

	/** Clears the Frozen Steve count and this session's numbers (the total stays). */
	static void reset() {
		Config c = Config.get();
		c.sinkerSteves = 0;
		sessionSinkers = sessionSteves = 0;
		lastTook = -1;
		waitingPickup = countedFromPickup = 0;
		Config.save();
	}

	/** For the settings window. */
	static String infoText() {
		Config c = Config.get();
		return c.sinkerTotal + " total · " + c.sinkerSteves + " Steves since";
	}
}
