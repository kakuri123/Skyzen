package dev.skyzen;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your current pet in a HUD box: from the tab list's Pet widget when it's on (level and XP), otherwise from Autopet and
 * "You summoned your ..." messages.
 */
public final class Pets {
	static final Pattern AUTOPET = Pattern.compile("^Autopet equipped your \\[Lvl (\\d+)] (.+?)(?: ✦)?! VIEW RULE$");
	static final Pattern SUMMON = Pattern.compile("^You summoned your (.+?)(?: ✦)?!$");
	static final Pattern DESPAWN = Pattern.compile("^You despawned your (.+?)(?: ✦)?!$");
	static final Pattern TAB_PET = Pattern.compile("\\[Lvl (\\d+)] (.+?)(?: ✦)?$");

	static String name = "";
	static int level;
	/** "1.2M/5M XP (24.5%)" or "MAX LEVEL", from the tab list. */
	static String progress = "";
	private static int ticks;

	private Pets() {
	}

	static void onChat(String clean) {
		Matcher m = AUTOPET.matcher(clean);
		if (m.matches()) {
			level = Integer.parseInt(m.group(1));
			name = m.group(2).trim();
			progress = "";
			return;
		}
		m = SUMMON.matcher(clean);
		if (m.matches()) {
			String n = m.group(1).trim();
			if (!n.equals(name)) {
				level = 0;
				progress = "";
			}
			name = n;
			return;
		}
		m = DESPAWN.matcher(clean);
		if (m.matches()) {
			name = "";
			level = 0;
			progress = "";
		}
	}

	/** The tab list's Pet widget: a "Pet:" line, then "[Lvl 200] Golden Dragon", then its XP line. */
	static void tick() {
		if (++ticks % 20 != 0) return;
		List<String> tab = Hypixel.tab;
		for (int i = 0; i < tab.size(); i++) {
			if (!tab.get(i).strip().equals("Pet:")) continue;
			for (int j = i + 1; j < Math.min(tab.size(), i + 4); j++) {
				String l = tab.get(j).strip();
				Matcher m = TAB_PET.matcher(l);
				if (m.find()) {
					level = Integer.parseInt(m.group(1));
					name = m.group(2).trim();
					progress = "";
					if (j + 1 < tab.size()) {
						String p = tab.get(j + 1).strip();
						if (p.contains("XP") || p.contains("MAX LEVEL")) progress = p;
					}
					return;
				}
				if (l.equalsIgnoreCase("None") || l.contains("No pet")) {
					name = "";
					return;
				}
			}
		}
	}

	static boolean visible() {
		return Config.get().petBox.enabled && !name.isEmpty();
	}

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		out.add(new Stonks.Line("Pet", Stonks.GOLD));
		if (name.isEmpty()) {
			if (preview) {
				out.add(new Stonks.Line("[Lvl 200] Golden Dragon", 0xFFFFAA00));
				out.add(new Stonks.Line("MAX LEVEL", Stonks.GRAY));
			}
			return out;
		}
		out.add(new Stonks.Line((level > 0 ? "[Lvl " + level + "] " : "") + name, 0xFFFFAA00));
		if (!progress.isEmpty()) out.add(new Stonks.Line(progress, Stonks.GRAY));
		return out;
	}

	static String text() {
		return name.isEmpty() ? "None seen yet" : (level > 0 ? "[Lvl " + level + "] " : "") + name;
	}
}
