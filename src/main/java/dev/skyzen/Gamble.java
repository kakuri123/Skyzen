package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gambling tracker: what you spend, how many you do, and what you make, for each of
 * dragons (Summoning Eyes you place, loot you pick up), Archfiend Dice (rolls, 6s, 7s) and
 * Divan runs (Crystal Nucleus runs: keys and parts in, loot bundle out).
 */
public final class Gamble {
	// ---------- dragons ----------
	private static final Pattern DRAGON_DOWN = Pattern.compile("^\\s*([A-Z]+) DRAGON DOWN!\\s*$");
	private static final Pattern DRAGON_LOOT = Pattern.compile("^(?:(?:SUPERIOR|STRONG|WISE|UNSTABLE|YOUNG|OLD|PROTECTOR|HOLY)_FRAGMENT"
			+ "|ENDER_PEARL|ENCHANTED_ENDER_PEARL|ASPECT_OF_THE_DRAGON|DRAGON_CLAW|DRAGON_HORN|RITUAL_RESIDUE"
			+ "|LVL_1_(?:EPIC|LEGENDARY)_ENDER_DRAGON|(?:SUPERIOR|STRONG|WISE|UNSTABLE|YOUNG|OLD|PROTECTOR|HOLY)_DRAGON_(?:HELMET|CHESTPLATE|LEGGINGS|BOOTS))$");
	/** Loot shows up as you pick it up, and sack messages can come up to 30 s later. */
	private static final long LOOT_WINDOW = 90_000;
	private static int fightEyes;
	private static long fightEyesAt;
	private static String lootType = "";
	private static long lootUntil;
	private static int lootEyes;
	private static double lootMade;
	private static final Map<String, Long> lootItems = new LinkedHashMap<>();

	// ---------- dice ----------
	static final long DICE_COST = 666_666, HC_COST = 6_666_666, DICE_WIN = 15_000_000, HC_WIN = 100_000_000;
	private static final Pattern ROLLED = Pattern.compile("(?i)\\brolled an? ([1-7])\\b");
	private static long lastRollAt, lastSixAt, lastSevenAt;
	private static boolean lastRollHigh, faceKnown;
	/** A "rolled a N" chat line that came before the purse update, waiting for its roll. */
	private static int chatFace;
	private static long chatFaceAt;
	/** Hypixel said "rolled a 6": if the 15M/100M doesn't show in the purse soon, the win is counted anyway. */
	private static long pendingSixAt;

	// ---------- Divan (Crystal Nucleus) runs ----------
	private static final Pattern LOOT_LINE = Pattern.compile("^(.+?)(?: x([\\d,]+))?$");
	/** Loot lines that aren't items. */
	private static final Pattern EXTRA = Pattern.compile("(?i)(?: Exp| Experience| XP| Powder)$");
	private static String extra = "";
	static final String[] PARTS = {"CONTROL_SWITCH", "ELECTRON_TRANSMITTER", "FTX_3070", "ROBOTRON_REFLECTOR", "SUPERLITE_MOTOR", "SYNTHETIC_HEART"};
	private static boolean inBundle;
	private static long bundleAt;
	private static final Map<String, Long> bundle = new LinkedHashMap<>();

	private static long lastDragonAt, lastDiceAt, lastRunAt;

	private Gamble() {
	}

	static boolean active() {
		Config c = Config.get();
		long now = System.currentTimeMillis();
		return (c.gambleDragons && Hypixel.inEnd()) || (c.gambleNucleus && Hypixel.inCrystalHollows())
				|| now - Math.max(lastDragonAt, Math.max(lastDiceAt, lastRunAt)) < 30 * 60_000;
	}

	/** Should the HUD box show right now? */
	static boolean visible() {
		Config c = Config.get();
		return !c.gambleOnlyWhenUsed || active() || fightEyes > 0;
	}

	static void tick() {
		long now = System.currentTimeMillis();
		if (lootUntil > 0 && now > lootUntil) finishDragon();
		if (fightEyes > 0 && now - fightEyesAt > 20 * 60_000) fightEyes = 0;   // left without a kill: eyes stay spent
		if (inBundle && now - bundleAt > 10_000) finishRun();
		if (pendingSixAt > 0 && now - pendingSixAt > 4000) {
			pendingSixAt = 0;
			if (now - lastSixAt > 15_000 && now - lastRollAt < 15_000) six(lastRollHigh);
		}
	}

	static void onChat(String msg) {
		Config c = Config.get();
		if (c.gambleDragons) dragonChat(msg);
		if (c.gambleDice) diceChat(msg);
		if (c.gambleNucleus) nucleusChat(msg);
	}

	/** Eyes you placed for the dragon that went down at downAt (0 if you placed none for that one). */
	static int eyesFor(long downAt) {
		return lootUntil > 0 && Math.abs((lootUntil - LOOT_WINDOW) - downAt) < 2000 ? lootEyes : 0;
	}

	/** Returns true if the item was dragon or dice loot (so it isn't counted as a Zealot drop too). */
	static boolean onGain(String id, int n) {
		long now = System.currentTimeMillis();
		Config c = Config.get();
		if (c.gambleDice && id.equals("DYE_ARCHFIEND") && now - lastRollAt < 30_000) {
			seven(lastRollHigh);
			return true;
		}
		if (c.gambleDragons && now < lootUntil && DRAGON_LOOT.matcher(id).matches()) {
			Config.Activity a = c.gamble.dragons;
			a.items.merge(id, (long) n, Long::sum);
			lootItems.merge(id, (long) n, Long::sum);
			Trackers.value(id, n, v -> {
				a.made += v;
				lootMade += v;
			});
			if (id.equals("ASPECT_OF_THE_DRAGON") || id.equals("DRAGON_CLAW") || id.contains("ENDER_DRAGON")) bigWin("Dragon drop!", pretty(id), 5);
			return true;
		}
		return false;
	}

	// ---------- dragons ----------

	private static void dragonChat(String msg) {
		Config.GambleStats g = Config.get().gamble;
		long now = System.currentTimeMillis();
		if (msg.contains("You placed a Summoning Eye!")) {
			fightEyes++;
			fightEyesAt = now;
			lastDragonAt = now;
			g.eyesPlaced++;
			Trackers.value("SUMMONING_EYE", 1, v -> g.dragons.spent += v);
			Config.save();
			return;
		}
		if (msg.startsWith("You recovered a Summoning Eye!") && fightEyes > 0) {
			fightEyes--;
			g.eyesPlaced = Math.max(0, g.eyesPlaced - 1);
			Trackers.value("SUMMONING_EYE", 1, v -> g.dragons.spent -= v);
			Config.save();
			return;
		}
		Matcher m = DRAGON_DOWN.matcher(msg);
		if (m.find() && fightEyes > 0 && !m.group(1).equals("ENDSTONE")) {
			if (lootUntil > 0) finishDragon();
			String type = m.group(1).charAt(0) + m.group(1).substring(1).toLowerCase(Locale.ROOT);
			g.dragons.done++;
			g.dragonTypes.merge(type, 1L, Long::sum);
			lootType = type;
			lootEyes = fightEyes;
			lootMade = 0;
			lootItems.clear();
			lootUntil = now + LOOT_WINDOW;
			lastDragonAt = now;
			fightEyes = 0;
			Config.save();
		}
	}

	/** After the loot window: chat summary for this dragon. */
	private static void finishDragon() {
		lootUntil = 0;
		Config c = Config.get();
		double spent = lootEyes * Prices.price("SUMMONING_EYE");
		double profit = lootMade - spent;
		Config.Activity a = c.gamble.dragons;
		if (profit > a.best) {
			a.best = profit;
			a.bestText = lootType + " Dragon, " + Stonks.signed(profit);
		}
		Config.save();
		if (!c.gambleChat) return;
		MutableComponent line = Component.literal("[SZ] " + lootType + " Dragon: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(lootEyes + " eye" + (lootEyes == 1 ? "" : "s") + " (-" + Flips.coins(spent) + "), loot " + Flips.coins(lootMade) + " → ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(Stonks.signed(profit)).withStyle(profit >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
		Trackers.chat(line);
	}

	// ---------- dice ----------

	/** The purse on the sidebar changed. Dice cost exactly 666,666 (High Class: 6,666,666) a roll and pay 15M (100M) on a 6. */
	static void onPurse(long delta) {
		if (!Config.get().gambleDice) return;
		long now = System.currentTimeMillis();
		if (delta == -DICE_COST) roll(false);
		else if (delta == -HC_COST) roll(true);
		else if (delta == DICE_WIN - DICE_COST) {
			roll(false);
			six(false);
		} else if (delta == HC_WIN - HC_COST) {
			roll(true);
			six(true);
		} else if (delta == DICE_WIN && !lastRollHigh && now - lastRollAt < 10_000) six(false);
		else if (delta == HC_WIN && lastRollHigh && now - lastRollAt < 10_000) six(true);
	}

	private static void diceChat(String msg) {
		if (!msg.toLowerCase(Locale.ROOT).contains("dice")) return;
		Matcher m = ROLLED.matcher(msg);
		if (!m.find()) return;
		int face = Integer.parseInt(m.group(1));
		long now = System.currentTimeMillis();
		if (now - lastRollAt < 3000 && !faceKnown) {   // the purse update came first
			Config.get().gamble.faces[face]++;
			faceKnown = true;
		} else {
			chatFace = face;
			chatFaceAt = now;
		}
		if (face == 6) pendingSixAt = now;
		if (face == 7 && now - lastRollAt < 10_000) seven(lastRollHigh);
	}

	private static void roll(boolean high) {
		Config.GambleStats g = Config.get().gamble;
		long now = System.currentTimeMillis();
		g.dice.done++;
		g.dice.spent += high ? HC_COST : DICE_COST;
		if (high) g.highClassRolls++;
		lastRollAt = lastDiceAt = now;
		lastRollHigh = high;
		faceKnown = false;
		if (chatFaceAt > 0 && now - chatFaceAt < 3000) {   // the chat line came first (each line counts once)
			g.faces[chatFace]++;
			faceKnown = true;
			chatFaceAt = 0;
		}
		Config.save();
	}

	private static void six(boolean high) {
		long now = System.currentTimeMillis();
		if (now - lastSixAt < 5000) return;
		lastSixAt = now;
		pendingSixAt = 0;
		Config.GambleStats g = Config.get().gamble;
		g.sixes++;
		if (!faceKnown) {
			g.faces[6]++;
			faceKnown = true;
		}
		long win = high ? HC_WIN : DICE_WIN;
		g.dice.made += win;
		// a 6 uses up the dice
		Trackers.value(high ? "HIGH_CLASS_ARCHFIEND_DICE" : "ARCHFIEND_DICE", 1, v -> g.dice.spent += v);
		if (win > g.dice.best) {
			g.dice.best = win;
			g.dice.bestText = "Rolled a 6" + (high ? " (High Class)" : "") + ", +" + Flips.coins(win);
		}
		Config.save();
		bigWin("You rolled a 6!", "+" + Flips.coins(win) + " · the dice is used up", 4);
	}

	private static void seven(boolean high) {
		long now = System.currentTimeMillis();
		if (now - lastSevenAt < 30_000) return;
		lastSevenAt = now;
		Config.GambleStats g = Config.get().gamble;
		g.sevens++;
		if (!faceKnown) {
			g.faces[7]++;
			faceKnown = true;
		}
		Trackers.value("DYE_ARCHFIEND", 1, v -> {
			g.dice.made += v;
			if (v > g.dice.best) {
				g.dice.best = v;
				g.dice.bestText = "Rolled a 7: Archfiend Dye, " + Flips.coins(v);
			}
		});
		Trackers.value(high ? "HIGH_CLASS_ARCHFIEND_DICE" : "ARCHFIEND_DICE", 1, v -> g.dice.spent += v);
		g.dice.items.merge("DYE_ARCHFIEND", 1L, Long::sum);
		Config.save();
		bigWin("ARCHFIEND DYE!", "You rolled a 7", 5);
	}

	// ---------- Divan (Crystal Nucleus) runs ----------

	private static void nucleusChat(String msg) {
		if (msg.contains("CRYSTAL NUCLEUS LOOT BUNDLE")) {
			if (inBundle) finishRun();
			inBundle = true;
			bundleAt = System.currentTimeMillis();
			bundle.clear();
			extra = "";
			return;
		}
		if (!inBundle) return;
		String t = msg.strip();
		if (t.length() >= 20 && t.chars().allMatch(ch -> ch == '▬')) {
			finishRun();
			return;
		}
		if (!msg.startsWith("    ") || t.isEmpty()) return;   // loot lines start with 4 spaces
		if (t.equals("REWARDS")) return;
		if (t.startsWith("[") || t.endsWith("!")) return;   // another mod's line in the middle of it, or Hypixel saying where to pick it up
		Matcher m = LOOT_LINE.matcher(t);
		if (!m.find()) return;
		String name = m.group(1).replaceFirst("^[^\\p{L}\\p{N}+]+", "").strip();   // gemstones have their symbol in front
		if (EXTRA.matcher(name).find()) {   // "+800 HOTM Exp", "Gemstone Powder x3,200": nice, but you can't sell it
			extra = m.group(2) == null ? name : "+" + m.group(2) + " " + name;
			return;
		}
		long n = m.group(2) == null ? 1 : Long.parseLong(m.group(2).replace(",", ""));
		if (name.startsWith("Enchanted Book (") && name.endsWith(")")) name = name.substring(16, name.length() - 1);
		bundle.merge(key(name), n, Long::sum);
	}

	/** An item's ID, or "?" and its name when nothing's known by that name (yet: prices may still be loading). */
	private static String key(String name) {
		String id = Drops.id(new Drops.Drop("", name, 1, ""), 3);
		return id.isEmpty() ? "?" + name : id;
	}

	/** What a run's loot sells for altogether. */
	static double worth(Map<String, Long> items) {
		double v = 0;
		for (Map.Entry<String, Long> e : items.entrySet()) if (!e.getKey().startsWith("?")) v += Math.max(0, Prices.price(e.getKey())) * e.getValue();
		return v;
	}

	/** Run cost: a Jungle Key, a Precursor Apparatus or its 6 parts (whichever is cheaper) and a Goblin Egg. */
	static double runCost() {
		double parts = 0;
		for (String p : PARTS) parts += Prices.price(p);
		double app = Prices.price("PRECURSOR_APPARATUS");
		double sapphire = app > 0 && parts > 0 ? Math.min(app, parts) : Math.max(app, parts);
		return Prices.price("JUNGLE_KEY") + sapphire + Prices.price("GOBLIN_EGG");
	}

	private static void finishRun() {
		inBundle = false;
		if (bundle.isEmpty()) return;
		Config c = Config.get();
		Config.GambleStats g = c.gamble;
		Config.Activity a = g.nucleus;
		long now = System.currentTimeMillis();
		lastRunAt = now;
		a.done++;
		Map<String, Long> items = new LinkedHashMap<>(bundle);
		bundle.clear();
		String also = extra;
		extra = "";
		long run = a.done;
		Runnable price = () -> {
			// names that meant nothing before prices were in
			Map<String, Long> loot = new LinkedHashMap<>();
			for (Map.Entry<String, Long> e : items.entrySet()) loot.merge(e.getKey().startsWith("?") ? key(e.getKey().substring(1)) : e.getKey(), e.getValue(), Long::sum);
			double cost = runCost(), made = worth(loot), profit = made - cost;
			NucleusCard.Run r = new NucleusCard.Run(loot, cost, made, a.best, run > 1 ? (a.made - a.spent) / (run - 1) : 0, run, also, false, () -> {
				if (c.gambleChat) Trackers.chat(Component.literal("[SZ] Divan run: ").withStyle(ChatFormatting.GOLD)
						.append(Component.literal("cost " + Flips.coins(cost) + ", loot " + Flips.coins(made) + " → ").withStyle(ChatFormatting.GRAY))
						.append(Component.literal(Stonks.signed(profit)).withStyle(profit >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
				if (cost > 0 && profit > 0) Trophies.unlock("nu_paid");
				if (cost > 0 && made < cost * 0.35) Trophies.unlock("nu_bottom");
				for (String id : loot.keySet()) if (id.startsWith("FLAWLESS_")) Trophies.unlock("nu_flawless");
				if (loot.containsKey("DIVAN_ALLOY")) Catches.addEvent("gamble", "DIVAN'S ALLOY!", "From your Divan run", 5);
			});
			a.spent += cost;
			a.made += made;
			if (profit > a.best) {
				a.best = profit;
				a.bestText = "Divan run, " + Stonks.signed(profit);
			}
			net.minecraft.client.Minecraft.getInstance().execute(() -> NucleusCard.reveal(r));
			Config.save();
		};
		for (Map.Entry<String, Long> e : items.entrySet()) a.items.merge(e.getKey(), e.getValue(), Long::sum);
		long frags = items.getOrDefault("DIVAN_FRAGMENT", 0L), alloys = items.getOrDefault("DIVAN_ALLOY", 0L);
		g.divanFragments += frags;
		g.divanAlloys += alloys;
		if (alloys > 0 && c.nucleusShow == 3) {   // otherwise the scratch card or slot machine celebrates it
			Catches.showTitle("DIVAN'S ALLOY!", "From your Divan run", Catches.RARITY_COLORS[5], 4000);
			net.minecraft.client.Minecraft.getInstance().execute(() -> Fishing.playAlert(Fishing.soundIndex("Fanfare")));
		}
		if (Prices.ready()) price.run();
		else Trackers.value("JUNGLE_KEY", 0, v -> price.run());
		Config.save();
	}

	// ---------- shared ----------

	private static void bigWin(String title, String detail, int rarity) {
		Catches.addEvent("gamble", title, detail, rarity);
		Catches.showTitle(title, detail, Catches.RARITY_COLORS[rarity], 4000);
		net.minecraft.client.Minecraft.getInstance().execute(() -> Fishing.playAlert(Fishing.soundIndex("Fanfare")));
	}

	static String pretty(String id) {
		String s = id.replace("LVL_1_", "").replace('_', ' ').toLowerCase(Locale.ROOT);
		StringBuilder b = new StringBuilder();
		for (String w : s.split(" ")) {
			if (w.isEmpty()) continue;
			boolean small = b.length() > 0 && (w.equals("of") || w.equals("the"));
			b.append(b.length() > 0 ? " " : "").append(small ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
		}
		return b.toString();
	}

	// ---------- HUD ----------

	static List<Stonks.Line> hudLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		Config c = Config.get();
		Config.GambleStats g = c.gamble;
		out.add(new Stonks.Line("Gambling", Stonks.GOLD));
		boolean any = g.dragons.done + g.eyesPlaced + g.dice.done + g.nucleus.done > 0;
		if (preview && !any) {
			out.add(new Stonks.Line("Dragons ×12  +5.4M", Stonks.GREEN));
			out.add(new Stonks.Line("  spent 14.4M · made 19.8M", Stonks.GRAY));
			out.add(new Stonks.Line("Dice ×230  -33.1M", Stonks.RED));
			out.add(new Stonks.Line("  spent 153M · made 120M · 6s 3 · 7s 0", Stonks.GRAY));
			out.add(new Stonks.Line("Divan runs ×8  +4.4M", Stonks.GREEN));
			out.add(new Stonks.Line("  spent 9.6M · made 14M · alloys 0", Stonks.GRAY));
			return out;
		}
		if (fightEyes > 0) out.add(new Stonks.Line("This dragon: " + fightEyes + " eye" + (fightEyes == 1 ? "" : "s") + " placed", Stonks.AQUA));
		if (c.gambleDragons && (g.dragons.done > 0 || g.eyesPlaced > 0)) add(out, "Dragons", g.dragons, "");
		if (c.gambleDice && g.dice.done > 0) add(out, "Dice", g.dice, " · 6s " + g.sixes + " · 7s " + g.sevens);
		if (c.gambleNucleus && g.nucleus.done > 0) add(out, "Divan runs", g.nucleus, " · alloys " + g.divanAlloys);
		if (out.size() == 1) out.add(new Stonks.Line("Nothing yet: place eyes, roll dice or do a Divan run", Stonks.GRAY));
		return out;
	}

	private static void add(List<Stonks.Line> out, String name, Config.Activity a, String extra) {
		double p = a.made - a.spent;
		out.add(new Stonks.Line(name + " ×" + Trackers.num(a.done) + "  " + Stonks.signed(p), p >= 0 ? Stonks.GREEN : Stonks.RED));
		out.add(new Stonks.Line("  spent " + Flips.coins(a.spent) + " · made " + Flips.coins(a.made) + extra, Stonks.GRAY));
	}

	/** "×12 · +5.4M" for the settings window. */
	static String shortLine(Config.Activity a) {
		if (a.done == 0 && a.spent == 0) return "none yet";
		return "×" + Trackers.num(a.done) + " · " + Stonks.signed(a.made - a.spent);
	}

	// ---------- /sz gamble ----------

	static void showSummary(FabricClientCommandSource src) {
		Config.GambleStats g = Config.get().gamble;
		src.sendFeedback(Component.literal("[SZ] Gambling tracker").withStyle(ChatFormatting.GOLD));
		summary(src, "Dragons", g.dragons, Trackers.num(g.eyesPlaced) + " eyes placed" + (g.dragonTypes.isEmpty() ? "" : " · " + joined(g.dragonTypes, "")));
		StringBuilder faces = new StringBuilder();
		for (int i = 1; i <= 7; i++) if (g.faces[i] > 0) faces.append(faces.length() > 0 ? ", " : "").append(i).append(": ").append(g.faces[i]);
		summary(src, "Archfiend Dice", g.dice, Trackers.num(g.dice.done) + " rolls (" + g.highClassRolls + " High Class) · 6s " + g.sixes + " · 7s " + g.sevens
				+ (faces.length() > 0 ? " · rolls seen " + faces : ""));
		summary(src, "Divan runs", g.nucleus, "Divan Fragments " + g.divanFragments + " · Divan's Alloys " + g.divanAlloys);
		src.sendFeedback(Component.literal("  Dragons count Summoning Eyes you place and dragon loot you pick up. Dice read your purse (666,666 or 6,666,666 a roll). Divan runs read the Crystal Nucleus loot bundle; cost = Jungle Key + Precursor Apparatus (or its 6 parts) + Goblin Egg. /sz gamble clear confirm resets.").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static void summary(FabricClientCommandSource src, String name, Config.Activity a, String detail) {
		double p = a.made - a.spent;
		src.sendFeedback(Component.literal("  " + name + ": ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal("done " + Trackers.num(a.done) + " · spent " + Flips.coins(a.spent) + " · made " + Flips.coins(a.made) + " → ").withStyle(ChatFormatting.WHITE))
				.append(Component.literal(Stonks.signed(p)).withStyle(p >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
		src.sendFeedback(Component.literal("    " + detail + (a.bestText.isEmpty() ? "" : " · best: " + a.bestText)).withStyle(ChatFormatting.GRAY));
	}

	private static String joined(Map<String, Long> m, String suffix) {
		StringBuilder b = new StringBuilder();
		for (Map.Entry<String, Long> e : m.entrySet()) b.append(b.length() > 0 ? ", " : "").append(e.getKey()).append(" ").append(e.getValue()).append(suffix);
		return b.toString();
	}

	static void clearAll() {
		Config.get().gamble = new Config.GambleStats();
		fightEyes = 0;
		lootUntil = 0;
		Config.save();
	}
}
