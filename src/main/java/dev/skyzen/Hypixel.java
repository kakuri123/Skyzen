package dev.skyzen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads what Hypixel shows you: the tab list (Bestiary and Pity widgets, your area), the sidebar (purse, sub-area),
 * items you pick up and items that go into your sacks. Everything here only reads; nothing is sent to the server.
 */
public final class Hypixel {
	private static final Pattern PURSE = Pattern.compile("(?:Purse|Piggy): ([\\d,]+(?:\\.\\d+)?)");
	private static final Pattern SACK_LINE = Pattern.compile("([+-])([\\d,]+) (.+?) \\((.+?)\\)");
	static final Set<String> END_AREAS = Set.of("The End", "Dragon's Nest", "Void Sepulture", "Zealot Bruiser Hideout", "Void Slate");

	/** Tab list lines without colour codes. */
	static volatile List<String> tab = List.of();
	static volatile List<String> sidebar = List.of();
	/** Island from the tab list ("The End", "Crystal Hollows"), and the sub-area from the sidebar ("Dragon's Nest"). */
	static volatile String island = "", subArea = "";
	/** Visiting someone else's island (the sidebar title ends in GUEST). */
	static volatile boolean guest;
	static long purse = -1;
	private static Map<String, Integer> lastInventory;
	/** Your inventory just before a menu opened, to see what you put away (into sacks) while it was open. */
	private static Map<String, Integer> beforeMenu;
	private static int ticks;

	private Hypixel() {
	}

	static void tick(Minecraft mc) {
		ticks++;
		if (mc.player == null) return;
		if (ticks % 10 == 0) {
			readTab(mc);
			readSidebar(mc);
			scanInventory(mc);
		}
	}

	static boolean inEnd() {
		return island.equals("The End") || END_AREAS.contains(subArea);
	}

	static boolean inCrystalHollows() {
		return island.equals("Crystal Hollows") || subArea.equals("Crystal Nucleus");
	}

	// ---------- tab list ----------

	private static void readTab(Minecraft mc) {
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) return;
		List<String> out = new ArrayList<>();
		String isl = "";
		for (PlayerInfo info : conn.getOnlinePlayers()) {
			Component name = info.getTabListDisplayName();
			if (name == null) continue;
			String s = ChatFormatting.stripFormatting(name.getString());
			if (s == null || s.isBlank()) continue;
			out.add(s);
			String t = s.strip();
			if (t.startsWith("Area: ")) isl = t.substring(6).strip();
		}
		tab = out;
		if (!isl.isEmpty()) island = isl;
	}

	// ---------- sidebar ----------

	private static void readSidebar(Minecraft mc) {
		if (mc.level == null) return;
		try {
			Scoreboard sb = mc.level.getScoreboard();
			Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
			if (obj == null) return;
			String title = ChatFormatting.stripFormatting(obj.getDisplayName().getString());
			guest = title != null && title.strip().endsWith("GUEST");
			List<String> lines = new ArrayList<>();
			for (ScoreHolder holder : sb.getTrackedPlayers()) {
				if (!sb.listPlayerScores(holder).containsKey(obj)) continue;
				PlayerTeam team = sb.getPlayersTeam(holder.getScoreboardName());
				if (team == null) continue;
				String s = ChatFormatting.stripFormatting(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());
				if (s != null && !s.isBlank()) lines.add(s);
			}
			sidebar = lines;
			for (String l : lines) {
				String t = l.strip();
				if (t.startsWith("⏣") || t.startsWith("ф")) subArea = t.substring(1).strip();
				Matcher m = PURSE.matcher(t);
				if (m.find()) {
					long p = Math.round(Double.parseDouble(m.group(1).replace(",", "")));
					if (purse >= 0 && p != purse) {
						Gamble.onPurse(p - purse);
						DeathRecap.onPurse(p - purse);
						Profit.onPurse(p - purse);
						CoinLog.onPurse(p - purse);
					}
					purse = p;
				}
			}
		} catch (RuntimeException e) {
			SkyzenClient.LOGGER.debug("[Skyzen] Could not read the sidebar", e);
		}
	}

	// ---------- items you pick up ----------

	/** Compares your inventory with a moment ago. Skipped while a menu is open, because items move around in menus. */
	private static void scanInventory(Minecraft mc) {
		if (mc.gui.screen() instanceof AbstractContainerScreen<?>) {
			if (beforeMenu == null && lastInventory != null) beforeMenu = lastInventory;
			lastInventory = null;
			return;
		}
		Map<String, Integer> now = new HashMap<>();
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			String id = Prices.key(st);
			if (!id.isEmpty()) now.merge(id, st.getCount(), Integer::sum);
		}
		if (beforeMenu != null) {
			for (Map.Entry<String, Integer> e : beforeMenu.entrySet()) {
				int d = e.getValue() - now.getOrDefault(e.getKey(), 0);
				if (d > 0) Profit.stashed(e.getKey(), d);
			}
			beforeMenu = null;
		}
		Map<String, Integer> before = lastInventory;
		lastInventory = now;
		if (before == null) return;
		boolean gained = false;
		for (Map.Entry<String, Integer> e : now.entrySet())
			if (e.getValue() > before.getOrDefault(e.getKey(), 0)) gained = true;
		// Items that went while something else turned up are your compactor at work (160 raw out, 1 enchanted in).
		// Items that just went (used, dropped) don't matter to any tracker.
		if (gained) for (Map.Entry<String, Integer> e : before.entrySet()) {
			int d = e.getValue() - now.getOrDefault(e.getKey(), 0);
			if (d > 0) Trackers.onLoss(e.getKey(), d);
		}
		for (Map.Entry<String, Integer> e : now.entrySet()) {
			int d = e.getValue() - before.getOrDefault(e.getKey(), 0);
			if (d > 0) Trackers.onGain(e.getKey(), d, false);
		}
	}

	// ---------- items that go into sacks ----------

	/** "[Sacks] +12 items." The items are in the hover text: "+12 Superior Dragon Fragment (Dragon Sack)". */
	static void onSackMessage(Component message) {
		List<String> hovers = new ArrayList<>();
		collectHover(message, hovers, 0);
		for (String h : hovers) {
			String text = ChatFormatting.stripFormatting(h);
			if (text == null || !text.contains("Added items")) continue;
			// only the "Added items" part
			int cut = text.indexOf("Removed items");
			if (cut > 0) text = text.substring(0, cut);
			Matcher m = SACK_LINE.matcher(text);
			while (m.find()) {
				if (!m.group(1).equals("+")) continue;
				String id = Prices.idForName(m.group(3));
				if (id != null) Trackers.onGain(id, Integer.parseInt(m.group(2).replace(",", "")), true);
			}
		}
	}

	private static void collectHover(Component c, List<String> out, int depth) {
		if (c == null || depth > 6) return;
		if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText st && st.value() != null) out.add(st.value().getString());
		for (Component sib : c.getSiblings()) collectHover(sib, out, depth + 1);
	}

	/** For tests. */
	static void setForTest(List<String> tabLines, String isl, String sub) {
		tab = tabLines;
		island = isl;
		subArea = sub;
	}
}
