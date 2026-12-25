package dev.skyzen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** All settings, HUD layout and Stonks history, saved in config/skyzen.json. Only touched on the game thread. */
public final class Config {
	/** One movable HUD box. x and y are the top-left corner as a share of the screen (0 to 1). */
	public static final class Box {
		public double x;
		public double y;
		public float scale = 1f;
		public boolean enabled = true;

		public Box() {
		}

		Box(double x, double y) {
			this.x = x;
			this.y = y;
		}
	}

	/** A bazaar buy order or sell offer the order watcher keeps an eye on. */
	public static final class BzOrder {
		public boolean buy;
		public String name = "";
		public String id = "";
		public int amount;
		/** Coins per item. */
		public double price;
		/** When it was set up (or first seen in the orders menu). */
		public long at;
		/** The price that beat it when we last told you, so you hear about each new price once. */
		public double alertedAt;
	}

	/** One Stonks Auction round you bid in. */
	public static final class Round {
		/** When the round ends, in ms. */
		public long endsAt;
		/** Your bid in coins. */
		public long bid;
		/** Stocks your bid was on track for the last time the menu was read. */
		public int expected;
		/** Your place for that, like "TOP 500". */
		public String place = "";
		/** Stocks you actually received, or -1 while unknown. */
		public int received = -1;
		/** Stock price used for this round once it ended (0 until then). */
		public double price;
		/** When stocks were last added to this round (for stocks that arrive in more than one go). */
		public long receivedAt;

		public int stocks() {
			return received >= 0 ? received : expected;
		}
	}

	/** Zealot totals, kept across sessions. */
	public static final class ZealotStats {
		/** Zealot and Zealot Bruiser kills counted from your Bestiary / Pity. */
		public long kills;
		/** Special Zealots (each one gives you a Summoning Eye). */
		public long eyes;
		/** Kills since your last Special Zealot. */
		public long sinceEye;
		/** Kills it took for each of your recent eyes (newest last). */
		public List<Long> gaps = new ArrayList<>();
		/** Coins from drops you picked up while killing Zealots (eyes not included). */
		public double dropCoins;
		public Map<String, Long> drops = new LinkedHashMap<>();
		/** All-time numbers read from your Bestiary page (The End ➜ Zealot); -1 until you open it once. */
		public long bestiaryKills = -1;
		public long bestiaryEyes = -1;
		/** Our own kills and eyes when that page was read, so the all-time numbers keep counting after it. */
		public long killsAtRead;
		public long eyesAtRead;
	}

	/** One gambling activity: how many, coins spent, coins made, and what dropped. */
	/** One dragon fight, as the loot wheel saw it. */
	/** One of your best drops, for the back pages of the binder. */
	public static final class Pull {
		public String name = "", id = "", kind = "", mf = "";
		public double value;
		public long count = 1, serial, at;
		public int rarity, nth;
	}

	/** One of today's jobs: what kind, how much of it, how far you are. */
	public static final class Job {
		public String kind = "";
		public double goal, have;
		public boolean done, swapped;
	}

	public static final class DragonFight {
		public long at;
		public String type = "", drop = "";
		public int place, eyes;
		public double weight, value;
	}

	public static final class Activity {
		public long done;
		public double spent;
		public double made;
		public Map<String, Long> items = new LinkedHashMap<>();
		/** Biggest single result, for /sz gamble. */
		public double best;
		public String bestText = "";
	}

	/** One of your timers or alarms. */
	/** A chest on your island and what was in it the last time you opened it. */
	public static final class IslandChest {
		public String profile = "";
		public int x, y, z;
		/** The other half of a large chest. */
		public boolean paired;
		public int x2, y2, z2;
		/** SkyBlock ID to count, and ID to the name it showed. */
		public Map<String, Integer> items = new LinkedHashMap<>();
		public Map<String, String> names = new LinkedHashMap<>();
		public long seen;
	}

	/** One slayer's RNG meter: the drop you picked, its odds and XP, and the drops you've had. */
	public static final class RngInfo {
		public String item = "";
		public String id = "";
		/** Base chance per boss in percent, from the menu. */
		public double chance;
		public long need;
		public long stored = -1;
		/** Slayer XP a boss adds (measured from the meter). */
		public long gain;
		/** Every drop in the menu → its odds in percent, and the XP it needs. */
		public Map<String, Double> odds = new LinkedHashMap<>();
		public Map<String, Long> needs = new LinkedHashMap<>();
		/** Bosses counted, and the count when each drop last came. */
		public long bosses;
		public Map<String, Long> lastDropAt = new LinkedHashMap<>();
		public Map<String, Long> dropCount = new LinkedHashMap<>();
	}

	/** An etherwarp route: blocks in order. */
	public static final class Route {
		public String name = "Route";
		/** The island it shows on (from the tab list), empty for any. */
		public String island = "";
		public List<int[]> points = new ArrayList<>();
		public List<String> names = new ArrayList<>();
		public long pbLap;
		public List<Long> pbSplits = new ArrayList<>();
		public long laps;
	}

	public static final class Timer {
		public String name = "Timer";
		/** When it goes off next (epoch ms). */
		public long endsAt;
		/** For a repeating timer: how long between goes. 0 = once. */
		public long repeatMs;
		/** An alarm that goes off at the same time every day. */
		public boolean daily;
		/** For alarms: the time of day it was set for (hour -1 for plain timers). */
		public int hour = -1;
		public int minute;
	}

	/** What a stretch of Diana digging came to: one event, one scratch card, or everything. */
	public static final class DianaStats {
		/** Which mayor's term (for events). */
		public long id = -1;
		public long burrows, chains, mobs, shares, cards;
		/** Coins dug straight out of the ground. */
		public double coins;
		/** Time spent digging, breaks left out. */
		public long activeMs;
		public Map<String, Long> mobCounts = new LinkedHashMap<>();
		public Map<String, Long> drops = new LinkedHashMap<>();
	}

	public static final class DianaData {
		public DianaStats total = new DianaStats(), event = new DianaStats();
		/** What's been dug since the last scratch card. */
		public DianaStats card = new DianaStats();
		public List<DianaStats> past = new ArrayList<>();
		/** Rare mob → mobs since the last one. */
		public Map<String, Long> since = new LinkedHashMap<>();
		/** Most burrows an hour kept up for 10 minutes. */
		public double bestPace;
		public long cardNo;
		public double bestCard;
		/** What the last 50 cards were worth. */
		public List<Double> cardValues = new ArrayList<>();
	}

	public static final class GambleStats {
		public Activity dragons = new Activity();
		public long eyesPlaced;
		public Map<String, Long> dragonTypes = new LinkedHashMap<>();
		public Activity dice = new Activity();
		/** faces[n] = how many times you rolled n (1 to 7), when Hypixel told us. */
		public long[] faces = new long[8];
		public long sixes, sevens, highClassRolls;
		public Activity nucleus = new Activity();
		public long divanFragments, divanAlloys;
	}

	// ---------- HUD ----------
	public Box flips = new Box(0.01, 0.30);
	public Box stonks = new Box(0.01, 0.52);
	public Box zealotBox = new Box(0.74, 0.20);
	public Box gambleBox = new Box(0.74, 0.52);
	public Box skillBox = new Box(0.01, 0.06);
	public Box timerBox = new Box(0.40, 0.06);
	public Box profitBox = new Box(0.01, 0.74);
	public Box chestBox = new Box(0.70, 0.06);
	/** How see-through the HUD boxes are, 0.2 (faint) to 1 (solid). */
	public float hudOpacity = 0.8f;
	/** Index into Hud.ACCENTS. */
	public int accent = 0;

	// ---------- flip alerts ----------
	public boolean chatAlerts = true;
	public boolean alertSound = true;
	public boolean actionBar = true;

	// ---------- fishing ----------
	/** Play your own sound when a fish bites (Hypixel's "!!!" appears over the bobber). */
	public boolean biteSound = true;
	/** Index into Fishing.SOUNDS. */
	public int biteSoundType = 0;
	/** How loud the bite sound is, in percent: 100 is normal, up to 300 (extra copies played together). */
	public int biteLoudness = 100;
	/** How loud rare catch, Stonks and gambling alerts are, in percent (same scale). */
	public int alertLoudness = 100;
	/** 2 once the sounds were switched to the new list (old picks pointed at different sounds). */
	public int soundVersion = 0;
	public float bitePitch = 1f;
	/** Mute Hypixel's own bite sound (learned after a couple of bites). */
	public boolean muteHypixelBite = false;
	/** Flash a big "REEL!" in the middle of the screen. */
	public boolean biteFlash = false;
	/** The bite sound learned from Hypixel, as "sound.id@pitch" (empty until learned). */
	public String learnedBiteSound = "";

	// ---------- rare catch alerts ----------
	/** Index into Catches.CREATURE_CHOICES (2 = Legendary and up). */
	public int rareCreatures = 2;
	/** Index into Catches.DROP_CHOICES (1 = while fishing). */
	public int rareDrops = 1;
	/** Index into Drops.MIN_CHOICES: what a drop must be worth to alert. */
	public int rareDropMin = 3;
	/** Index into Catches.TROPHY_CHOICES (1 = Diamond). */
	public int trophyFish = 1;
	/** Great and Outstanding treasure catches. */
	public boolean bigTreasure = true;
	public boolean doubleHook = false;
	/** Count Icy Sinkers and the Frozen Steves it takes. */
	public boolean sinkerCounter = true;
	/** When one drops: 0 nothing in party chat, 1 a button to send it, 2 send it straight away. */
	public int sinkerParty = 2;
	public int sinkerTotal = 0;
	/** Frozen Steves since the last Icy Sinker, and all you've caught since counting started. */
	public int sinkerSteves = 0;
	public int sinkerSteveTotal = 0;
	/** Big title in the middle of the screen. */
	public boolean rareTitle = true;
	public boolean rareSound = true;
	/** Index into Fishing.SOUNDS (Fanfare by default). */
	public int rareSoundType = 12;

	// ---------- Stonks ----------
	public List<Round> rounds = new ArrayList<>();
	/** How stocks are valued: "offer" (sell offer, 0.1 under the cheapest) or "insta" (instant sell). */
	public String priceMode = "offer";
	/** Only show the Stonks box while Diaz has Stock Exchange (or a round you bid in is running). */
	public boolean stonksOnlyWhenActive = true;
	/** Warn before a Stonks Auction round ends: index into Stonks.WARN_CHOICES (3 = 5 minutes). */
	public int stonksWarn = 3;

	// ---------- Zealots ----------
	public ZealotStats zealots = new ZealotStats();
	/** Only show the Zealot box in the End (or right after killing Zealots). */
	public boolean zealotOnlyInEnd = true;
	/** Show coins made (eyes and drops) in the Zealot box. */
	public boolean zealotProfit = true;
	/** Special Zealot alert on the second-screen alert page. */
	public boolean zealotAlert = true;
	/** Average kills per eye over all time (all kills ÷ all eyes) instead of your last 50 eyes. */
	public boolean zealotAvgAllTime = true;
	/** Show your all-time Summoning Eyes (Special Zealots) and kills, from your Bestiary. */
	public boolean zealotTotals = true;

	// ---------- gambling ----------
	public GambleStats gamble = new GambleStats();
	public boolean gambleDragons = true;
	public boolean gambleDice = true;
	public boolean gambleNucleus = true;
	/** A chat line after each dragon, big dice result and nucleus run. */
	public boolean gambleChat = true;
	/** Spin a roulette wheel after a dragon you helped kill, landing on your drop. */
	public boolean wheelEnabled = true;
	/** The last 50 dragon fights the wheel spun for, newest last; and how many of each drop all-time. */
	public List<DragonFight> dragonLog = new ArrayList<>();
	public Map<String, Integer> dragonDrops = new LinkedHashMap<>();
	/** Player name (lower case) → your note on them. */
	public Map<String, String> playerNotes = new LinkedHashMap<>();
	/** Index into LootWheel.SPEEDS: how long a spin takes. */
	public int wheelSpeed = 1;
	/** Hide dragon loot on the ground (and its name tags) until you pick it up. */
	public boolean hideDragonLoot = true;
	/** Ticking sound as the wheel spins. */
	public boolean wheelTicks = true;
	/** 0 middle, 1 top, 2 left, 3 right. */
	public int wheelPosition = 0;
	/** Percent. */
	public int wheelSize = 100;
	/** Only show the gambling box while you're doing one of them (or did in the last 30 minutes). */
	public boolean gambleOnlyWhenUsed = true;
	/** How tracked items are valued on the bazaar: "offer" (sell offer) or "insta" (instant sell). */
	public String trackPriceMode = "offer";

	// ---------- skills ----------
	/** Show every skill trained this session instead of just the one you're training. */
	public boolean skillAllMode = false;
	/** Only show the skill box for 5 minutes after you last gained skill XP. */
	public boolean skillOnlyRecent = true;
	/** XP per hour pauses after this long without XP: index into Skills.IDLE_CHOICES (2 = 2 minutes). */
	public int skillIdle = 2;
	/** Title, sound and alert page when a skill levels up. */
	public boolean skillLevelAlert = true;
	/** Count coins from what you collect while training each skill. */
	public boolean profitEnabled = true;
	/** Show the coins made for that skill in the skill box. */
	public boolean profitInSkillBox = true;
	/** Small purse rises right after skill XP (mob coins) count as profit. */
	public boolean profitKillCoins = true;
	/** Only show the overall profit box while you're earning (and 5 minutes after). */
	public boolean profitOnlyRecent = true;

	// ---------- timers ----------
	public List<Timer> timers = new ArrayList<>();
	/** Remember chests you open on your island and point out the most valuable one. */
	public boolean chestTracking = true;
	/** Sparkles and a beam of light on the most valuable chest. */
	public boolean chestParticles = true;
	public List<IslandChest> islandChests = new ArrayList<>();
	/** Sven Packmaster tier 5: glow the wolf the boss's soul is in. */
	public boolean svenHighlight = true;
	/** Only your own boss (its "<you>'s SLAYER BOSS" tag), not other players' fighting near you. */
	public boolean svenOnlyMine = true;
	/** Index into Slayer.COLOURS. */
	public int svenColour = 0;
	/** Big title (and a ding) when the soul jumps into a new wolf. */
	public boolean svenTitle = true;

	// ---------- slayer tracker ----------
	public Box slayerBox = new Box(0.74, 0.34);
	/** A chat line after each boss: kill time, spawn time, PB. */
	public boolean slayerKillChat = true;
	/** Also put the kill time in party chat. */
	public boolean slayerPartyChat = false;
	public boolean slayerSpawnAlert = true;
	public boolean slayerMinibossAlert = true;
	/** Drops while doing slayer go in their own "Slayer" line of the profit tracker. */
	public boolean slayerProfit = true;
	/** Index into Fishing.SOUNDS (Pling), -1 for none. */
	public int slayerSound = 11;
	/** Best spawn-to-kill time per boss ("Sven Packmaster V") in ms, and how many you've killed. */
	public Map<String, Long> slayerPbs = new LinkedHashMap<>();
	public Map<String, Long> slayerKills = new LinkedHashMap<>();

	// ---------- RNG meter odds and the pace ghost ----------
	public Map<String, RngInfo> rng = new LinkedHashMap<>();
	/** A chat line after each boss with your meter and odds. */
	public boolean rngChat = true;
	/** A chat line when a slayer drop comes: bosses it took and how rare that is. */
	public boolean rngDropChat = true;
	public boolean rngHud = true;
	/** Extra Magic Find to count on top of the menu's odds (0 = use the menu's odds as they are). */
	public int rngMagicFind = 0;
	/** DPS, time to kill and pace against your best fight in the slayer box. */
	public boolean slayerPaceOn = true;
	/** Boss → health share every half second of your fastest fight. */
	public Map<String, List<Double>> slayerPace = new LinkedHashMap<>();

	// ---------- routes ----------
	public List<Route> routes = new ArrayList<>();
	public String routeActive = "";
	public Box routeBox = new Box(0.74, 0.62);
	public boolean routeCompass = true;
	public boolean routeLabels = true;
	/** How close counts as reaching a point, in blocks. */
	public double routeReach = 3;

	// ---------- coin log, trade check, goals ----------
	public boolean coinLog = true;
	public Box coinBox = offBox(0.01, 0.40);
	public boolean tradeCheck = true;
	/** Only items worth at least this. */
	public double tradeMinValue = 1_000_000;
	public String goalKind = "";
	public String goalSkill = "";
	public double goalTarget;
	public Box goalBox = new Box(0.40, 0.62);

	// ---------- mob highlighter (colours are indexes into Slayer.COLOURS) ----------
	public boolean hlBoss = true;
	public int hlBossColour = 2;
	public boolean hlMiniboss = true;
	public int hlMinibossColour = 1;
	public boolean hlSea = true;
	public int hlSeaColour = 3;
	public boolean hlDiana = true;
	public int hlDianaColour = 4;
	public boolean hlCustomOn = true;
	public int hlCustomColour = 5;
	public List<String> hlCustom = new ArrayList<>();

	// ---------- item prices ----------
	public boolean priceTooltips = true;
	public boolean tipBazaar = true;
	public boolean tipBin = true;
	public boolean tipNpc = false;
	/** Also the value of the whole stack. */
	public boolean tipStack = true;

	// ---------- chat cleaner and alerts ----------
	public boolean chatFilter = true;
	/** Kind id → hide it (missing = that kind's default). */
	public Map<String, Boolean> chatHide = new LinkedHashMap<>();
	public boolean notifyBazaar = true;
	public boolean notifyAuction = true;
	public boolean notifyOutbid = true;
	public boolean notifyRestart = true;
	/** Index into Notify.HEALTH_CHOICES (0 = off). */
	public int lowHealth = 0;
	/** Index into Fishing.SOUNDS (Bell), -1 for none. */
	public int notifySound = 6;
	public boolean notifyPage = true;

	// ---------- waypoints ----------
	public Box wpBox = new Box(0.40, 0.20);
	public boolean wpFromChat = true;
	/** Only party, guild and co-op chat (not all chat). */
	public boolean wpOnlyParty = true;
	public boolean wpBeam = true;
	/** A waypoint where you died. */
	public boolean wpDeath = true;
	/** Remove a waypoint when you get there. */
	public boolean wpAutoRemove = true;
	/** Index into Waypoints.EXPIRE_CHOICES. */
	public int wpExpire = 1;

	// ---------- dungeons and pets ----------
	public Box dungeonBox = new Box(0.74, 0.06);
	public boolean dungeonSplits = true;
	public boolean dungeonChat = true;
	/** "F7|Blood clear" → best time in ms after the run started. */
	public Map<String, Long> dungeonPbs = new LinkedHashMap<>();
	public Box petBox = new Box(0.01, 0.20);

	// ---------- items: accessory colours, upgrade list, NPC marker, shop value, drop guard, inventory ----------
	public boolean enrichHighlight = true;
	/** Index into Slayer.COLOURS. */
	public int enrichColour = 3;
	public boolean recombHighlight = true;
	public int recombColour = 1;
	public boolean upgradeTips = true;
	public boolean npcMarker = true;
	public boolean shopValue = true;
	public boolean dropGuard = true;
	/** Index into DropGuard.LIMITS. */
	public int dropGuardLimit = 1;
	public boolean invFullWarn = true;
	public Box invBox = new Box(0.40, 0.48);

	// ---------- bazaar order watcher ----------
	public boolean bzWatch = true;
	public boolean bzWatchAlert = true;
	public Box bzBox = new Box(0.40, 0.34);
	public List<BzOrder> bzOrders = new ArrayList<>();

	// ---------- Kuudra ----------
	public boolean kuudraDanger = true;
	public boolean kuudraOutline = true;
	public boolean kuudraTitle = true;
	public boolean kuudraSound = true;
	public boolean kuudraChat = true;
	/** 7 once 1.7.0's rebuilt Kuudra helpers have been switched on (some were off because they did nothing). */
	public int kuudraVersion = 0;
	/** Boxes and beams on supplies and fuel cells in the lava. */
	public boolean kuudraSupplies = true;
	/** The piles still waiting for a supply, and how far each is built. */
	public boolean kuudraPiles = true;
	/** Outline Kuudra with his health. */
	public boolean kuudraBoss = true;
	/** In the Infernal lair: which way to turn when he comes up somewhere else. */
	public boolean kuudraDirection = true;
	/** Supply phase: each tentacle's reach, supplies coloured clear or in reach. */
	public boolean kuudraTentacles = true;
	/** STAND STILL / LOOK AWAY while you're picking up a supply a tentacle can reach. */
	public boolean kuudraPickup = true;
	public boolean kuudraSafeSpots = true;
	/** Index into RoutePresets.ALL picked in the Routes tab. */
	public int routePreset;
	public Box kuudraBox = new Box(0.74, 0.06);
	/** "T5|Supplies" → best time for that phase in ms; "T5|Total" for the whole run. */
	public Map<String, Long> kuudraPbs = new LinkedHashMap<>();

	// ---------- Diana ----------
	public boolean dianaOn = true;
	public DianaData diana = new DianaData();
	public Box dianaBox = new Box(0.74, 0.20);
	/** Index into Diana.CARD_CHOICES. */
	public int dianaCards = 2;
	/** Your Tracking in percent: how much likelier rare mobs are for you (55 fits what Skyzen's first player got). */
	public int dianaTracking = 55;

	/** Boxes that would cover each other move down instead. */
	public boolean hudStack = true;

	/** What a Divan run's loot comes in on: index into NucleusCard.CHOICES. */
	public int nucleusShow;
	/** Nucleus scratch cards: you scratch them with the mouse (off: they drill themselves at the side). */
	public boolean nucleusByHand = true;

	/** Say in chat when a newer Skyzen is out, and the last version it said that about. */
	public boolean updateCheck = true;
	public String updateSeen = "";

	/** Everything off: no HUD, alerts, colours, glows or chat changes; /sz and the settings still open. */
	public boolean allOff;

	/** Drop cards: index into DropCard.MIN_CHOICES (how much a drop must be worth to get a card). */
	public int dropCards = 3;
	/** Cards dealt so far (the serial number on the next card is one more). */
	public long dropCardSerial;
	/** Drop name → how many cards you've had for it. */
	public Map<String, Integer> dropCardCounts = new LinkedHashMap<>();
	public double dropCardValue, dropCardBest;
	public String dropCardBestName = "";
	/** F7/M7 boss help: terminal plan, PY timer, boss box, terminal times, P3 report. */
	public boolean goldorEnabled = true;
	/** Outline your class's terminals, levers and device in each Goldor section. */
	public boolean terminalPlan = true;
	/** Index into Goldor.PRESETS. */
	public int goldorPreset;
	/** Index into Goldor.CLASS_CHOICES (0 = read from the tab list). */
	public int dungeonClass;
	public Box goldorBox = new Box(0.02, 0.38);
	public boolean pyTimer = true;
	public boolean p3Report = true;
	public boolean termTimesChat = true;
	/** Terminal kind → your fastest time (ms). */
	public Map<String, Long> termPbs = new LinkedHashMap<>();
	/** "M7|S1" … "M7|P3" → your fastest section and P3 times (ms). */
	public Map<String, Long> p3Pbs = new LinkedHashMap<>();
	/** The death recap card when you die. */
	public boolean deathRecap = true;
	/** Trophy ID → when you unlocked it. */
	public Map<String, Long> trophies = new LinkedHashMap<>();
	/** Trophy cards you've looked at in the binder (the others are still NEW). */
	public java.util.Set<String> trophySeen = new java.util.LinkedHashSet<>();
	/** Kuudras beaten, and slams stepped out of, for the trophies. */
	public long kuudraRuns, kuudraDodges;
	/** For the trophies: sea creatures caught, how many were Legendary or better, trophy fish kinds, the best tier (1 bronze to 4 diamond). */
	public long seaCreatures, seaLegendary;
	public java.util.Set<String> trophyFishKinds = new java.util.LinkedHashSet<>();
	public int trophyFishBest;
	/** Bazaar orders filled, auctions sold, and the most one went for. */
	public long bazaarFills, auctionsSold;
	public double auctionBest;
	/** The last day you played (2026-12-25), days in a row up to then, the longest run, and time played in all. */
	public String playDay = "";
	public int playStreak, playStreakBest;
	public long playMs;
	/** Card packs waiting to be opened, opened so far, and packs since the last Rainbow or better. */
	public int packs, goldPacks, packsOpened, packPity;
	/** Cards that weren't an upgrade: every ten make a new pack. */
	public int spareCards;
	/** What packs have been given out for: card IDs, and "set:3" for a finished set. */
	public java.util.Set<String> packsFor = new java.util.LinkedHashSet<>();
	/** Card ID → the best finish you've pulled for it: index into Packs.FINISHES. */
	public Map<String, Integer> finishes = new LinkedHashMap<>();
	/** Today's three jobs. */
	public boolean dailyJobs = true;
	public String jobDay = "";
	public boolean jobsPaid;
	public List<Job> jobs = new ArrayList<>();
	/** The binder's leather: a Covers ID. */
	public String binderCover = "";
	/** Your most valuable drops, dearest first (up to 27: three binder pages). */
	public List<Pull> bestPulls = new ArrayList<>();
	/** The slide-in note when you unlock a trophy. */
	public boolean trophyToasts = true;

	/** Sound when a timer goes off: index into Fishing.SOUNDS, -1 for none. */
	public int timerSound = 6;
	/** Timers also go to the second-screen alert page. */
	public boolean timerAlertPage = true;
	/** Length of the quick timer in the settings window: index into Timers.QUICK_CHOICES. */
	public int timerQuick = 1;

	private static Box offBox(double x, double y) {
		Box b = new Box(x, y);
		b.enabled = false;
		return b;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance;

	private Config() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("skyzen.json");
	}

	public static Config get() {
		if (instance == null) {
			try {
				Path f = file();
				// carry settings and Stonks history over from the old Flip Finder Link mod
				Path old = FabricLoader.getInstance().getConfigDir().resolve("flipfinder.json");
				if (!Files.exists(f) && Files.exists(old)) f = old;
				if (Files.exists(f)) instance = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Config.class);
			} catch (Exception e) {
				SkyzenClient.LOGGER.warn("[Skyzen] Could not read config/skyzen.json, starting fresh", e);
			}
			if (instance == null) instance = new Config();
			Config c = instance;
			if (c.flips == null) c.flips = new Box(0.01, 0.30);
			if (c.stonks == null) c.stonks = new Box(0.01, 0.52);
			if (c.rounds == null) c.rounds = new ArrayList<>();
			if (!"insta".equals(c.priceMode)) c.priceMode = "offer";
			if (c.learnedBiteSound == null) c.learnedBiteSound = "";
			c.hudOpacity = clamp(c.hudOpacity <= 0 ? 0.8f : c.hudOpacity, 0.2f, 1f);
			c.bitePitch = clamp(c.bitePitch <= 0 ? 1f : c.bitePitch, 0.5f, 2f);
			if (c.soundVersion < 2) {
				// new sound list: start everyone on the soft ones at normal loudness
				c.biteSoundType = Fishing.soundIndex("Soft chime");
				c.rareSoundType = Fishing.soundIndex("Fanfare");
				c.biteLoudness = 100;
				c.alertLoudness = 100;
				c.bitePitch = 1f;
				c.soundVersion = 2;
			}
			c.biteLoudness = Math.max(5, Math.min(300, c.biteLoudness));
			c.alertLoudness = Math.max(5, Math.min(300, c.alertLoudness));
			c.stonksWarn = Math.floorMod(c.stonksWarn, Stonks.WARN_MINS.length);
			if (c.zealotBox == null) c.zealotBox = new Box(0.74, 0.20);
			if (c.gambleBox == null) c.gambleBox = new Box(0.74, 0.52);
			if (c.zealots == null) c.zealots = new ZealotStats();
			if (c.zealots.gaps == null) c.zealots.gaps = new ArrayList<>();
			if (c.zealots.drops == null) c.zealots.drops = new LinkedHashMap<>();
			if (c.gamble == null) c.gamble = new GambleStats();
			GambleStats g = c.gamble;
			if (g.dragons == null) g.dragons = new Activity();
			if (g.dice == null) g.dice = new Activity();
			if (g.nucleus == null) g.nucleus = new Activity();
			for (Activity a : new Activity[]{g.dragons, g.dice, g.nucleus}) {
				if (a.items == null) a.items = new LinkedHashMap<>();
				if (a.bestText == null) a.bestText = "";
			}
			if (g.dragonTypes == null) g.dragonTypes = new LinkedHashMap<>();
			if (g.faces == null || g.faces.length != 8) g.faces = new long[8];
			if (!"insta".equals(c.trackPriceMode)) c.trackPriceMode = "offer";
			if (c.skillBox == null) c.skillBox = new Box(0.01, 0.06);
			if (c.timerBox == null) c.timerBox = new Box(0.40, 0.06);
			if (c.profitBox == null) c.profitBox = new Box(0.01, 0.74);
			if (c.timers == null) c.timers = new ArrayList<>();
			if (c.chestBox == null) c.chestBox = new Box(0.70, 0.06);
			if (c.islandChests == null) c.islandChests = new ArrayList<>();
			c.islandChests.removeIf(java.util.Objects::isNull);
			for (IslandChest ch : c.islandChests) {
				if (ch.profile == null) ch.profile = "";
				if (ch.items == null) ch.items = new LinkedHashMap<>();
				if (ch.names == null) ch.names = new LinkedHashMap<>();
			}
			c.timers.removeIf(t -> t == null || t.endsAt <= 0);
			for (Timer t : c.timers) if (t.name == null || t.name.isBlank()) t.name = "Timer";
			c.skillIdle = Math.floorMod(c.skillIdle, Skills.IDLE_SECONDS.length);
			c.timerQuick = Math.floorMod(c.timerQuick, Timers.QUICK_MINUTES.length);
			c.sinkerParty = Math.floorMod(c.sinkerParty, Sinkers.PARTY_CHOICES.length);
			c.wheelPosition = Math.floorMod(c.wheelPosition, LootWheel.POSITIONS.length);
			c.wheelSpeed = Math.floorMod(c.wheelSpeed, LootWheel.SPEEDS.length);
			if (c.dragonLog == null) c.dragonLog = new ArrayList<>();
			c.dragonLog.removeIf(f -> f == null || f.drop == null || f.type == null);
			if (c.dragonDrops == null) c.dragonDrops = new LinkedHashMap<>();
			if (c.playerNotes == null) c.playerNotes = new LinkedHashMap<>();
			c.svenColour = Math.floorMod(c.svenColour, Slayer.COLOURS.length);
			c.wheelSize = Math.max(50, Math.min(160, c.wheelSize == 0 ? 100 : c.wheelSize));
			c.sinkerTotal = Math.max(0, c.sinkerTotal);
			c.sinkerSteves = Math.max(0, c.sinkerSteves);
			c.sinkerSteveTotal = Math.max(0, c.sinkerSteveTotal);
			if (c.timerSound >= Fishing.SOUNDS.size()) c.timerSound = Fishing.soundIndex("Bell");
			if (c.slayerBox == null) c.slayerBox = new Box(0.74, 0.34);
			if (c.rng == null) c.rng = new LinkedHashMap<>();
			c.rng.values().removeIf(java.util.Objects::isNull);
			for (RngInfo i : c.rng.values()) {
				if (i.item == null) i.item = "";
				if (i.id == null) i.id = "";
				if (i.odds == null) i.odds = new LinkedHashMap<>();
				if (i.needs == null) i.needs = new LinkedHashMap<>();
				if (i.lastDropAt == null) i.lastDropAt = new LinkedHashMap<>();
				if (i.dropCount == null) i.dropCount = new LinkedHashMap<>();
			}
			if (c.slayerPace == null) c.slayerPace = new LinkedHashMap<>();
			c.slayerPace.values().removeIf(l -> l == null || l.size() < 2 || l.contains(null));
			if (c.routes == null) c.routes = new ArrayList<>();
			c.routes.removeIf(r -> r == null || r.points == null);
			for (Route r : c.routes) {
				if (r.name == null || r.name.isBlank()) r.name = "Route";
				if (r.island == null) r.island = "";
				r.points.removeIf(p -> p == null || p.length != 3);
				if (r.names == null) r.names = new ArrayList<>();
				while (r.names.size() < r.points.size()) r.names.add("");
				if (r.pbSplits == null) r.pbSplits = new ArrayList<>();
			}
			if (c.routeActive == null) c.routeActive = "";
			if (c.routeBox == null) c.routeBox = new Box(0.74, 0.62);
			if (c.routeReach <= 0) c.routeReach = 3;
			if (c.coinBox == null) {
				c.coinBox = new Box(0.01, 0.40);
				c.coinBox.enabled = false;
			}
			if (c.goalBox == null) c.goalBox = new Box(0.40, 0.62);
			if (c.goalKind == null) c.goalKind = "";
			if (c.goalSkill == null) c.goalSkill = "";
			if (c.tradeMinValue <= 0) c.tradeMinValue = 1_000_000;
			c.rngMagicFind = Math.max(0, Math.min(1000, c.rngMagicFind));
			if (c.wpBox == null) c.wpBox = new Box(0.40, 0.20);
			if (c.dungeonBox == null) c.dungeonBox = new Box(0.74, 0.06);
			if (c.petBox == null) c.petBox = new Box(0.01, 0.20);
			if (c.slayerPbs == null) c.slayerPbs = new LinkedHashMap<>();
			if (c.slayerKills == null) c.slayerKills = new LinkedHashMap<>();
			if (c.dungeonPbs == null) c.dungeonPbs = new LinkedHashMap<>();
			if (c.chatHide == null) c.chatHide = new LinkedHashMap<>();
			if (c.hlCustom == null) c.hlCustom = new ArrayList<>();
			c.hlCustom.removeIf(s -> s == null || s.isBlank());
			c.slayerPbs.values().removeIf(v -> v == null || v <= 0);
			c.dungeonPbs.values().removeIf(v -> v == null || v <= 0);
			if (c.slayerSound >= Fishing.SOUNDS.size()) c.slayerSound = Fishing.soundIndex("Pling (loud)");
			if (c.notifySound >= Fishing.SOUNDS.size()) c.notifySound = Fishing.soundIndex("Bell");
			c.lowHealth = Math.floorMod(c.lowHealth, Notify.HEALTH_CHOICES.length);
			c.wpExpire = Math.floorMod(c.wpExpire, Waypoints.EXPIRE_CHOICES.length);
			c.hlBossColour = Math.floorMod(c.hlBossColour, Slayer.COLOURS.length);
			c.hlMinibossColour = Math.floorMod(c.hlMinibossColour, Slayer.COLOURS.length);
			c.hlSeaColour = Math.floorMod(c.hlSeaColour, Slayer.COLOURS.length);
			c.hlDianaColour = Math.floorMod(c.hlDianaColour, Slayer.COLOURS.length);
			c.hlCustomColour = Math.floorMod(c.hlCustomColour, Slayer.COLOURS.length);
			c.enrichColour = Math.floorMod(c.enrichColour, Slayer.COLOURS.length);
			c.recombColour = Math.floorMod(c.recombColour, Slayer.COLOURS.length);
			c.dropGuardLimit = Math.floorMod(c.dropGuardLimit, DropGuard.LIMITS.length);
			c.routePreset = Math.floorMod(c.routePreset, RoutePresets.ALL.size());
			c.nucleusShow = Math.floorMod(c.nucleusShow, NucleusCard.CHOICES.length);
			c.dropCards = Math.floorMod(c.dropCards, DropCard.MIN_CHOICES.length);
			if (c.dropCardCounts == null) c.dropCardCounts = new LinkedHashMap<>();
			if (c.dropCardBestName == null) c.dropCardBestName = "";
			if (c.trophies == null) c.trophies = new LinkedHashMap<>();
			if (c.goldorBox == null) c.goldorBox = new Box(0.02, 0.38);
			if (c.termPbs == null) c.termPbs = new LinkedHashMap<>();
			if (c.p3Pbs == null) c.p3Pbs = new LinkedHashMap<>();
			c.goldorPreset = Math.floorMod(c.goldorPreset, Goldor.PRESETS.length);
			c.dungeonClass = Math.floorMod(c.dungeonClass, Goldor.CLASS_CHOICES.length);
			c.trophies.values().removeIf(v -> v == null);
			if (c.trophySeen == null) c.trophySeen = new java.util.LinkedHashSet<>();
			if (c.trophyFishKinds == null) c.trophyFishKinds = new java.util.LinkedHashSet<>();
			if (c.playDay == null) c.playDay = "";
			if (c.packsFor == null) c.packsFor = new java.util.LinkedHashSet<>();
			if (c.finishes == null) c.finishes = new LinkedHashMap<>();
			c.finishes.values().removeIf(v -> v == null || v < 1 || v >= Packs.FINISHES.length);
			c.packs = Math.max(0, c.packs);
			c.goldPacks = Math.max(0, c.goldPacks);
			if (c.jobDay == null) c.jobDay = "";
			if (c.jobs == null) c.jobs = new ArrayList<>();
			c.jobs.removeIf(j -> j == null || Jobs.kind(j.kind) == null || j.goal <= 0);
			if (c.binderCover == null) c.binderCover = "";
			if (c.bestPulls == null) c.bestPulls = new ArrayList<>();
			c.bestPulls.removeIf(p -> p == null || p.name == null || p.name.isBlank());
			for (Pull p : c.bestPulls) {
				if (p.id == null) p.id = "";
				if (p.kind == null) p.kind = "";
				if (p.mf == null) p.mf = "";
			}
			if (c.bestPulls.isEmpty() && c.dropCardBest > 0 && !c.dropCardBestName.isBlank()) {   // your best from before the binder
				Pull p = new Pull();
				p.name = c.dropCardBestName;
				p.value = c.dropCardBest;
				p.rarity = 4;
				c.bestPulls.add(p);
			}
			if (c.invBox == null) c.invBox = new Box(0.40, 0.48);
			if (c.bzBox == null) c.bzBox = new Box(0.40, 0.34);
			if (c.kuudraBox == null) c.kuudraBox = new Box(0.74, 0.06);
			if (c.dianaBox == null) c.dianaBox = new Box(0.74, 0.20);
			if (c.diana == null) c.diana = new DianaData();
			DianaData dd = c.diana;
			if (dd.total == null) dd.total = new DianaStats();
			if (dd.event == null) dd.event = new DianaStats();
			if (dd.card == null) dd.card = new DianaStats();
			if (dd.past == null) dd.past = new ArrayList<>();
			if (dd.since == null) dd.since = new LinkedHashMap<>();
			if (dd.cardValues == null) dd.cardValues = new ArrayList<>();
			if (c.bzOrders == null) c.bzOrders = new ArrayList<>();
			c.bzOrders.removeIf(o -> o == null || o.name == null || o.price <= 0);
			for (BzOrder o : c.bzOrders) if (o.id == null) o.id = "";
			if (c.kuudraPbs == null) c.kuudraPbs = new LinkedHashMap<>();
			if (c.kuudraVersion < 7) {
				c.kuudraVersion = 7;
				c.kuudraDanger = c.kuudraOutline = c.kuudraTitle = c.kuudraSound = c.kuudraChat = c.kuudraTentacles = c.kuudraPickup = c.kuudraSafeSpots = c.kuudraBox.enabled = true;
			}
			c.kuudraPbs.values().removeIf(v -> v == null || v <= 0);
			c.kuudraPbs.keySet().removeIf(k -> k == null || k.startsWith("T?"));   // from when the tier couldn't be read: every tier mixed together
		}
		return instance;
	}

	static float clamp(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	public static void resetHud() {
		Config c = get();
		c.flips = new Box(0.01, 0.30);
		c.stonks = new Box(0.01, 0.52);
		c.zealotBox = new Box(0.74, 0.20);
		c.gambleBox = new Box(0.74, 0.52);
		c.skillBox = new Box(0.01, 0.06);
		c.timerBox = new Box(0.40, 0.06);
		c.profitBox = new Box(0.01, 0.74);
		c.chestBox = new Box(0.70, 0.06);
		c.slayerBox = new Box(0.74, 0.34);
		c.wpBox = new Box(0.40, 0.20);
		c.dungeonBox = new Box(0.74, 0.06);
		c.petBox = new Box(0.01, 0.20);
		c.routeBox = new Box(0.74, 0.62);
		boolean coinsOn = c.coinBox != null && c.coinBox.enabled;
		c.coinBox = new Box(0.01, 0.40);
		c.coinBox.enabled = coinsOn;
		c.goalBox = new Box(0.40, 0.62);
		c.invBox = new Box(0.40, 0.48);
		c.bzBox = new Box(0.40, 0.34);
		c.kuudraBox = new Box(0.74, 0.06);
		c.dianaBox = new Box(0.74, 0.20);
		c.goldorBox = new Box(0.02, 0.38);
	}

	public static void save() {
		try {
			Config c = get();
			while (c.rounds.size() > 300) c.rounds.remove(0);
			Files.writeString(file(), GSON.toJson(c), StandardCharsets.UTF_8);
		} catch (Exception e) {
			SkyzenClient.LOGGER.warn("[Skyzen] Could not save config/skyzen.json", e);
		}
	}
}
