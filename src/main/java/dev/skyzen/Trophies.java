package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.ZonedDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Skyzen trophies: collectable cards for things that happen while you play, each with its own picture. There are fourteen
 * sets of nine, one of them secret. Unlocking one drops the card in at the top right, where its picture develops like an instant photo
 * before it goes into your binder (/sz binder). Ones you're part way to show how far along you are, and anything you'd
 * already done before the card existed counts.
 */
public final class Trophies {
	/** How far along you are: plain numbers, coins or milliseconds. */
	record Progress(double now, double goal, int kind) {
		float part() {
			return (float) Math.max(0, Math.min(1, now / goal));
		}

		String text() {
			double n = Math.min(now, goal);
			return kind == COINS ? Flips.coins(Math.floor(n)) + " / " + Flips.coins(goal) : kind == TIME ? Skills.duration((long) n) + " / " + Skills.duration((long) goal)
					: Trackers.num((long) n) + " / " + Trackers.num((long) goal);
		}
	}

	record Trophy(String id, int set, int tier, String name, String how, Supplier<Progress> progress) {
		/** Where you are with it, or null if it isn't something you build up to. */
		Progress now() {
			if (progress == null) return null;
			try {
				return progress.get();
			} catch (RuntimeException e) {   // a list changed while it was being added up: next time
				return null;
			}
		}
	}

	record Set(String name, String about, int colour) {
	}

	private static final int PLAIN = 0, COINS = 1, TIME = 2;
	static final int PROMO = 4, SECRET = 5;
	static final String[] TIERS = {"Bronze", "Silver", "Gold", "Diamond", "Promo", "Secret"};
	static final int[] TIER_COLOURS = {0xFFE0954A, 0xFFC9D1E0, 0xFFFFD34D, 0xFF7DF0FF, 0xFFFF9AD4, 0xFF5AFFB0};

	static final List<Set> SETS = List.of(
			new Set("Casino", "Spins, scratches and lucky drops", 0xFFE8506E),
			new Set("Myths", "Diana's burrows and what's in them", 0xFFE9A23C),
			new Set("The Hunt", "Slayers, Zealots and dragons", 0xFFB06BFF),
			new Set("Raids", "Dungeons and Kuudra", 0xFF6D8CFF),
			new Set("Fortune", "Coins, catches and treasure", 0xFF3FD08A),
			new Set("Oddities", "The daft ones", 0xFF4DC9E8),
			new Set("Promos", "Only out on special days", 0xFFFF7AC8),
			new Set("Bounties", "Every slayer boss there is", 0xFFD9483B),
			new Set("Dragon's Nest", "All seven, and their attitudes", 0xFFC77DFF),
			new Set("Deep End", "Sea creatures and trophy fish", 0xFF3FA9F5),
			new Set("The Hollows", "Crystals, geodes and bad luck", 0xFF5FE0C0),
			new Set("The Grind", "Levels, streaks and lost sleep", 0xFFB8E04A),
			new Set("Money Moves", "Orders, auctions and deep pockets", 0xFFF2C14E),
			new Set("Secrets", "You'll have to work these out", 0xFF5AFFB0));

	static final List<Trophy> ALL = List.of(
			// Casino
			once("first_spin", 0, 0, "Pull the Lever", "See your loot come in after a Divan run"),
			once("jackpot", 0, 2, "Jackpot!", "Hit the jackpot on a Divan run"),
			upTo("card_first", 0, 0, "Collector", "Get your first drop card", 1, () -> c().dropCardSerial),
			upTo("card_25", 0, 1, "Full Deck", "Get 25 drop cards", 25, () -> c().dropCardSerial),
			upTo("card_same", 0, 0, "Déjà Vu", "Get the same drop card 3 times", 3, () -> most(c().dropCardCounts)),
			coins("card_holo", 0, 2, "Holographic", "Get a drop card worth 10M or more", 10_000_000, () -> c().dropCardBest),
			coins("card_value", 0, 2, "House Always Loses", "Get 100M worth of drop cards altogether", 100_000_000, () -> c().dropCardValue),
			once("crazy", 0, 1, "RNGesus Listens", "Get a CRAZY RARE, INSANE or PRAY TO RNGESUS drop card"),
			upTo("divan_10", 0, 1, "Regular", "Finish 10 Divan runs", 10, () -> c().gamble.nucleus.done),
			// Myths
			once("diana_card", 1, 0, "Scratch That Itch", "Scratch your first Diana card"),
			coins("diana_card_big", 1, 2, "Greek Gift", "Scratch a card worth 10M or more", 10_000_000, () -> c().diana.bestCard),
			upTo("diana_mythic", 1, 1, "Myth Buster", "Dig up a Manticore or King Minos", 1, () -> mobs("Manticore") + mobs("King Minos")),
			upTo("burrows_1k", 1, 0, "Dig Site", "Dig 1,000 burrows", 1_000, () -> c().diana.total.burrows),
			upTo("burrows_10k", 1, 1, "Hole Truth", "Dig 10,000 burrows", 10_000, () -> c().diana.total.burrows),
			upTo("burrows_50k", 1, 3, "Swiss Cheese", "Dig 50,000 burrows", 50_000, () -> c().diana.total.burrows),
			upTo("diana_chimera", 1, 2, "Three Heads Are Better", "Drop a Chimera book", 1, () -> c().diana.total.drops.getOrDefault("Chimera I", 0L)),
			upTo("diana_pace", 1, 1, "Excavator", "Keep up 500 burrows an hour for 10 minutes", 500, () -> c().diana.bestPace),
			upTo("diana_inq", 1, 1, "Nobody Expects Them", "Dig up 100 Minos Inquisitors", 100, () -> mobs("Minos Inquisitor")),
			// The Hunt
			once("wheel_rare", 2, 2, "Dragon Whisperer", "Land a rare drop on the dragon loot wheel"),
			upTo("slayer_1", 2, 0, "First Contract", "Kill a slayer boss", 1, () -> sum(c().slayerKills)),
			upTo("slayer_100", 2, 1, "Tally Marks", "Kill 100 slayer bosses", 100, () -> sum(c().slayerKills)),
			once("slayer_pb", 2, 1, "Speed Kill", "Beat your best time on a slayer boss"),
			upTo("zealot_eye", 2, 0, "The Special One", "Find a Special Zealot", 1, () -> Math.max(c().zealots.eyes, Zealots.lifeEyes())),
			upTo("zealots_5k", 2, 1, "Eyes in the Dark", "Kill 5,000 Zealots", 5_000, () -> Math.max(c().zealots.kills, Zealots.lifeKills())),
			upTo("zealot_pity", 2, 0, "Pity Party", "Go 380 Zealots without a special one", 380, () -> Math.max(c().zealots.sinceEye, Zealots.pityNow())),
			upTo("dragon_top", 2, 1, "Dragonslayer", "Do the most damage to a dragon", 1, Trophies::firstPlaces),
			upTo("dragon_frags", 2, 0, "Again?!", "Get nothing but fragments from 3 dragons in a row", 3, Trophies::fragStreak),
			// Raids
			upTo("dungeon_1", 3, 0, "Down We Go", "Finish a dungeon", 1, () -> c().dungeonPbs.keySet().stream().filter(k -> k.endsWith("|Done")).count()),
			once("dungeon_pb", 3, 1, "Against the Clock", "Beat your best time on a dungeon floor"),
			once("term_fast", 3, 1, "Terminal Velocity", "Finish a terminal in under 2 seconds"),
			once("p3_mvp", 3, 1, "Carry", "Do the most in P3 (top of the report card)"),
			upTo("kuudra_1", 3, 0, "Gone Fishing", "Beat Kuudra", 1, () -> Math.max(c().kuudraRuns, c().kuudraPbs.keySet().stream().filter(k -> k.endsWith("|Total")).count())),
			upTo("kuudra_infernal", 3, 2, "King of the Hollow", "Beat Kuudra on Infernal", 1, () -> c().kuudraPbs.containsKey("T5|Total") ? 1 : 0),
			once("kuudra_pb", 3, 1, "Ballistic", "Beat your best time on a Kuudra tier"),
			upTo("kuudra_25", 3, 1, "Supply Line", "Beat Kuudra 25 times", 25, () -> c().kuudraRuns),
			upTo("kuudra_dodge", 3, 0, "The Floor Is Lava", "Step out of 10 tentacle slams in time", 10, () -> c().kuudraDodges),
			// Fortune
			once("mythic_sc", 4, 2, "Sea Monster", "Catch a mythic sea creature"),
			once("stonks", 4, 0, "Stonks", "Get a Stock of Stonks payout logged"),
			coins("million", 4, 1, "Seven Figures", "Make 1M profit in one session", 1_000_000, () -> Profit.overall.coins),
			coins("ten_million", 4, 2, "Big Fish", "Make 10M profit in one session", 10_000_000, () -> Profit.overall.coins),
			coins("hoard", 4, 3, "Dragon's Hoard", "Make 100M profit in one session", 100_000_000, () -> Profit.overall.coins),
			once("diamond_fish", 4, 1, "Frozen in Diamond", "Catch a Diamond trophy fish"),
			once("outstanding", 4, 1, "Outstanding!", "Reel in an OUTSTANDING CATCH"),
			upTo("sea_100", 4, 1, "Something in the Water", "Catch 100 sea creatures in one session", 100, () -> Catches.sessionCreatures),
			coins("big_chest", 4, 1, "Buried Treasure", "Have a chest on your island worth 50M", 50_000_000, () -> Chests.bestValue),
			// Oddities
			once("one_shot", 5, 0, "Glass Cannon", "Go from full health to dead in under a second"),
			once("deaths5", 5, 0, "Respawn Speedrun", "Die 5 times in 10 minutes"),
			once("night_owl", 5, 0, "Night Owl", "Still playing at 3am"),
			new Trophy("marathon", 5, 1, "Marathon", "Play for 4 hours in one go", () -> new Progress(System.currentTimeMillis() - Session.STARTED, 4 * 3_600_000.0, TIME)),
			once("zen", 5, 0, "Zen Mode", "Turn everything off with the master switch"),
			once("route_pb", 5, 1, "Personal Best", "Beat your best lap on a route"),
			once("level_up", 5, 0, "Level Up", "Level up a skill"),
			once("butterfingers", 5, 0, "Butterfingers", "Find a setting even though you spelled it wrong"),
			new Trophy("all", 5, 3, "Completionist", "Unlock every card but promos and secrets", Trophies::others),
			// Promos
			once("promo_xmas", 6, PROMO, "Unwrapped", "Play on Christmas Day"),
			once("promo_newyear", 6, PROMO, "Fresh Start", "Play on New Year's Day"),
			once("promo_love", 6, PROMO, "Date Night", "Play on Valentine's Day"),
			once("promo_fool", 6, PROMO, "Fooled You", "Play on April Fools' Day"),
			once("promo_birthday", 6, PROMO, "Birthday Cake", "Play on SkyBlock's birthday, 11 June"),
			once("promo_spooky", 6, PROMO, "Spooky Zen", "Play on Halloween"),
			once("promo_unlucky", 6, PROMO, "Unlucky for Some", "Play on a Friday the 13th"),
			once("promo_moon", 6, PROMO, "Moonlit", "Play within a day of a real full moon"),
			once("promo_wish", 6, PROMO, "Make a Wish", "Be playing at 11:11"),
			// Bounties
			upTo("sl_zombie", 7, 0, "Grave Robber", "Kill a Revenant Horror", 1, () -> slain("Revenant", "Atoned")),
			upTo("sl_spider", 7, 0, "Itsy Bitsy", "Kill a Tarantula Broodfather", 1, () -> slain("Tarantula", "Conjoined")),
			upTo("sl_wolf", 7, 0, "Bad Dog", "Kill a Sven Packmaster", 1, () -> slain("Sven")),
			upTo("sl_ender", 7, 1, "Don't Blink", "Kill a Voidgloom Seraph", 1, () -> slain("Voidgloom")),
			upTo("sl_blaze", 7, 1, "Too Hot to Handle", "Kill an Inferno Demonlord", 1, () -> slain("Inferno")),
			upTo("sl_vampire", 7, 1, "Garlic Bread", "Kill a Riftstalker Bloodfiend", 1, () -> slain("Riftstalker", "Bloodfiend")),
			upTo("sl_all", 7, 2, "Six for Six", "Kill every kind of slayer boss", 6, Trophies::bossKinds),
			upTo("sl_500", 7, 2, "Overtime", "Kill 500 slayer bosses", 500, () -> sum(c().slayerKills)),
			upTo("sl_fast", 7, 2, "Blink and You Miss It", "Kill a slayer boss in under 15 seconds", 1, () -> c().slayerPbs.values().stream().anyMatch(v -> v < 15_000) ? 1 : 0),
			// Dragon's Nest
			dragon("dr_protector", 0, "Shield Wall", "Protector"),
			dragon("dr_old", 0, "Old Bones", "Old"),
			dragon("dr_unstable", 0, "Handle With Care", "Unstable"),
			dragon("dr_young", 0, "Terrible Twos", "Young"),
			dragon("dr_strong", 0, "Gym Rat", "Strong"),
			dragon("dr_wise", 0, "Bookworm", "Wise"),
			dragon("dr_superior", 2, "Your Highness", "Superior"),
			upTo("dr_all", 8, 3, "Dragon Tamer", "Beat all seven kinds of dragon", 7, Trophies::dragonKinds),
			upTo("dr_50", 8, 1, "Frequent Flyer", "Beat 50 dragons you put eyes in for", 50, () -> c().gamble.dragons.done),
			// Deep End
			upTo("fi_first", 9, 0, "First Nibble", "Catch a sea creature", 1, () -> c().seaCreatures),
			upTo("fi_500", 9, 1, "Net Worth", "Catch 500 sea creatures", 500, () -> c().seaCreatures),
			upTo("fi_5000", 9, 2, "Salt in the Blood", "Catch 5,000 sea creatures", 5_000, () -> c().seaCreatures),
			once("fi_double", 9, 0, "Two for One", "Get a Double Hook"),
			upTo("fi_trophy", 9, 0, "Wall Mount", "Catch a trophy fish", 1, () -> c().trophyFishKinds.size()),
			upTo("fi_gold", 9, 1, "Good as Gold", "Catch a Gold trophy fish or better", 1, () -> c().trophyFishBest >= 3 ? 1 : 0),
			upTo("fi_kinds", 9, 1, "Full Tank", "Catch 10 different trophy fish", 10, () -> c().trophyFishKinds.size()),
			once("fi_shark", 9, 1, "Bigger Boat", "Catch a shark"),
			upTo("fi_leg", 9, 2, "Legend of the Deep", "Catch 10 Legendary or Mythic sea creatures", 10, () -> c().seaLegendary),
			// The Hollows
			upTo("nu_25", 10, 1, "Commuter", "Finish 25 Divan runs", 25, () -> c().gamble.nucleus.done),
			upTo("nu_100", 10, 3, "Part of the Furniture", "Finish 100 Divan runs", 100, () -> c().gamble.nucleus.done),
			once("nu_hand", 10, 0, "Hands On", "Scratch a whole geode yourself"),
			once("nu_fast", 10, 1, "Speed Scraper", "Scratch a whole geode in under 8 seconds"),
			once("nu_paid", 10, 0, "In the Black", "Make a profit on a Divan run"),
			once("nu_bottom", 10, 0, "Rock Bottom", "Get back barely a third of what a run cost"),
			once("nu_flawless", 10, 2, "Flawless", "Find a Flawless gemstone on a Divan run"),
			upTo("nu_alloy", 10, 3, "One in a Thousand", "Get a Divan's Alloy", 1, () -> c().gamble.divanAlloys),
			upTo("nu_frag", 10, 1, "Some Assembly Required", "Get 10 Divan Fragments", 10, () -> c().gamble.divanFragments),
			// The Grind
			upTo("gr_25", 11, 0, "Getting There", "Reach level 25 in a skill", 25, Trophies::topSkill),
			upTo("gr_50", 11, 1, "Half a Century", "Reach level 50 in a skill", 50, Trophies::topSkill),
			upTo("gr_60", 11, 2, "Nothing Left to Learn", "Reach level 60 in a skill", 60, Trophies::topSkill),
			upTo("gr_three", 11, 1, "Hat Trick", "Level up skills 3 times in one session", 3, () -> Skills.states.values().stream().mapToInt(s -> s.levelsGained).sum()),
			upTo("gr_streak3", 11, 0, "Habit", "Play 3 days in a row", 3, () -> c().playStreakBest),
			upTo("gr_streak7", 11, 1, "Every Day This Week", "Play 7 days in a row", 7, () -> c().playStreakBest),
			upTo("gr_streak30", 11, 3, "Touch Grass", "Play 30 days in a row", 30, () -> c().playStreakBest),
			new Trophy("gr_hours", 11, 2, "Part-Time Job", "Play for 100 hours with Skyzen on", () -> new Progress(c().playMs, 100 * 3_600_000.0, TIME)),
			once("gr_early", 11, 0, "Early Bird", "Already playing at 6am"),
			// Money Moves
			upTo("mo_order", 12, 0, "Special Delivery", "Have a bazaar order filled", 1, () -> c().bazaarFills),
			upTo("mo_orders50", 12, 1, "Bulk Buyer", "Have 50 bazaar orders filled", 50, () -> c().bazaarFills),
			upTo("mo_sold", 12, 0, "Sold!", "Sell something at the auction house", 1, () -> c().auctionsSold),
			coins("mo_big", 12, 2, "Going Once, Going Twice", "Sell one auction for 10M or more", 10_000_000, () -> c().auctionBest),
			upTo("mo_stonks5", 12, 1, "Diversified", "Get paid for 5 rounds of Stonks", 5, () -> c().rounds.stream().filter(r -> r.received > 0).count()),
			once("mo_goal", 12, 0, "Goalkeeper", "Reach a goal you set with /sz goal"),
			coins("mo_purse", 12, 2, "Deep Pockets", "Have 100M in your purse", 100_000_000, () -> Hypixel.purse),
			once("mo_guard", 12, 0, "Phew!", "Have the drop guard save something dear"),
			upTo("mo_chests", 12, 1, "Hoarder", "Have 50 island chests remembered", 50, () -> c().islandChests.size()),
			// Secrets
			once("secret_zen", 13, SECRET, "Hello, You", "Say hello to Zen (/sz zen)"),
			once("secret_code", 13, SECRET, "Thirty Lives", "Enter the old cheat code in the binder"),
			once("secret_duck", 13, SECRET, "Quack", "Catch the duck that lives in your binder"),
			once("secret_edge", 13, SECRET, "Wrong End", "Drill a geode's plain stone for 5 seconds"),
			once("secret_sum", 13, SECRET, "Quick Maths", "Ask /sz calc what 9 + 10 is"),
			once("secret_flick", 13, SECRET, "Speed Reader", "Flick through the whole binder in 5 seconds"),
			once("secret_timing", 13, SECRET, "Priorities", "Open the binder with a slayer boss on you"),
			once("secret_more", 13, SECRET, "One More Go", "Play 10 test animations in one session"),
			once("secret_eye", 13, SECRET, "It Blinked", "Stare at a hidden card until it stares back"));

	/** All you get to go on for a secret card until you've found it. */
	private static final Map<String, String> HINTS = Map.of(
			"secret_zen", "Somebody made all of this. You could say hello.",
			"secret_code", "An old cheat code still works in here.",
			"secret_duck", "Something yellow lives between these pages.",
			"secret_edge", "Crystals aren't the only thing you can drill.",
			"secret_sum", "What's nine plus ten?",
			"secret_flick", "Read the whole thing. Quickly.",
			"secret_timing", "There's a time and a place. This isn't it.",
			"secret_more", "The tests are free. You could get hooked.",
			"secret_eye", "Don't look at this one for too long.");

	/** A secret you haven't found: no name, no picture, only a hint. */
	static boolean hidden(Trophy t) {
		return t.tier() == SECRET && !has(t.id());
	}

	static String name(Trophy t) {
		return hidden(t) ? "???" : t.name();
	}

	static String how(Trophy t) {
		return hidden(t) ? HINTS.getOrDefault(t.id(), "") : t.how();
	}

	private static Trophy dragon(String id, int tier, String name, String type) {
		return upTo(id, 8, tier, name, "Beat " + (type.equals("Old") || type.equals("Unstable") ? "an " : "a ") + type + " Dragon you put eyes in for", 1, () -> dragons(type));
	}

	private static long dragons(String type) {
		return Math.max(c().gamble.dragonTypes.getOrDefault(type, 0L), c().dragonLog.stream().filter(f -> type.equalsIgnoreCase(f.type)).count());
	}

	private static int dragonKinds() {
		int n = 0;
		for (String t : new String[]{"Protector", "Old", "Unstable", "Young", "Strong", "Wise", "Superior"}) if (dragons(t) > 0) n++;
		return n;
	}

	/** Slayer bosses killed whose name has one of these in it. */
	private static long slain(String... names) {
		long n = 0;
		for (Map.Entry<String, Long> e : c().slayerKills.entrySet()) for (String w : names) if (e.getKey().contains(w)) {
			n += e.getValue();
			break;
		}
		return n;
	}

	private static int bossKinds() {
		return (slain("Revenant", "Atoned") > 0 ? 1 : 0) + (slain("Tarantula", "Conjoined") > 0 ? 1 : 0) + (slain("Sven") > 0 ? 1 : 0) + (slain("Voidgloom") > 0 ? 1 : 0) + (slain("Inferno") > 0 ? 1 : 0)
				+ (slain("Riftstalker", "Bloodfiend") > 0 ? 1 : 0);
	}

	private static int topSkill() {
		return Skills.states.values().stream().mapToInt(s -> s.level).max().orElse(0);
	}

	private static Trophy once(String id, int set, int tier, String name, String how) {
		return new Trophy(id, set, tier, name, how, null);
	}

	private static Trophy upTo(String id, int set, int tier, String name, String how, double goal, Supplier<? extends Number> now) {
		return new Trophy(id, set, tier, name, how, () -> new Progress(Math.max(0, now.get().doubleValue()), goal, PLAIN));
	}

	private static Trophy coins(String id, int set, int tier, String name, String how, double goal, Supplier<? extends Number> now) {
		return new Trophy(id, set, tier, name, how, () -> new Progress(Math.max(0, now.get().doubleValue()), goal, COINS));
	}

	private static Config c() {
		return Config.get();
	}

	private static long mobs(String name) {
		return c().diana.total.mobCounts.getOrDefault(name, 0L);
	}

	private static long sum(Map<String, Long> m) {
		long n = 0;
		for (long v : m.values()) n += v;
		return n;
	}

	private static int most(Map<String, Integer> m) {
		int n = 0;
		for (int v : m.values()) n = Math.max(n, v);
		return n;
	}

	private static long firstPlaces() {
		return c().dragonLog.stream().filter(f -> f.place == 1).count();
	}

	/** Dragons in a row, up to now, that only gave fragments. One from the last two minutes might still turn into something. */
	private static int fragStreak() {
		List<Config.DragonFight> log = c().dragonLog;
		int best = 0, run = 0;
		for (Config.DragonFight f : log) {
			if (System.currentTimeMillis() - f.at < 120_000) continue;
			run = f.drop.contains("Fragment") ? run + 1 : 0;
			best = Math.max(best, run);
		}
		return Math.max(best >= 3 ? best : 0, run);
	}

	private static Progress others() {
		int n = 0, of = 0;
		for (Trophy t : ALL) {
			if (t.tier() == PROMO || t.tier() == SECRET || t.id().equals("all")) continue;
			of++;
			if (has(t.id())) n++;
		}
		return new Progress(n, of, PLAIN);
	}

	private static final Map<String, Trophy> BY_ID = new HashMap<>();

	static {
		for (Trophy t : ALL) BY_ID.put(t.id(), t);
	}

	/** Cards waiting to be shown, and when the last one arrived. */
	private static final Deque<Trophy> queue = new ArrayDeque<>();
	private static long queuedAt;
	private static Trophy showing;
	/** A stack of cards shown as one note, when a lot come at once. */
	private static List<Trophy> stack = List.of();
	private static long shownAt;
	private static boolean developed, binned;
	private static int ticks;
	/** Trophies unlocked this session (for Session Wrapped). */
	static int sessionUnlocks;

	private Trophies() {
	}

	static Trophy byId(String id) {
		return BY_ID.get(id);
	}

	static boolean has(String id) {
		return Config.get().trophies.containsKey(id);
	}

	static int count() {
		int n = 0;
		for (Trophy t : ALL) if (has(t.id())) n++;
		return n;
	}

	static List<Trophy> inSet(int set) {
		return ALL.subList(set * 9, set * 9 + 9);
	}

	static int countIn(int set) {
		int n = 0;
		for (Trophy t : inSet(set)) if (has(t.id())) n++;
		return n;
	}

	/** Unlocked, but not looked at in the binder yet. */
	static boolean unseen(Trophy t) {
		return has(t.id()) && !Config.get().trophySeen.contains(t.id());
	}

	/** Locked ones you've started on, closest to done first. */
	static List<Trophy> nearly(int max) {
		Map<Trophy, Float> part = new HashMap<>();
		for (Trophy t : ALL) {
			Progress p = has(t.id()) || t.id().equals("all") ? null : t.now();
			if (p != null && p.part() > 0) part.put(t, p.part());
		}
		List<Trophy> out = new ArrayList<>(part.keySet());
		out.sort((a, b) -> Float.compare(part.get(b), part.get(a)));
		return out.subList(0, Math.min(max, out.size()));
	}

	/** Unlocks a trophy (once ever). The card shows the next time the HUD is drawn. */
	static void unlock(String id) {
		Trophy t = byId(id);
		if (t == null || has(id)) return;
		Config c = Config.get();
		c.trophies.put(id, System.currentTimeMillis());
		Config.save();
		sessionUnlocks++;
		synchronized (queue) {
			queue.addLast(t);
			queuedAt = System.currentTimeMillis();
		}
		if (!id.equals("all")) {
			Progress p = others();
			if (p.now() >= p.goal()) unlock("all");
		}
	}

	/** Every tick: the ones that depend on the clock, or on something you build up to. */
	static void tick() {
		if (++ticks % 40 != 0) return;
		played(System.currentTimeMillis(), LocalDate.now());
		checkTotals();
		Packs.settle();
		Jobs.tick(LocalDate.now());
		if (LocalTime.now().getHour() == 3) unlock("night_owl");
		if (LocalTime.now().getHour() == 6) unlock("gr_early");
		for (String id : promos(ZonedDateTime.now())) unlock(id);
	}

	private static long playedAt, savedAt;

	/** Adds up time played and days in a row, by your own clock. */
	static void played(long now, LocalDate today) {
		Config c = Config.get();
		if (playedAt > 0 && now > playedAt) c.playMs += Math.min(5000, now - playedAt);
		playedAt = now;
		boolean newDay = !today.toString().equals(c.playDay);
		if (newDay) {
			c.playStreak = today.minusDays(1).toString().equals(c.playDay) ? c.playStreak + 1 : 1;
			c.playStreakBest = Math.max(c.playStreakBest, c.playStreak);
			c.playDay = today.toString();
		}
		if (newDay || now - savedAt > 120_000) {
			savedAt = now;
			Config.save();
		}
	}

	/** Test animations played this session. */
	static int tests;

	static void tested() {
		if (++tests >= 10) unlock("secret_more");
	}

	static void checkTotals() {
		for (Trophy t : ALL) {
			if (t.progress() == null || has(t.id())) continue;
			Progress p = t.now();
			if (p != null && p.now() >= p.goal()) unlock(t.id());
		}
	}

	// ---------- special days ----------

	/** Which promo cards are out at this moment, by your own clock. */
	static List<String> promos(ZonedDateTime at) {
		List<String> out = new ArrayList<>();
		MonthDay d = MonthDay.from(at);
		if (d.equals(MonthDay.of(12, 25))) out.add("promo_xmas");
		if (d.equals(MonthDay.of(1, 1))) out.add("promo_newyear");
		if (d.equals(MonthDay.of(2, 14))) out.add("promo_love");
		if (d.equals(MonthDay.of(4, 1))) out.add("promo_fool");
		if (d.equals(MonthDay.of(6, 11))) out.add("promo_birthday");
		if (d.equals(MonthDay.of(10, 31))) out.add("promo_spooky");
		if (at.getDayOfMonth() == 13 && at.getDayOfWeek() == DayOfWeek.FRIDAY) out.add("promo_unlucky");
		if (Math.abs(at.toInstant().toEpochMilli() - nearestFullMoon(at.toInstant().toEpochMilli())) <= 24 * 3_600_000L) out.add("promo_moon");
		if (at.getHour() % 12 == 11 && at.getMinute() == 11) out.add("promo_wish");
		return out;
	}

	/** The full moon closest to this time (ms), good to a few minutes: Meeus, Astronomical Algorithms, chapter 49. */
	static long nearestFullMoon(long ms) {
		double days = ms / 86_400_000.0 + 2440587.5;
		long n = Math.round((days - 2451550.09766) / 29.530588861 - 0.5), best = 0;
		for (long i = n - 1; i <= n + 1; i++) {
			double k = i + 0.5, m = Math.toRadians(2.5534 + 29.1053567 * k), mp = Math.toRadians(201.5643 + 385.81693528 * k), f = Math.toRadians(160.7108 + 390.67050284 * k);
			double jd = 2451550.09766 + 29.530588861 * k - 0.40614 * Math.sin(mp) + 0.17302 * Math.sin(m) + 0.01614 * Math.sin(2 * mp) + 0.01043 * Math.sin(2 * f)
					+ 0.00734 * Math.sin(mp - m) - 0.00515 * Math.sin(mp + m);
			long at = Math.round((jd - 2440587.5) * 86_400_000.0);
			if (Math.abs(at - ms) < Math.abs(best - ms)) best = at;
		}
		return best;
	}

	// ---------- /sz trophies list ----------

	static String summary() {
		int fresh = 0;
		for (Trophy t : ALL) if (unseen(t)) fresh++;
		return count() + " of " + ALL.size() + " cards" + (fresh > 0 ? ", " + fresh + " new" : "") + ". /sz binder opens it too.";
	}

	static void show(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("[SZ] Trophies · " + count() + "/" + ALL.size() + " unlocked").withStyle(ChatFormatting.GOLD));
		int set = -1;
		for (Trophy t : ALL) {
			if (t.set() != set) {
				set = t.set();
				src.sendFeedback(Component.literal(" " + SETS.get(set).name() + " " + countIn(set) + "/9").withColor(SETS.get(set).colour() & 0xFFFFFF));
			}
			Long at = Config.get().trophies.get(t.id());
			if (at != null) {
				src.sendFeedback(Component.literal("  ◆ ").withColor(TIER_COLOURS[t.tier()] & 0xFFFFFF)
						.append(Component.literal(t.name()).withStyle(ChatFormatting.YELLOW))
						.append(Component.literal((Packs.finish(t.id()) > 0 ? " (" + Packs.FINISHES[Packs.finish(t.id())] + ")" : "") + " · " + t.how() + " · " + TrophyCard.day(at)).withStyle(ChatFormatting.GRAY)));
			} else {
				Progress p = t.now();
				src.sendFeedback(Component.literal("  ◇ " + name(t) + " · " + how(t) + (p != null && p.now() > 0 ? " (" + p.text() + ")" : "")).withStyle(ChatFormatting.DARK_GRAY));
			}
		}
	}

	// ---------- the card dropping in ----------

	private static final long IN = 420, HOLD = 5600, BIN = 520, STAY = 700;

	/** Something else is having its moment: the card waits its turn (and doesn't give away what the wheel will land on). */
	private static boolean stageTaken() {
		return DropCard.busy() || ScratchCard.busy() || NucleusCard.busy() || SlotMachine.phase != 0 || LootWheel.phase != 0 || Minecraft.getInstance().gui.screen() instanceof BinderScreen || Minecraft.getInstance().gui.screen() instanceof PackScreen;
	}

	static void render(GuiGraphicsExtractor g, Font font) {
		long now = System.currentTimeMillis();
		if (showing == null && !next(now)) return;
		long t = now - shownAt;
		if (t > HOLD + BIN + STAY) {
			showing = null;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		float s = Math.max(0.7f, Math.min(1.2f, Math.min(h / 320f, w / 480f)));
		float x = w - TrophyCard.W / 2f * s - 12, y = 12 + TrophyCard.H / 2f * s;
		float binX = x, binY = 12 + TrophyCard.H * s + 34;
		int col = TIER_COLOURS[showing.tier()];
		var pose = g.pose();

		if (!developed && t > IN + TrophyCard.DEVELOP * 0.7) {
			developed = true;
			int best = showing.tier();
			for (Trophy k : stack) best = Math.max(best, k.tier());
			Fishing.playAlert(Fishing.soundIndex(best >= 2 ? "Fanfare" : "Level up"));
		}
		if (!binned && t > HOLD + BIN * 0.9) {
			binned = true;
			Fishing.blip(SoundEvents.BOOK_PUT, 1f, 0.9f);
		}
		// the little binder that comes out to collect it
		float out = ease((t - HOLD + 260) / 260f) * (1 - ease((t - HOLD - BIN - STAY + 250) / 250f));
		if (out > 0.01f) {
			float hop = binned ? (float) Math.max(0, 1 - (t - HOLD - BIN * 0.9) / 260.0) : 0;
			pose.pushMatrix();
			pose.translate(binX + (1 - out) * 80, binY + hop * 3);
			pose.scale(1 + hop * 0.12f, 1 - hop * 0.14f);
			TrophyCard.tex(g, TrophyCard.ui("icon_hide"), -22, -17, 44, 34, a(Covers.now().tint(now), out));
			TrophyCard.tex(g, TrophyCard.ui("icon"), -22, -17, 44, 34, a(0xFFFFFFFF, out));
			pose.popMatrix();
			if (binned) TrophyCard.mid(g, font, "/sz binder", binX, binY + 20, 0.7f, a(0xFFE9CF8A, out));
		}
		if (t > HOLD + BIN) return;

		// dropped in from the corner, spinning a little, then into the binder
		float in = (float) DropCard.easeOutBack(Math.min(1, t / (double) IN), 1.3);
		float bin = Math.max(0, Math.min(1, (t - HOLD) / (float) BIN));
		float fall = bin * bin;
		float px = x + (1 - in) * 130 + (float) Math.sin(bin * Math.PI) * -18, py = y - (1 - in) * 50 + fall * (binY - y - 6);
		float size = s * (1 - 0.86f * fall), turn = (1 - in) * 38 + (t > IN && bin == 0 ? (float) Math.sin((t - IN) / 900.0) * 1.3f : 0) - fall * 30;
		float alpha = Math.min(1, t / 160f) * (bin > 0.85f ? (1 - bin) / 0.15f : 1);
		float dev = Math.max(0, Math.min(1, (t - IN) / (float) TrophyCard.DEVELOP));
		pose.pushMatrix();
		pose.translate(px, py);
		pose.scale(size, size);
		pose.rotate((float) Math.toRadians(turn));
		if (dev >= 1 && bin == 0) TrophyCard.tex(g, LootWheel.GLOW, -85, -85, 170, 170, a(col, 0.3f + 0.1f * (float) Math.sin(t / 300.0)));
		for (int i = Math.min(4, stack.size() - 1); i >= 1; i--) {   // the rest of the stack, fanned out behind
			pose.pushMatrix();
			pose.translate(-i * 5, i * 1.5f);
			pose.rotate((float) Math.toRadians(-7 * i * in));
			TrophyCard.draw(g, font, stack.get(i), true, 1, alpha, now, false, Float.NaN);
			pose.popMatrix();
			g.nextStratum();
		}
		TrophyCard.draw(g, font, showing, true, dev, alpha, now, true, Float.NaN);
		pose.popMatrix();
		if (bin == 0 && dev > 0.5f) {
			float words = Math.min(1, (dev - 0.5f) * 3);
			String head = stack.isEmpty() ? "NEW CARD" : stack.size() + " NEW CARDS";
			head += " · " + count() + "/" + ALL.size();
			float ty = 12 + TrophyCard.H * s + (stack.isEmpty() ? 6 : 15);
			int half = font.width(head) / 2 + 5;
			g.nextStratum();
			Hud.panel(g, Math.round(x) - half, Math.round(ty), half * 2, 13, 0.85f * words, 0x221C2E, 0x100D18);
			g.centeredText(font, head, Math.round(x), Math.round(ty) + 3, a(col, words));
		}
	}

	/** Starts the next card (or a stack of them), once whatever's on screen is done. */
	private static boolean next(long now) {
		List<Trophy> batch = new ArrayList<>();
		synchronized (queue) {
			if (queue.isEmpty() || now - queuedAt < 300 || stageTaken()) return false;
			queue.removeIf(t -> !has(t.id()));
			if (queue.size() > 2) {   // a lot at once (a new version, say): one note for the lot
				batch.addAll(queue);
				queue.clear();
			} else if (!queue.isEmpty()) batch.add(queue.pollFirst());
		}
		if (batch.isEmpty()) return false;
		batch.sort((p, q) -> q.tier() - p.tier());
		Trophy first = batch.get(0);
		if (batch.size() == 1) {
			Trackers.chat(Component.literal("[SZ] New card: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(first.name()).withColor(TIER_COLOURS[first.tier()] & 0xFFFFFF))
					.append(Component.literal(" · " + first.how() + " (" + count() + "/" + ALL.size() + ") +1 card pack: /sz packs").withStyle(ChatFormatting.GRAY)));
		} else {
			StringBuilder names = new StringBuilder();
			for (Trophy t : batch) names.append(names.isEmpty() ? "" : ", ").append(t.name());
			Trackers.chat(Component.literal("[SZ] " + batch.size() + " new cards in your binder: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(names.toString()).withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(" (" + count() + "/" + ALL.size() + ", /sz binder)").withStyle(ChatFormatting.GRAY)));
		}
		if (!Config.get().trophyToasts) return false;
		showing = first;
		stack = batch.size() > 1 ? batch : List.of();
		shownAt = now;
		developed = binned = false;
		Fishing.blip(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.9f);
		return true;
	}

	/** For tests: forget what's waiting and showing. */
	static void clearNotes() {
		synchronized (queue) {
			queue.clear();
		}
		showing = null;
	}

	static Trophy showing() {
		return showing;
	}

	private static float ease(float x) {
		return (float) DropCard.easeOutCubic(Math.max(0, Math.min(1, x)));
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
