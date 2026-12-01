package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Player notes: "/sz note Bob carried hard, add again" and Skyzen reminds you of it whenever Bob joins your party or
 * dungeon group, or you join his. Handy for Party Finder: remember who was great and who left at Maxor.
 */
public final class Notes {
	static final Pattern PF_JOIN = Pattern.compile("^Party Finder > (\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");
	static final Pattern PARTY_JOIN = Pattern.compile("^(?:\\[[^\\]]+] )?(\\w{1,16}) joined the party\\.$");
	static final Pattern YOU_JOIN = Pattern.compile("^You have joined (?:\\[[^\\]]+] )?(\\w{1,16})'s party!$");
	static final Pattern TEAM_CHAT = Pattern.compile("^(?:Party|Guild|Co-op) > (?:\\[[^\\]]+] )?(\\w{1,16})(?: \\[[^\\]]+])?: ");
	static final long CHAT_EVERY = 10 * 60_000;
	private static final Map<String, Long> lastShown = new HashMap<>();

	private Notes() {
	}

	static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	/** Chat line (clean). */
	static void onChat(String line) {
		Map<String, String> notes = Config.get().playerNotes;
		if (notes.isEmpty()) return;
		Matcher m = PF_JOIN.matcher(line);
		if (m.matches()) {
			remind(m.group(1), true);
			return;
		}
		m = PARTY_JOIN.matcher(line);
		if (m.matches()) {
			remind(m.group(1), true);
			return;
		}
		m = YOU_JOIN.matcher(line);
		if (m.matches()) {
			remind(m.group(1), true);
			return;
		}
		m = TEAM_CHAT.matcher(line);
		if (m.find()) remind(m.group(1), false);
	}

	/** Shows the note on this player, if there is one (a join always; chat at most every 10 minutes). */
	static boolean remind(String name, boolean joined) {
		String note = Config.get().playerNotes.get(key(name));
		if (note == null) return false;
		long now = System.currentTimeMillis();
		Long last = lastShown.get(key(name));
		if (!joined && last != null && now - last < CHAT_EVERY) return false;
		lastShown.put(key(name), now);
		Trackers.chat(Component.literal("[SZ] Note on ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(name).withStyle(ChatFormatting.YELLOW))
				.append(Component.literal(": " + note).withStyle(ChatFormatting.WHITE)));
		if (joined) Fishing.blip(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f, 0.6f);
		return true;
	}

	/** /sz note <player> [text | clear] */
	static void set(FabricClientCommandSource src, String name, String text) {
		Map<String, String> notes = Config.get().playerNotes;
		if (text == null || text.isBlank()) {
			String note = notes.get(key(name));
			src.sendFeedback(Component.literal(note == null ? "[SZ] No note on " + name + ". /sz note " + name + " <text> adds one." : "[SZ] Note on " + name + ": " + note).withStyle(ChatFormatting.GOLD));
			return;
		}
		if (text.strip().equalsIgnoreCase("clear") || text.strip().equalsIgnoreCase("remove")) {
			boolean had = notes.remove(key(name)) != null;
			Config.save();
			src.sendFeedback(Component.literal(had ? "[SZ] Note on " + name + " removed." : "[SZ] There was no note on " + name + ".").withStyle(ChatFormatting.GOLD));
			return;
		}
		String clipped = text.strip().length() > 120 ? text.strip().substring(0, 120) : text.strip();
		notes.put(key(name), clipped);
		Config.save();
		src.sendFeedback(Component.literal("[SZ] Noted. You'll see it when " + name + " joins your party or group.").withStyle(ChatFormatting.GREEN));
	}

	/** /sz notes */
	static void list(FabricClientCommandSource src) {
		Map<String, String> notes = Config.get().playerNotes;
		if (notes.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] No player notes yet. /sz note <player> <text> adds one.").withStyle(ChatFormatting.GOLD));
			return;
		}
		src.sendFeedback(Component.literal("[SZ] Player notes (" + notes.size() + "):").withStyle(ChatFormatting.GOLD));
		for (Map.Entry<String, String> e : notes.entrySet())
			src.sendFeedback(Component.literal("  " + e.getKey()).withStyle(ChatFormatting.YELLOW).append(Component.literal(": " + e.getValue()).withStyle(ChatFormatting.GRAY)));
	}
}
