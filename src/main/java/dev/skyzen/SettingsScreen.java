package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * /sz: the Skyzen settings window. Everything is drawn by hand (panel, sidebar, toggles, sliders, pickers)
 * and saves as soon as you change it.
 */
public class SettingsScreen extends Screen {
	private static final int SIDE = 96, HEADER = 28, FOOTER = 16, ROW = 30;
	private static final int TEXT = 0xFFE8EAF0, DIM = 0xFF8A90A0, LINE = 0x22FFFFFF, KNOB = 0xFFF4F5F8, TRACK = 0xFF3A3F4D;
	private static int lastTab = 0;

	private record Tab(String name, String icon, List<Row> rows) {
	}

	/** Where something was drawn this frame, for clicks. */
	private record Hit(Row row, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Tab> tabs = new ArrayList<>();
	private final List<Hit> hits = new ArrayList<>();
	private final List<int[]> tabHits = new ArrayList<>();
	private int tab = lastTab, scroll, maxScroll;
	private int px, py, pw, ph;
	private int[] closeBtn = new int[4];
	private Slider dragging;
	private long confirmClearUntil, confirmZealotUntil, confirmGambleUntil, confirmTimersUntil, confirmDungeonUntil, confirmKuudraUntil;

	public SettingsScreen() {
		super(Component.literal("Skyzen"));
		Config c = Config.get();
		tabs.add(new Tab("Skyzen", "◉", List.of(
				new Toggle("Turn everything off", () -> "No HUD, alerts, glows or chat changes. /sz still opens this.", () -> c.allOff, v -> c.allOff = v),
				new Choice("Drop cards", () -> "Big drops are dealt to you as a flipping card.", () -> c.dropCards, v -> c.dropCards = v, () -> DropCard.MIN_CHOICES, null),
				new Action("Drop card", () -> "Closes this and deals a test card.", () -> "Deal", () -> {
					minecraft.gui.setScreen(null);
					DropCard.test();
				}),
				new Info("Cards so far", () -> "Your best: " + (c.dropCardBestName.isEmpty() ? "none yet" : c.dropCardBestName + " (" + Flips.coins(c.dropCardBest) + ")"), () -> String.valueOf(c.dropCardSerial)),
				new Toggle("Death recap", () -> "What killed you, your health graph, coins lost.", () -> c.deathRecap, v -> c.deathRecap = v),
				new Action("Death recap", () -> "Closes this and shows a test recap.", () -> "Test", () -> {
					minecraft.gui.setScreen(null);
					DeathRecap.test();
				}),
				new Toggle("Trophy notes", () -> "Slides in when you unlock a trophy.", () -> c.trophyToasts, v -> c.trophyToasts = v),
				new Info("Trophies", () -> "/sz trophies lists them all.", () -> Trophies.count() + "/" + Trophies.ALL.size()),
				new Action("Session Wrapped", () -> "Your session as story slides.", () -> "Show", () -> {
					minecraft.gui.setScreen(null);
					Trackers.chat(Component.literal("[SZ] " + Wrapped.toggle()).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
				}))));
		tabs.add(new Tab("Flips", "◆", List.of(
				new Toggle("Flip alerts in chat", () -> "New flips from the page, with [OPEN].", () -> c.chatAlerts, v -> c.chatAlerts = v),
				new Toggle("Alert sound", () -> "A chime when a new flip comes in.", () -> c.alertSound, v -> c.alertSound = v),
				new Toggle("Hotbar line", () -> "The newest flip, above your hotbar.", () -> c.actionBar, v -> c.actionBar = v),
				new Info("Open-flip key", () -> "Change it in Controls > Key Binds.", () -> Flips.keyName().getString()),
				new Info("Web page link", () -> "Local link on port " + LinkServer.PORT + ".", Flips::linkStatus),
				new Action("Skyzen page", () -> "Opens the flip finder page.", () -> "Open page", SkyzenClient::openPage))));
		tabs.add(new Tab("HUD", "▣", List.of(
				new Toggle("Flip alerts box", () -> "Your newest flips and the open key.", () -> c.flips.enabled, v -> c.flips.enabled = v),
				new Toggle("Stonks box", () -> "Time left, your bid and profit.", () -> c.stonks.enabled, v -> c.stonks.enabled = v),
				new Toggle("Stonks box only when needed", () -> "Hides it when no auction is on.", () -> c.stonksOnlyWhenActive, v -> c.stonksOnlyWhenActive = v),
				new Slider("Background", () -> "How solid the boxes are.", () -> c.hudOpacity, v -> c.hudOpacity = (float) v, 0.2, 1, 0.05, v -> Math.round(v * 100) + "%"),
				new Choice("Accent colour", () -> "Box headers and this window.", () -> c.accent, v -> c.accent = v, () -> Hud.ACCENT_NAMES, null),
				new Action("Layout", () -> "Drag, resize or hide the boxes.", () -> "Move boxes", () -> minecraft.gui.setScreen(new HudEditorScreen(this))))));
		tabs.add(new Tab("Fishing", "≈", List.of(
				new Toggle("Custom bite sound", () -> "Plays when \"!!!\" shows over your bobber.", () -> c.biteSound, v -> c.biteSound = v),
				new Choice("Sound", () -> "Click to change, right-click: back.", () -> c.biteSoundType, v -> c.biteSoundType = v,
						() -> Fishing.SOUNDS.stream().map(Fishing.Sound::name).toArray(String[]::new), Fishing::preview),
				new Slider("Loudness", () -> Fishing.loudnessHint(c.biteLoudness), () -> c.biteLoudness, v -> c.biteLoudness = (int) Math.round(v), 5, 300, 5,
						v -> Math.round(v) + "%", Fishing::preview),
				new Slider("Pitch", () -> "Higher cuts through noise.", () -> c.bitePitch, v -> c.bitePitch = (float) v, 0.5, 2, 0.05, v -> String.format("%.2f×", v), Fishing::preview),
				new Action("Try it", () -> "Plays your bite sound now.", () -> "Test sound", Fishing::preview),
				new Toggle("Mute Hypixel's bite sound", Fishing::learnedText, () -> c.muteHypixelBite, v -> c.muteHypixelBite = v),
				new Action("Second-screen alert", () -> "Flashes and beeps on another monitor.", () -> "Open page", SkyzenClient::openAlerts),
				new Toggle("Flash REEL! on screen", () -> "Big red REEL! in the middle.", () -> c.biteFlash, v -> c.biteFlash = v),
				new Action("Re-learn Hypixel's sound", () -> "If the wrong sound gets muted.", () -> "Forget", Fishing::forget))));
		tabs.add(new Tab("Catches", "★", List.of(
				new Choice("Rare sea creatures", () -> "Alerts when one spawns.", () -> c.rareCreatures, v -> c.rareCreatures = v, () -> Catches.CREATURE_CHOICES, null),
				new Choice("Rare drops", () -> "RARE DROP!, PET DROP! and so on.", () -> c.rareDrops, v -> c.rareDrops = v, () -> Catches.DROP_CHOICES, null),
				new Choice("Trophy fish", () -> "Which tiers alert you.", () -> c.trophyFish, v -> c.trophyFish = v, () -> Catches.TROPHY_CHOICES, null),
				new Toggle("Great / Outstanding catch", () -> "Big treasure from fishing.", () -> c.bigTreasure, v -> c.bigTreasure = v),
				new Toggle("Double hook", () -> "Two creatures on one catch.", () -> c.doubleHook, v -> c.doubleHook = v),
				new Toggle("Big title on screen", () -> "Name in its rarity colour.", () -> c.rareTitle, v -> c.rareTitle = v),
				new Toggle("Rare catch sound", () -> "Different from the bite sound.", () -> c.rareSound, v -> c.rareSound = v),
				new Choice("Sound", () -> "Click to change, right-click: back.", () -> c.rareSoundType, v -> c.rareSoundType = v,
						() -> Fishing.SOUNDS.stream().map(Fishing.Sound::name).toArray(String[]::new), () -> Fishing.playAlert(c.rareSoundType)),
				new Slider("Alert loudness", () -> "Rare catches, Stonks, gambling wins.", () -> c.alertLoudness,
						v -> c.alertLoudness = (int) Math.round(v), 5, 300, 5, v -> Math.round(v) + "%", () -> Fishing.playAlert(c.rareSoundType)),
				new Action("Try it", () -> "Shows a test alert here and on the alert page.", () -> "Test alert", Catches::test),
				new Toggle("Icy Sinker counter", () -> "Counts sinkers and Frozen Steves.", () -> c.sinkerCounter, v -> c.sinkerCounter = v),
				new Choice("Sinker to party chat", () -> "When an Icy Sinker drops.", () -> c.sinkerParty, v -> c.sinkerParty = v, () -> Sinkers.PARTY_CHOICES, null),
				new Info("Icy Sinkers", () -> "/sz sinkers for more.", Sinkers::infoText),
				new Action("Party chat", () -> "Sends your sinker count now.", () -> "Send", Sinkers::sendToParty),
				new Action("Frozen Steves", () -> "Starts the Steve count again.", () -> "Reset", Sinkers::reset),
				new Info("Sea creatures known", () -> "From Hypixel's spawn messages.", () -> String.valueOf(Catches.creatureCount())))));
		tabs.add(new Tab("Stonks", "▲", List.of(
				new Choice("Value stocks at", () -> "Bazaar price used for profit.", () -> "insta".equals(c.priceMode) ? 1 : 0, v -> c.priceMode = v == 1 ? "insta" : "offer",
						() -> new String[]{"Sell offer", "Instant sell"}, null),
				new Choice("Warn before it ends", () -> "Title, bell and the alert page.", () -> c.stonksWarn, v -> c.stonksWarn = v, () -> Stonks.WARN_CHOICES, null),
				new Info("Round ends", Stonks::endSource, () -> {
					long e = Stonks.roundEnd();
					return e > System.currentTimeMillis() ? "in " + Stonks.until(e) : "no round on";
				}),
				new Action("Try it", () -> "Shows a test warning.", () -> "Test warning", Stonks::testWarning),
				new Info("Stock price", () -> "On the bazaar, after tax.", () -> Stonks.value() > 0 ? Stonks.coins(Stonks.value() * (1 - Stonks.BZ_TAX)) : "loading…"),
				new Info("Total profit", () -> "Rounds you bid in.", () -> {
					double[] t = Stonks.totals();
					return t[1] > 0 ? Stonks.signed(t[0]) + " · " + (int) t[1] + " round" + (t[1] == 1 ? "" : "s") : "no rounds yet";
				}),
				new Info("Mayor", () -> "Needs Diaz with Stock Exchange.", () -> !Stonks.exchangeKnown ? "checking…" : Stonks.exchangeOn ? "Stock Exchange is on" : Stonks.mayorName.isEmpty() ? "not running" : Stonks.mayorName + ", not running"),
				new Action("History", () -> "Deletes your saved rounds.", () -> System.currentTimeMillis() < confirmClearUntil ? "Click again" : "Clear history", () -> {
					if (System.currentTimeMillis() < confirmClearUntil) {
						Config.get().rounds.clear();
						confirmClearUntil = 0;
					} else confirmClearUntil = System.currentTimeMillis() + 3000;
				}))));
		tabs.add(new Tab("Zealots", "✦", List.of(
				new Toggle("Zealot box", () -> "Kills, pity meter, eyes, coins made.", () -> c.zealotBox.enabled, v -> c.zealotBox.enabled = v),
				new Toggle("Only in the End", () -> "Or for 5 min after your last kill.", () -> c.zealotOnlyInEnd, v -> c.zealotOnlyInEnd = v),
				new Toggle("Profit tracker", () -> "Eyes and drops, and coins per hour.", () -> c.zealotProfit, v -> c.zealotProfit = v),
				new Toggle("Special Zealot alert", () -> "A chat line and the alert page.", () -> c.zealotAlert, v -> c.zealotAlert = v),
				new Choice("Average per eye", () -> "Kills per Summoning Eye.", () -> c.zealotAvgAllTime ? 0 : 1, v -> c.zealotAvgAllTime = v == 0,
						() -> new String[]{"All time", "Last 50 eyes"}, null),
				new Toggle("All-time totals", () -> "Total eyes and kills, from your Bestiary.", () -> c.zealotTotals, v -> c.zealotTotals = v),
				new Info("Bestiary totals", () -> "Open /be → The End → Zealot once.", () -> Zealots.lifeEyes() >= 0
						? Trackers.num(Zealots.lifeEyes()) + " eyes · " + Trackers.num(Math.max(0, Zealots.lifeKills())) + " kills" : "not loaded yet"),
				new Info("Kills read from", () -> "Tab list widgets: Bestiary, Pity.", Zealots::sourceText),
				new Info("Pity meter", () -> "400 kills guarantee a Special Zealot.", () -> (Zealots.pity >= 0 ? "" : "~") + Zealots.pityNow() + "/" + (Zealots.pity >= 0 ? Zealots.pityMax : 400)),
				new Info("All time", () -> "Kills and Summoning Eyes.", () -> Trackers.num(c.zealots.kills) + " kills · " + Trackers.num(c.zealots.eyes) + " eyes"),
				new Action("Session", () -> "Restarts the per-hour numbers.", () -> "Reset session", Zealots::resetSession),
				new Action("Everything", () -> "Clears all Zealot numbers.", () -> System.currentTimeMillis() < confirmZealotUntil ? "Click again" : "Clear", () -> {
					if (System.currentTimeMillis() < confirmZealotUntil) {
						Zealots.clearAll();
						confirmZealotUntil = 0;
					} else confirmZealotUntil = System.currentTimeMillis() + 3000;
				}))));
		tabs.add(new Tab("Gambling", "$", List.of(
				new Toggle("Gambling box", () -> "Spent, done and made for each.", () -> c.gambleBox.enabled, v -> c.gambleBox.enabled = v),
				new Toggle("Only while gambling", () -> "End, Crystal Hollows, or 30 min after.", () -> c.gambleOnlyWhenUsed, v -> c.gambleOnlyWhenUsed = v),
				new Toggle("Dragons", () -> "Eyes you place, loot you pick up.", () -> c.gambleDragons, v -> c.gambleDragons = v),
				new Toggle("Archfiend Dice", () -> "Rolls, 6s and 7s, from your purse.", () -> c.gambleDice, v -> c.gambleDice = v),
				new Toggle("Divan runs", () -> "Crystal Nucleus loot bundles.", () -> c.gambleNucleus, v -> c.gambleNucleus = v),
				new Toggle("Result in chat", () -> "After each dragon and Divan run.", () -> c.gambleChat, v -> c.gambleChat = v),
				new Toggle("Dragon loot wheel", () -> "Spins after a kill, stops on your drop.", () -> c.wheelEnabled, v -> c.wheelEnabled = v),
				new Choice("Spin length", () -> "How long the wheel takes to land.", () -> c.wheelSpeed, v -> c.wheelSpeed = v, () -> LootWheel.SPEEDS, null),
				new Toggle("Hide loot on the ground", () -> "Dragon loot stays invisible till you pick it up.", () -> c.hideDragonLoot, v -> c.hideDragonLoot = v),
				new Toggle("Wheel ticking", () -> "Clicks as it spins.", () -> c.wheelTicks, v -> c.wheelTicks = v),
				new Choice("Wheel position", () -> "Where on screen.", () -> c.wheelPosition, v -> c.wheelPosition = v, () -> LootWheel.POSITIONS, null),
				new Slider("Wheel size", () -> "Bigger or smaller.", () -> c.wheelSize, v -> c.wheelSize = (int) Math.round(v), 50, 160, 10, v -> Math.round(v) + "%", null),
				new Action("Loot wheel", () -> "Closes this and spins a test wheel.", () -> "Spin", () -> LootWheel.test(null)),
				new Toggle("Divan slot machine", () -> "Your Crystal Nucleus loot, spun on three reels.", () -> c.slotsEnabled, v -> c.slotsEnabled = v),
				new Action("Slot machine", () -> "Closes this and pulls the lever.", () -> "Spin", SlotMachine::test),
				new Choice("Value items at", () -> "Bazaar price, Zealots and gambling.", () -> "insta".equals(c.trackPriceMode) ? 1 : 0, v -> c.trackPriceMode = v == 1 ? "insta" : "offer",
						() -> new String[]{"Sell offer", "Instant sell"}, null),
				new Info("Dragons", () -> "Done, then profit.", () -> Gamble.shortLine(c.gamble.dragons)),
				new Info("Dice", () -> "Rolls, then profit.", () -> Gamble.shortLine(c.gamble.dice)),
				new Info("Divan runs", () -> "Runs, then profit.", () -> Gamble.shortLine(c.gamble.nucleus)),
				new Action("Everything", () -> "Clears all gambling numbers.", () -> System.currentTimeMillis() < confirmGambleUntil ? "Click again" : "Clear", () -> {
					if (System.currentTimeMillis() < confirmGambleUntil) {
						Gamble.clearAll();
						confirmGambleUntil = 0;
					} else confirmGambleUntil = System.currentTimeMillis() + 3000;
				}))));
		tabs.add(new Tab("Skills", "⚒", List.of(
				new Toggle("Skill box", () -> "Level, progress, XP/h, time to next level.", () -> c.skillBox.enabled, v -> c.skillBox.enabled = v),
				new Choice("Show", () -> "One skill, or all you've trained.", () -> c.skillAllMode ? 1 : 0, v -> c.skillAllMode = v == 1,
						() -> new String[]{"Training now", "Every skill"}, null),
				new Toggle("Only while training", () -> "Hides 5 min after your last XP.", () -> c.skillOnlyRecent, v -> c.skillOnlyRecent = v),
				new Choice("Pause XP/h after", () -> "Breaks don't drag your rate down.", () -> c.skillIdle, v -> c.skillIdle = v, () -> Skills.IDLE_CHOICES, null),
				new Toggle("Level-up alert", () -> "Title, sound and the alert page.", () -> c.skillLevelAlert, v -> c.skillLevelAlert = v),
				new Info("Training now", () -> "Turn on Skills in /widget for levels.", Skills::nowText),
				new Action("Session", () -> "Starts the XP and XP/h again.", () -> "Reset", Skills::reset),
				new Toggle("Profit tracker", () -> "Coins from what you collect per skill.", () -> c.profitEnabled, v -> c.profitEnabled = v),
				new Toggle("Profit in skill box", () -> "Coins and coins/h for that skill.", () -> c.profitInSkillBox, v -> c.profitInSkillBox = v),
				new Toggle("Overall profit box", () -> "Total, each skill, top items.", () -> c.profitBox.enabled, v -> c.profitBox.enabled = v),
				new Toggle("Only while earning", () -> "Hides the profit box 5 min after.", () -> c.profitOnlyRecent, v -> c.profitOnlyRecent = v),
				new Toggle("Coins from kills", () -> "Mob coins right after skill XP.", () -> c.profitKillCoins, v -> c.profitKillCoins = v),
				new Choice("Value items at", () -> "Bazaar price for all trackers.", () -> "insta".equals(c.trackPriceMode) ? 1 : 0, v -> c.trackPriceMode = v == 1 ? "insta" : "offer",
						() -> new String[]{"Sell offer", "Instant sell"}, null),
				new Info("Profit this session", () -> "/sz profit for the full list.", Profit::sessionText),
				new Action("Profit", () -> "Starts the profit tracker again.", () -> "Reset", Profit::reset))));
		List<Row> timerRows = new ArrayList<>(List.of(
				new Toggle("Timer box", () -> "Countdowns on screen.", () -> c.timerBox.enabled, v -> c.timerBox.enabled = v),
				new Choice("Sound", () -> "When a timer goes off.", () -> c.timerSound + 1, v -> c.timerSound = v - 1,
						() -> java.util.stream.Stream.concat(java.util.stream.Stream.of("Off"), Fishing.SOUNDS.stream().map(Fishing.Sound::name)).toArray(String[]::new),
						() -> {
							if (c.timerSound >= 0) Fishing.playAlert(c.timerSound);
						}),
				new Toggle("Alert page", () -> "Also on your second-screen page.", () -> c.timerAlertPage, v -> c.timerAlertPage = v),
				new Choice("Quick timer", () -> "How long the button below runs.", () -> c.timerQuick, v -> c.timerQuick = v, () -> Timers.QUICK_CHOICES, null),
				new Action("Start it", () -> "Starts a quick timer now.", () -> "Start", Timers::quick)));
		for (int i = 0; i < 5; i++) {
			int n = i;
			timerRows.add(new Action("Timer " + (i + 1), () -> Timers.describe(Timers.slot(n)), () -> Timers.slot(n) != null ? "Remove" : "",
					() -> Timers.removeTimer(Timers.slot(n))));
		}
		timerRows.add(new Action("Everything", () -> "Removes all timers and alarms.", () -> System.currentTimeMillis() < confirmTimersUntil ? "Click again" : "Clear", () -> {
			if (System.currentTimeMillis() < confirmTimersUntil) {
				Timers.clear();
				confirmTimersUntil = 0;
			} else confirmTimersUntil = System.currentTimeMillis() + 3000;
		}));
		timerRows.add(new Info("Your own", () -> "/sz timer 10m Cake · /sz alarm 18:30 Jacob", () -> ""));
		tabs.add(new Tab("Timers", "◷", timerRows));
		tabs.add(new Tab("Slayer", "⚔", List.of(
				new Toggle("Slayer box", () -> "Boss health, phase, fight time, bosses/h.", () -> c.slayerBox.enabled, v -> c.slayerBox.enabled = v),
				new Toggle("Kill time in chat", () -> "Spawn-to-kill time and your PB.", () -> c.slayerKillChat, v -> c.slayerKillChat = v),
				new Toggle("Kill time to party", () -> "Puts it in party chat too.", () -> c.slayerPartyChat, v -> c.slayerPartyChat = v),
				new Toggle("Boss spawn alert", () -> "Title and sound when yours spawns.", () -> c.slayerSpawnAlert, v -> c.slayerSpawnAlert = v),
				new Toggle("Mini-boss alert", () -> "When a slayer mini-boss spawns.", () -> c.slayerMinibossAlert, v -> c.slayerMinibossAlert = v),
				new Choice("Alert sound", () -> "For spawns and mini-bosses.", () -> c.slayerSound + 1, v -> c.slayerSound = v - 1, SettingsScreen::soundNames, () -> {
					if (c.slayerSound >= 0) Fishing.playAlert(c.slayerSound);
				}),
				new Toggle("Slayer profit line", () -> "Drops count as \"Slayer\" in the profit box.", () -> c.slayerProfit, v -> c.slayerProfit = v),
				new Toggle("Pace ghost and DPS", () -> "Ahead or behind your PB fight, live.", () -> c.slayerPaceOn, v -> c.slayerPaceOn = v),
				new Info("RNG meter", () -> "/sz rng for the full odds.", RngMeter::text),
				new Toggle("RNG odds in the box", () -> "Meter, chance per boss, bosses left.", () -> c.rngHud, v -> c.rngHud = v),
				new Toggle("RNG line after each boss", () -> "Meter and odds in chat.", () -> c.rngChat, v -> c.rngChat = v),
				new Toggle("Drop luck in chat", () -> "Bosses a drop took and how rare that is.", () -> c.rngDropChat, v -> c.rngDropChat = v),
				new Slider("Extra Magic Find", () -> "Only if the menu's odds don't count yours.", () -> c.rngMagicFind, v -> c.rngMagicFind = (int) Math.round(v), 0, 500, 10, v -> Math.round(v) + ""),
				new Info("This session", () -> "/sz slayer for everything.", SlayerTracker::sessionText),
				new Info("Personal best", () -> "Spawn to kill, per boss and tier.", SlayerTracker::pbText),
				new Action("Session", () -> "Starts bosses/h and XP/h again.", () -> "Reset", SlayerTracker::resetSession),
				new Toggle("Possessed wolf glow", () -> "T5 Sven: outlines the wolf the soul is in.", () -> c.svenHighlight, v -> c.svenHighlight = v),
				new Choice("Glow colour", () -> "Colour of the outline.", () -> c.svenColour, v -> c.svenColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Only my boss", () -> "Off: other players' bosses near you too.", () -> c.svenOnlyMine, v -> c.svenOnlyMine = v),
				new Toggle("Possessed wolf title", () -> "Its name big on screen when the soul jumps.", () -> c.svenTitle, v -> c.svenTitle = v),
				new Info("Possessed now", () -> "/sz sven for details.", Slayer::possessedText),
				new Action("Glow test", () -> "Outlines the nearest mob for 10s.", () -> "Test", () -> Trackers.chat(Component.literal("[SZ] " + Slayer.glowTest()).withStyle(ChatFormatting.GOLD))),
				new Action("Record a fight", () -> "Saves 3 min of mobs and chat to a file.", () -> Recorder.active() ? "Stop" : "Record",
						() -> Trackers.chat(Component.literal("[SZ] " + (Recorder.active() ? Recorder.stop() : Recorder.start(180))).withStyle(ChatFormatting.GOLD))))));
		tabs.add(new Tab("Mobs", "◎", List.of(
				new Toggle("Your slayer boss", () -> "Outlined through walls.", () -> c.hlBoss, v -> c.hlBoss = v),
				new Choice("Colour", () -> "For your boss.", () -> c.hlBossColour, v -> c.hlBossColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Slayer mini-bosses", () -> "Revenant Champion, Sven Alpha and the rest.", () -> c.hlMiniboss, v -> c.hlMiniboss = v),
				new Choice("Colour", () -> "For mini-bosses.", () -> c.hlMinibossColour, v -> c.hlMinibossColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Rare sea creatures", () -> "Legendary and Mythic: Jawbus, Thunder...", () -> c.hlSea, v -> c.hlSea = v),
				new Choice("Colour", () -> "For sea creatures.", () -> c.hlSeaColour, v -> c.hlSeaColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Diana rare mobs", () -> "Minos Inquisitor and friends.", () -> c.hlDiana, v -> c.hlDiana = v),
				new Choice("Colour", () -> "For Diana mobs.", () -> c.hlDianaColour, v -> c.hlDianaColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Your own list", () -> "/sz highlight add <name>", () -> c.hlCustomOn, v -> c.hlCustomOn = v),
				new Choice("Colour", () -> "For your list.", () -> c.hlCustomColour, v -> c.hlCustomColour = v, () -> Slayer.COLOURS, null),
				new Info("Your list", () -> "Any part of the mob's name works.", Highlights::listText),
				new Info("Outlined now", () -> "Mobs within 48 blocks.", () -> String.valueOf(Highlights.total())),
				new Action("Glow test", () -> "Outlines the nearest mob for 10s.", () -> "Test", () -> Trackers.chat(Component.literal("[SZ] " + Slayer.glowTest()).withStyle(ChatFormatting.GOLD))))));
		tabs.add(new Tab("Dungeons", "♜", List.of(
				new Toggle("Run splits", () -> "Blood, boss, F7 phases, from Mort's line.", () -> c.dungeonSplits, v -> c.dungeonSplits = v),
				new Toggle("Splits box", () -> "Each split, ahead or behind your PB.", () -> c.dungeonBox.enabled, v -> c.dungeonBox.enabled = v),
				new Toggle("Run time in chat", () -> "Total, blood and boss times at the end.", () -> c.dungeonChat, v -> c.dungeonChat = v),
				new Info("Personal best", () -> "/sz dungeon lists every floor.", Dungeons::pbText),
				new Action("Personal bests", () -> "Forgets every dungeon PB.", () -> System.currentTimeMillis() < confirmDungeonUntil ? "Click again" : "Forget", () -> {
					if (System.currentTimeMillis() < confirmDungeonUntil) {
						Config.get().dungeonPbs.clear();
						confirmDungeonUntil = 0;
					} else confirmDungeonUntil = System.currentTimeMillis() + 3000;
				}),
				new Toggle("F7 / M7 boss help", () -> "Terminal plan, PY timer, boss box, P3 report.", () -> c.goldorEnabled, v -> c.goldorEnabled = v),
				new Toggle("Terminal plan", () -> "Outlines your class's terminals in each P3 section.", () -> c.terminalPlan, v -> c.terminalPlan = v),
				new Choice("Plan", () -> "M7 Guides: the community split by class.", () -> c.goldorPreset, v -> c.goldorPreset = v, () -> Goldor.PRESETS, null),
				new Choice("Your class", () -> "Auto reads it from the tab list.", () -> c.dungeonClass, v -> c.dungeonClass = v, () -> Goldor.CLASS_CHOICES, null),
				new Info("Class now", () -> "/sz p3 lists your jobs in every section.", () -> Goldor.myClass() == null ? "unknown" : Goldor.myClass()),
				new Toggle("PY crush timer", () -> "Big countdown to crushing Storm under purple.", () -> c.pyTimer, v -> c.pyTimer = v),
				new Toggle("Boss box", () -> "Storm pad and lightning, Goldor tick, P3 progress.", () -> c.goldorBox.enabled, v -> c.goldorBox.enabled = v),
				new Toggle("P3 report card", () -> "Section times and who did what, at the Core.", () -> c.p3Report, v -> c.p3Report = v),
				new Toggle("Terminal times in chat", () -> "How long each of your terminals took, with PBs.", () -> c.termTimesChat, v -> c.termTimesChat = v),
				new Action("P3 report + PY timer", () -> "Closes this and shows a sample of both.", () -> "Test", () -> {
					minecraft.gui.setScreen(null);
					Goldor.test();
				}))));
		List<Row> chatRows = new ArrayList<>();
		chatRows.add(new Toggle("Chat cleaner", () -> "Hides the kinds of spam turned on below.", () -> c.chatFilter, v -> c.chatFilter = v));
		chatRows.add(new Info("Hidden this session", () -> "/sz chat shows each kind.", () -> Trackers.num(ChatFilter.total()) + " lines"));
		for (int i = 0; i < ChatFilter.KINDS.size(); i++) {
			ChatFilter.Kind k = ChatFilter.KINDS.get(i);
			int n = i;
			chatRows.add(new Toggle(k.name(), () -> ChatFilter.hidden[n] > 0 ? k.desc() + " · " + ChatFilter.hidden[n] + " hidden" : k.desc(),
					() -> {
						Boolean v = c.chatHide.get(k.id());
						return v != null ? v : k.byDefault();
					}, v -> ChatFilter.set(k, v)));
		}
		tabs.add(new Tab("Chat", "✎", chatRows));
		tabs.add(new Tab("Alerts", "!", List.of(
				new Toggle("Bazaar order filled", () -> "Your buy order or sell offer filled.", () -> c.notifyBazaar, v -> c.notifyBazaar = v),
				new Toggle("Watch my bazaar orders", () -> "Checked against the bazaar every minute.", () -> c.bzWatch, v -> c.bzWatch = v),
				new Toggle("Outbid / undercut", () -> "When someone beats your order's price.", () -> c.bzWatchAlert, v -> c.bzWatchAlert = v),
				new Toggle("Bazaar orders box", () -> "Each order and whether it's still on top.", () -> c.bzBox.enabled, v -> c.bzBox.enabled = v),
				new Info("Orders watched", () -> "/sz orders lists them.", () -> String.valueOf(Config.get().bzOrders.size())),
				new Toggle("Auction sold", () -> "Someone bought your auction.", () -> c.notifyAuction, v -> c.notifyAuction = v),
				new Toggle("Outbid", () -> "Someone outbid you.", () -> c.notifyOutbid, v -> c.notifyOutbid = v),
				new Toggle("Server restart", () -> "Countdown so you can warp out in time.", () -> c.notifyRestart, v -> c.notifyRestart = v),
				new Choice("Low health warning", () -> "Red glow round the screen and a sound.", () -> c.lowHealth, v -> c.lowHealth = v, () -> Notify.HEALTH_CHOICES, null),
				new Choice("Alert sound", () -> "For these alerts.", () -> c.notifySound + 1, v -> c.notifySound = v - 1, SettingsScreen::soundNames, () -> {
					if (c.notifySound >= 0) Fishing.playAlert(c.notifySound);
				}),
				new Toggle("Alert page too", () -> "Also on your second-screen page.", () -> c.notifyPage, v -> c.notifyPage = v),
				new Action("Try it", () -> "Shows a test alert.", () -> "Test", () -> Notify.alert("BUY ORDER FILLED", "64x Enchanted Diamond · test", 0xFF55FF55)))));
		tabs.add(new Tab("Tools", "⚙", List.of(
				new Toggle("Prices on items", () -> "Bazaar, lowest BIN on every tooltip.", () -> c.priceTooltips, v -> c.priceTooltips = v),
				new Toggle("Bazaar price", () -> "Buy and sell price.", () -> c.tipBazaar, v -> c.tipBazaar = v),
				new Toggle("Lowest BIN", () -> "For auction house items.", () -> c.tipBin, v -> c.tipBin = v),
				new Toggle("NPC price", () -> "What an NPC pays.", () -> c.tipNpc, v -> c.tipNpc = v),
				new Toggle("Whole stack", () -> "Price ×64 when you have a stack.", () -> c.tipStack, v -> c.tipStack = v),
				new Info("Menu value key", () -> "In a chest or backpack. Change in Key Binds.", () -> SkyzenClient.valueKey == null ? "V" : SkyzenClient.valueKey.getTranslatedKeyMessage().getString()),
				new Toggle("Waypoints from chat", () -> "Coordinates people post become beacons.", () -> c.wpFromChat, v -> c.wpFromChat = v),
				new Toggle("Only party, guild, co-op", () -> "Off: all chat too (x: y: z: only).", () -> c.wpOnlyParty, v -> c.wpOnlyParty = v),
				new Toggle("Beam of light", () -> "Particles on the spot (within 30 blocks).", () -> c.wpBeam, v -> c.wpBeam = v),
				new Toggle("Waypoint box", () -> "Distance and an arrow to each one.", () -> c.wpBox.enabled, v -> c.wpBox.enabled = v),
				new Toggle("Remove when reached", () -> "Gone once you're there.", () -> c.wpAutoRemove, v -> c.wpAutoRemove = v),
				new Toggle("Death spot", () -> "A waypoint where you died, to get back.", () -> c.wpDeath, v -> c.wpDeath = v),
				new Choice("Waypoints last", () -> "Then they disappear.", () -> c.wpExpire, v -> c.wpExpire = v, () -> Waypoints.EXPIRE_CHOICES, null),
				new Action("Share my spot", () -> "Puts your coordinates in party chat.", () -> "Send", () -> Waypoints.share("")),
				new Toggle("Pet box", () -> "Your current pet and its level.", () -> c.petBox.enabled, v -> c.petBox.enabled = v),
				new Info("Pet now", () -> "Turn on the Pet widget in /widget for XP.", Pets::text),
				new Toggle("Trade chat prices", () -> "The real price under trade messages.", () -> c.tradeCheck, v -> c.tradeCheck = v),
				new Choice("Only items worth", () -> "Smaller items are left alone.", () -> tradeIndex(c.tradeMinValue), v -> c.tradeMinValue = TRADE_MIN[v], () -> new String[]{"100k+", "1M+", "10M+", "100M+"}, null),
				new Toggle("Coin log", () -> "Why your purse changed. /sz coins", () -> c.coinLog, v -> c.coinLog = v),
				new Toggle("Coin box", () -> "The last few changes on screen.", () -> c.coinBox.enabled, v -> c.coinBox.enabled = v),
				new Info("Coins this session", () -> "By reason in /sz coins.", CoinLog::text),
				new Toggle("Goal box", () -> "/sz goal coins 100m, bosses 50, xp farming 5m.", () -> c.goalBox.enabled, v -> c.goalBox.enabled = v),
				new Info("Goal", () -> "Progress counts from when you set it.", Goals::text),
				new Info("/sz calc 64*1.2m", () -> "Calculator with k, m and b.", () -> ""))));
		tabs.add(new Tab("Items", "◈", List.of(
				new Toggle("Missing enrichment", () -> "Legendary+ accessories without one get coloured.", () -> c.enrichHighlight, v -> c.enrichHighlight = v),
				new Choice("Colour", () -> "Fills the slot behind the accessory.", () -> c.enrichColour, v -> c.enrichColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Missing recombobulator", () -> "Bar on accessories a recomb would power up.", () -> c.recombHighlight, v -> c.recombHighlight = v),
				new Choice("Colour", () -> "The bar along the top of the slot.", () -> c.recombColour, v -> c.recombColour = v, () -> Slayer.COLOURS, null),
				new Info("Accessory bag", () -> "Open every page, then /sz mp.", Gear::mpText),
				new Toggle("Upgrades left", () -> "Books, recomb, Art of War and the cost, on tooltips.", () -> c.upgradeTips, v -> c.upgradeTips = v),
				new Toggle("NPC pays more", () -> "Green bar when an NPC beats the market.", () -> c.npcMarker, v -> c.npcMarker = v),
				new Toggle("Shop value", () -> "Coins per Bit, Copper, Mote, Pelt, North Star.", () -> c.shopValue, v -> c.shopValue = v),
				new Toggle("Drop guard", () -> "First Q on a valuable item is held back.", () -> c.dropGuard, v -> c.dropGuard = v),
				new Choice("Guard items worth", () -> "Press Q twice to drop one of these.", () -> c.dropGuardLimit, v -> c.dropGuardLimit = v, () -> DropGuard.LIMIT_CHOICES, null),
				new Toggle("Inventory full warning", () -> "Title and sound when it fills up.", () -> c.invFullWarn, v -> c.invFullWarn = v),
				new Toggle("Inventory box", () -> "Free slots when nearly full, and your stash.", () -> c.invBox.enabled, v -> c.invBox.enabled = v))));
		tabs.add(new Tab("Kuudra", "☄", List.of(
				new Toggle("Tentacle reach", () -> "Supplies: where each tentacle can grab you.", () -> c.kuudraTentacles, v -> c.kuudraTentacles = v),
				new Toggle("Pickup guard", () -> "Stand still / look away while picking up.", () -> c.kuudraPickup, v -> c.kuudraPickup = v),
				new Toggle("Safe spots", () -> "Marks the spots no tentacle reaches.", () -> c.kuudraSafeSpots, v -> c.kuudraSafeSpots = v),
				new Toggle("Slam zone warning", () -> "Finds the floor a tentacle is about to hit.", () -> c.kuudraDanger, v -> c.kuudraDanger = v),
				new Toggle("Outline slam zones", () -> "Particles round the edge of each zone.", () -> c.kuudraOutline, v -> c.kuudraOutline = v),
				new Toggle("MOVE! title", () -> "With an arrow to the nearest safe floor.", () -> c.kuudraTitle, v -> c.kuudraTitle = v),
				new Toggle("Warning sound", () -> "Your alert sound (Alerts tab).", () -> c.kuudraSound, v -> c.kuudraSound = v),
				new Toggle("Kuudra box", () -> "Phase splits, supplies and the floor.", () -> c.kuudraBox.enabled, v -> c.kuudraBox.enabled = v),
				new Toggle("Run time in chat", () -> "Every phase at the end of a run.", () -> c.kuudraChat, v -> c.kuudraChat = v),
				new Info("Best run", () -> "/sz kuudra lists every tier.", Kuudra::text),
				new Action("Personal bests", () -> "Forgets every Kuudra PB.", () -> System.currentTimeMillis() < confirmKuudraUntil ? "Click again" : "Forget", () -> {
					if (System.currentTimeMillis() < confirmKuudraUntil) {
						Config.get().kuudraPbs.clear();
						confirmKuudraUntil = 0;
					} else confirmKuudraUntil = System.currentTimeMillis() + 3000;
				}))));
		tabs.add(new Tab("Routes", "➹", List.of(
				new Info("Route", () -> "/sz route lists them all.", Routes::text),
				new Choice("Built-in route", () -> "Galatea foraging routes, ready to go.", () -> c.routePreset, v -> c.routePreset = v, RoutePresets::names, null),
				new Action("Use it", () -> RoutePresets.blurb(c.routePreset), () -> "Load", () -> Trackers.chat(RoutePresets.install(RoutePresets.ALL.get(Math.floorMod(c.routePreset, RoutePresets.ALL.size()))))),
				new Action("Record one", () -> "Then etherwarp along it. Click again to save.", () -> Routes.recording != null ? "Stop + save" : "Start", () -> Trackers.chat(Routes.recording != null ? Routes.stopRecording() : Routes.startRecording("Route " + (c.routes.size() + 1)))),
				new Action("Paste a route", () -> "Skyblocker, Skytils or Coleweight, from your clipboard.", () -> "Import", () -> Trackers.chat(Routes.importClipboard("Pasted " + (c.routes.size() + 1)))),
				new Action("Share this route", () -> "Copies it (Coleweight format).", () -> "Copy", () -> Trackers.chat(Routes.exportClipboard(""))),
				new Action("Back to point 1", () -> "Restarts the lap clock.", () -> "Restart", Routes::restart),
				new Action("Route off", () -> "Hides the boxes and arrow.", () -> "Turn off", () -> Trackers.chat(Routes.off())),
				new Toggle("Route box", () -> "Next point, distance, lap time and splits.", () -> c.routeBox.enabled, v -> c.routeBox.enabled = v),
				new Toggle("Arrow under crosshair", () -> "Points at the next block.", () -> c.routeCompass, v -> c.routeCompass = v),
				new Toggle("Numbers over points", () -> "The next three, floating over them.", () -> c.routeLabels, v -> c.routeLabels = v),
				new Slider("Reached within", () -> "How close counts as there.", () -> c.routeReach, v -> c.routeReach = v, 1.5, 6, 0.5, v -> String.format("%.1fb", v)),
				new Info("/sz route record Figs", () -> "load, import, export, skip, back, delete…", () -> ""))));
		tabs.add(new Tab("Chests", "■", List.of(
				new Toggle("Remember chests", () -> "Saves what's in chests you open on your island.", () -> c.chestTracking, v -> c.chestTracking = v),
				new Toggle("Best chest box", () -> "Value, best item and an arrow to it.", () -> c.chestBox.enabled, v -> c.chestBox.enabled = v),
				new Toggle("Beacon on it", () -> "Sparkles and a beam of light.", () -> c.chestParticles, v -> c.chestParticles = v),
				new Info("Best chest", () -> "Open your chests to fill this in.", Chests::bestText),
				new Info("Chests saved", () -> "/sz chests lists the top 10.", Chests::savedText),
				new Action("Saved chests", () -> "Forgets this profile's chests.", () -> "Forget", Chests::clear))));
		tabs.add(new Tab("About", "?", List.of(
				new Info("Skyzen", () -> "SkyBlock helper for Minecraft 26.2.", () -> "v" + SkyzenClient.VERSION),
				new Info("/sz", () -> "Opens this window.", () -> ""),
				new Info("/sz flips", () -> "Top flips in chat. O opens the newest.", () -> ""),
				new Info("/sz hud", () -> "Move and resize the HUD boxes.", () -> ""),
				new Info("/sz alerts", () -> "Fishing alerts for your other screen.", () -> ""),
				new Info("/sz stonks", () -> "Your Stonks rounds and total profit.", () -> ""),
				new Info("/sz zealot", () -> "Zealot kills, eyes, pity and drops.", () -> ""),
				new Info("/sz gamble", () -> "Dragons, dice and Divan runs.", () -> ""),
				new Info("/sz skills", () -> "XP, XP/h and levels for each skill.", () -> ""),
				new Info("/sz profit", () -> "Coins made per skill and overall.", () -> ""),
				new Info("/sz sinkers", () -> "Icy Sinkers and Frozen Steves. pc: party.", () -> ""),
				new Info("/sz wheel", () -> "Test spin of the dragon loot wheel.", () -> ""),
				new Info("/sz slots", () -> "Test spin of the Divan slot machine.", () -> ""),
				new Info("/sz card", () -> "Deals a test drop card.", () -> ""),
				new Info("/sz deaths", () -> "This session's deaths. test: a sample recap.", () -> ""),
				new Info("/sz trophies", () -> "Every trophy, and how to get the rest.", () -> ""),
				new Info("/sz p3", () -> "Your terminal jobs in every section. test: samples.", () -> ""),
				new Info("/sz dragons", () -> "Your last dragon fights and what each dropped.", () -> ""),
				new Info("/sz note <player> <text>", () -> "Reminds you when they join your party.", () -> ""),
				new Info("/sz bedtime <1h | 01:30>", () -> "A goodnight reminder, then Session Wrapped.", () -> ""),
				new Info("/sz wrapped", () -> "Your session as story slides.", () -> ""),
				new Info("/sz chests", () -> "Most valuable chests on your island.", () -> ""),
				new Info("/sz sven", () -> "Possessed wolf glow. /sz glow tests it.", () -> ""),
				new Info("/sz record", () -> "Saves a fight to a file for checking.", () -> ""),
				new Info("/sz slayer", () -> "Bosses, kill times, PBs, XP/h, RNG meter.", () -> ""),
				new Info("/sz highlight add <name>", () -> "Outlines mobs with that name.", () -> ""),
				new Info("/sz price <item>", () -> "Bazaar, lowest BIN and NPC price.", () -> ""),
				new Info("/sz value", () -> "What your inventory is worth. V in a chest.", () -> ""),
				new Info("/sz wp", () -> "Waypoints: add, share, remove, clear.", () -> ""),
				new Info("/sz dungeon", () -> "Your dungeon split PBs.", () -> ""),
				new Info("/sz chat", () -> "What the chat cleaner hid.", () -> ""),
				new Info("/sz calc 64*1.2m", () -> "Calculator with k, m and b.", () -> ""),
				new Info("/sz session", () -> "Everything from this session.", () -> ""),
				new Info("/sz rng", () -> "RNG meter odds, bosses left, dry streaks.", () -> ""),
				new Info("/sz luck", () -> "Your slayer luck: drops had vs expected.", () -> ""),
				new Info("/sz route", () -> "Etherwarp routes with lap splits.", () -> ""),
				new Info("/sz coins", () -> "Where your coins came from and went.", () -> ""),
				new Info("/sz goal coins 100m", () -> "A goal with progress and an ETA.", () -> ""),
				new Info("/sz timer 10m", () -> "Timers and alarms: /sz timers lists them.", () -> ""),
				new Info("/sz mp", () -> "Accessory bag: power, enrichments, recombs.", () -> ""),
				new Info("/sz kuudra", () -> "Kuudra phase bests and the slam warning.", () -> ""),
				new Info("/sz orders", () -> "Your bazaar orders: on top or beaten.", () -> ""),
				new Info("Safe by design", () -> "It never clicks, bids or buys anything for you.", () -> ""))));
		tab = Math.floorMod(tab, tabs.size());
	}

	// ---------- rows ----------

	private abstract class Row {
		final String label;
		final Supplier<String> desc;

		Row(String label, Supplier<String> desc) {
			this.label = label;
			this.desc = desc;
		}

		int controlWidth() {
			return 0;
		}

		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
		}

		void click(double mx, double my, int x, int w, int button) {
		}
	}

	private final class Toggle extends Row {
		final BooleanSupplier get;
		final Consumer<Boolean> set;

		Toggle(String label, Supplier<String> desc, BooleanSupplier get, Consumer<Boolean> set) {
			super(label, desc);
			this.get = get;
			this.set = set;
		}

		@Override
		int controlWidth() {
			return 26;
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			boolean on = get.getAsBoolean();
			int bg = on ? Hud.accent() : (hover ? 0xFF4A5060 : TRACK);
			g.fill(x + 1, y, x + 25, y + 12, bg);
			g.fill(x, y + 1, x + 26, y + 11, bg);
			int kx = on ? x + 15 : x + 2;
			g.fill(kx, y + 2, kx + 9, y + 10, KNOB);
		}

		@Override
		void click(double mx, double my, int x, int w, int button) {
			set.accept(!get.getAsBoolean());
		}
	}

	private final class Slider extends Row {
		final DoubleSupplier get;
		final DoubleConsumer set;
		final double min, max, step;
		final DoubleFunction<String> fmt;
		/** Runs when you let go of the slider (plays the sound at its new loudness). */
		Runnable after;

		Slider(String label, Supplier<String> desc, DoubleSupplier get, DoubleConsumer set, double min, double max, double step, DoubleFunction<String> fmt, Runnable after) {
			this(label, desc, get, set, min, max, step, fmt);
			this.after = after;
		}

		Slider(String label, Supplier<String> desc, DoubleSupplier get, DoubleConsumer set, double min, double max, double step, DoubleFunction<String> fmt) {
			super(label, desc);
			this.get = get;
			this.set = set;
			this.min = min;
			this.max = max;
			this.step = step;
			this.fmt = fmt;
		}

		@Override
		int controlWidth() {
			return 108;
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			double t = (get.getAsDouble() - min) / (max - min);
			int tx = x + 38, tw = 70, kx = tx + (int) Math.round(t * (tw - 6));
			g.text(font, fmt.apply(get.getAsDouble()), x, y + 2, TEXT);
			g.fill(tx, y + 5, tx + tw, y + 7, TRACK);
			g.fill(tx, y + 5, kx + 3, y + 7, Hud.accent());
			g.fill(kx, y + 1, kx + 6, y + 11, hover || dragging == this ? 0xFFFFFFFF : KNOB);
		}

		@Override
		void click(double mx, double my, int x, int w, int button) {
			dragging = this;
			drag(mx, x);
		}

		void drag(double mx, int x) {
			int tx = x + 38, tw = 70;
			double t = Math.max(0, Math.min(1, (mx - tx - 3) / (tw - 6)));
			double v = min + t * (max - min);
			v = Math.round(v / step) * step;
			set.accept(Math.max(min, Math.min(max, v)));
		}
	}

	private final class Choice extends Row {
		final IntSupplier get;
		final IntConsumer set;
		final Supplier<String[]> names;
		final Runnable after;

		Choice(String label, Supplier<String> desc, IntSupplier get, IntConsumer set, Supplier<String[]> names, Runnable after) {
			super(label, desc);
			this.get = get;
			this.set = set;
			this.names = names;
			this.after = after;
		}

		@Override
		int controlWidth() {
			return 100;
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			String[] n = names.get();
			String v = n[Math.floorMod(get.getAsInt(), n.length)];
			button(g, x, y - 1, 100, hover);
			g.text(font, "‹", x + 5, y + 2, DIM);
			g.text(font, "›", x + 91, y + 2, DIM);
			if (label.startsWith("Accent")) g.fill(x + 14, y + 3, x + 20, y + 9, Hud.accent());
			g.centeredText(font, v, x + 50 + (label.startsWith("Accent") ? 4 : 0), y + 2, TEXT);
		}

		@Override
		void click(double mx, double my, int x, int w, int button) {
			int n = names.get().length;
			set.accept(Math.floorMod(get.getAsInt() + (button == InputConstants.MOUSE_BUTTON_RIGHT || mx < x + 14 ? -1 : 1), n));
			if (after != null) after.run();
		}
	}

	private final class Action extends Row {
		final Supplier<String> text;
		final Runnable run;

		Action(String label, Supplier<String> desc, Supplier<String> text, Runnable run) {
			super(label, desc);
			this.text = text;
			this.run = run;
		}

		@Override
		int controlWidth() {
			return 100;
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			button(g, x, y - 1, 100, hover);
			g.centeredText(font, text.get(), x + 50, y + 2, hover ? 0xFFFFFFFF : TEXT);
		}

		@Override
		void click(double mx, double my, int x, int w, int button) {
			run.run();
		}
	}

	private final class Info extends Row {
		final Supplier<String> value;

		Info(String label, Supplier<String> desc, Supplier<String> value) {
			super(label, desc);
			this.value = value;
		}

		@Override
		int controlWidth() {
			return Math.min(150, font.width(value.get()));
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			g.text(font, fit(value.get(), 150), x, y + 2, Hud.accent());
		}
	}

	private static final double[] TRADE_MIN = {100_000, 1_000_000, 10_000_000, 100_000_000};

	private static int tradeIndex(double v) {
		for (int i = TRADE_MIN.length - 1; i >= 0; i--) if (v >= TRADE_MIN[i]) return i;
		return 0;
	}

	/** "Off" and then every sound, for sound pickers where -1 means none. */
	private static String[] soundNames() {
		return java.util.stream.Stream.concat(java.util.stream.Stream.of("Off"), Fishing.SOUNDS.stream().map(Fishing.Sound::name)).toArray(String[]::new);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, boolean hover) {
		int bg = hover ? 0xFF3C4252 : 0xFF2C313D;
		g.fill(x + 1, y, x + w - 1, y + 14, bg);
		g.fill(x, y + 1, x + w, y + 13, bg);
		g.fill(x + 1, y + 13, x + w - 1, y + 14, 0x40000000);
	}

	private String fit(String s, int max) {
		if (font.width(s) <= max) return s;
		while (s.length() > 1 && font.width(s + "…") > max) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	// ---------- drawing ----------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		int acc = Hud.accent();
		pw = Math.min(width - 16, 460);
		ph = Math.min(height - 16, 300);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		hits.clear();
		tabHits.clear();

		// window
		Hud.panel(g, px, py, pw, ph, 0.97f, 0x1B1F2B, 0x11141C);
		g.fill(px + 1, py, px + pw - 1, py + 2, acc);
		// header: logo mark, name, tagline, close button
		g.fill(px + 10, py + 9, px + 16, py + 15, acc);
		g.fill(px + 12, py + 7, px + 14, py + 17, acc);
		g.pose().pushMatrix();
		g.pose().translate(px + 22, py + 7);
		g.pose().scale(1.5f, 1.5f);
		g.text(font, "Skyzen", 0, 0, TEXT);
		g.pose().popMatrix();
		g.text(font, "v" + SkyzenClient.VERSION, px + 22 + Math.round(font.width("Skyzen") * 1.5f) + 6, py + 12, DIM);
		String tag = Config.get().allOff ? "EVERYTHING OFF" : "SkyBlock helper";
		int cx = px + pw - 20;
		closeBtn = new int[]{cx, py + 7, 14, 14};
		boolean overClose = mouseX >= cx && mouseX < cx + 14 && mouseY >= py + 7 && mouseY < py + 21;
		g.text(font, tag, cx - 8 - font.width(tag), py + 11, Config.get().allOff ? 0xFFFF6B6B : DIM);
		g.fill(cx, py + 7, cx + 14, py + 21, overClose ? 0xFFE5484D : 0xFF2C313D);
		g.centeredText(font, "✕", cx + 7, py + 10, TEXT);
		g.fill(px + 1, py + HEADER, px + pw - 1, py + HEADER + 1, LINE);

		// sidebar
		int sy = py + HEADER + 1;
		g.fill(px + 1, sy, px + SIDE, py + ph - 1, 0x22000000);
		g.fill(px + SIDE, sy, px + SIDE + 1, py + ph - 1, LINE);
		// tabs sit 22 apart, closer if the window is too short for all of them
		int step = Math.max(10, Math.min(22, (py + ph - 6 - (sy + 6)) / tabs.size()));
		int th = step - 2, tpad = (th - 8) / 2;
		for (int i = 0; i < tabs.size(); i++) {
			int ty = sy + (step == 22 ? 8 : 6) + i * step;
			boolean sel = i == tab, over = mouseX >= px && mouseX < px + SIDE && mouseY >= ty && mouseY < ty + th;
			if (sel) {
				g.fill(px + 1, ty, px + SIDE, ty + th, 0x30FFFFFF);
				g.fill(px + 1, ty, px + 3, ty + th, acc);
			} else if (over) g.fill(px + 1, ty, px + SIDE, ty + th, 0x18FFFFFF);
			g.text(font, tabs.get(i).icon(), px + 10, ty + tpad, sel ? acc : DIM);
			g.text(font, tabs.get(i).name(), px + 24, ty + tpad, sel ? 0xFFFFFFFF : TEXT);
			tabHits.add(new int[]{px, ty, SIDE, th, i});
		}

		// rows
		List<Row> rows = tabs.get(tab).rows();
		int cx0 = px + SIDE + 12, cw = pw - SIDE - 24;
		int top = py + HEADER + 8, bottom = py + ph - FOOTER - 4;
		int visible = Math.max(1, (bottom - top) / ROW);
		maxScroll = Math.max(0, rows.size() - visible);
		scroll = Math.max(0, Math.min(scroll, maxScroll));
		g.text(font, tabs.get(tab).name(), cx0, top - 1, acc);
		top += 12;
		visible = Math.max(1, (bottom - top) / ROW);
		maxScroll = Math.max(0, rows.size() - visible);
		scroll = Math.max(0, Math.min(scroll, maxScroll));
		for (int i = scroll; i < Math.min(rows.size(), scroll + visible); i++) {
			Row r = rows.get(i);
			int ry = top + (i - scroll) * ROW;
			boolean rowHover = mouseX >= cx0 - 4 && mouseX < cx0 + cw + 4 && mouseY >= ry && mouseY < ry + ROW - 2;
			if (rowHover) g.fill(cx0 - 4, ry, cx0 + cw + 4, ry + ROW - 2, 0x12FFFFFF);
			int ctrlW = r.controlWidth(), ctrlX = cx0 + cw - ctrlW, ctrlY = ry + (ROW - 2 - 12) / 2;
			int textW = cw - ctrlW - 10;
			g.text(font, fit(r.label, textW), cx0, ry + 4, TEXT);
			g.text(font, fit(r.desc.get(), textW), cx0, ry + 15, DIM);
			boolean ctrlHover = mouseX >= ctrlX - 2 && mouseX < ctrlX + ctrlW + 2 && mouseY >= ctrlY - 2 && mouseY < ctrlY + 14;
			r.drawControl(g, ctrlX, ctrlY, ctrlHover);
			hits.add(new Hit(r, ctrlX - 2, ctrlY - 2, ctrlW + 4, 16));
			if (i < rows.size() - 1) g.fill(cx0, ry + ROW - 1, cx0 + cw, ry + ROW, 0x10FFFFFF);
		}
		if (maxScroll > 0) {
			String more = scroll < maxScroll ? "▾ scroll for more" : "▴ scroll up";
			g.text(font, more, cx0 + cw - font.width(more), bottom + 2, DIM);
		}
		// footer
		g.text(font, "Esc to close · changes save by themselves", cx0, py + ph - FOOTER + 2, 0xFF6B7180);
	}

	// ---------- input ----------

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		double mx = click.x(), my = click.y();
		if (mx >= closeBtn[0] && mx < closeBtn[0] + closeBtn[2] && my >= closeBtn[1] && my < closeBtn[1] + closeBtn[3]) {
			onClose();
			return true;
		}
		for (int[] t : tabHits) {
			if (mx >= t[0] && mx < t[0] + t[2] && my >= t[1] && my < t[1] + t[3]) {
				if (tab != t[4]) {
					tab = t[4];
					scroll = 0;
				}
				return true;
			}
		}
		for (Hit h : hits) {
			if (h.contains(mx, my)) {
				h.row().click(mx, my, h.x() + 2, h.w() - 4, click.button());
				Config.save();
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		if (dragging != null) {
			for (Hit h : hits) if (h.row() == dragging) dragging.drag(click.x(), h.x() + 2);
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if (dragging != null) {
			Runnable after = dragging.after;
			dragging = null;
			Config.save();
			if (after != null) after.run();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (verticalAmount != 0 && maxScroll > 0) {
			scroll = Math.max(0, Math.min(maxScroll, scroll + (verticalAmount < 0 ? 1 : -1)));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		lastTab = tab;
		Config.save();
		super.onClose();
	}
}
