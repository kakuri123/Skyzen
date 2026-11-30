package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Chat cleaner: hides spam you never read, sorted into groups you turn on or off. It runs after Skyzen's own trackers
 * have seen the line, so hiding a line never breaks a Skyzen feature. Patterns follow Skyblocker's and SkyHanni's filters.
 */
public final class ChatFilter {
	/** One kind of spam: id (saved in the config), name, description, on by default, the lines it hides. */
	record Kind(String id, String name, String desc, boolean byDefault, Pattern pattern) {
	}

	private static final String N = "[\\d,.]+";
	static final List<Kind> KINDS = List.of(
			new Kind("locraw", "Server info lines", "{\"server\":\"mini2D\",...} from other mods.", true,
					Pattern.compile("^\\{\"server\":\".*}$")),
			new Kind("aote", "Blocks in the way", "\"There are blocks in the way!\"", true,
					Pattern.compile("^There are blocks in the way!$")),
			new Kind("cooldown", "Ability cooldowns", "\"This ability is on cooldown for 1s.\"", true,
					Pattern.compile("^(?:This ability is on cooldown for " + N + "s\\.|No more charges, next one in " + N + "s!)$")),
			new Kind("damage", "Ability damage", "\"Your Implosion hit 3 enemies for...\"", true,
					Pattern.compile("^Your .+ hit " + N + " enem(?:y|ies) for " + N + " damage\\.$")),
			new Kind("combo", "Kill combo", "\"+10 Kill Combo\" and when it runs out.", true,
					Pattern.compile("^\\+\\d+ Kill Combo.*$|^Your Kill Combo has expired! You reached a \\d+ Kill Combo!$")),
			new Kind("immune", "Immune to damage", "\"This enemy is currently immune to...\"", true,
					Pattern.compile("^This enemy is (?:currently )?immune to .+!$")),
			new Kind("heal", "Healing messages", "Slayer kill healing, healer heals.", true,
					Pattern.compile("^(?:Your Slayer Kill gave you .+ healing for \\d+ seconds!|You healed yourself for " + N + " health!|[A-Za-z0-9_]{2,16} healed you for " + N + " health!)$")),
			new Kind("watchdog", "Watchdog notices", "Ban counts and the reminder.", true,
					Pattern.compile("^(?:\\[WATCHDOG ANNOUNCEMENT]|Watchdog has banned .+|Staff have banned an additional .+|Blacklisted modifications are a bannable offense!)$")),
			new Kind("processing", "Bazaar / AH \"processing\"", "\"Putting item in escrow...\" and so on.", true,
					Pattern.compile("^(?:\\[Bazaar] )?(?:Putting (?:item|coins|goods) in escrow|Setting up the auction|Processing (?:purchase|bid)|Claiming BIN auction|Submitting (?:sell offer|buy order)|Executing instant (?:sell|buy)|Cancelling order|Claiming order|Depositing coins|Withdrawing coins)\\.\\.\\.$")),
			new Kind("buffs", "Daily buff messages", "Sky Mall, Lottery and Beekeeper.", true,
					Pattern.compile("^(?:New day! Your (?:Sky Mall|Lottery|Beekeeper) buff changed!|New buff: .+|You can disable this messaging by toggling .+ in your /hot[mf]!)$")),
			new Kind("gexp", "GEXP and event XP", "\"You earned 2 GEXP from playing SkyBlock!\"", true,
					Pattern.compile("^You earned " + N + " (?:GEXP|Event EXP).* from playing SkyBlock!$")),
			new Kind("pads", "Teleport pads", "\"Warped from the ... Teleport Pad...\"", true,
					Pattern.compile("^(?:Warped from the .+ to the .+!|This Teleport Pad does not have a destination set!)$")),
			new Kind("warping", "Warping and loading", "\"Sending to server mini12A...\", \"Warping...\"", false,
					Pattern.compile("^(?:Sending to server .+\\.\\.\\.|Request join for (?:Hub|Dungeon Hub) .+\\.\\.\\.|Warping\\.\\.\\.|Warping you to your SkyBlock island\\.\\.\\.|Warping using transfer token\\.\\.\\.|Finding player\\.\\.\\.|Sending a visit request\\.\\.\\.)$")),
			new Kind("profile", "Profile messages", "\"You are playing on profile: ...\"", false,
					Pattern.compile("^(?:You are playing on profile: .+|Profile ID: .+)$")),
			new Kind("autopet", "Autopet", "\"Autopet equipped your [Lvl 100] ...\"", false,
					Pattern.compile("^Autopet equipped your .+! VIEW RULE$")),
			new Kind("stash", "Stash reminders", "\"You have 406 items stashed away!\"", false,
					Pattern.compile("^(?:You have " + N + " (?:items?|materials?) stashed away!|>>> CLICK HERE to pick (?:them|it) up! <<<|\\(This totals \\d+ types? of materials? stashed!\\))$")),
			new Kind("joins", "Guild & friend joins", "\"Guild > Bob joined.\"", false,
					Pattern.compile("^(?:Guild|Friend) > \\S+ (?:joined|left)\\.$")),
			new Kind("showoff", "Show-off messages", "\"Bob is holding [Hyperion]\"", false,
					Pattern.compile("^(?:\\[[^]]+] )*[A-Za-z0-9_]{2,16} (?:is holding|is wearing|is friends with a|has) \\[.+]$")),
			new Kind("slow", "\"Slow down\" warnings", "Sending commands too fast and so on.", false,
					Pattern.compile("^(?:You are sending commands too fast! Please slow down\\.|Whoa! Slow down there!|Wait a moment before confirming!|Please wait a few seconds between refreshing!)$")));

	/** Lines hidden this session, per kind. */
	static final int[] hidden = new int[KINDS.size()];

	private ChatFilter() {
	}

	static boolean on(Kind k) {
		Config c = Config.get();
		Boolean v = c.chatHide.get(k.id());
		return c.chatFilter && (v != null ? v : k.byDefault());
	}

	static void set(Kind k, boolean v) {
		Config.get().chatHide.put(k.id(), v);
	}

	/** Fabric's ALLOW_GAME: false hides the line. Registered after Skyzen's trackers, so they always see it first. */
	public static boolean onChat(Component message, boolean overlay) {
		if (overlay || message == null) return true;
		try {
			String clean = ChatFormatting.stripFormatting(message.getString());
			if (clean == null) return true;
			clean = clean.replace(' ', ' ').strip();
			if (clean.isEmpty() || clean.startsWith("[SZ]")) return true;
			int k = match(clean);
			if (k < 0) return true;
			hidden[k]++;
			return false;
		} catch (RuntimeException e) {
			return true;
		}
	}

	/** The kind of spam this line is (and that you hide), or -1. */
	static int match(String clean) {
		for (int i = 0; i < KINDS.size(); i++) {
			Kind k = KINDS.get(i);
			if (on(k) && k.pattern().matcher(clean).matches()) return i;
		}
		return -1;
	}

	static int total() {
		int n = 0;
		for (int h : hidden) n += h;
		return n;
	}

	static void showSummary(FabricClientCommandSource src) {
		Config c = Config.get();
		src.sendFeedback(Component.literal("[SZ] Chat cleaner: " + (c.chatFilter ? "on" : "off") + " · " + Trackers.num(total()) + " lines hidden this session").withStyle(ChatFormatting.GOLD));
		for (int i = 0; i < KINDS.size(); i++) {
			Kind k = KINDS.get(i);
			src.sendFeedback(Component.literal("  " + (on(k) ? "✔ " : "✘ ") + k.name() + (hidden[i] > 0 ? " · " + hidden[i] + " hidden" : "")).withStyle(on(k) ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
		}
		src.sendFeedback(Component.literal("  Turn each one on or off in /sz → Chat.").withStyle(ChatFormatting.DARK_GRAY));
	}
}
