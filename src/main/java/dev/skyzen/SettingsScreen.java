package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * /sz: the Skyzen settings window. Start typing and it searches every setting on every page. Pages sit in groups down the
 * side, settings sit on cards, and everything saves as soon as you change it.
 */
public class SettingsScreen extends Screen {
	private static final int SIDE = 104, HEADER = 32, ROW = 28, HEAD = 20, PAGE_STEP = 14;
	private static final int TEXT = 0xFFEDEAF6, DIM = 0xFF9D97B0, FAINT = 0xFF6E6880, LINE = 0x1CFFFFFF, KNOB = 0xFFF6F4FB, TRACK = 0xFF3B3650, CARD = 0x0FFFFFFF;
	private static int lastPage = 0;

	private record Page(String group, String name, String icon, String about, List<Row> rows) {
	}

	/** One line of what's showing: a heading or a setting, and how far down the list it sits. */
	private record Item(Row row, int page, int y, int h, boolean first, boolean last) {
	}

	/** Where something was drawn this frame, for clicks. */
	private record Hit(Row row, int x, int y, int w, int h, Runnable go) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Page> pages = new ArrayList<>();
	private final List<Hit> hits = new ArrayList<>(), sideHits = new ArrayList<>();
	private List<Item> items = List.of();
	private int contentH, found;
	private int page = lastPage;
	private String query = "";
	private EditBox search;
	/** Where the list is scrolled to, and where it's shown (it glides there). */
	private float scroll, shown, sideScroll, sideShown;
	private int maxScroll, maxSide;
	private int px, py, pw, ph, listTop, listBottom;
	private Slider dragging;
	private boolean draggingBar;
	/** The open drop-down list. */
	private Choice menu;
	private int menuX, menuY, menuFrom;
	private int[] menuBox = new int[4];
	private long openedAt, lastFrame;
	private long confirmClearUntil, confirmZealotUntil, confirmGambleUntil, confirmTimersUntil, confirmDungeonUntil, confirmKuudraUntil;

	public SettingsScreen() {
		super(Component.literal("Skyzen"));
		Config c = Config.get();
		List<Row> timerRows = new ArrayList<>(List.of(
				new Toggle("Timer box", () -> "Countdowns on screen.", () -> c.timerBox.enabled, v -> c.timerBox.enabled = v),
				new Choice("Timer sound", () -> "When a timer goes off.", () -> c.timerSound + 1, v -> c.timerSound = v - 1,
						() -> java.util.stream.Stream.concat(java.util.stream.Stream.of("Off"), Fishing.SOUNDS.stream().map(Fishing.Sound::name)).toArray(String[]::new),
						() -> {
							if (c.timerSound >= 0) Fishing.playAlert(c.timerSound);
						}),
				new Toggle("Timers on the alert page", () -> "Also on your second-screen page.", () -> c.timerAlertPage, v -> c.timerAlertPage = v),
				new Choice("Quick timer", () -> "How long the button below runs.", () -> c.timerQuick, v -> c.timerQuick = v, () -> Timers.QUICK_CHOICES, null),
				new Action("Start the quick timer", () -> "Starts a quick timer now.", () -> "Start", Timers::quick)));
		for (int i = 0; i < 5; i++) {
			int n = i;
			timerRows.add(new Action("Timer " + (i + 1), () -> Timers.describe(Timers.slot(n)), () -> Timers.slot(n) != null ? "Remove" : "",
					() -> Timers.removeTimer(Timers.slot(n))));
		}
		timerRows.add(new Action("Clear every timer", () -> "Removes all timers and alarms.", () -> System.currentTimeMillis() < confirmTimersUntil ? "Click again" : "Clear", () -> {
			if (System.currentTimeMillis() < confirmTimersUntil) {
				Timers.clear();
				confirmTimersUntil = 0;
			} else confirmTimersUntil = System.currentTimeMillis() + 3000;
		}));
		timerRows.add(new Info("Your own", () -> "/sz timer 10m Cake · /sz alarm 18:30 Jacob", () -> ""));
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
		pages.add(new Page("GENERAL", "Skyzen", "◉", "The big switch, your trophies and session extras.", List.of(
				new Toggle("Turn everything off", () -> "No HUD, alerts, glows or chat changes. /sz still opens this.", () -> c.allOff, v -> c.allOff = v),
				new Toggle("Update notes", () -> Updates.text(), () -> c.updateCheck, v -> c.updateCheck = v),
				new Action("Is Skyzen seeing the game?", () -> "Closes this and lists what it can read, in chat.", () -> "Check", () -> {
					minecraft.gui.setScreen(null);
					Check.show(Trackers::chat);
				}),
				new Head("Death recap"),
				new Toggle("Death recap", () -> "What killed you, your health graph, coins lost.", () -> c.deathRecap, v -> c.deathRecap = v),
				new Action("Try the death recap", () -> "Closes this and shows a test recap.", () -> "Test", () -> {
					minecraft.gui.setScreen(null);
					DeathRecap.test();
				}),
				new Head("Trophies and Wrapped"),
				new Toggle("New card notes", () -> "Drops the card in when you unlock a trophy.", () -> c.trophyToasts, v -> c.trophyToasts = v),
				new Action("Trophy binder", () -> Trophies.summary(), () -> "Open", () -> minecraft.gui.setScreen(new BinderScreen(this))),
				new Action("Card packs", Packs::summary, () -> "Open", () -> minecraft.gui.setScreen(new PackScreen(this))),
				new Toggle("Daily jobs", () -> "Three a day from what you play. Each pays a card pack.", () -> c.dailyJobs, v -> c.dailyJobs = v),
				new Action("Session Wrapped", () -> "Your session as story slides.", () -> "Show", () -> {
					minecraft.gui.setScreen(null);
					Trackers.chat(Component.literal("[SZ] " + Wrapped.toggle()).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
				}))));
		pages.add(new Page("GENERAL", "HUD", "▣", "Boxes on your screen, and how they look.", List.of(
				new Action("Layout", () -> "Drag, resize or hide the boxes.", () -> "Move boxes", () -> minecraft.gui.setScreen(new HudEditorScreen(this))),
				new Toggle("Keep boxes apart", () -> "Boxes that would cover each other slide down instead.", () -> c.hudStack, v -> c.hudStack = v),
				new Slider("Background", () -> "How solid the boxes are.", () -> c.hudOpacity, v -> c.hudOpacity = (float) v, 0.2, 1, 0.05, v -> Math.round(v * 100) + "%"),
				new Choice("Accent colour", () -> "Box headers and this window.", () -> c.accent, v -> c.accent = v, () -> Hud.ACCENT_NAMES, null),
				new Head("Boxes"),
				new Toggle("Flip alerts box", () -> "Your newest flips and the open key.", () -> c.flips.enabled, v -> c.flips.enabled = v),
				new Toggle("Stonks box", () -> "Time left, your bid and profit.", () -> c.stonks.enabled, v -> c.stonks.enabled = v),
				new Toggle("Stonks box only when needed", () -> "Hides it when no auction is on.", () -> c.stonksOnlyWhenActive, v -> c.stonksOnlyWhenActive = v))));
		pages.add(new Page("GENERAL", "Alerts", "!", "Bazaar, auctions, restarts and low health.", List.of(
				new Choice("Alert sound", () -> "For these alerts.", () -> c.notifySound + 1, v -> c.notifySound = v - 1, SettingsScreen::soundNames, () -> {
					if (c.notifySound >= 0) Fishing.playAlert(c.notifySound);
				}),
				new Toggle("Alert page too", () -> "Also on your second-screen page.", () -> c.notifyPage, v -> c.notifyPage = v),
				new Action("Try an alert", () -> "Shows a test alert.", () -> "Test", () -> Notify.alert("BUY ORDER FILLED", "64x Enchanted Diamond · test", 0xFF55FF55)),
				new Head("Bazaar"),
				new Toggle("Bazaar order filled", () -> "Your buy order or sell offer filled.", () -> c.notifyBazaar, v -> c.notifyBazaar = v),
				new Toggle("Watch my bazaar orders", () -> "Checked against the bazaar every minute.", () -> c.bzWatch, v -> c.bzWatch = v),
				new Toggle("Order outbid or undercut", () -> "When someone beats your order's price.", () -> c.bzWatchAlert, v -> c.bzWatchAlert = v),
				new Toggle("Bazaar orders box", () -> "Each order and whether it's still on top.", () -> c.bzBox.enabled, v -> c.bzBox.enabled = v),
				new Info("Orders watched", () -> "/sz orders lists them.", () -> String.valueOf(Config.get().bzOrders.size())),
				new Head("Auctions"),
				new Toggle("Auction sold", () -> "Someone bought your auction.", () -> c.notifyAuction, v -> c.notifyAuction = v),
				new Toggle("Outbid on an auction", () -> "Someone outbid you.", () -> c.notifyOutbid, v -> c.notifyOutbid = v),
				new Head("Staying alive"),
				new Toggle("Server restart", () -> "Countdown so you can warp out in time.", () -> c.notifyRestart, v -> c.notifyRestart = v),
				new Choice("Low health warning", () -> "Red glow round the screen and a sound.", () -> c.lowHealth, v -> c.lowHealth = v, () -> Notify.HEALTH_CHOICES, null))));
		pages.add(new Page("GENERAL", "Chat", "✎", "Hides the spam. Nothing you need goes missing.", chatRows));
		pages.add(new Page("GENERAL", "Timers", "◷", "Countdowns and alarms.", timerRows));
		pages.add(new Page("MONEY", "Flips", "◆", "Flip alerts from your Skyzen page.", List.of(
				new Toggle("Flip alerts in chat", () -> "New flips from the page, with [OPEN].", () -> c.chatAlerts, v -> c.chatAlerts = v),
				new Toggle("Alert sound", () -> "A chime when a new flip comes in.", () -> c.alertSound, v -> c.alertSound = v),
				new Toggle("Hotbar line", () -> "The newest flip, above your hotbar.", () -> c.actionBar, v -> c.actionBar = v),
				new Info("Open-flip key", () -> "Change it in Controls > Key Binds.", () -> Flips.keyName().getString()),
				new Info("Web page link", () -> "Local link on port " + LinkServer.PORT + ".", Flips::linkStatus),
				new Action("Skyzen page", () -> "Opens the flip finder page.", () -> "Open page", SkyzenClient::openPage))));
		pages.add(new Page("MONEY", "Stonks", "▲", "Stock of Stonks bids and profit.", List.of(
				new Choice("Value stocks at", () -> "Bazaar price used for profit.", () -> "insta".equals(c.priceMode) ? 1 : 0, v -> c.priceMode = v == 1 ? "insta" : "offer",
						() -> new String[]{"Sell offer", "Instant sell"}, null),
				new Choice("Warn before it ends", () -> "Title, bell and the alert page.", () -> c.stonksWarn, v -> c.stonksWarn = v, () -> Stonks.WARN_CHOICES, null),
				new Info("Round ends", Stonks::endSource, () -> {
					long e = Stonks.roundEnd();
					return e > System.currentTimeMillis() ? "in " + Stonks.until(e) : "no round on";
				}),
				new Action("Try the warning", () -> "Shows a test warning.", () -> "Test warning", Stonks::testWarning),
				new Info("Stock price", () -> "On the bazaar, after tax.", () -> Stonks.value() > 0 ? Stonks.coins(Stonks.value() * (1 - Stonks.BZ_TAX)) : "loading…"),
				new Info("Total profit", () -> "Rounds you bid in.", () -> {
					double[] t = Stonks.totals();
					return t[1] > 0 ? Stonks.signed(t[0]) + " · " + (int) t[1] + " round" + (t[1] == 1 ? "" : "s") : "no rounds yet";
				}),
				new Info("Mayor", () -> "Needs Diaz with Stock Exchange.", () -> !Stonks.exchangeKnown ? "checking…" : Stonks.exchangeOn ? "Stock Exchange is on" : Stonks.mayorName.isEmpty() ? "not running" : Stonks.mayorName + ", not running"),
				new Action("Stonks history", () -> "Deletes your saved rounds.", () -> System.currentTimeMillis() < confirmClearUntil ? "Click again" : "Clear history", () -> {
					if (System.currentTimeMillis() < confirmClearUntil) {
						Config.get().rounds.clear();
						confirmClearUntil = 0;
					} else confirmClearUntil = System.currentTimeMillis() + 3000;
				}))));
		pages.add(new Page("MONEY", "Drops", "★", "Only makes a fuss about drops that are worth something.", List.of(
				new Choice("Rare drop alerts", () -> "Title and sound for drops worth enough (below).", () -> c.rareDrops, v -> c.rareDrops = v, () -> Catches.DROP_CHOICES, null),
				new Choice("Alert for drops worth", () -> "The whole drop, at bazaar or lowest BIN price.", () -> c.rareDropMin, v -> c.rareDropMin = v, () -> Drops.MIN_CHOICES, null),
				new Toggle("Title for rare catches and drops", () -> "Name in its rarity colour.", () -> c.rareTitle, v -> c.rareTitle = v),
				new Toggle("Sound for rare catches and drops", () -> "Different from the bite sound.", () -> c.rareSound, v -> c.rareSound = v),
				new Choice("Rare catch sound: which", () -> "Click for the list, right-click for the next one.", () -> c.rareSoundType, v -> c.rareSoundType = v,
						() -> Fishing.SOUNDS.stream().map(Fishing.Sound::name).toArray(String[]::new), () -> Fishing.playAlert(c.rareSoundType)),
				new Slider("Alert loudness", () -> "Rare catches, Stonks, gambling wins.", () -> c.alertLoudness,
						v -> c.alertLoudness = (int) Math.round(v), 5, 300, 5, v -> Math.round(v) + "%", () -> Fishing.playAlert(c.rareSoundType)),
				new Head("Drop cards"),
				new Choice("Drop cards", () -> "Big drops are dealt to you as a flipping card.", () -> c.dropCards, v -> c.dropCards = v, () -> DropCard.MIN_CHOICES, null),
				new Action("Try a drop card", () -> "Closes this and deals a test card.", () -> "Deal", () -> {
					minecraft.gui.setScreen(null);
					DropCard.test();
				}),
				new Info("Cards so far", () -> "Your best: " + (c.dropCardBestName.isEmpty() ? "none yet" : c.dropCardBestName + " (" + Flips.coins(c.dropCardBest) + ")"), () -> String.valueOf(c.dropCardSerial)),
				new Action("Best pulls", () -> "Your 27 dearest, at the back of the binder.", () -> "Open", () -> minecraft.gui.setScreen(new BinderScreen(this, BinderScreen.PULLS))))));
		pages.add(new Page("MONEY", "Gambling", "$", "Dragons, dice, Divan runs and the loot wheel.", List.of(
				new Head("Dragon loot wheel"),
				new Toggle("Dragon loot wheel", () -> "Waits for your loot, then lands on what you got.", () -> c.wheelEnabled, v -> c.wheelEnabled = v),
				new Choice("Wheel spin length", () -> "How long the wheel takes to land.", () -> c.wheelSpeed, v -> c.wheelSpeed = v, () -> LootWheel.SPEEDS, null),
				new Toggle("Hide dragon loot on the ground", () -> "Dragon loot stays invisible till you pick it up.", () -> c.hideDragonLoot, v -> c.hideDragonLoot = v),
				new Toggle("Wheel ticking", () -> "Clicks as it spins.", () -> c.wheelTicks, v -> c.wheelTicks = v),
				new Choice("Wheel position", () -> "Where on screen.", () -> c.wheelPosition, v -> c.wheelPosition = v, () -> LootWheel.POSITIONS, null),
				new Slider("Wheel size", () -> "Bigger or smaller.", () -> c.wheelSize, v -> c.wheelSize = (int) Math.round(v), 50, 160, 10, v -> Math.round(v) + "%", null),
				new Action("Try the wheel", () -> "Closes this and spins a test wheel.", () -> "Spin", () -> LootWheel.test(null)),
				new Head("Nucleus scratch card and slot machine"),
				new Choice("After a Divan run", () -> "How your Crystal Nucleus loot is shown off.", () -> c.nucleusShow, v -> c.nucleusShow = v, () -> NucleusCard.CHOICES, null),
				new Toggle("Scratch it yourself", () -> "You hold the drill. Off: the card drills itself at the side.", () -> c.nucleusByHand, v -> c.nucleusByHand = v),
				new Action("Try the scratch card", () -> "Closes this and brings up a made-up geode.", () -> "Scratch", NucleusCard::test),
				new Action("Try the slot machine", () -> "Closes this and pulls the lever.", () -> "Spin", SlotMachine::test),
				new Head("Tracker"),
				new Toggle("Gambling box", () -> "Spent, done and made for each.", () -> c.gambleBox.enabled, v -> c.gambleBox.enabled = v),
				new Toggle("Box only while gambling", () -> "End, Crystal Hollows, or 30 min after.", () -> c.gambleOnlyWhenUsed, v -> c.gambleOnlyWhenUsed = v),
				new Toggle("Track dragons", () -> "Eyes you place, loot you pick up.", () -> c.gambleDragons, v -> c.gambleDragons = v),
				new Toggle("Track Archfiend Dice", () -> "Rolls, 6s and 7s, from your purse.", () -> c.gambleDice, v -> c.gambleDice = v),
				new Toggle("Track Divan runs", () -> "Crystal Nucleus loot bundles.", () -> c.gambleNucleus, v -> c.gambleNucleus = v),
				new Toggle("Results in chat", () -> "After each dragon and Divan run.", () -> c.gambleChat, v -> c.gambleChat = v),
				new Choice("Value loot at", () -> "Bazaar price, Zealots and gambling.", () -> "insta".equals(c.trackPriceMode) ? 1 : 0, v -> c.trackPriceMode = v == 1 ? "insta" : "offer",
						() -> new String[]{"Sell offer", "Instant sell"}, null),
				new Info("Dragons", () -> "Done, then profit.", () -> Gamble.shortLine(c.gamble.dragons)),
				new Info("Dice", () -> "Rolls, then profit.", () -> Gamble.shortLine(c.gamble.dice)),
				new Info("Divan runs", () -> "Runs, then profit.", () -> Gamble.shortLine(c.gamble.nucleus)),
				new Action("Clear gambling numbers", () -> "Clears all gambling numbers.", () -> System.currentTimeMillis() < confirmGambleUntil ? "Click again" : "Clear", () -> {
					if (System.currentTimeMillis() < confirmGambleUntil) {
						Gamble.clearAll();
						confirmGambleUntil = 0;
					} else confirmGambleUntil = System.currentTimeMillis() + 3000;
				}))));
		pages.add(new Page("MONEY", "Items", "◈", "Prices and marks on your items.", List.of(
				new Head("Prices on tooltips"),
				new Toggle("Prices on items", () -> "Bazaar, lowest BIN on every tooltip.", () -> c.priceTooltips, v -> c.priceTooltips = v),
				new Toggle("Bazaar price on items", () -> "Buy and sell price.", () -> c.tipBazaar, v -> c.tipBazaar = v),
				new Toggle("Lowest BIN on items", () -> "For auction house items.", () -> c.tipBin, v -> c.tipBin = v),
				new Toggle("NPC price on items", () -> "What an NPC pays.", () -> c.tipNpc, v -> c.tipNpc = v),
				new Toggle("Price of the whole stack", () -> "Price ×64 when you have a stack.", () -> c.tipStack, v -> c.tipStack = v),
				new Info("Value key", () -> "In a chest or backpack. Change in Key Binds.", () -> SkyzenClient.valueKey == null ? "V" : SkyzenClient.valueKey.getTranslatedKeyMessage().getString()),
				new Toggle("NPC pays more", () -> "Green bar when an NPC beats the market.", () -> c.npcMarker, v -> c.npcMarker = v),
				new Toggle("Shop value", () -> "Coins per Bit, Copper, Mote, Pelt, North Star.", () -> c.shopValue, v -> c.shopValue = v),
				new Toggle("Upgrades left", () -> "Books, recomb, Art of War and the cost, on tooltips.", () -> c.upgradeTips, v -> c.upgradeTips = v),
				new Head("Accessories"),
				new Toggle("Missing enrichment", () -> "Legendary+ accessories without one get coloured.", () -> c.enrichHighlight, v -> c.enrichHighlight = v),
				new Choice("Enrichment colour", () -> "Fills the slot behind the accessory.", () -> c.enrichColour, v -> c.enrichColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Missing recombobulator", () -> "Bar on accessories a recomb would power up.", () -> c.recombHighlight, v -> c.recombHighlight = v),
				new Choice("Recombobulator colour", () -> "The bar along the top of the slot.", () -> c.recombColour, v -> c.recombColour = v, () -> Slayer.COLOURS, null),
				new Info("Accessory bag", () -> "Open every page, then /sz mp.", Gear::mpText),
				new Head("Inventory"),
				new Toggle("Drop guard", () -> "First Q on a valuable item is held back.", () -> c.dropGuard, v -> c.dropGuard = v),
				new Choice("Guard items worth", () -> "Press Q twice to drop one of these.", () -> c.dropGuardLimit, v -> c.dropGuardLimit = v, () -> DropGuard.LIMIT_CHOICES, null),
				new Toggle("Inventory full warning", () -> "Title and sound when it fills up.", () -> c.invFullWarn, v -> c.invFullWarn = v),
				new Toggle("Inventory box", () -> "Free slots when nearly full, and your stash.", () -> c.invBox.enabled, v -> c.invBox.enabled = v),
				new Head("Coins and trading"),
				new Toggle("Trade chat prices", () -> "The real price under trade messages.", () -> c.tradeCheck, v -> c.tradeCheck = v),
				new Choice("Trade prices from", () -> "Smaller items are left alone.", () -> tradeIndex(c.tradeMinValue), v -> c.tradeMinValue = TRADE_MIN[v], () -> new String[]{"100k+", "1M+", "10M+", "100M+"}, null),
				new Toggle("Coin log", () -> "Why your purse changed. /sz coins", () -> c.coinLog, v -> c.coinLog = v),
				new Toggle("Coin box", () -> "The last few changes on screen.", () -> c.coinBox.enabled, v -> c.coinBox.enabled = v),
				new Info("Coins this session", () -> "By reason in /sz coins.", CoinLog::text),
				new Toggle("Goal box", () -> "/sz goal coins 100m, bosses 50, xp farming 5m.", () -> c.goalBox.enabled, v -> c.goalBox.enabled = v),
				new Info("Goal", () -> "Progress counts from when you set it.", Goals::text),
				new Info("/sz calc 64*1.2m", () -> "Calculator with k, m and b.", () -> ""))));
		pages.add(new Page("MONEY", "Chests", "■", "Finds the most valuable chest on your island.", List.of(
				new Toggle("Remember chests", () -> "Saves what's in chests you open on your island.", () -> c.chestTracking, v -> c.chestTracking = v),
				new Toggle("Best chest box", () -> "Value, best item and an arrow to it.", () -> c.chestBox.enabled, v -> c.chestBox.enabled = v),
				new Toggle("Beam on the best chest", () -> "A box, a beam and its value, through walls.", () -> c.chestParticles, v -> c.chestParticles = v),
				new Info("Best chest", () -> "Open your chests to fill this in.", Chests::bestText),
				new Info("Chests saved", () -> "/sz chests lists the top 10.", Chests::savedText),
				new Action("Saved chests", () -> "Forgets this profile's chests.", () -> "Forget", Chests::clear))));
		pages.add(new Page("COMBAT", "Slayer", "⚔", "Bosses, kill times and RNG odds.", List.of(
				new Toggle("Slayer box", () -> "Boss health, phase, fight time, bosses/h.", () -> c.slayerBox.enabled, v -> c.slayerBox.enabled = v),
				new Toggle("Kill time in chat", () -> "Spawn-to-kill time and your PB.", () -> c.slayerKillChat, v -> c.slayerKillChat = v),
				new Toggle("Kill time to party", () -> "Puts it in party chat too.", () -> c.slayerPartyChat, v -> c.slayerPartyChat = v),
				new Toggle("Boss spawn alert", () -> "Title and sound when yours spawns.", () -> c.slayerSpawnAlert, v -> c.slayerSpawnAlert = v),
				new Toggle("Mini-boss alert", () -> "When a slayer mini-boss spawns.", () -> c.slayerMinibossAlert, v -> c.slayerMinibossAlert = v),
				new Choice("Slayer alert sound", () -> "For spawns and mini-bosses.", () -> c.slayerSound + 1, v -> c.slayerSound = v - 1, SettingsScreen::soundNames, () -> {
					if (c.slayerSound >= 0) Fishing.playAlert(c.slayerSound);
				}),
				new Toggle("Slayer profit line", () -> "Drops count as \"Slayer\" in the profit box.", () -> c.slayerProfit, v -> c.slayerProfit = v),
				new Toggle("Pace ghost and DPS", () -> "Ahead or behind your PB fight, live.", () -> c.slayerPaceOn, v -> c.slayerPaceOn = v),
				new Head("RNG meter"),
				new Info("RNG meter", () -> "/sz rng for the full odds.", RngMeter::text),
				new Toggle("RNG odds in the box", () -> "Meter, chance per boss, bosses left.", () -> c.rngHud, v -> c.rngHud = v),
				new Toggle("RNG line after each boss", () -> "Meter and odds in chat.", () -> c.rngChat, v -> c.rngChat = v),
				new Toggle("Drop luck in chat", () -> "For your slayer's own rare drops only.", () -> c.rngDropChat, v -> c.rngDropChat = v),
				new Slider("Extra Magic Find", () -> "Only if the menu's odds don't count yours.", () -> c.rngMagicFind, v -> c.rngMagicFind = (int) Math.round(v), 0, 500, 10, v -> Math.round(v) + ""),
				new Head("Sven Packmaster"),
				new Toggle("Possessed wolf glow", () -> "T5 Sven: outlines the wolf the soul is in.", () -> c.svenHighlight, v -> c.svenHighlight = v),
				new Choice("Wolf glow colour", () -> "Colour of the outline.", () -> c.svenColour, v -> c.svenColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Only my boss", () -> "Off: other players' bosses near you too.", () -> c.svenOnlyMine, v -> c.svenOnlyMine = v),
				new Toggle("Possessed wolf title", () -> "Its name big on screen when the soul jumps.", () -> c.svenTitle, v -> c.svenTitle = v),
				new Info("Possessed now", () -> "/sz sven for details.", Slayer::possessedText),
				new Head("Your numbers"),
				new Info("Slayer session", () -> "/sz slayer for everything.", SlayerTracker::sessionText),
				new Info("Slayer personal best", () -> "Spawn to kill, per boss and tier.", SlayerTracker::pbText),
				new Action("Reset the slayer session", () -> "Starts bosses/h and XP/h again.", () -> "Reset", SlayerTracker::resetSession),
				new Action("Glow test", () -> "Outlines the nearest mob for 10s.", () -> "Test", () -> Trackers.chat(Component.literal("[SZ] " + Slayer.glowTest()).withStyle(ChatFormatting.GOLD))),
				new Action("Record a fight", () -> "Saves 3 min of mobs and chat to a file.", () -> Recorder.active() ? "Stop" : "Record",
						() -> Trackers.chat(Component.literal("[SZ] " + (Recorder.active() ? Recorder.stop() : Recorder.start(180))).withStyle(ChatFormatting.GOLD))))));
		pages.add(new Page("COMBAT", "Mobs", "◎", "Outlines the mobs you care about.", List.of(
				new Toggle("Your slayer boss", () -> "Outlined through walls.", () -> c.hlBoss, v -> c.hlBoss = v),
				new Choice("Your boss: colour", () -> "For your boss.", () -> c.hlBossColour, v -> c.hlBossColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Slayer mini-bosses", () -> "Revenant Champion, Sven Alpha and the rest.", () -> c.hlMiniboss, v -> c.hlMiniboss = v),
				new Choice("Mini-bosses: colour", () -> "For mini-bosses.", () -> c.hlMinibossColour, v -> c.hlMinibossColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Rare sea creatures", () -> "Legendary and Mythic: Jawbus, Thunder...", () -> c.hlSea, v -> c.hlSea = v),
				new Choice("Sea creatures: colour", () -> "For sea creatures.", () -> c.hlSeaColour, v -> c.hlSeaColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Diana rare mobs", () -> "Minos Inquisitor and friends.", () -> c.hlDiana, v -> c.hlDiana = v),
				new Choice("Diana mobs: colour", () -> "For Diana mobs.", () -> c.hlDianaColour, v -> c.hlDianaColour = v, () -> Slayer.COLOURS, null),
				new Toggle("Your own list", () -> "/sz highlight add <name>", () -> c.hlCustomOn, v -> c.hlCustomOn = v),
				new Choice("Your list: colour", () -> "For your list.", () -> c.hlCustomColour, v -> c.hlCustomColour = v, () -> Slayer.COLOURS, null),
				new Info("Your list", () -> "Any part of the mob's name works.", Highlights::listText),
				new Info("Outlined now", () -> "Mobs within 48 blocks.", () -> String.valueOf(Highlights.total())),
				new Action("Glow test", () -> "Outlines the nearest mob for 10s.", () -> "Test", () -> Trackers.chat(Component.literal("[SZ] " + Slayer.glowTest()).withStyle(ChatFormatting.GOLD))))));
		pages.add(new Page("COMBAT", "Zealots", "✦", "Kills, pity and Summoning Eyes.", List.of(
				new Toggle("Zealot box", () -> "Kills, pity meter, eyes, coins made.", () -> c.zealotBox.enabled, v -> c.zealotBox.enabled = v),
				new Toggle("Zealot box only in the End", () -> "Or for 5 min after your last kill.", () -> c.zealotOnlyInEnd, v -> c.zealotOnlyInEnd = v),
				new Toggle("Zealot profit", () -> "Eyes and drops, and coins per hour.", () -> c.zealotProfit, v -> c.zealotProfit = v),
				new Toggle("Special Zealot alert", () -> "A chat line and the alert page.", () -> c.zealotAlert, v -> c.zealotAlert = v),
				new Choice("Average per eye", () -> "Kills per Summoning Eye.", () -> c.zealotAvgAllTime ? 0 : 1, v -> c.zealotAvgAllTime = v == 0,
						() -> new String[]{"All time", "Last 50 eyes"}, null),
				new Toggle("All-time totals", () -> "Total eyes and kills, from your Bestiary.", () -> c.zealotTotals, v -> c.zealotTotals = v),
				new Head("Your numbers"),
				new Info("Bestiary totals", () -> "Open /be → The End → Zealot once.", () -> Zealots.lifeEyes() >= 0
						? Trackers.num(Zealots.lifeEyes()) + " eyes · " + Trackers.num(Math.max(0, Zealots.lifeKills())) + " kills" : "not loaded yet"),
				new Info("Kills read from", () -> "Tab list widgets: Bestiary, Pity.", Zealots::sourceText),
				new Info("Pity meter", () -> "400 kills guarantee a Special Zealot.", () -> (Zealots.pity >= 0 ? "" : "~") + Zealots.pityNow() + "/" + (Zealots.pity >= 0 ? Zealots.pityMax : 400)),
				new Info("All-time Zealots", () -> "Kills and Summoning Eyes.", () -> Trackers.num(c.zealots.kills) + " kills · " + Trackers.num(c.zealots.eyes) + " eyes"),
				new Action("Zealot session", () -> "Restarts the per-hour numbers.", () -> "Reset session", Zealots::resetSession),
				new Action("Clear Zealot numbers", () -> "Clears all Zealot numbers.", () -> System.currentTimeMillis() < confirmZealotUntil ? "Click again" : "Clear", () -> {
					if (System.currentTimeMillis() < confirmZealotUntil) {
						Zealots.clearAll();
						confirmZealotUntil = 0;
					} else confirmZealotUntil = System.currentTimeMillis() + 3000;
				}))));
		pages.add(new Page("COMBAT", "Diana", "☽", "Your burrow score, rare mob odds and scratch cards.", List.of(
				new Toggle("Diana tracker", () -> "Counts burrows, mobs, treasure and drops from chat.", () -> c.dianaOn, v -> c.dianaOn = v),
				new Toggle("Diana box", () -> "Pace, chains, mobs since each rare one, coins made.", () -> c.dianaBox.enabled, v -> c.dianaBox.enabled = v),
				new Slider("Your Tracking", () -> "Makes rare mobs likelier. Used for your odds and luck.", () -> c.dianaTracking, v -> c.dianaTracking = (int) Math.round(v), 0, 200, 5, v -> Math.round(v) + "%"),
				new Head("Scratch cards"),
				new Choice("Scratch card", () -> "What those burrows were worth, scratched off.", () -> c.dianaCards, v -> c.dianaCards = v, () -> Diana.CARD_CHOICES, null),
				new Action("Try a scratch card", () -> "Closes this and scratches a made-up one.", () -> "Scratch", ScratchCard::test),
				new Head("Your numbers"),
				new Info("This event", () -> "/sz diana for all of it, with your luck.", Diana::text),
				new Action("Fill in your past events", () -> Diana.importNote.isEmpty() ? "Reads the logs Minecraft kept. Nothing leaves your PC." : Diana.importNote, () -> Diana.importing ? "Reading…" : "Read logs", () -> Trackers.chat(Component.literal("[SZ] " + Diana.startImport()).withStyle(ChatFormatting.GOLD))))));
		pages.add(new Page("COMBAT", "Dungeons", "♜", "Run splits, and help for F7 and M7.", List.of(
				new Toggle("Run splits", () -> "Blood, boss, F7 phases, from Mort's line.", () -> c.dungeonSplits, v -> c.dungeonSplits = v),
				new Toggle("Splits box", () -> "Each split, ahead or behind your PB.", () -> c.dungeonBox.enabled, v -> c.dungeonBox.enabled = v),
				new Toggle("Dungeon time in chat", () -> "Total, blood and boss times at the end.", () -> c.dungeonChat, v -> c.dungeonChat = v),
				new Info("Dungeon personal best", () -> "/sz dungeon lists every floor.", Dungeons::pbText),
				new Action("Dungeon personal bests", () -> "Forgets every dungeon PB.", () -> System.currentTimeMillis() < confirmDungeonUntil ? "Click again" : "Forget", () -> {
					if (System.currentTimeMillis() < confirmDungeonUntil) {
						Config.get().dungeonPbs.clear();
						confirmDungeonUntil = 0;
					} else confirmDungeonUntil = System.currentTimeMillis() + 3000;
				}),
				new Head("F7 and M7 boss"),
				new Toggle("F7 / M7 boss help", () -> "Terminal plan, PY timer, boss box, P3 report.", () -> c.goldorEnabled, v -> c.goldorEnabled = v),
				new Toggle("Terminal plan", () -> "Outlines your class's terminals in each P3 section.", () -> c.terminalPlan, v -> c.terminalPlan = v),
				new Choice("Terminal split", () -> "M7 Guides: the community split by class.", () -> c.goldorPreset, v -> c.goldorPreset = v, () -> Goldor.PRESETS, null),
				new Choice("Your class", () -> "Auto reads it from the tab list.", () -> c.dungeonClass, v -> c.dungeonClass = v, () -> Goldor.CLASS_CHOICES, null),
				new Info("Class now", () -> "/sz p3 lists your jobs in every section.", () -> Goldor.myClass() == null ? "unknown" : Goldor.myClass()),
				new Toggle("PY crush timer", () -> "Big countdown to crushing Storm under purple.", () -> c.pyTimer, v -> c.pyTimer = v),
				new Toggle("F7 boss box", () -> "Storm pad and lightning, Goldor tick, P3 progress.", () -> c.goldorBox.enabled, v -> c.goldorBox.enabled = v),
				new Toggle("P3 report card", () -> "Section times and who did what, at the Core.", () -> c.p3Report, v -> c.p3Report = v),
				new Toggle("Terminal times in chat", () -> "How long each of your terminals took, with PBs.", () -> c.termTimesChat, v -> c.termTimesChat = v),
				new Action("P3 report + PY timer", () -> "Closes this and shows a sample of both.", () -> "Test", () -> {
					minecraft.gui.setScreen(null);
					Goldor.test();
				}))));
		pages.add(new Page("COMBAT", "Kuudra", "☄", "From fishing up supplies to the lair.", List.of(
				new Toggle("Kuudra box", () -> "Phase times, supplies, build and boss health.", () -> c.kuudraBox.enabled, v -> c.kuudraBox.enabled = v),
				new Toggle("Kuudra time in chat", () -> "Every phase at the end of a run.", () -> c.kuudraChat, v -> c.kuudraChat = v),
				new Info("Right now", () -> "What Skyzen can see of your run.", Kuudra::status),
				new Head("Supplies"),
				new Toggle("Supplies and fuel cells", () -> "A box and beam on each. Green is safe, red is in reach.", () -> c.kuudraSupplies, v -> c.kuudraSupplies = v),
				new Toggle("Drop-off piles", () -> "The ones still empty, then how far each is built.", () -> c.kuudraPiles, v -> c.kuudraPiles = v),
				new Toggle("Tentacle reach", () -> "A ring where each tentacle can grab you.", () -> c.kuudraTentacles, v -> c.kuudraTentacles = v),
				new Toggle("Pickup guard", () -> "Stand still / look away while picking up.", () -> c.kuudraPickup, v -> c.kuudraPickup = v),
				new Toggle("Safe spots", () -> "Marks the spots no tentacle reaches.", () -> c.kuudraSafeSpots, v -> c.kuudraSafeSpots = v),
				new Head("Slam zones"),
				new Toggle("Slam zone warning", () -> "Finds the floor a tentacle is about to hit.", () -> c.kuudraDanger, v -> c.kuudraDanger = v),
				new Toggle("Slam zones on the floor", () -> "Filled in and outlined, with the safe floor in green.", () -> c.kuudraOutline, v -> c.kuudraOutline = v),
				new Toggle("MOVE! title", () -> "With an arrow to the nearest safe floor.", () -> c.kuudraTitle, v -> c.kuudraTitle = v),
				new Toggle("Kuudra warning sound", () -> "Your alert sound (Alerts tab).", () -> c.kuudraSound, v -> c.kuudraSound = v),
				new Head("Kuudra himself"),
				new Toggle("Boss outline and health", () -> "Through walls, once supplies are in.", () -> c.kuudraBoss, v -> c.kuudraBoss = v),
				new Toggle("Which way he came up", () -> "Infernal lair: AHEAD, LEFT, RIGHT or BEHIND YOU.", () -> c.kuudraDirection, v -> c.kuudraDirection = v),
				new Head("Personal bests"),
				new Info("Best Kuudra run", () -> "/sz kuudra lists every tier.", Kuudra::text),
				new Action("Kuudra personal bests", () -> "Forgets every Kuudra PB.", () -> System.currentTimeMillis() < confirmKuudraUntil ? "Click again" : "Forget", () -> {
					if (System.currentTimeMillis() < confirmKuudraUntil) {
						Config.get().kuudraPbs.clear();
						confirmKuudraUntil = 0;
					} else confirmKuudraUntil = System.currentTimeMillis() + 3000;
				}))));
		pages.add(new Page("SKILLS", "Fishing", "≈", "Bite sounds, rare catches and Icy Sinkers.", List.of(
				new Head("Bites"),
				new Toggle("Custom bite sound", () -> "Plays when \"!!!\" shows over your bobber.", () -> c.biteSound, v -> c.biteSound = v),
				new Choice("Bite sound", () -> "Click for the list, right-click for the next one.", () -> c.biteSoundType, v -> c.biteSoundType = v,
						() -> Fishing.SOUNDS.stream().map(Fishing.Sound::name).toArray(String[]::new), Fishing::preview),
				new Slider("Bite loudness", () -> Fishing.loudnessHint(c.biteLoudness), () -> c.biteLoudness, v -> c.biteLoudness = (int) Math.round(v), 5, 300, 5,
						v -> Math.round(v) + "%", Fishing::preview),
				new Slider("Bite pitch", () -> "Higher cuts through noise.", () -> c.bitePitch, v -> c.bitePitch = (float) v, 0.5, 2, 0.05, v -> String.format("%.2f×", v), Fishing::preview),
				new Action("Try the bite sound", () -> "Plays your bite sound now.", () -> "Test sound", Fishing::preview),
				new Toggle("Mute Hypixel's bite sound", Fishing::learnedText, () -> c.muteHypixelBite, v -> c.muteHypixelBite = v),
				new Toggle("Flash REEL! on screen", () -> "Big red REEL! in the middle.", () -> c.biteFlash, v -> c.biteFlash = v),
				new Action("Re-learn Hypixel's sound", () -> "If the wrong sound gets muted.", () -> "Forget", Fishing::forget),
				new Action("Alerts on another screen", () -> "Flashes and beeps on another monitor.", () -> "Open page", SkyzenClient::openAlerts),
				new Head("Rare catches"),
				new Choice("Rare sea creatures", () -> "Alerts when one spawns.", () -> c.rareCreatures, v -> c.rareCreatures = v, () -> Catches.CREATURE_CHOICES, null),
				new Choice("Trophy fish", () -> "Which tiers alert you.", () -> c.trophyFish, v -> c.trophyFish = v, () -> Catches.TROPHY_CHOICES, null),
				new Toggle("Great / Outstanding catch", () -> "Big treasure from fishing.", () -> c.bigTreasure, v -> c.bigTreasure = v),
				new Toggle("Double hook", () -> "Two creatures on one catch.", () -> c.doubleHook, v -> c.doubleHook = v),
				new Action("Try a rare catch", () -> "Shows a test alert here and on the alert page.", () -> "Test alert", Catches::test),
				new Info("Sea creatures known", () -> "From Hypixel's spawn messages.", () -> String.valueOf(Catches.creatureCount())),
				new Head("Icy Sinkers"),
				new Toggle("Icy Sinker counter", () -> "Counts sinkers and Frozen Steves.", () -> c.sinkerCounter, v -> c.sinkerCounter = v),
				new Choice("Sinker to party chat", () -> "When an Icy Sinker drops.", () -> c.sinkerParty, v -> c.sinkerParty = v, () -> Sinkers.PARTY_CHOICES, null),
				new Info("Icy Sinkers", () -> "/sz sinkers for more.", Sinkers::infoText),
				new Action("Sinkers to party", () -> "Sends your sinker count now.", () -> "Send", Sinkers::sendToParty),
				new Action("Frozen Steve count", () -> "Starts the Steve count again.", () -> "Reset", Sinkers::reset))));
		pages.add(new Page("SKILLS", "Skills", "⚒", "XP, levels and coins from grinding.", List.of(
				new Toggle("Skill box", () -> "Level, progress, XP/h, time to next level.", () -> c.skillBox.enabled, v -> c.skillBox.enabled = v),
				new Choice("Skills shown", () -> "One skill, or all you've trained.", () -> c.skillAllMode ? 1 : 0, v -> c.skillAllMode = v == 1,
						() -> new String[]{"Training now", "Every skill"}, null),
				new Toggle("Skill box only while training", () -> "Hides 5 min after your last XP.", () -> c.skillOnlyRecent, v -> c.skillOnlyRecent = v),
				new Choice("Pause XP/h after", () -> "Breaks don't drag your rate down.", () -> c.skillIdle, v -> c.skillIdle = v, () -> Skills.IDLE_CHOICES, null),
				new Toggle("Level-up alert", () -> "Title, sound and the alert page.", () -> c.skillLevelAlert, v -> c.skillLevelAlert = v),
				new Info("Training now", () -> "Turn on Skills in /widget for levels.", Skills::nowText),
				new Action("Skill session", () -> "Starts the XP and XP/h again.", () -> "Reset", Skills::reset),
				new Head("Profit"),
				new Toggle("Skill profit", () -> "Coins from what you collect per skill.", () -> c.profitEnabled, v -> c.profitEnabled = v),
				new Toggle("Profit in skill box", () -> "Coins and coins/h for that skill.", () -> c.profitInSkillBox, v -> c.profitInSkillBox = v),
				new Toggle("Overall profit box", () -> "Total, each skill, top items.", () -> c.profitBox.enabled, v -> c.profitBox.enabled = v),
				new Toggle("Profit box only while earning", () -> "Hides the profit box 5 min after.", () -> c.profitOnlyRecent, v -> c.profitOnlyRecent = v),
				new Toggle("Coins from kills", () -> "Mob coins right after skill XP.", () -> c.profitKillCoins, v -> c.profitKillCoins = v),
				new Choice("Value items at", () -> "Bazaar price for all trackers.", () -> "insta".equals(c.trackPriceMode) ? 1 : 0, v -> c.trackPriceMode = v == 1 ? "insta" : "offer",
						() -> new String[]{"Sell offer", "Instant sell"}, null),
				new Info("Profit this session", () -> "/sz profit for the full list.", Profit::sessionText),
				new Action("Profit session", () -> "Starts the profit tracker again.", () -> "Reset", Profit::reset),
				new Head("Pets"),
				new Toggle("Pet box", () -> "Your current pet and its level.", () -> c.petBox.enabled, v -> c.petBox.enabled = v),
				new Info("Pet now", () -> "Turn on the Pet widget in /widget for XP.", Pets::text))));
		pages.add(new Page("SKILLS", "Routes", "➹", "Etherwarp routes and waypoints.", List.of(
				new Head("Routes"),
				new Info("Route", () -> "/sz route lists them all.", Routes::text),
				new Choice("Built-in route", () -> "Galatea foraging routes, ready to go.", () -> c.routePreset, v -> c.routePreset = v, RoutePresets::names, null),
				new Action("Load built-in route", () -> RoutePresets.blurb(c.routePreset), () -> "Load", () -> Trackers.chat(RoutePresets.install(RoutePresets.ALL.get(Math.floorMod(c.routePreset, RoutePresets.ALL.size()))))),
				new Action("Record a route", () -> "Then etherwarp along it. Click again to save.", () -> Routes.recording != null ? "Stop + save" : "Start", () -> Trackers.chat(Routes.recording != null ? Routes.stopRecording() : Routes.startRecording("Route " + (c.routes.size() + 1)))),
				new Action("Paste a route", () -> "Skyblocker, Skytils or Coleweight, from your clipboard.", () -> "Import", () -> Trackers.chat(Routes.importClipboard("Pasted " + (c.routes.size() + 1)))),
				new Action("Share this route", () -> "Copies it (Coleweight format).", () -> "Copy", () -> Trackers.chat(Routes.exportClipboard(""))),
				new Action("Back to point 1", () -> "Restarts the lap clock.", () -> "Restart", Routes::restart),
				new Action("Route off", () -> "Hides the boxes and arrow.", () -> "Turn off", () -> Trackers.chat(Routes.off())),
				new Toggle("Route box", () -> "Next point, distance, lap time and splits.", () -> c.routeBox.enabled, v -> c.routeBox.enabled = v),
				new Toggle("Arrow under crosshair", () -> "Points at the next block.", () -> c.routeCompass, v -> c.routeCompass = v),
				new Toggle("Numbers over points", () -> "The next three, floating over them.", () -> c.routeLabels, v -> c.routeLabels = v),
				new Slider("Reached within", () -> "How close counts as there.", () -> c.routeReach, v -> c.routeReach = v, 1.5, 6, 0.5, v -> String.format("%.1fb", v)),
				new Info("/sz route record Figs", () -> "load, import, export, skip, back, delete…", () -> ""),
				new Head("Waypoints"),
				new Toggle("Waypoints from chat", () -> "Coordinates people post become beacons.", () -> c.wpFromChat, v -> c.wpFromChat = v),
				new Toggle("Waypoints from party and guild only", () -> "Off: all chat too (x: y: z: only).", () -> c.wpOnlyParty, v -> c.wpOnlyParty = v),
				new Toggle("Waypoint beams", () -> "A box, a beam and the distance, through walls.", () -> c.wpBeam, v -> c.wpBeam = v),
				new Toggle("Waypoint box", () -> "Distance and an arrow to each one.", () -> c.wpBox.enabled, v -> c.wpBox.enabled = v),
				new Toggle("Remove waypoints when reached", () -> "Gone once you're there.", () -> c.wpAutoRemove, v -> c.wpAutoRemove = v),
				new Toggle("Death waypoint", () -> "A waypoint where you died, to get back.", () -> c.wpDeath, v -> c.wpDeath = v),
				new Choice("Waypoints last", () -> "Then they disappear.", () -> c.wpExpire, v -> c.wpExpire = v, () -> Waypoints.EXPIRE_CHOICES, null),
				new Action("Share my spot", () -> "Puts your coordinates in party chat.", () -> "Send", () -> Waypoints.share("")))));
		pages.add(new Page("", "Commands", "?", "Everything you can type. All of it starts with /sz.", List.of(
				new Info("Skyzen", () -> "SkyBlock helper for Minecraft " + SkyzenClient.MINECRAFT + ".", () -> "v" + SkyzenClient.VERSION),
				new Info("/sz", () -> "Opens this window.", () -> ""),
				new Info("/sz flips", () -> "Top flips in chat. O opens the newest.", () -> ""),
				new Info("/sz hud", () -> "Move and resize the HUD boxes.", () -> ""),
				new Info("/sz diana", () -> "Burrows, rare mobs, luck and coins. import reads old logs.", () -> ""),
				new Info("/sz check", () -> "What Skyzen can read right now, if something seems dead.", () -> ""),
				new Info("/sz alerts", () -> "Fishing alerts for your other screen.", () -> ""),
				new Info("/sz stonks", () -> "Your Stonks rounds and total profit.", () -> ""),
				new Info("/sz zealot", () -> "Zealot kills, eyes, pity and drops.", () -> ""),
				new Info("/sz gamble", () -> "Dragons, dice and Divan runs.", () -> ""),
				new Info("/sz skills", () -> "XP, XP/h and levels for each skill.", () -> ""),
				new Info("/sz profit", () -> "Coins made per skill and overall.", () -> ""),
				new Info("/sz sinkers", () -> "Icy Sinkers and Frozen Steves. pc: party.", () -> ""),
				new Info("/sz wheel", () -> "Test spin of the dragon loot wheel.", () -> ""),
				new Info("/sz nucleus", () -> "A test nucleus scratch card.", () -> ""),
				new Info("/sz slots", () -> "Test spin of the Divan slot machine.", () -> ""),
				new Info("/sz card", () -> "Deals a test drop card.", () -> ""),
				new Info("/sz deaths", () -> "This session's deaths. test: a sample recap.", () -> ""),
				new Info("/sz binder", () -> "Your trophy cards and best pulls.", () -> ""),
				new Info("/sz packs", () -> "Open your card packs, and today's jobs.", () -> ""),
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
		page = Math.floorMod(page, pages.size());
		layout();
	}

	// ---------- what's showing ----------

	/** Works out the list: the open page, or every setting that fits the search with its page as the heading. */
	private void layout() {
		List<Item> out = new ArrayList<>();
		int y = 0;
		found = 0;
		String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
		if (query.isBlank()) y = add(out, pages.get(page).rows(), page, y);
		else {
			for (int pass = 0; pass < 2 && found == 0; pass++) {   // second go: forgive a typo
				for (int p = 0; p < pages.size(); p++) {
					List<Row> hit = new ArrayList<>();
					for (Row r : pages.get(p).rows()) if (!(r instanceof Head) && matches(r, pages.get(p), words, pass == 1)) hit.add(r);
					if (hit.isEmpty()) continue;
					found += hit.size();
					if (pass == 1) Trophies.unlock("butterfingers");
					// the ones with the word in their name first
					hit.sort(java.util.Comparator.comparingInt(r -> r.label.toLowerCase(Locale.ROOT).contains(words[0]) ? 0 : 1));
					hit.add(0, new Head(pages.get(p).name()));
					y = add(out, hit, p, y);
				}
			}
		}
		items = out;
		contentH = y;
	}

	private static int add(List<Item> out, List<Row> rows, int page, int y) {
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			boolean head = r instanceof Head;
			if (head && y > 0) y += 6;
			boolean first = !head && (i == 0 || rows.get(i - 1) instanceof Head), last = !head && (i == rows.size() - 1 || rows.get(i + 1) instanceof Head);
			int h = head ? HEAD : ROW;
			out.add(new Item(r, page, y, h, first, last));
			y += h;
		}
		return y;
	}

	private static boolean matches(Row r, Page p, String[] words, boolean loose) {
		String text = (r.label + " " + r.desc.get() + " " + p.name()).toLowerCase(Locale.ROOT);
		for (String w : words) if (!text.contains(w) && !(loose && near(w, text))) return false;
		return true;
	}

	/** A word that's one slip away ("kudra", "whele"): one letter wrong, missing, extra or swapped. */
	static boolean near(String w, String text) {
		if (w.length() < 4) return false;
		for (String t : text.split("[^a-z0-9]+")) {
			if (Math.abs(t.length() - w.length()) > 1) continue;
			int i = 0, j = 0;
			while (i < w.length() && i < t.length() && w.charAt(i) == t.charAt(i)) i++;
			while (j < w.length() - i && j < t.length() - i && w.charAt(w.length() - 1 - j) == t.charAt(t.length() - 1 - j)) j++;
			int a = w.length() - i - j, b = t.length() - i - j;
			if (a <= 1 && b <= 1) return true;
			if (a == 2 && b == 2 && w.charAt(i) == t.charAt(i + 1) && w.charAt(i + 1) == t.charAt(i)) return true;
		}
		return false;
	}

	private void open(int p) {
		page = p;
		if (!query.isEmpty()) search.setValue("");
		query = "";
		scroll = shown = 0;
		menu = null;
		layout();
	}

	/** Types into the search box (also for tests). */
	void find(String text) {
		search.setValue(text);
	}

	// for the in-game tests: what's found, opening a page, and where a control or a list entry is on screen
	int foundCount() {
		return found;
	}

	int pageCount() {
		return pages.size();
	}

	void show(int p, boolean end) {
		open(p);
		scrollSideTo(p);
		if (end) scroll = Integer.MAX_VALUE;
	}

	int[] control(String label) {
		for (Hit h : hits) if (h.row() != null && h.row().label.equals(label)) return new int[]{h.x() + h.w() - 12, h.y() + h.h() / 2};
		return null;
	}

	int[] menuRow(int i) {
		return new int[]{menuBox[0] + 20, menuBox[1] + 3 + i * MENU_H + 5};
	}

	@Override
	protected void init() {
		pw = Math.min(width - 16, 540);
		ph = Math.min(height - 16, 330);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		listTop = py + HEADER + 30;
		listBottom = py + ph - 8;
		if (openedAt == 0) openedAt = lastFrame = System.currentTimeMillis();
		search = new EditBox(font, px + SIDE + 28, py + 12, pw - SIDE - 28 - 58, 10, Component.literal("Search settings"));
		search.setBordered(false);
		search.setMaxLength(40);
		search.setTextColor(TEXT);
		search.setValue(query);
		search.setCanLoseFocus(false);   // just start typing
		search.setResponder(s -> {
			if (s.equals(query)) return;
			query = s;
			scroll = shown = 0;
			menu = null;
			layout();
		});
		addRenderableWidget(search);
		setInitialFocus(search);
		scrollSideTo(page);
	}

	// ---------- rows ----------

	private abstract static class Row {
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

		void click(double mx, double my, int x, int y, int w, int button) {
		}
	}

	/** A heading between cards. */
	private static final class Head extends Row {
		Head(String label) {
			super(label, () -> "");
		}
	}

	private final class Toggle extends Row {
		final BooleanSupplier get;
		final Consumer<Boolean> set;
		private float at = -1;

		Toggle(String label, Supplier<String> desc, BooleanSupplier get, Consumer<Boolean> set) {
			super(label, desc);
			this.get = get;
			this.set = set;
		}

		@Override
		int controlWidth() {
			return 24;
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			boolean on = get.getAsBoolean();
			if (at < 0) at = on ? 1 : 0;
			at += ((on ? 1 : 0) - at) * step(16);
			int bg = DropCard.mix(hover ? 0xFF4C4664 : TRACK, Hud.accent(), at);
			pill(g, x, y, 24, 12, bg);
			int kx = x + 2 + Math.round(12 * at);
			g.fill(kx + 1, y + 2, kx + 7, y + 10, KNOB);
			g.fill(kx, y + 3, kx + 8, y + 9, KNOB);
		}

		@Override
		void click(double mx, double my, int x, int y, int w, int button) {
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
			return 114;
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			double t = Math.max(0, Math.min(1, (get.getAsDouble() - min) / (max - min)));
			int tx = x + 38, tw = 76, kx = tx + (int) Math.round(t * (tw - 6));
			String v = fmt.apply(get.getAsDouble());
			g.text(font, v, x + 32 - font.width(v), y + 2, TEXT);
			g.fill(tx, y + 4, tx + tw, y + 8, TRACK);
			g.fill(tx, y + 4, kx + 3, y + 8, Hud.accent());
			boolean hot = hover || dragging == this;
			g.fill(kx, y + (hot ? 0 : 1), kx + 6, y + (hot ? 12 : 11), hot ? 0xFFFFFFFF : KNOB);
		}

		@Override
		void click(double mx, double my, int x, int y, int w, int button) {
			dragging = this;
			drag(mx, x);
		}

		void drag(double mx, int x) {
			int tx = x + 38, tw = 76;
			double t = Math.max(0, Math.min(1, (mx - tx - 3) / (tw - 6)));
			double v = min + t * (max - min);
			v = Math.round(v / step) * step;
			set.accept(Math.max(min, Math.min(max, v)));
		}
	}

	/** Click for the whole list, right-click for the next one. */
	private final class Choice extends Row {
		static final int W = 114;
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
			return W;
		}

		boolean swatches() {
			return label.startsWith("Accent");
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			String[] n = names.get();
			boolean open = menu == this;
			button(g, x, y - 1, W, hover || open);
			int tx = x + 6;
			if (swatches()) {
				g.fill(tx, y + 3, tx + 6, y + 9, Hud.accent());
				tx += 10;
			}
			g.text(font, fit(n[Math.floorMod(get.getAsInt(), n.length)], x + W - 16 - tx), tx, y + 2, TEXT);
			int ax = x + W - 12, ay = y + (open ? 7 : 5);
			for (int i = 0; i < 3; i++) g.fill(ax + i, ay + (open ? -i : i), ax + 6 - i, ay + 1 + (open ? -i : i), DIM);
		}

		@Override
		void click(double mx, double my, int x, int y, int w, int button) {
			int n = names.get().length;
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				pick(Math.floorMod(get.getAsInt() + 1, n));
				return;
			}
			menu = menu == this ? null : this;
			menuX = x;
			menuY = y;
			menuFrom = Math.max(0, Math.min(Math.floorMod(get.getAsInt(), n) - 3, n - MENU_ROWS));
		}

		void pick(int i) {
			set.accept(i);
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
			String t = text.get();
			return t.isEmpty() ? 0 : Math.max(56, font.width(t) + 16);
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			int w = controlWidth(), acc = Hud.accent();
			if (w == 0) return;
			pill(g, x, y - 1, w, 14, hover ? acc : DropCard.mix(0xFF1D1930, acc, 0.45f));
			pill(g, x + 1, y, w - 2, 12, hover ? acc : DropCard.mix(0xFF1D1930, acc, 0.14f));
			g.centeredText(font, text.get(), x + w / 2, y + 2, hover ? 0xFF14101F : acc);
		}

		@Override
		void click(double mx, double my, int x, int y, int w, int button) {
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
			return Math.min(170, font.width(value.get()));
		}

		@Override
		void drawControl(GuiGraphicsExtractor g, int x, int y, boolean hover) {
			g.text(font, fit(value.get(), 170), x, y + 2, Hud.accent());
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

	// ---------- drawing helpers ----------

	/** Seconds since the last frame times a speed, as a share of the way still to go. */
	private float dt;

	private float step(float speed) {
		return Math.min(1, dt * speed);
	}

	/** A box with its corners taken off. */
	private static void pill(GuiGraphicsExtractor g, int x, int y, int w, int h, int col) {
		g.fill(x + 2, y, x + w - 2, y + 1, col);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, col);
		g.fill(x, y + 2, x + w, y + h - 2, col);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, col);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, col);
	}

	private static void button(GuiGraphicsExtractor g, int x, int y, int w, boolean hover) {
		pill(g, x, y, w, 14, hover ? 0xFF4A4463 : 0xFF2E2942);
		pill(g, x + 1, y + 1, w - 2, 12, hover ? 0xFF3A3450 : 0xFF211D31);
	}

	private String fit(String s, int max) {
		if (font.width(s) <= max) return s;
		while (s.length() > 1 && font.width(s + "…") > max) s = s.substring(0, s.length() - 1);
		return s.stripTrailing() + "…";
	}

	/** The Skyzen mark: a zen brush circle, thick where the brush lands and thin where it lifts off, with a star in it. */
	static void mark(GuiGraphicsExtractor g, float x, float y, float r, int col, float sweep) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(0.25f, 0.25f);
		int n = 44;
		for (int i = 0; i < n * Math.min(1, sweep); i++) {
			float t = i / (float) n;
			int thick = Math.round((float) (r * 4 * (0.40 - 0.30 * t)));
			int half = Math.round(r * 4 * 0.12f);
			pose.pushMatrix();
			pose.rotate((float) Math.toRadians(-60 + 318 * t));
			g.fill(-half, Math.round(-r * 4), half, Math.round(-r * 4) + Math.max(2, thick), DropCard.mix(col, 0xFFFFFFFF, 0.35f * (1 - t)));
			pose.popMatrix();
		}
		int s = Math.max(2, Math.round(r * 0.5f));
		g.fill(-s / 2, -s * 2, s / 2 + 1, s * 2 + 1, 0xFFFFFFFF);
		g.fill(-s * 2, -s / 2, s * 2 + 1, s / 2 + 1, 0xFFFFFFFF);
		pose.popMatrix();
	}

	/** Faint stars behind everything, each twinkling at its own pace. */
	private void stars(GuiGraphicsExtractor g, long now) {
		long seed = 7;
		for (int i = 0; i < 70; i++) {
			seed = seed * 6364136223846793005L + 1442695040888963407L;
			int x = px + 4 + (int) ((seed >>> 33) % Math.max(1, pw - 8)), y = py + 4 + (int) ((seed >>> 18 & 0x7FFF) % Math.max(1, ph - 8));
			float tw = 0.5f + 0.5f * (float) Math.sin(now / (700.0 + (i * 137 % 900)) + i);
			int c = Hud.alpha(i % 9 == 0 ? Hud.accent() : 0xFFFFFF, 0.05f + 0.22f * tw);
			g.fill(x, y, x + 1, y + 1, c);
		}
	}

	// ---------- drawing ----------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		long now = System.currentTimeMillis();
		dt = Math.max(0, Math.min(0.1f, (now - lastFrame) / 1000f));
		lastFrame = now;
		int acc = Hud.accent();
		boolean off = Config.get().allOff;
		hits.clear();
		sideHits.clear();
		boolean menuOpen = menu != null;
		int mx = menuOpen ? -999 : mouseX, my = menuOpen ? -999 : mouseY;   // nothing under an open list lights up

		// window: a night sky, darker towards the ground
		Hud.panel(g, px, py, pw, ph, 0.98f, 0x1C1730, 0x0C0A14);
		stars(g, now);
		g.fill(px + 1, py + HEADER, px + pw - 1, py + HEADER + 1, LINE);
		g.fill(px, py + HEADER + 1, px + SIDE, py + ph - 1, 0x38000000);
		g.fill(px + SIDE, py + HEADER + 1, px + SIDE + 1, py + ph - 1, LINE);

		// header: mark and name, search, close
		mark(g, px + 17, py + 16.5f, 8, off ? 0xFFFF6B6B : acc, (now - openedAt) / 420f);
		g.pose().pushMatrix();
		g.pose().translate(px + 31, py + 11);
		g.pose().scale(1.5f, 1.5f);
		g.text(font, "Skyzen", 0, 0, TEXT);
		g.pose().popMatrix();
		int bx = px + SIDE + 8, bw = pw - SIDE - 8 - 34;
		boolean busy = !query.isEmpty();
		pill(g, bx, py + 7, bw, 18, busy ? acc : 0xFF3A3450);
		pill(g, bx + 1, py + 8, bw - 2, 16, 0xFF15111F);
		glass(g, bx + 7, py + 11, busy ? acc : DIM);
		if (!busy) g.text(font, "Search " + settingCount() + " settings, just start typing", bx + 24, py + 12, FAINT);
		else {
			String n = found == 0 ? "" : String.valueOf(found);
			g.text(font, n, bx + bw - 8 - font.width(n), py + 12, DIM);
		}
		int cx = px + pw - 25, cy = py + 8;
		boolean overClose = in(mx, my, cx, cy, 16, 16);
		pill(g, cx, cy, 16, 16, overClose ? 0xFFE5484D : 0xFF2E2942);
		for (int i = 0; i < 6; i++) {
			g.fill(cx + 5 + i, cy + 5 + i, cx + 6 + i, cy + 6 + i, TEXT);
			g.fill(cx + 10 - i, cy + 5 + i, cx + 11 - i, cy + 6 + i, TEXT);
		}
		sideHits.add(new Hit(null, cx, cy, 16, 16, this::onClose));

		side(g, mx, my, acc);

		// page title, or how the search went
		int x0 = px + SIDE + 10, w = pw - SIDE - 20, ty = py + HEADER + 8;
		String title = busy ? found == 0 ? "Nothing found" : found + (found == 1 ? " setting" : " settings") : pages.get(page).name();
		String about = off && !(page == 0 && !busy) ? "Everything is off right now. Turn it back on under Skyzen." : busy ? found == 0 ? "No setting has \"" + fit(query, 120) + "\" in it. Try one word, like wheel or bazaar."
				: "Click a heading to open its page. Esc clears the search." : pages.get(page).about();
		g.text(font, title, x0, ty, acc);
		g.text(font, fit(about, w - font.width(title) - 10), x0 + font.width(title) + 8, ty, off ? 0xFFFF8A8A : DIM);

		list(g, mx, my, x0, w, acc);
		super.extractRenderState(g, mouseX, mouseY, a);   // the search box's text
		if (menu != null) menu(g, mouseX, mouseY, acc);
	}

	private int settingCount() {
		int n = 0;
		for (Page p : pages) for (Row r : p.rows()) if (r instanceof Toggle || r instanceof Slider || r instanceof Choice || r instanceof Action) n++;
		return n;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** A small magnifying glass. */
	private static void glass(GuiGraphicsExtractor g, int x, int y, int col) {
		g.fill(x + 2, y, x + 5, y + 1, col);
		g.fill(x + 2, y + 6, x + 5, y + 7, col);
		g.fill(x, y + 2, x + 1, y + 5, col);
		g.fill(x + 6, y + 2, x + 7, y + 5, col);
		g.fill(x + 1, y + 1, x + 2, y + 2, col);
		g.fill(x + 5, y + 1, x + 6, y + 2, col);
		g.fill(x + 1, y + 5, x + 2, y + 6, col);
		g.fill(x + 5, y + 5, x + 6, y + 6, col);
		for (int i = 0; i < 3; i++) g.fill(x + 6 + i, y + 6 + i, x + 8 + i, y + 8 + i, col);
	}

	private int sideTop() {
		return py + HEADER + 5;
	}

	private int sideBottom() {
		return py + ph - 15;
	}

	/** How far down the side a page sits. */
	private int sideY(int p) {
		int y = 0;
		String group = null;
		for (int i = 0; i <= p; i++) {
			if (!pages.get(i).group().equals(group)) {
				group = pages.get(i).group();
				y += i == 0 ? 10 : group.isEmpty() ? 5 : 14;
			}
			if (i < p) y += PAGE_STEP;
		}
		return y;
	}

	private void scrollSideTo(int p) {
		int view = sideBottom() - sideTop();
		maxSide = Math.max(0, sideY(pages.size() - 1) + PAGE_STEP - view);
		sideScroll = Math.max(0, Math.min(maxSide, sideScroll));
		int y = sideY(p);
		if (y - sideScroll < 12) sideScroll = Math.max(0, y - 12);
		if (y + PAGE_STEP - sideScroll > view) sideScroll = Math.min(maxSide, y + PAGE_STEP - view);
		sideShown = sideScroll;
	}

	private void side(GuiGraphicsExtractor g, int mx, int my, int acc) {
		int top = sideTop(), bottom = sideBottom();
		sideShown += (sideScroll - sideShown) * step(18);
		int off = Math.round(sideShown);
		g.enableScissor(px, top, px + SIDE, bottom);
		String group = null;
		for (int i = 0; i < pages.size(); i++) {
			Page p = pages.get(i);
			int y = top + sideY(i) - off;
			if (!p.group().equals(group)) {
				group = p.group();
				if (!group.isEmpty()) small(g, group, px + 9, y - 8, FAINT);
			}
			boolean sel = i == page && query.isEmpty(), over = my >= top && my < bottom && in(mx, my, px + 4, y, SIDE - 8, PAGE_STEP);
			if (sel) {
				pill(g, px + 4, y, SIDE - 8, PAGE_STEP - 1, Hud.alpha(acc, 0.20f));
				g.fill(px + 4, y + 2, px + 6, y + PAGE_STEP - 3, acc);
			} else if (over) pill(g, px + 4, y, SIDE - 8, PAGE_STEP - 1, 0x14FFFFFF);
			g.centeredText(font, p.icon(), px + 15, y + 3, sel ? acc : over ? TEXT : DIM);
			g.text(font, p.name(), px + 25, y + 3, sel ? 0xFFFFFFFF : over ? TEXT : 0xFFC9C4DA);
			int go = i, y0 = Math.max(top, y), y1 = Math.min(bottom, y + PAGE_STEP);
			if (y1 > y0) sideHits.add(new Hit(null, px + 4, y0, SIDE - 8, y1 - y0, () -> open(go)));
		}
		g.disableScissor();
		if (maxSide > 0 && sideScroll < maxSide - 1) g.fillGradient(px, bottom - 10, px + SIDE, bottom, 0x000C0A14, 0xE00C0A14);
		boolean newer = Updates.available();
		String v = newer ? Updates.latest + " is out" : "v" + SkyzenClient.VERSION;
		boolean over = newer && in(mx, my, px + 4, bottom + 2, SIDE - 8, 11);
		small(g, v, px + 9, bottom + 5, newer ? over ? 0xFFFFFFFF : acc : FAINT);
		if (newer) sideHits.add(new Hit(null, px + 4, bottom + 2, SIDE - 8, 11, Updates::openPage));
	}

	private void small(GuiGraphicsExtractor g, String s, float x, float y, int col) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private void list(GuiGraphicsExtractor g, int mx, int my, int x0, int w, int acc) {
		int top = listTop - 8, bottom = listBottom;
		maxScroll = Math.max(0, contentH - (bottom - top));
		scroll = Math.max(0, Math.min(maxScroll, scroll));
		shown += (scroll - shown) * step(18);
		if (Math.abs(scroll - shown) < 0.4f) shown = scroll;
		int off = Math.round(shown);
		boolean inside = my >= top && my < bottom;
		g.enableScissor(px + SIDE + 1, top, px + pw - 1, bottom);
		String first = query.isBlank() ? "" : query.toLowerCase(Locale.ROOT).trim().split("\\s+")[0];
		for (Item it : items) {
			int y = top + it.y() - off;
			if (y + it.h() <= top || y >= bottom) continue;
			Row r = it.row();
			if (r instanceof Head) {
				boolean link = !query.isBlank(), over = link && inside && in(mx, my, x0, y, w, HEAD - 4);
				String icon = link ? pages.get(it.page()).icon() + "  " : "";
				g.text(font, icon + r.label + (link ? "  ›" : ""), x0 + 1, y + 7, over ? 0xFFFFFFFF : link ? acc : 0xFFC9C4DA);
				int go = it.page();
				if (link) hits.add(new Hit(null, x0, Math.max(top, y), w, HEAD - 4, () -> open(go)));
				continue;
			}
			card(g, x0, y, w, it.first(), it.last(), inside && in(mx, my, x0, y, w, ROW));
			int cw = r.controlWidth(), cx = x0 + w - 8 - cw, cy = y + (ROW - 12) / 2;
			int textW = w - 16 - cw - (cw > 0 ? 10 : 0);
			String label = fit(r.label, textW), desc = r.desc.get();
			int ly = desc.isEmpty() ? y + 10 : y + 5;
			int at = first.isEmpty() ? -1 : label.toLowerCase(Locale.ROOT).indexOf(first);
			if (at >= 0) {   // show what matched
				int hx = x0 + 8 + font.width(label.substring(0, at)), hw = font.width(label.substring(at, at + first.length()));
				g.fill(hx - 1, ly - 1, hx + hw, ly + 9, Hud.alpha(acc, 0.35f));
			}
			g.text(font, label, x0 + 8, ly, TEXT);
			if (!desc.isEmpty()) g.text(font, fit(desc, textW), x0 + 8, y + 15, DIM);
			boolean over = inside && in(mx, my, cx - 3, cy - 3, cw + 6, 18);
			r.drawControl(g, cx, cy, over);
			// a switch flips from anywhere on its row; the rest need their own control
			int hx = r instanceof Toggle ? x0 : cx - 3, hy = r instanceof Toggle ? y : cy - 3, hw = r instanceof Toggle ? w : cw + 6, hh = r instanceof Toggle ? ROW : 18;
			int y0 = Math.max(top, hy), y1 = Math.min(bottom, hy + hh);
			if (cw > 0 && y1 > y0) hits.add(new Hit(r, hx, y0, hw, y1 - y0, null));
		}
		g.disableScissor();
		if (maxScroll > 0) {
			int track = bottom - top, bar = Math.max(16, track * track / contentH), by = top + Math.round((track - bar) * (shown / maxScroll));
			g.fill(px + pw - 6, top, px + pw - 4, bottom, 0x14FFFFFF);
			g.fill(px + pw - 6, by, px + pw - 4, by + bar, draggingBar || in(mx, my, px + pw - 9, top, 8, track) ? acc : 0x60FFFFFF);
		}
	}

	private static void card(GuiGraphicsExtractor g, int x, int y, int w, boolean first, boolean last, boolean hover) {
		int col = hover ? 0x1EFFFFFF : CARD, h = ROW;
		int y0 = y, y1 = y + h;
		if (first) {
			g.fill(x + 2, y, x + w - 2, y + 1, 0x22FFFFFF);
			g.fill(x + 1, y + 1, x + w - 1, y + 2, col);
			y0 += 2;
		}
		if (last) {
			g.fill(x + 2, y1 - 1, x + w - 2, y1, col);
			g.fill(x + 1, y1 - 2, x + w - 1, y1 - 1, col);
			y1 -= 2;
		}
		g.fill(x, y0, x + w, y1, col);
		if (!last) g.fill(x + 8, y + h - 1, x + w - 8, y + h, 0x12FFFFFF);
	}

	private static final int MENU_ROWS = 9, MENU_H = 13;

	/** The open drop-down list, over everything else. */
	private void menu(GuiGraphicsExtractor g, int mx, int my, int acc) {
		String[] n = menu.names.get();
		int rows = Math.min(MENU_ROWS, n.length), w = Choice.W, h = rows * MENU_H + 6;
		int x = menuX, y = menuY + 15;
		if (y + h > py + ph - 2) y = menuY - h - 3;
		y = Math.max(4, Math.min(height - h - 4, y));
		menuBox = new int[]{x, y, w, h};
		menuFrom = Math.max(0, Math.min(menuFrom, n.length - rows));
		g.nextStratum();
		g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0x70000000);
		pill(g, x, y, w, h, 0xFF544D70);
		pill(g, x + 1, y + 1, w - 2, h - 2, 0xFF1A1628);
		int cur = Math.floorMod(menu.get.getAsInt(), n.length);
		for (int i = 0; i < rows; i++) {
			int k = menuFrom + i, ry = y + 3 + i * MENU_H;
			boolean over = in(mx, my, x, ry, w, MENU_H);
			if (over) g.fill(x + 2, ry, x + w - 2, ry + MENU_H, Hud.alpha(acc, 0.28f));
			int tx = x + 7;
			if (menu.swatches()) {
				g.fill(tx, ry + 3, tx + 6, ry + 9, Hud.ACCENTS[k]);
				tx += 10;
			}
			g.text(font, fit(n[k], w - 12 - (tx - x)), tx, ry + 3, k == cur ? acc : over ? 0xFFFFFFFF : TEXT);
			if (k == cur) g.fill(x + w - 9, ry + 5, x + w - 6, ry + 8, acc);
		}
		if (n.length > rows) {
			int track = h - 6, bar = Math.max(8, track * rows / n.length);
			g.fill(x + w - 3, y + 3 + (track - bar) * menuFrom / (n.length - rows), x + w - 2, y + 3 + (track - bar) * menuFrom / (n.length - rows) + bar, 0x80FFFFFF);
		}
	}

	// ---------- input ----------

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		double mx = click.x(), my = click.y();
		if (menu != null) {
			Choice m = menu;
			if (in(mx, my, menuBox[0], menuBox[1], menuBox[2], menuBox[3])) {
				int i = (int) Math.floor((my - menuBox[1] - 3) / MENU_H) + menuFrom;
				if (i >= 0 && i < m.names.get().length) {
					m.pick(i);
					Config.save();
				}
			}
			menu = null;
			return true;
		}
		for (Hit h : sideHits) {
			if (h.contains(mx, my)) {
				h.go().run();
				return true;
			}
		}
		if (maxScroll > 0 && in(mx, my, px + pw - 9, listTop - 8, 8, listBottom - listTop + 8)) {
			draggingBar = true;
			dragBar(my);
			return true;
		}
		for (Hit h : hits) {
			if (h.contains(mx, my)) {
				if (h.go() != null) h.go().run();
				else {
					h.row().click(mx, my, h.x() + 3, h.y() + 3, h.w() - 6, click.button());
					Config.save();
				}
				return true;
			}
		}
		if (search.isMouseOver(mx, my)) return super.mouseClicked(click, doubled);
		return true;   // the search box keeps the keyboard
	}

	private void dragBar(double my) {
		int top = listTop - 8, track = listBottom - top, bar = Math.max(16, track * track / Math.max(1, contentH));
		scroll = shown = (float) Math.max(0, Math.min(maxScroll, (my - top - bar / 2.0) / Math.max(1, track - bar) * maxScroll));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		if (draggingBar) {
			dragBar(click.y());
			return true;
		}
		if (dragging != null) {
			for (Hit h : hits) if (h.row() == dragging) dragging.drag(click.x(), h.x() + 3);
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		draggingBar = false;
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
		if (verticalAmount == 0) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
		if (menu != null) {
			menuFrom += verticalAmount < 0 ? 1 : -1;
			return true;
		}
		if (mouseX < px + SIDE) sideScroll = (float) Math.max(0, Math.min(maxSide, sideScroll - verticalAmount * PAGE_STEP * 2));
		else scroll = (float) Math.max(0, Math.min(maxScroll, scroll - verticalAmount * ROW * 1.5));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE && (menu != null || !query.isEmpty())) {   // Esc backs out one step at a time
			if (menu != null) menu = null;
			else search.setValue("");
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		lastPage = page;
		Config.save();
		super.onClose();
	}
}
