package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Starts the real game and plays Hypixel's side of it: real chat lines from SkyBlock sessions (with the icon characters
 * Hypixel uses now), its sidebar, and the mobs and signs of a Kuudra run and a dragon fight. Takes pictures on the way.
 */
public class SkyzenGameTest implements FabricClientGameTest {
	private final List<String> failed = new ArrayList<>();
	private ClientGameTestContext ctx;
	private TestSingleplayerContext world;
	private int passed;

	private void check(String what, boolean ok) {
		if (ok) passed++;
		else failed.add(what);
		System.out.println("SKYZEN " + (ok ? "ok   " : "FAIL ") + what);
	}

	private <T> void same(String what, T want, T got) {
		check(what + (java.util.Objects.equals(want, got) ? "" : " | wanted " + want + ", got " + got), java.util.Objects.equals(want, got));
	}

	private void cmd(String c) {
		world.getServer().runCommand(c);
	}

	/** A chat line from the server. */
	private void say(String text) {
		cmd("tellraw @a {text:\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"}");
		ctx.waitTicks(2);
	}

	private void waitMs(long ms) {
		long end = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < end) ctx.waitTick();
	}

	private boolean until(long ms, Predicate<Minecraft> p) {
		long end = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < end) {
			ctx.waitTick();
			if (get(p::test)) return true;
		}
		return false;
	}

	private <T> T get(Function<Minecraft, T> f) {
		return ctx.computeOnClient(f::apply);
	}

	private void run(Runnable r) {
		ctx.runOnClient(mc -> r.run());
	}

	private void shot(String name) {
		ctx.waitTicks(2);
		ctx.takeScreenshot(name);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		context.runOnClient(client -> MixinEnvironment.getCurrentEnvironment().audit());
		// another mod that gets to a line first and hides it, the way IQ redraws the supply line
		Identifier rude = Identifier.fromNamespaceAndPath("skyzen_test", "rude");
		ClientReceiveMessageEvents.ALLOW_GAME.register(rude, (m, o) -> !m.getString().contains("recovered one of Elle's supplies"));
		ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(rude, Identifier.fromNamespaceAndPath("skyzen", "read_first"));
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			mc.resizeGui();
			Config c = Config.get();
			c.updateCheck = false;
			Trophies.tests = -1000;   // these play a lot of test animations
			c.rareDrops = 2;
			c.lowHealth = 0;
		});
		prices();
		logic();
		try (var w = context.worldBuilder().create()) {
			world = w;
			context.waitTicks(40);
			cmd("gamerule send_command_feedback false");
			cmd("time set noon");
			if (on("keys")) keys();
			if (on("look")) look();
			if (on("commands")) commands();
			if (on("hud")) hud();
			if (on("diana")) diana();
			if (on("nucleus")) nucleus();
			if (on("binder")) binder();
			if (on("packs")) packs();
			if (on("main")) {
			settings();
			drops();
			sidebar("Catacombs", "\uE067 The Catacombs (M7)");
			check("knows the dungeon floor", get(mc -> Dungeons.FLOOR.matcher(Hypixel.subArea).find()));
			run(() -> Config.get().lowHealth = 4);
			// Hypixel's action bar is a chat message marked as an overlay
			run(() -> ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(net.minecraft.network.chat.Component.literal("800/2,000\uE010     500\uE008 Defense"), true));
			ctx.waitTicks(3);
			check("low health from the new icons", get(mc -> System.currentTimeMillis() - Notify.lowHealthAt < 5000));
			run(() -> Config.get().lowHealth = 0);
			sidebar("The End", "\uE067 Dragon's Nest");
			waypoints();
			dragons();
			kuudra();
			}
		}
		System.out.println("SKYZEN " + passed + " checks passed, " + failed.size() + " failed");
		if (!failed.isEmpty()) throw new AssertionError("SKYZEN failed: " + String.join(" ; ", failed));
	}

	/** Which parts to run: "all", or a few by name while working on something. */
	private static final String PARTS = "all";

	private static boolean on(String part) {
		return PARTS.equals("all") || List.of(PARTS.split(" ")).contains(part);
	}

	private static int carried(Minecraft mc, String id) {
		int n = 0;
		for (int i = 0; i < 36; i++) if (Prices.key(mc.player.getInventory().getItem(i)).equals(id)) n += mc.player.getInventory().getItem(i).getCount();
		return n;
	}

	/** Real key presses and clicks, the things that change under a mod's feet between Minecraft versions. */
	private void keys() {
		run(() -> Config.get().dropGuard = true);
		cmd("clear @p");
		cmd("give @p diamond[custom_data={id:\"OVERFLUX_CAPACITOR\"},custom_name={text:\"Overflux Capacitor\"}] 3");
		check("has something valuable to drop", until(3000, mc -> carried(mc, "OVERFLUX_CAPACITOR") == 3));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(o -> o.keyDrop);
		ctx.waitTicks(5);
		same("the first Q is held back", 3, get(mc -> carried(mc, "OVERFLUX_CAPACITOR")));
		ctx.getInput().pressKey(o -> o.keyDrop);
		ctx.waitTicks(5);
		same("the second one drops it", 2, get(mc -> carried(mc, "OVERFLUX_CAPACITOR")));
		waitMs(4000);
		// the same in a menu, with the mouse over the item
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
		ctx.waitTicks(3);
		double sc = get(mc -> (double) mc.getWindow().getGuiScale());
		int[] slot = get(mc -> new int[]{(mc.gui.screen().width - 176) / 2 + 8 + 8, (mc.gui.screen().height - 166) / 2 + 142 + 8});
		ctx.getInput().setCursorPos(slot[0] * sc, slot[1] * sc);
		ctx.waitTicks(3);
		int had = get(mc -> carried(mc, "OVERFLUX_CAPACITOR"));
		ctx.getInput().pressKey(o -> o.keyDrop);
		ctx.waitTicks(5);
		same("held back in a menu too", had, get(mc -> carried(mc, "OVERFLUX_CAPACITOR")));
		shot("keys-inventory");
		ctx.setScreen(() -> null);
		check("the settings and binder keys start with nothing set", get(mc -> SkyzenClient.settingsKey.isUnbound() && SkyzenClient.binderKey.isUnbound()));
		check("O and V are set", get(mc -> SkyzenClient.openKey.getTranslatedKeyMessage().getString().equals("O") && SkyzenClient.valueKey.getTranslatedKeyMessage().getString().equals("V")));
		cmd("clear @p");
		run(() -> DropGuard.saved = 0);
	}

	/** A picture of everything Skyzen can put on screen. */
	private void look() {
		run(() -> {
			Trophies.unlock("wheel_rare");
			SlotMachine.test();
		});
		waitMs(1500);
		shot("look-slots-spin");
		waitMs(5500);
		shot("look-slots-done");
		waitMs(6000);
		run(DeathRecap::test);
		waitMs(1800);
		shot("look-death");
		waitMs(12_000);
		run(Goldor::test);
		waitMs(1500);
		shot("look-p3");
		waitMs(14_000);
		say("CRAZY RARE DROP! (Overflux Capacitor) (+245%\uE01A Magic Find)");
		waitMs(9000);
		run(() -> Wrapped.toggle());
		for (int i = 0; i < 4; i++) {
			waitMs(2300);
			shot("look-wrapped-" + i);
		}
		run(() -> Wrapped.toggle());
		waitMs(1000);
		ctx.setScreen(HudEditorScreen::new);
		waitMs(400);
		shot("look-hud-editor");
		ctx.setScreen(() -> null);
		run(() -> Catches.test());
		waitMs(600);
		shot("look-title");
		cmd("give @p diamond_chestplate[custom_data={id:\"STRONG_DRAGON_CHESTPLATE\"},custom_name={text:\"Strong Dragon Chestplate\",color:\"gold\"}]");
		ctx.waitTicks(5);
	}

	// ---------- the HUD layout ----------

	private static boolean apart(List<int[]> l) {
		for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) {
			int[] a = l.get(i), b = l.get(j);
			if (a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]) return false;
		}
		return true;
	}

	private void hud() {
		run(Config::resetHud);
		// boxes put on top of each other slide apart
		check("boxes that overlap slide apart", get(mc -> {
			Config c = Config.get();
			List<Hud.Showing> l = new ArrayList<>();
			for (Hud.Element e : Hud.elements()) if (e.box().get() == c.dianaBox || e.box().get() == c.zealotBox || e.box().get() == c.gambleBox) l.add(new Hud.Showing(e.box().get(), e.preview().get()));
			List<int[]> at = Hud.place(mc.font, l, 640, 500, true);
			return l.size() == 3 && apart(at) && !apart(Hud.place(mc.font, l, 640, 500, false));
		}));
		ctx.setScreen(HudEditorScreen::new);
		waitMs(300);
		shot("hud-any");
		run(() -> ((HudEditorScreen) Minecraft.getInstance().gui.screen()).tidy());
		waitMs(200);
		for (String when : Hud.WHEN) check("tidied boxes don't overlap: " + when, get(mc -> {
			List<int[]> l = new ArrayList<>();
			for (Hud.Element e : Hud.elements())
				if ((e.when().equals(Hud.ANY) || e.when().equals(when)) && e.box().get().enabled) l.add(Hud.bounds(mc.font, e.box().get(), e.preview().get(), mc.gui.screen().width, mc.gui.screen().height));
			return apart(l);
		}));
		// the Diana situation, then drag its box to the left edge: it snaps
		int[] chip = get(mc -> new int[]{8 + mc.font.width("Any time") + 15 + mc.font.width("Slayer") + 15 + 10, mc.gui.screen().height - 40 + 12});
		click(chip);
		shot("hud-diana-tidy");
		int[] b = get(mc -> Hud.bounds(mc.font, Config.get().dianaBox, Diana.hudLines(true), mc.gui.screen().width, mc.gui.screen().height));
		double sc = get(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos((b[0] + 20) * sc, (b[1] + 6) * sc);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		ctx.getInput().setCursorPos((b[0] - 100) * sc, 162 * sc);
		ctx.waitTicks(1);
		ctx.getInput().setCursorPos((b[0] - 130) * sc, 160 * sc);
		ctx.waitTicks(1);
		shot("hud-drag");
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		int[] after = get(mc -> Hud.bounds(mc.font, Config.get().dianaBox, Diana.hudLines(true), mc.gui.screen().width, mc.gui.screen().height));
		check("dragging moves it", after[0] < b[0] - 60 && after[1] > b[1] + 60);
		same("snaps to a line close by", 4, HudEditorScreen.snap(7, 50, List.of(4, 300))[0]);
		same("lines up its right edge too", 250, HudEditorScreen.snap(247, 50, List.of(4, 300))[0]);
		same("leaves it alone further out", 120, HudEditorScreen.snap(120, 50, List.of(4, 300))[0]);
		ctx.setScreen(() -> null);
		run(Config::resetHud);
	}

	// ---------- Diana ----------

	/** A Minecraft log like the ones on your PC, made up here. */
	private static void log(java.nio.file.Path p, String... chat) {
		StringBuilder b = new StringBuilder("[00:00:01] [main/INFO]: Loading Minecraft\r\n");
		int t = 3600;
		for (String c : chat) {
			t += 7;
			b.append(String.format("[%02d:%02d:%02d] [Render thread/INFO]: [CHAT] %s\r\n", t / 3600, t / 60 % 60, t % 60, c));
		}
		try {
			byte[] raw = b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
			if (p.toString().endsWith(".gz")) {
				var bytes = new java.io.ByteArrayOutputStream();
				try (var z = new java.util.zip.GZIPOutputStream(bytes)) {
					z.write(raw);
				}
				raw = bytes.toByteArray();
			}
			java.nio.file.Files.createDirectories(p.getParent());
			java.nio.file.Files.write(p, raw);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	private void diana() {
		run(() -> {
			Config.get().diana = new Config.DianaData();
			Config.get().dianaCards = 1;
		});
		say("Uh oh! You dug out Siamese Lynxes!");
		say("You dug out a Griffin Burrow! (1/10)");
		say("Woah! You dug out a Minos Inquisitor!");
		say("You dug out a Griffin Burrow! (2/10)");
		say("Wow! You dug out 50,000 coins!");
		say("You dug out a Griffin Burrow! (1/10)");
		say("RARE DROP! You dug out a Griffin Feather!");
		say("You dug out a Griffin Burrow! (3/10)");
		say("RARE DROP! Enchanted Book (Chimera I) (+300%\uE01A Magic Find)");
		say("CHARM! You charmed the Empyrean Sphinx and received 3 Sphinx Shards!");
		say("LOOT SHARE You received loot for assisting CatBoyWill!");
		say("Party > Bob: Woah! You dug out a King Minos!");
		Config.DianaData d = get(mc -> Config.get().diana);
		same("burrows", 4L, d.total.burrows);
		same("mobs (someone saying it doesn't count)", 2L, d.total.mobs);
		same("since the Inquisitor", 0L, d.since.get("Minos Inquisitor"));
		same("since King Minos", 2L, d.since.get("King Minos"));
		same("coins", 50_000.0, d.total.coins);
		same("drops", "{Griffin Feather=1, Chimera I=1, Sphinx Shard=3}", d.total.drops.toString());
		same("loot shares", 1L, d.total.shares);
		same("two chains on the go", "3 1", get(mc -> Diana.live().chains.stream().map(c -> String.valueOf(c[0])).collect(java.util.stream.Collectors.joining(" "))));
		check("this mayor's term", get(mc -> d.event.id == Diana.term(System.currentTimeMillis())));
		same("Diana's last term ended when she left", 1_798_312_500_000L, Diana.termEnd(1_798_088_400_000L));
		// a scratch card after 50
		run(() -> {
			String[] mobs = {"a Minos Hunter", "Siamese Lynxes", "a Stranded Nymph", "a Harpy", "a Minotaur", "a Minos Champion"};
			for (int i = 0; i < 46; i++) {
				if (i % 3 != 0) Diana.onChat("Oi! You dug out " + mobs[i % mobs.length] + "!");
				else if (i % 6 == 0) Diana.onChat("Wow! You dug out 25,000 coins!");
				else Diana.onChat("RARE DROP! You dug out a Griffin Feather!");
				Diana.onChat(i % 10 == 9 ? "You finished the Griffin burrow chain! (10/10)" : "You dug out a Griffin Burrow! (" + (i % 10 + 1) + "/10)");
			}
		});
		check("a scratch card is dealt", get(mc -> ScratchCard.busy()));
		same("nine squares", 9, get(mc -> ScratchCard.squares()));
		same("and counting starts again", 0L, get(mc -> Config.get().diana.card.burrows));
		waitMs(2000);
		shot("diana-scratching");
		waitMs(3800);
		shot("diana-scratched");
		check("worth the Chimera and the rest", get(mc -> ScratchCard.total() > 98_000_000));
		waitMs(6500);
		run(ScratchCard::test);
		waitMs(5600);
		shot("diana-test-card");
		check("a test card isn't counted", get(mc -> Config.get().diana.cardNo == 1));
		run(() -> Minecraft.getInstance().player.connection.sendCommand("sz diana"));
		waitMs(400);
		shot("diana-command");
		waitMs(6000);
		// old logs
		java.nio.file.Path logs = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("skyzen-old-logs");
		log(logs.resolve("2026-12-04-2.log.gz"), "Oi! You dug out a Sphinx! (4)", "\u00a7eYou dug out a Griffin Burrow! \u00a77(1/10) (2)", "RARE DROP! You dug out a Griffin Feather! (3)", "You finished the Griffin burrow chain! (10/10)");
		log(logs.resolve("2026-12-04-10.log.gz"), "Danger! You dug out a Minos Hunter!", "You dug out a Griffin Burrow! (2/10)");
		log(logs.resolve("2026-12-22-1.log"), "[MVP+] Bob: You dug out a Griffin Burrow! (2/10)", "Wow! You dug out 1,000,000 coins!", "You dug out a Griffin Burrow! (2/10)");
		Config.DianaData o = Diana.readLogs(logs);
		same("reads old logs", "4 burrows, 1 chain, 2 mobs, 1000000 coins", o.total.burrows + " burrows, " + o.total.chains + " chain, " + o.total.mobs + " mobs, " + Math.round(o.total.coins) + " coins");
		same("in order, over two events", "1 past, since Sphinx 1", o.past.size() + " past, since Sphinx " + o.since.get("Sphinx"));
		run(() -> Diana.finish(o));
		same("never swaps a longer count for a shorter one", 50L, get(mc -> Config.get().diana.total.burrows));
		ctx.setScreen(SettingsScreen::new);
		waitMs(400);
		run(() -> ((SettingsScreen) Minecraft.getInstance().gui.screen()).show(14, false));
		waitMs(400);
		shot("diana-settings");
		ctx.setScreen(() -> null);
	}

	// ---------- nucleus scratch cards ----------

	/** A loot bundle the way Hypixel prints it, with another mod's line in the middle. */
	private void bundle(String... loot) {
		say("\u2726 You placed the Topaz Crystal!");
		say("\u25AC".repeat(64));
		say("  CRYSTAL NUCLEUS LOOT BUNDLE ");
		say("");
		say("  REWARDS");
		for (String l : loot) say("    " + l);
		say("[SkyHanni] Profit for Crystal Nucleus Run: -829k");
		say("\u25AC".repeat(64));
		say("Pick it up near the Nucleus Vault!");
	}

	/** Moves the mouse back and forth over a seal with the button held, the way you would. */
	private void rub(int seal, int rows) {
		double sc = get(mc -> (double) mc.getWindow().getGuiScale());
		float[] at = get(mc -> NucleusCard.sealAt(seal));
		ctx.getInput().setCursorPos((at[0] - 20 * at[2]) * sc, (at[1] - 24 * at[2]) * sc);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		for (int i = 0; i < rows && get(mc -> NucleusCard.sealed(seal)); i++) {
			ctx.getInput().setCursorPos((at[0] + (i % 2 == 0 ? 20 : -20) * at[2]) * sc, (at[1] + (-24 + i * 9) * at[2]) * sc);
			ctx.waitTicks(1);
		}
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
	}

	private void scratching() {
		run(() -> {
			Config.get().nucleusByHand = true;
			Config.get().trophies.remove("first_spin");
		});
		String[] loot = {"Divan Fragment x2", " Fine Jasper Gemstone x2", "Jaderald", "Treasurite x10", " Flawed Topaz Gemstone x86", " Fine Ruby Gemstone", " Fine Jade Gemstone", "Recall Potion", "+800 HOTM Exp"};
		// it waits while you're in something else
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
		bundle(loot);
		until(2000, mc -> NucleusCard.busy());
		waitMs(900);
		check("doesn't barge into another screen", get(mc -> !(mc.gui.screen() instanceof NucleusScreen) && NucleusCard.sealed(0)));
		shot("scratch-waiting");
		ctx.setScreen(() -> null);
		check("comes up once that's closed", until(3000, mc -> mc.gui.screen() instanceof NucleusScreen));
		waitMs(1200);
		shot("scratch-ready");
		rub(6, 7);
		check("the middle one is locked at first", get(mc -> NucleusCard.sealed(6)));
		shot("scratch-locked");
		check("nothing opens without the button", get(mc -> NucleusCard.sealed(0)));
		rub(0, 3);
		check("half a scratch isn't enough", get(mc -> NucleusCard.sealed(0)));
		int said = get(mc -> Trackers.said);

		// half way, the button still down
		double sc = get(mc -> (double) mc.getWindow().getGuiScale());
		float[] one = get(mc -> NucleusCard.sealAt(1));
		ctx.getInput().setCursorPos((one[0] - 18 * one[2]) * sc, (one[1] - 16 * one[2]) * sc);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		for (int i = 0; i < 4; i++) {
			ctx.getInput().setCursorPos((one[0] + (i % 2 == 0 ? 18 : -14) * one[2]) * sc, (one[1] + (-12 + i * 6) * one[2]) * sc);
			ctx.waitTicks(1);
		}
		ctx.takeScreenshot("scratch-half");
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		for (int i = 0; i < 6; i++) {
			int seal = i;
			rub(seal, 7);
			check("seal " + seal + " comes off", get(mc -> !NucleusCard.sealed(seal)));
		}
		check("not done with one left", get(mc -> !NucleusCard.done() && NucleusCard.sealed(6)));
		waitMs(500);
		same("chat doesn't give it away", said, get(mc -> Trackers.said));
		shot("scratch-last-one");
		rub(6, 7);
		check("then the middle one", get(mc -> !NucleusCard.sealed(6)));
		check("and it's done", until(3000, mc -> NucleusCard.done()));
		waitMs(500);
		shot("scratch-done");
		check("it stays until you've had a look", get(mc -> mc.gui.screen() instanceof NucleusScreen));
		check("counts for the card", get(mc -> Trophies.has("first_spin") && Trophies.has("nu_hand")));
		check("and then chat says it", get(mc -> Trackers.said) > said);
		click(new int[]{40, 40});
		check("a click puts it away", until(2000, mc -> mc.gui.screen() == null) && until(3000, mc -> !NucleusCard.busy()));

		// closing it early: the drill finishes at the side
		run(NucleusCard::test);
		until(3000, mc -> mc.gui.screen() instanceof NucleusScreen);
		waitMs(900);
		rub(0, 7);
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		check("Esc gives you the game back", until(1000, mc -> mc.gui.screen() == null) && get(mc -> NucleusCard.busy()));
		waitMs(1400);
		shot("scratch-side");
		check("and the rest gets drilled", until(9000, mc -> !NucleusCard.sealed(6)));
		check("and doesn't come back up", get(mc -> mc.gui.screen() == null));
		until(12_000, mc -> !NucleusCard.busy());

		// Space: the drill does it in front of you
		run(NucleusCard::test);
		until(3000, mc -> mc.gui.screen() instanceof NucleusScreen);
		waitMs(700);
		ctx.getInput().pressKey(InputConstants.KEY_SPACE);
		check("Space lets the drill do it", until(9000, mc -> NucleusCard.done()) && get(mc -> mc.gui.screen() instanceof NucleusScreen));
		ctx.getInput().pressKey(InputConstants.KEY_SPACE);
		check("and closes it when it's done", until(2000, mc -> mc.gui.screen() == null));
		until(3000, mc -> !NucleusCard.busy());
	}

	private void nucleus() {
		run(() -> {
			Config c = Config.get();
			c.gamble.nucleus = new Config.Activity();
			c.nucleusShow = 0;
			c.nucleusByHand = false;   // first on its own, then by hand
			for (Trophies.Trophy t : Trophies.ALL) if (!t.id().equals("first_spin") && !t.id().equals("jackpot")) c.trophies.putIfAbsent(t.id(), 1L);
			c.trophies.remove("first_spin");
			c.trophies.remove("jackpot");
			Trophies.clearNotes();
		});
		bundle("Pickonimbus 2000", "\uE0A1 Fine Amber Gemstone", "\uE0A2 Fine Amethyst Gemstone", "\u2618 Fine Jade Gemstone", " Fine Jasper Gemstone", " Fine Ruby Gemstone", " Fine Sapphire Gemstone", " Fine Topaz Gemstone x2",
				" Flawed Amber Gemstone x6", " Flawed Jade Gemstone x36", " Flawed Topaz Gemstone x86", "+800 HOTM Exp", "Enchanted Book (Lapidary I)", "Prehistoric Egg");
		check("a nucleus run deals a card", until(2000, mc -> NucleusCard.busy()));
		double worth = 55_000 + 31_000 + 29_000 + 33_000 + 190_000 + 30_000 + 30_000 + 68_000 + 2_400 + 14_400 + 36_120 + 48_000;
		same("worth what's in it", Math.round(worth), get(mc -> Math.round(NucleusCard.total())));
		same("seven seals", 7, get(mc -> NucleusCard.finds().size()));
		same("the best one is in the middle", "Fine Jasper", get(mc -> NucleusCard.finds().get(6).name()));
		check("the XP isn't loot", get(mc -> Config.get().gamble.nucleus.items.keySet().stream().noneMatch(k -> k.contains("Exp") || k.contains("Pick it") || k.contains("Profit"))));
		check("the book is", get(mc -> Config.get().gamble.nucleus.items.containsKey("ENCHANTMENT_LAPIDARY_1")));
		same("counted once", 1L, get(mc -> Config.get().gamble.nucleus.done));
		waitMs(150);
		shot("nucleus-start");
		waitMs(1000);
		shot("nucleus-drilling");
		waitMs(1750);
		shot("nucleus-last");
		waitMs(2300);
		shot("nucleus-loss");
		check("and gives the card for it", get(mc -> Trophies.has("first_spin") && !Trophies.has("jackpot")));
		check("then it goes away", until(9000, mc -> !NucleusCard.busy()));
		bundle("Divan Fragment x2", " Fine Jasper Gemstone x2", "Jaderald", "Treasurite x10", " Flawed Topaz Gemstone x86", "Recall Potion", "Gemstone Powder x3,200");
		until(2000, mc -> NucleusCard.busy());
		waitMs(6200);
		shot("nucleus-profit");
		until(9000, mc -> !NucleusCard.busy());
		bundle("Divan's Alloy", "Quick Claw", " Fine Jasper Gemstone", " Fine Topaz Gemstone", " Fine Ruby Gemstone", " Flawed Topaz Gemstone x12", "+800 HOTM Exp");
		until(2000, mc -> NucleusCard.busy());
		waitMs(3500);
		shot("nucleus-tease");
		waitMs(1500);
		shot("nucleus-burst");
		waitMs(1400);
		shot("nucleus-jackpot");
		check("a jackpot counts", get(mc -> Trophies.has("jackpot") && NucleusCard.sessionJackpots == 1));
		until(9000, mc -> !NucleusCard.busy());
		same("odds of an Alloy", 1063L, NucleusCard.oneIn("DIVAN_ALLOY"));
		run(() -> Config.get().nucleusShow = 1);
		bundle("Divan Fragment", " Fine Jasper Gemstone", " Fine Topaz Gemstone");
		check("or the slot machine, if you'd rather", until(2000, mc -> SlotMachine.phase != 0) && get(mc -> !NucleusCard.busy()));
		until(12_000, mc -> SlotMachine.phase == 0);
		run(() -> Config.get().nucleusShow = 3);
		bundle("Divan Fragment", " Fine Jasper Gemstone");
		waitMs(500);
		check("or nothing", get(mc -> SlotMachine.phase == 0 && !NucleusCard.busy()));
		same("all of them counted", 5L, get(mc -> Config.get().gamble.nucleus.done));
		run(() -> Config.get().nucleusShow = 0);
		scratching();
		ctx.getInput().resizeWindow(1920, 1080);
		run(() -> {
			Minecraft.getInstance().options.guiScale().set(3);
			Minecraft.getInstance().resizeGui();
			Config.get().nucleusByHand = false;
			NucleusCard.test();
		});
		waitMs(5800);
		shot("nucleus-big");
		until(9000, mc -> !NucleusCard.busy());
		ctx.getInput().resizeWindow(1280, 720);
		run(() -> {
			Minecraft.getInstance().options.guiScale().set(2);
			Minecraft.getInstance().resizeGui();
			Config.get().trophies.clear();
			Config.get().gamble.nucleus = new Config.Activity();
			Trophies.clearNotes();
		});
	}

	// ---------- trophy cards and the binder ----------

	private static List<String> promos(String when) {
		return Trophies.promos(java.time.ZonedDateTime.parse(when));
	}

	private static BinderScreen binder(Minecraft mc) {
		return (BinderScreen) mc.gui.screen();
	}

	private void binder() {
		check("fourteen sets of nine", Trophies.ALL.size() == Trophies.SETS.size() * 9 && get(mc -> {
			for (int i = 0; i < Trophies.ALL.size(); i++) if (Trophies.ALL.get(i).set() != i / 9) return false;
			return true;
		}));
		same("no two share an ID", Trophies.ALL.size(), (int) Trophies.ALL.stream().map(Trophies.Trophy::id).distinct().count());
		for (Trophies.Trophy t : Trophies.ALL) {
			boolean art = SkyzenGameTest.class.getResource("/assets/skyzen/textures/gui/cards/" + t.id() + ".png") != null;
			boolean fits = get(mc -> mc.font.width(t.name()) <= 125 && DropCard.wrap(mc.font, t.how(), 160).size() <= 2 && DropCard.wrap(mc.font, Trophies.how(t), 160).size() <= 2)
					&& SkyzenGameTest.class.getResource("/assets/skyzen/textures/gui/cards/plain/" + t.id() + ".png") != null;
			if (!art || !fits) check("card " + t.id() + (art ? " is too wordy" : " has no picture"), false);
		}
		same("Christmas", List.of("promo_xmas"), promos("2026-12-25T12:30:00Z"));
		same("New Year at 11:11", List.of("promo_newyear", "promo_wish"), promos("2027-01-01T23:11:20Z"));
		same("Friday the 13th", List.of("promo_unlucky"), promos("2027-08-13T10:00:00Z"));
		same("full moon, 24 December 2026", List.of("promo_moon"), promos("2026-12-24T01:28:00Z"));
		same("an ordinary day", List.of(), promos("2027-01-13T10:00:00Z"));
		check("the full moon is right to 15 minutes", Math.abs(Trophies.nearestFullMoon(java.time.Instant.parse("2027-01-20T00:00:00Z").toEpochMilli()) - java.time.Instant.parse("2027-01-22T12:17:00Z").toEpochMilli()) < 15 * 60_000);

		// updating from 1.8.0 with a lot already done
		Map<String, Long> had = get(mc -> new java.util.LinkedHashMap<>(Config.get().trophies));
		run(() -> {
			Config c = Config.get();
			Trophies.clearNotes();
			c.trophies.clear();
			c.trophySeen.clear();
			long old = System.currentTimeMillis() - 86_400_000;
			c.trophies.put("million", old);
			c.trophies.put("ten_million", old);
			c.diana.total.burrows = 44_919;
			c.diana.total.mobCounts.put("Minos Inquisitor", 222L);
			c.diana.total.mobCounts.put("King Minos", 36L);
			c.diana.total.drops.put("Chimera I", 23L);
			c.diana.bestPace = 582;
			c.slayerKills.put("Sven Packmaster IV", 61L);
			c.gamble.nucleus.done = 4;
			c.bestPulls.clear();
			Object[][] pulls = {{"Chimera I", "ENCHANTMENT_CHIMERA_1", "RARE", 96_000_000.0, 5}, {"Overflux Capacitor", "OVERFLUX_CAPACITOR", "CRAZY RARE", 31_500_000.0, 4}, {"Judgement Core", "JUDGEMENT_CORE", "CRAZY RARE", 210_000_000.0, 4},
					{"Daedalus Stick", "DAEDALUS_STICK", "RARE", 7_400_000.0, 4}, {"Ender Dragon", "", "PET", 640_000_000.0, 4}, {"Summoning Eye", "SUMMONING_EYE", "RARE", 1_300_000.0, 3},
					{"Dwarf Turtle Shelmet", "DWARF_TURTLE_SHELMET", "RARE", 900_000.0, 2}, {"Minos Relic", "MINOS_RELIC", "RARE", 21_000_000.0, 3}, {"Crochet Tiger Plushie", "CROCHET_TIGER_PLUSHIE", "RARE", 300_000.0, 3}, {"Griffin Feather", "GRIFFIN_FEATHER", "RARE", 40_000.0, 2}};
			for (Object[] o : pulls) {
				Config.Pull p = new Config.Pull();
				p.name = (String) o[0];
				p.id = (String) o[1];
				p.kind = (String) o[2];
				p.value = (Double) o[3];
				p.rarity = (Integer) o[4];
				p.at = System.currentTimeMillis();
				p.nth = 3;
				p.serial = 41;
				p.mf = "+245%";
				c.bestPulls.add(p);
			}
			c.bestPulls.sort((a, b) -> Double.compare(b.value, a.value));
			Trophies.checkTotals();
		});
		check("what you'd already done counts", get(mc -> Trophies.has("burrows_1k") && Trophies.has("burrows_10k") && !Trophies.has("burrows_50k") && Trophies.has("diana_inq") && Trophies.has("diana_mythic") && Trophies.has("diana_chimera")
				&& Trophies.has("diana_pace") && Trophies.has("slayer_1") && !Trophies.has("slayer_100")));
		check("a lot at once is one note", until(4000, mc -> Trophies.showing() != null));
		waitMs(2600);
		shot("binder-note-stack");
		waitMs(3100);
		shot("binder-note-collect");
		check("and then it's gone", until(4000, mc -> Trophies.showing() == null || !Trophies.showing().id().equals("diana_chimera")));
		run(() -> Trophies.unlock("jackpot"));
		until(3000, mc -> Trophies.showing() != null);
		waitMs(300);
		shot("binder-note-in");
		waitMs(500);
		shot("binder-note-developing");
		waitMs(1900);
		shot("binder-note");
		until(8000, mc -> Trophies.showing() == null);

		run(() -> Minecraft.getInstance().player.connection.sendCommand("sz binder"));
		check("/sz binder opens it", until(2000, mc -> mc.gui.screen() instanceof BinderScreen));
		waitMs(120);
		shot("binder-opening-1");
		waitMs(180);
		shot("binder-opening-2");
		waitMs(900);
		shot("binder-developing");
		same("at the page with the new cards", 0, get(mc -> binder(mc).spread()));
		waitMs(2500);
		shot("binder-cover");
		check("seen ones aren't new any more", get(mc -> Config.get().trophySeen.contains("jackpot")));
		click(get(mc -> binder(mc).tabAt(1)));
		same("a tab turns to its set", 1, get(mc -> binder(mc).spread()));
		for (int i = 1; i < 4; i++) {
			float at = new float[]{0, 0.35f, 0.55f, 0.72f}[i];
			run(() -> binder(Minecraft.getInstance()).held = at);
			shot("binder-turning-" + i);
		}
		run(() -> binder(Minecraft.getInstance()).held = -1);
		waitMs(5200);
		shot("binder-myths-hunt");
		click(get(mc -> binder(mc).pocketAt(2, 6)));
		check("a click takes the card out", get(mc -> binder(mc).zoomed()));
		waitMs(700);
		shot("binder-zoom");
		ctx.getInput().scroll(1);
		ctx.waitTicks(2);
		waitMs(400);
		shot("binder-zoom-locked");
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		ctx.waitTicks(2);
		check("Esc puts it back and leaves the binder open", get(mc -> mc.gui.screen() instanceof BinderScreen b && !b.zoomed()));
		waitMs(500);
		for (int i = 2; i < BinderScreen.SPREADS; i++) {
			int at = i;
			ctx.getInput().pressKey(InputConstants.KEY_RIGHT);
			ctx.waitTicks(2);
			same("right arrow turns to spread " + i, at, get(mc -> binder(mc).spread()));
			waitMs(900);
			shot("binder-spread-" + i);
		}
		run(() -> binder(Minecraft.getInstance()).go(BinderScreen.PULLS / 2));
		waitMs(900);
		click(get(mc -> binder(mc).pocketAt(BinderScreen.PULLS, 0)));
		waitMs(700);
		shot("binder-zoom-pull");
		click(new int[]{20, 20});
		waitMs(500);
		ctx.getInput().resizeWindow(1920, 1080);
		run(() -> {
			Minecraft.getInstance().options.guiScale().set(3);
			Minecraft.getInstance().resizeGui();
		});
		run(() -> {
			for (Trophies.Trophy t : Trophies.ALL) Config.get().trophies.put(t.id(), System.currentTimeMillis());
			for (Trophies.Trophy t : Trophies.ALL) Config.get().trophySeen.add(t.id());
		});
		ctx.setScreen(() -> new BinderScreen(null, 0));
		waitMs(1300);
		for (int i = 0; i < BinderScreen.SPREADS; i++) {
			int at = i;
			run(() -> binder(Minecraft.getInstance()).go(at));
			waitMs(900);
			shot("binder-full-" + i);
		}
		run(() -> binder(Minecraft.getInstance()).zoom(6, 8));
		waitMs(700);
		shot("binder-full-zoom");
		ctx.getInput().resizeWindow(854, 480);
		run(() -> {
			Minecraft.getInstance().options.guiScale().set(2);
			Minecraft.getInstance().resizeGui();
		});
		ctx.setScreen(() -> new BinderScreen(null, 3));
		waitMs(1500);
		shot("binder-small");
		ctx.setScreen(() -> null);
		ctx.getInput().resizeWindow(1280, 720);
		run(() -> {
			Minecraft.getInstance().resizeGui();
			Config c = Config.get();
			c.trophies.clear();
			c.trophies.putAll(had);
			c.trophySeen.clear();
			c.bestPulls.clear();
			c.diana = new Config.DianaData();
			c.slayerKills.clear();
			c.gamble.nucleus.done = 0;
			Trophies.clearNotes();
		});
	}

	/** Every /sz command that only shows something. */
	// ---------- packs, jobs, covers and secrets ----------

	private static PackScreen packs(Minecraft mc) {
		return (PackScreen) mc.gui.screen();
	}

	/** Packs waiting, leaving out the ones for cards (some more may unlock while this runs). */
	private static int jobPacks(Minecraft mc) {
		return Config.get().packs - (int) Config.get().packsFor.stream().filter(k -> !k.startsWith("set:")).count();
	}

	private static Packs.Pull pull(String id, int finish) {
		return new Packs.Pull(Trophies.byId(id), finish, Packs.finish(id));
	}

	/** Holds the mouse down on the pack's top and drags across it, stopping part way for a picture. */
	private void ripOpen(String half) {
		double sc = get(mc -> (double) mc.getWindow().getGuiScale());
		int[] a = get(mc -> packs(mc).ripAt(0.03f)), b = get(mc -> packs(mc).ripAt(0.6f)), c = get(mc -> packs(mc).ripAt(1.02f));
		ctx.getInput().setCursorPos(a[0] * sc, a[1] * sc);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		for (int i = 1; i <= 8; i++) {
			ctx.getInput().setCursorPos((a[0] + (b[0] - a[0]) * i / 8.0) * sc, a[1] * sc);
			ctx.waitTicks(1);
		}
		if (half != null) ctx.takeScreenshot(half);
		check("half a rip isn't open yet", get(mc -> packs(mc).phase()) == PackScreen.SEALED);
		for (int i = 1; i <= 8; i++) {
			ctx.getInput().setCursorPos((b[0] + (c[0] - b[0]) * i / 8.0) * sc, a[1] * sc);
			ctx.waitTicks(1);
		}
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
	}

	private void packs() {
		int[] n = new int[5], gold = new int[5];
		for (int i = 0; i < 60_000; i++) {
			n[Packs.roll(false, (i + 0.5) / 60_000)]++;
			gold[Packs.roll(true, (i + 0.5) / 60_000)]++;
		}
		same("the odds are the odds", List.of(49_900, 7_500, 2_000, 500, 100), java.util.Arrays.stream(n).boxed().toList());
		same("golden packs do better", List.of(0, 52_200, 6_000, 1_500, 300), java.util.Arrays.stream(gold).boxed().toList());

		Map<String, Long> had = get(mc -> new java.util.LinkedHashMap<>(Config.get().trophies));
		String got = get(mc -> {
			Config c = Config.get();
			c.trophies.clear();
			c.packsFor.clear();
			c.finishes.clear();
			c.packs = c.goldPacks = c.spareCards = c.packPity = 0;
			for (Trophies.Trophy t : Trophies.ALL.subList(0, 20)) c.trophies.put(t.id(), System.currentTimeMillis());
			Packs.settle();
			String s = c.packs + " " + c.goldPacks;
			Packs.settle();
			return s + " " + c.packs;
		});
		same("a pack for every card you had, a golden one for each full set", "20 2 20", got);
		check("the last card is always shiny, and the twentieth pack is better", get(mc -> {
			for (int i = 0; i < 300; i++) if (Packs.fill(false, false).get(2).finish() < 1) return false;
			Config.get().packPity = 19;
			for (int i = 0; i < 300; i++) if (Packs.fill(false, false).stream().mapToInt(Packs.Pull::finish).max().orElse(0) < 2) return false;
			Config.get().packPity = 0;
			return true;
		}));

		// today's jobs
		check("three different jobs a day", get(mc -> {
			Jobs.deal(java.time.LocalDate.now());
			return Config.get().jobs.size() == 3 && Config.get().jobs.stream().map(j -> j.kind).distinct().count() == 3;
		}));
		same("doing them pays packs", "1 | 2 | 23 3", get(mc -> {
			Config c = Config.get();
			double made = Profit.overall.coins;
			String[] kinds = {"profit", "sea", "bosses"};
			for (int i = 0; i < 3; i++) {
				Config.Job j = new Config.Job();
				j.kind = kinds[i];
				j.goal = i == 0 ? 2_000_000 : 15;
				c.jobs.set(i, j);
			}
			java.time.LocalDate day = java.time.LocalDate.now();
			Profit.overall.coins = 1_000_000;
			Jobs.tick(day);
			for (double v : new double[]{2_500_000, 1_200_000, 2_500_000, 2_900_000}) {   // down and back up again isn't profit twice
				Profit.overall.coins = v;
				Jobs.tick(day);
			}
			String s = c.jobs.stream().filter(j -> j.done).count() + "";
			if (c.jobs.get(0).have != 1_900_000) return "profit counted as " + c.jobs.get(0).have;
			c.seaCreatures += 20;
			Jobs.tick(day);
			s = c.jobs.stream().filter(j -> j.done).count() + " | ";
			Profit.overall.coins = 3_100_000;
			Jobs.tick(day);
			s += c.jobs.stream().filter(j -> j.done).count() + " | ";
			c.slayerKills.merge("Sven Packmaster IV", 15L, Long::sum);
			Jobs.tick(day);
			Profit.overall.coins = made;
			return s + c.packs + " " + c.goldPacks;
		}));
		run(() -> Jobs.deal(java.time.LocalDate.now()));
		run(() -> {   // some to look at
			String[] kinds = {"burrows", "bosses", "profit"};
			double[] goals = {150, 8, 5_000_000}, have = {96, 8, 1_340_000};
			for (int i = 0; i < 3; i++) {
				Config.Job j = new Config.Job();
				j.kind = kinds[i];
				j.goal = goals[i];
				j.have = have[i];
				j.done = i == 1;
				Config.get().jobs.set(i, j);
			}
		});

		run(() -> Minecraft.getInstance().player.connection.sendCommand("sz packs"));
		check("/sz packs opens the table", until(2000, mc -> mc.gui.screen() instanceof PackScreen));
		waitMs(1100);
		shot("packs-table");
		click(get(mc -> packs(mc).swapAt(0)));
		check("a job can be swapped once", get(mc -> !Config.get().jobs.get(0).kind.equals("burrows") && Config.get().jobs.get(0).swapped && !Jobs.swap(0)));
		int left = get(SkyzenGameTest::jobPacks);
		run(() -> packs(Minecraft.getInstance()).rig(List.of(pull("burrows_1k", 0), pull("jackpot", 1), pull("diana_mythic", 2))));
		ripOpen("packs-ripping");
		check("then it's open", get(mc -> packs(mc).phase()) != PackScreen.SEALED);
		waitMs(150);
		ctx.takeScreenshot("packs-torn");
		waitMs(500);
		ctx.takeScreenshot("packs-rising");
		check("and the cards are out", until(3000, mc -> packs(mc).phase() == PackScreen.CARDS));
		same("that's one pack fewer", left - 1, get(SkyzenGameTest::jobPacks));
		waitMs(300);
		shot("packs-face-down");
		click(get(mc -> packs(mc).cardAt(0)));
		waitMs(120);
		ctx.takeScreenshot("packs-turning");
		check("a click turns one over", until(2000, mc -> packs(mc).shown(0)) && get(mc -> !packs(mc).shown(1)));
		click(get(mc -> packs(mc).cardAt(1)));
		click(get(mc -> packs(mc).cardAt(2)));
		check("and the others", until(3000, mc -> packs(mc).shown(1) && packs(mc).shown(2)));
		waitMs(900);
		shot("packs-turned");
		same("the binder keeps the finishes", "0 1 2 1", get(mc -> Packs.finish("burrows_1k") + " " + Packs.finish("jackpot") + " " + Packs.finish("diana_mythic") + " " + Config.get().spareCards));
		click(get(mc -> packs(mc).cardAt(1)));
		check("a click brings the next one", get(mc -> packs(mc).phase()) == PackScreen.SEALED);
		run(() -> packs(Minecraft.getInstance()).rig(List.of(pull("burrows_10k", 3), pull("jackpot", 1), pull("card_holo", 4))));
		ctx.getInput().pressKey(InputConstants.KEY_SPACE);
		check("Space rips it for you", until(4000, mc -> packs(mc).phase() == PackScreen.CARDS));
		waitMs(200);
		ctx.getInput().pressKey(InputConstants.KEY_SPACE);
		waitMs(700);
		ctx.takeScreenshot("packs-trembling");
		check("and turns them all over", until(9000, mc -> packs(mc).shown(0) && packs(mc).shown(1) && packs(mc).shown(2)));
		waitMs(250);
		ctx.takeScreenshot("packs-best-burst");
		waitMs(1000);
		shot("packs-best");
		check("one you had is a spare", get(mc -> Config.get().spareCards == 2 && Packs.finish("card_holo") == 4 && Packs.finish("burrows_10k") == 3 && Config.get().packPity == 0));
		run(() -> Config.get().spareCards = 9);
		int before = get(mc -> Config.get().packs);
		check("ten spares make a pack", get(mc -> Packs.keep(List.of(pull("jackpot", 1)), false) && Config.get().packs == before && Config.get().spareCards == 0));

		run(() -> Config.get().goldPacks = 1);
		ctx.setScreen(() -> new PackScreen(null));
		waitMs(900);
		int kept = get(mc -> Config.get().finishes.hashCode() + Config.get().packs);
		ctx.setScreen(() -> new PackScreen(null, true));
		waitMs(600);
		ctx.getInput().pressKey(InputConstants.KEY_SPACE);
		until(4000, mc -> packs(mc).phase() == PackScreen.CARDS);
		ctx.getInput().pressKey(InputConstants.KEY_SPACE);
		until(9000, mc -> packs(mc).shown(0) && packs(mc).shown(1) && packs(mc).shown(2));
		waitMs(700);
		shot("packs-test");
		same("a test pack isn't kept", kept, get(mc -> Config.get().finishes.hashCode() + Config.get().packs));
		run(() -> {
			Config.get().packs = 0;
			Config.get().goldPacks = 1;
		});
		ctx.setScreen(() -> new PackScreen(null));
		waitMs(1000);
		shot("packs-golden");
		run(() -> Config.get().goldPacks = 0);
		ctx.setScreen(() -> new PackScreen(null));
		waitMs(700);
		shot("packs-empty");

		// finishes and covers in the binder
		run(() -> {
			Config c = Config.get();
			c.trophies.clear();
			for (Trophies.Trophy t : Trophies.ALL.subList(0, 36)) c.trophies.put(t.id(), System.currentTimeMillis());
			for (Trophies.Trophy t : Trophies.ALL) {
				c.trophySeen.add(t.id());
				c.packsFor.add(t.id());
			}
			for (int i = 0; i < 9; i++) c.finishes.put(Trophies.ALL.get(9 + i).id(), 1 + i % 4);
			c.packs = 12;
		});
		ctx.setScreen(() -> new BinderScreen(null, 0));
		waitMs(1300);
		shot("binder-covers");
		click(get(mc -> binder(mc).swatchAt(9)));
		same("a locked cover stays locked", "", get(mc -> Config.get().binderCover));
		click(get(mc -> binder(mc).swatchAt(1)));
		same("an open one goes on", "crimson", get(mc -> Config.get().binderCover));
		run(() -> binder(Minecraft.getInstance()).go(1));
		waitMs(900);
		shot("binder-finishes");
		for (int i = 0; i < 4; i++) {
			int at = i;
			run(() -> binder(Minecraft.getInstance()).zoom(2, at));
			waitMs(700);
			shot("binder-finish-" + Packs.FINISHES[1 + i].toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
		}
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		waitMs(500);
		click(get(mc -> binder(mc).packsAt()));
		check("the packs button opens them", get(mc -> mc.gui.screen() instanceof PackScreen));
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		ctx.waitTicks(2);
		check("and Esc comes back to the binder", get(mc -> mc.gui.screen() instanceof BinderScreen));

		// you know what
		run(() -> binder(Minecraft.getInstance()).go(7));
		waitMs(900);
		shot("extra-1");
		run(() -> binder(Minecraft.getInstance()).zoom(14, 3));
		waitMs(300);
		run(() -> binder(Minecraft.getInstance()).looked(8_400));
		waitMs(200);
		ctx.takeScreenshot("extra-2");
		run(() -> binder(Minecraft.getInstance()).looked(4_000));
		check("extra 1", until(3000, mc -> Trophies.has("secret_eye")));
		waitMs(300);
		ctx.takeScreenshot("extra-3");
		waitMs(1500);
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		waitMs(500);
		run(() -> binder(Minecraft.getInstance()).duck());
		waitMs(1500);
		shot("extra-4");
		click(get(mc -> binder(mc).duckAt()));
		check("extra 2", get(mc -> Trophies.has("secret_duck")));
		for (int k : new int[]{InputConstants.KEY_UP, InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_DOWN, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, InputConstants.KEY_B, InputConstants.KEY_A}) {
			ctx.getInput().pressKey(k);
			ctx.waitTicks(1);
		}
		check("extra 3", get(mc -> Trophies.has("secret_code")));
		waitMs(500);
		ctx.takeScreenshot("extra-5");
		run(() -> {
			for (int i = 0; i < BinderScreen.SPREADS; i++) binder(Minecraft.getInstance()).go(i);
		});
		check("extra 4", get(mc -> Trophies.has("secret_flick")));
		run(() -> SlayerTracker.spawnAt = System.currentTimeMillis());
		ctx.setScreen(() -> new BinderScreen(null, 0));
		run(() -> SlayerTracker.spawnAt = 0);
		check("extra 5", get(mc -> Trophies.has("secret_timing")));
		ctx.setScreen(() -> null);
		run(() -> Minecraft.getInstance().player.connection.sendCommand("sz zen"));
		run(() -> Minecraft.getInstance().player.connection.sendCommand("sz calc 9 + 10"));
		check("extra 6", until(2000, mc -> Trophies.has("secret_zen") && Trophies.has("secret_sum")));
		run(() -> {
			Trophies.tests = 9;
			Config.get().nucleusByHand = true;
		});
		run(NucleusCard::test);
		check("extra 7", get(mc -> Trophies.has("secret_more")));
		run(() -> Trophies.tests = -1000);
		check("the geode comes up", until(3000, mc -> mc.gui.screen() instanceof NucleusScreen));
		waitMs(1000);
		double sc = get(mc -> (double) mc.getWindow().getGuiScale());
		float[] mid = get(mc -> NucleusCard.sealAt(6));
		ctx.getInput().setCursorPos((mid[0] - 80 * mid[2]) * sc, (mid[1] + 10 * mid[2]) * sc);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		waitMs(2500);
		check("not straight away", get(mc -> !Trophies.has("secret_edge")));
		check("extra 8", until(5000, mc -> Trophies.has("secret_edge")));
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		until(15_000, mc -> !NucleusCard.busy());
		check("all nine", get(mc -> Trophies.countIn(13)) == 9);
		run(() -> {
			Config.get().binderCover = "void";
			for (Trophies.Trophy t : Trophies.ALL) Config.get().trophies.put(t.id(), System.currentTimeMillis());
		});
		ctx.setScreen(() -> new BinderScreen(null, 14));
		waitMs(330);
		ctx.takeScreenshot("extra-6");
		waitMs(1200);
		shot("extra-7");
		run(() -> Config.get().binderCover = "prism");
		run(() -> binder(Minecraft.getInstance()).go(0));
		waitMs(900);
		shot("extra-8");
		ctx.setScreen(() -> null);
		same("days in a row", "3 3 1 3", get(mc -> {
			Config c = Config.get();
			c.playDay = "2026-12-24";
			c.playStreak = c.playStreakBest = 2;
			long now = System.currentTimeMillis();
			Trophies.played(now, java.time.LocalDate.parse("2026-12-25"));
			String s = c.playStreak + " " + c.playStreakBest;
			Trophies.played(now, java.time.LocalDate.parse("2026-12-25"));
			Trophies.played(now, java.time.LocalDate.parse("2026-12-27"));
			s += " " + c.playStreak + " " + c.playStreakBest;
			c.playDay = java.time.LocalDate.now().toString();
			return s;
		}));
		run(() -> {
			Config c = Config.get();
			c.trophies.clear();
			c.trophies.putAll(had);
			c.trophySeen.clear();
			c.finishes.clear();
			c.slayerKills.clear();
			c.packs = c.goldPacks = c.spareCards = 0;
			c.binderCover = "";
			Trophies.clearNotes();
		});
	}

	private void commands() {
		for (String c : new String[]{"flips", "stonks", "stonks test", "zealot", "gamble", "skills", "profit", "sinkers", "slayer", "sven", "highlight", "chat", "wp", "wp add Test spot", "dungeon", "calc 64*1.2m",
				"session", "nucleus", "deaths", "p3", "dragons", "notes", "note Bob good tank", "notes", "bedtime 2h", "trophies list", "trophies", "binder raids", "rng", "luck", "route", "route preset", "coins", "mp", "check", "kuudra", "orders", "goal coins 100m", "goal",
				"chests", "timer 10m Cake", "alarm 18:30 Jacob", "timers", "diana", "price overflux", "value", "status", "last", "glow", "settings"}) {
			run(() -> Minecraft.getInstance().player.connection.sendCommand("sz " + c));
			ctx.waitTicks(3);
		}
		waitMs(300);
		shot("commands-end");
		ctx.setScreen(() -> null);
		run(() -> {
			Waypoints.points.clear();
			Config.get().timers.clear();
		});
	}

	private void prices() {
		run(() -> {
			Map<String, double[]> bz = new HashMap<>();
			Map<String, Double> bin = new HashMap<>();
			Map<String, String> names = new HashMap<>();
			Object[][] p = {{"POTATO_ITEM", "Potato", 3.0}, {"GRIFFIN_FEATHER", "Griffin Feather", 9_000.0}, {"NURSE_SHARK_TOOTH", "Nurse Shark Tooth", 4_000.0},
					{"FINE_CITRINE_GEM", "Fine Citrine Gemstone", 40_000.0}, {"OVERFLUX_CAPACITOR", "Overflux Capacitor", 21_000_000.0}, {"HAMSTER_WHEEL", "Hamster Wheel", 21_000.0},
					{"COMPACTED_MOONFLOWER", "Compacted Moonflower", 60_000.0}, {"ENCHANTMENT_ULTIMATE_CHIMERA_1", "", 98_000_000.0}, {"DAEDALUS_STICK", "Daedalus Stick", 3_400_000.0},
					{"ENCHANTMENT_CRITICAL_6", "", 300_000.0}, {"SUMMONING_EYE", "Summoning Eye", 700_000.0}, {"STRONG_FRAGMENT", "Strong Dragon Fragment", 9_000.0},
					{"FINE_AMBER_GEM", "Fine Amber Gemstone", 31_000.0}, {"FINE_AMETHYST_GEM", "Fine Amethyst Gemstone", 29_000.0}, {"FINE_JADE_GEM", "Fine Jade Gemstone", 33_000.0}, {"FINE_JASPER_GEM", "Fine Jasper Gemstone", 190_000.0},
					{"FINE_RUBY_GEM", "Fine Ruby Gemstone", 30_000.0}, {"FINE_SAPPHIRE_GEM", "Fine Sapphire Gemstone", 30_000.0}, {"FINE_TOPAZ_GEM", "Fine Topaz Gemstone", 34_000.0}, {"FLAWED_TOPAZ_GEM", "Flawed Topaz Gemstone", 420.0},
					{"FLAWED_AMBER_GEM", "Flawed Amber Gemstone", 400.0}, {"FLAWED_JADE_GEM", "Flawed Jade Gemstone", 400.0}, {"DIVAN_FRAGMENT", "Divan Fragment", 260_000.0}, {"PICKONIMBUS", "Pickonimbus 2000", 55_000.0},
					{"ENCHANTMENT_LAPIDARY_1", "", 48_000.0}, {"DIVAN_ALLOY", "Divan's Alloy", 640_000_000.0}, {"JUNGLE_KEY", "Jungle Key", 410_000.0}, {"PRECURSOR_APPARATUS", "Precursor Apparatus", 900_000.0}, {"GOBLIN_EGG", "Goblin Egg", 21_000.0},
					{"QUICK_CLAW", "Quick Claw", 9_400_000.0}, {"GEMSTONE_MIXTURE", "Gemstone Mixture", 210_000.0}, {"JADERALD", "Jaderald", 730_000.0}, {"TREASURITE", "Treasurite", 12_000.0}, {"RECALL_POTION", "Recall Potion", 90_000.0}};
			for (Object[] o : p) {
				double v = (Double) o[2];
				bz.put((String) o[0], new double[]{v * 0.97, v, v + 0.1});
				if (!((String) o[1]).isEmpty()) names.put((String) o[1], (String) o[0]);
			}
			names.put("Hilt of Revelations", "HILT_OF_REVELATIONS");
			bin.put("HILT_OF_REVELATIONS", 250_000.0);
			bin.put("STRONG_DRAGON_CHESTPLATE", 2_100_000.0);
			bin.put("LVL_1_LEGENDARY_MEGALODON", 14_000_000.0);
			Prices.setForTest(bz, bin, names);
		});
	}

	private static String parsed(String line) {
		Drops.Drop d = Drops.parse(line);
		return d == null ? "-" : d.kind() + "|" + d.name() + "|" + d.count() + "|" + d.mf();
	}

	private static boolean rare(String line, int rarity) {
		Drops.Drop d = Drops.parse(Glyphs.clean(line));
		return d != null && Drops.rare(d, rarity, 1_000_000);
	}

	private void logic() {
		same("area icon", "⏣ Kuudra's Hollow (T5)", Glyphs.clean("§7\uE067 §cKuudra's Hollow §8(T5)"));
		same("health bar", "1,234/2,000❤     500❈ Defense", Glyphs.clean("§c1,234/2,000\uE010     §a500\uE008 Defense"));
		same("dropped icon", "GREAT CATCH! You caught a Hat!", Glyphs.clean("\uE025 GREAT CATCH! You caught a Hat!"));
		same("gem icon", "RARE DROP! Fine Citrine Gemstone (+300% ✯ Magic Find)", Glyphs.clean("RARE DROP! \uE053 Fine Citrine Gemstone (+300% \uE01A Magic Find)"));
		same("drop: plain", "RARE|Volta|1|+245%", parsed("RARE DROP! Volta (+245%✯ Magic Find)"));
		same("drop: repeat counter", "RARE|Volta|1|+245%", parsed("RARE DROP! Volta (+245%✯ Magic Find) (2)"));
		same("drop: dug out", "RARE|Griffin Feather|1|", parsed("RARE DROP! You dug out a Griffin Feather!"));
		same("drop: brackets", "VERY RARE|Hamster Wheel|4|+180%", parsed("VERY RARE DROP! (4x Hamster Wheel) (+180% ✯ Magic Find)"));
		same("drop: book", "RARE|Chimera I|1|+300%", parsed("RARE DROP! Enchanted Book (Chimera I) (+300%✯ Magic Find)"));
		same("drop: you dropped", "CRAZY RARE|Compacted Moonflower|2|", parsed("CRAZY RARE DROP! You dropped 2x Compacted Moonflower!"));
		same("drop: plain bonus", "RARE|Mantid Claw|1|", parsed("RARE DROP! Mantid Claw (+350)"));
		same("drop: pet", "PET|Ender Dragon|1|", parsed("PET DROP! Ender Dragon"));
		same("drop: someone talking", "-", parsed("Bob: RARE DROP! lol"));
		same("drop: floor", "-", parsed("FLOOR DROP! You found Fig Log x465 on the ground!"));
		String[] junk = {"RARE DROP! Potato (+245%\uE01A Magic Find)", "RARE DROP! You dug out a Griffin Feather!", "RARE DROP! Nurse Shark Tooth (+90%\uE01A Magic Find) (2)",
				"RARE DROP! \uE053 Fine Citrine Gemstone (+90%\uE01A Magic Find)", "VERY RARE DROP! (4x Hamster Wheel) (+180%\uE01A Magic Find)", "RARE DROP! Hilt of Revelations (+90%\uE01A Magic Find)",
				"CRAZY RARE DROP! You dropped 2x Compacted Moonflower!", "RARE DROP! Mob the Fish", "RARE DROP! Crochet Tiger Plushie (+90%\uE01A Magic Find)", "CRAZY RARE DROP! (Critical VI) (+90%\uE01A Magic Find)"};
		for (String s : junk) check("not rare: " + s.substring(0, Math.min(44, s.length())), !rare(s, 2));
		check("rare: Overflux", rare("CRAZY RARE DROP! (Overflux Capacitor) (+180%\uE01A Magic Find)", 4));
		check("rare: Chimera book", rare("RARE DROP! Enchanted Book (Chimera I) (+300%\uE01A Magic Find)", 3));
		check("rare: Daedalus Stick", rare("RARE DROP! Daedalus Stick (+300%\uE01A Magic Find)", 4));
		check("rare: Megalodon Pet", rare("RARE DROP! Megalodon Pet (+300%\uE01A Magic Find)", 4));
		check("rare: unpriced but CRAZY", rare("CRAZY RARE DROP! (Warden Heart) (+300%\uE01A Magic Find)", 4));
		check("meter: Overflux is on Sven's", Drops.onMeter(RngMeter.NEED.get("Sven Packmaster"), null, Drops.parse("CRAZY RARE DROP! (Overflux Capacitor)")));
		check("meter: shark tooth isn't", !Drops.onMeter(RngMeter.NEED.get("Sven Packmaster"), null, Drops.parse("RARE DROP! Nurse Shark Tooth")));
		check("meter: Critical VI is", Drops.onMeter(RngMeter.NEED.get("Sven Packmaster"), null, Drops.parse("VERY RARE DROP! (Critical VI)")));
		check("meter: Hamster Wheel is too common", !Drops.onMeter(RngMeter.NEED.get("Sven Packmaster"), null, Drops.parse("VERY RARE DROP! (4x Hamster Wheel)")));
		check("versions", Updates.newer("1.10.0", "1.9.2") && !Updates.newer("1.7.0", "1.7.0") && !Updates.newer("1.6.9", "1.7.0") && !Updates.newer("", "1.7.0"));
		String both = "{\"assets\":[{\"name\":\"skyzen-1.7.0-sources.jar\"},{\"name\":\"skyzen-1.8.0-mc26.3.jar\"},{\"name\":\"skyzen-1.7.0.jar\"}]}";
		same("release version on 26.2", "1.7.0", Updates.version(both, "26.2"));
		same("release version on 26.3", "1.8.0", Updates.version(both, "26.3"));
		same("no jar for this Minecraft", "", Updates.version(both, "26.4"));
		same("knows which Minecraft it's for", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString(), SkyzenClient.MINECRAFT);
		check("search typos", SettingsScreen.near("kudra", "kuudra warning") && SettingsScreen.near("whele", "loot wheel") && !SettingsScreen.near("whale", "loot box"));
		check("bazaar filled", Notify.BZ_FILLED.matcher("[Bazaar] Your Buy Order for 640x Hard Stone was filled! [Go To Orders]").matches());
		check("mini-boss", SlayerTracker.MINIBOSS.matcher("SLAYER MINIBOSS! The Primordial Jockey spawned!").matches() && SlayerTracker.MINIBOSS.matcher("MINIBOSS! A Follower Soul spawned!").matches());
	}

	// ---------- the settings window ----------

	private SettingsScreen screen(Minecraft mc) {
		return (SettingsScreen) mc.gui.screen();
	}

	private void settings() {
		ctx.setScreen(SettingsScreen::new);
		waitMs(700);
		shot("settings-home");
		ctx.getInput().typeChars("wheel");
		waitMs(300);
		check("typing searches", get(mc -> screen(mc).foundCount()) >= 7);
		shot("settings-search-wheel");
		run(() -> screen(Minecraft.getInstance()).find("kudra warning"));
		waitMs(200);
		check("typo still finds it", get(mc -> screen(mc).foundCount()) >= 1);
		run(() -> screen(Minecraft.getInstance()).find("zzzzqq"));
		waitMs(200);
		same("nothing found", 0, get(mc -> screen(mc).foundCount()));
		shot("settings-search-none");
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		ctx.waitTicks(3);
		check("esc clears the search first", get(mc -> mc.gui.screen() instanceof SettingsScreen s && s.foundCount() == 0));
		// every page opens and scrolls to the end
		for (int[] p : new int[][]{{7, 0}, {8, 0}, {15, 0}, {17, 0}, {17, 1}}) {
			run(() -> screen(Minecraft.getInstance()).show(p[0], p[1] == 1));
			waitMs(500);
			shot("settings-page-" + p[0] + (p[1] == 1 ? "-end" : ""));
		}
		int pages = get(mc -> screen(mc).pageCount());
		same("pages", 21, pages);
		for (int i = 0; i < pages; i++) {
			int n = i;
			run(() -> screen(Minecraft.getInstance()).show(n, false));
			ctx.waitTicks(3);
		}
		// flip a switch and pick from a list with the mouse
		run(() -> screen(Minecraft.getInstance()).find("wheel ticking"));
		waitMs(300);
		boolean before = get(mc -> Config.get().wheelTicks);
		int[] at = get(mc -> screen(mc).control("Wheel ticking"));
		check("switch is on screen", at != null);
		if (at != null) click(at);
		check("clicking a switch flips it", get(mc -> Config.get().wheelTicks) != before);
		run(() -> Config.get().wheelTicks = before);
		run(() -> screen(Minecraft.getInstance()).find("bite sound"));
		waitMs(300);
		at = get(mc -> screen(mc).control("Bite sound"));
		if (at != null) {
			click(at);
			waitMs(150);
			shot("settings-list");
			int was = get(mc -> Config.get().biteSoundType);
			int[] third = get(mc -> screen(mc).menuRow(3));
			click(third);
			check("picking from the list sets it", get(mc -> Config.get().biteSoundType) != was);
			run(() -> Config.get().biteSoundType = was);
		} else check("list is on screen", false);
		// small windows and big interfaces still work
		run(() -> {
			Minecraft mc = Minecraft.getInstance();
			mc.options.guiScale().set(3);
			mc.resizeGui();
		});
		run(() -> screen(Minecraft.getInstance()).show(17, false));
		waitMs(300);
		shot("settings-small");
		run(() -> {
			Minecraft mc = Minecraft.getInstance();
			mc.options.guiScale().set(2);
			mc.resizeGui();
		});
		ctx.setScreen(() -> null);
		ctx.waitTicks(3);
	}

	private void click(int[] at) {
		double s = get(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(at[0] * s, at[1] * s);
		ctx.waitTicks(1);
		ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
	}

	// ---------- drops ----------

	private void drops() {
		long seq = get(mc -> Catches.seq);
		int cards = get(mc -> DropCard.sessionCards);
		say("RARE DROP! Potato (+245%\uE01A Magic Find)");
		say("RARE DROP! You dug out a Griffin Feather!");
		say("RARE DROP! Nurse Shark Tooth (+245%\uE01A Magic Find)");
		say("CRAZY RARE DROP! You dropped 2x Compacted Moonflower!");
		same("junk drops stay quiet", seq, get(mc -> Catches.seq));
		same("and get no card", cards, get(mc -> DropCard.sessionCards));
		say("CRAZY RARE DROP! (Overflux Capacitor) (+245%\uE01A Magic Find)");
		same("a real one alerts", seq + 1, get(mc -> Catches.seq));
		same("and gets a card", cards + 1, get(mc -> DropCard.sessionCards));
		waitMs(2600);
		shot("drop-card");
		say("\uE025 GREAT CATCH! You caught a Shimmering Light Hood!");
		same("treasure catch", seq + 2, get(mc -> Catches.seq));
		say("\uE02A TROPHY FISH! You caught your 3rd DIAMOND Volcanic Stonefish!");
		same("trophy fish", seq + 3, get(mc -> Catches.seq));
		waitMs(6500);
	}

	private void sidebar(String island, String area) {
		cmd("scoreboard objectives remove sb");
		cmd("scoreboard objectives add sb dummy \"SKYBLOCK\"");
		cmd("scoreboard objectives setdisplay sidebar sb");
		String[] lines = {" \uE067 " + area.replace("\uE067 ", ""), "Purse: 12,345"};
		for (int i = 0; i < lines.length; i++) {
			cmd("team add l" + i);
			cmd("team modify l" + i + " prefix {text:\"" + lines[i] + "\"}");
			cmd("team join l" + i + " line" + i);
			cmd("scoreboard players set line" + i + " sb " + (9 - i));
		}
		waitMs(1200);
		same("reads the area", area.replace("\uE067 ", ""), get(mc -> Hypixel.subArea));
		same("reads the purse", 12345L, get(mc -> Hypixel.purse));
	}

	// ---------- dragons ----------

	private void down(String dragon) {
		say("                     " + dragon + " DRAGON DOWN!");
		say("            1st Damager - Bob - 1,000,000");
		say("                  Your Damage: 800,000 (Position #2)");
	}

	private void item(String mcId, String sb, String name, String at) {
		cmd("execute at @p run summon item " + at + " {PickupDelay:32767s,Item:{id:\"minecraft:" + mcId + "\",count:1,components:{\"minecraft:custom_data\":{id:\"" + sb + "\"}}}}");
		cmd("execute at @p run summon armor_stand " + at + " {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:{text:\"" + name + "\",color:\"gold\"}}");
	}

	private void dragons() {
		run(() -> {
			Config c = Config.get();
			c.dragonLog.clear();
			c.dragonDrops.clear();
			c.wheelSpeed = 0;
			c.wheelTicks = false;
		});
		down("STRONG");
		waitMs(1500);
		check("wheel spins", get(mc -> LootWheel.phase == 1));
		shot("wheel-spin");
		waitMs(5500);
		check("still waiting, no guess", get(mc -> LootWheel.phase == 1 && LootWheel.pending == null && LootWheel.idle > 0.9));
		shot("wheel-waiting");
		// other people's and other dragons' things don't count
		item("paper", "WISE_FRAGMENT", "Wise Dragon Fragment", "~3 ~ ~3");
		say("SACRIFICE! You turned Holy Dragon Boots into 30 Dragon Essence!");
		waitMs(6000);
		check("another dragon's fragments ignored", get(mc -> LootWheel.pending == null && LootWheel.phase == 1));
		item("paper", "STRONG_FRAGMENT", "Strong Dragon Fragment", "~2 ~ ~4");
		waitMs(1500);
		item("leather_chestplate", "STRONG_DRAGON_CHESTPLATE", "Strong Dragon Chestplate", "~3 ~ ~4");
		check("lands", until(9000, mc -> LootWheel.phase == 3));
		same("on the chestplate", "Strong Dragon Chestplate", get(mc -> LootWheel.result == null ? null : LootWheel.result.name()));
		waitMs(900);
		shot("wheel-landed");
		check("loot is hidden on the ground", get(mc -> !LootWheel.hiddenIds.isEmpty()));
		same("logged once", 1, get(mc -> Config.get().dragonLog.size()));
		waitMs(6000);
		check("goes away", get(mc -> LootWheel.phase == 0));
		cmd("kill @e[type=item]");
		cmd("kill @e[type=armor_stand]");

		// fragments only
		down("PROTECTOR");
		waitMs(1000);
		item("paper", "HOLY_FRAGMENT", "Holy Dragon Fragment", "~2 ~ ~4");
		check("fragments land after a few seconds", until(12000, mc -> LootWheel.phase == 3));
		same("Protector gives Holy", "Holy Dragon Fragments", get(mc -> LootWheel.result == null ? null : LootWheel.result.name()));
		// the real drop turns up late: glide, no second spin
		run(() -> LootWheel.onGain("HOLY_DRAGON_HELMET"));
		check("glides on to the late drop", get(mc -> LootWheel.late && LootWheel.phase == 2));
		check("and lands", until(3000, mc -> LootWheel.phase == 3));
		same("still one log line for that fight", 2, get(mc -> Config.get().dragonLog.size()));
		waitMs(6500);
		cmd("kill @e[type=item]");
		cmd("kill @e[type=armor_stand]");

		// nothing seen at all: no made-up result
		down("WISE");
		waitMs(67_000);
		check("gives up quietly", get(mc -> LootWheel.phase == 0));
		same("and logs nothing", 2, get(mc -> Config.get().dragonLog.size()));
	}

	// ---------- Kuudra ----------

	private void waypoints() {
		cmd("tp @p 0 -60 0 0 0");
		ctx.waitTicks(10);
		say("Party > Bob: x: 6, y: -58, z: 40");
		waitMs(300);
		check("waypoint from party chat", get(mc -> !Waypoints.points.isEmpty()));
		check("with a label", get(mc -> Marks.labelCount() >= 1));
		shot("waypoint");
		run(() -> Waypoints.points.clear());
	}

	private void kuudra() {
		cmd("forceload add -144 -144 -64 -64");
		cmd("fill -118 77 -122 -86 77 -90 minecraft:polished_blackstone");
		cmd("fill -118 60 -122 -86 60 -90 minecraft:air");
		cmd("tp @p -102 78 -104 90 8");
		ctx.waitTicks(40);
		sidebar("Kuudra", "\uE067 Kuudra's Hollow (T5)");
		run(() -> {
			Config.get().kuudraPbs.clear();
			Config.get().notifySound = -1;
		});
		say("-----------------------------\n[MVP+] Kakuri18 entered Kuudra's Hollow, Infernal Tier!\n-----------------------------");
		same("tier", 5, get(mc -> Kuudra.tier));
		say("[NPC] Elle: Okay adventurers, I will go and fish up Kuudra!");
		check("run started", get(mc -> Kuudra.running()));
		String giant = " {NoAI:1b,NoGravity:1b,Silent:1b,PersistenceRequired:1b,Invulnerable:1b,active_effects:[{id:\"minecraft:invisibility\",duration:-1,show_particles:0b}],equipment:{mainhand:{id:\"minecraft:player_head\",count:1}}}";
		cmd("summon giant -124 62 -108" + giant);
		cmd("summon giant -132 62 -96" + giant);
		cmd("summon giant -126 62 -84" + giant);
		cmd("summon magma_cube -136 70 -112 {Size:2,NoAI:1b,NoGravity:1b,PersistenceRequired:1b,active_effects:[{id:\"minecraft:invisibility\",duration:-1,show_particles:0b}]}");
		waitMs(1200);
		same("supplies found", 3, get(mc -> KuudraSupplies.supplyList.size()));
		same("tentacle found", 1, get(mc -> KuudraSupplies.tentacles.size()));
		check("one supply in reach, one clear", get(mc -> KuudraSupplies.supplyList.stream().anyMatch(KuudraSupplies.Supply::inReach) && KuudraSupplies.supplyList.stream().anyMatch(s -> !s.inReach())));
		shot("kuudra-supplies");
		say("Bob recovered one of Elle's supplies! (1/6)");
		same("counts a line another mod hid", 1, get(mc -> Kuudra.supplies));
		cmd("summon armor_stand -106 79 -113 {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:{text:\"✓ SUPPLIES RECEIVED ✓\",color:\"green\"}}");
		cmd("summon armor_stand -110 79 -106 {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:{text:\"✓ SUPPLIES RECEIVED ✓\",color:\"green\"}}");
		waitMs(600);
		same("piles filled", 2, get(mc -> Kuudra.supplies));
		// at a supply, facing a tentacle that can reach
		cmd("summon magma_cube -126 70 -110 {Size:2,NoAI:1b,NoGravity:1b,PersistenceRequired:1b,active_effects:[{id:\"minecraft:invisibility\",duration:-1,show_particles:0b}]}");
		cmd("summon giant -114 62 -112" + giant);
		cmd("tp @p -115 78 -108 100 5");
		waitMs(700);
		check("in a tentacle's reach", get(mc -> !KuudraSupplies.reaching.isEmpty()));
		check("at a supply", get(mc -> KuudraSupplies.atSupply));
		same("says look away", "LOOK AWAY", get(mc -> Catches.titleText));
		shot("kuudra-tentacle");

		cmd("kill @e[type=armor_stand]");
		cmd("kill @e[type=giant]");
		cmd("kill @e[type=magma_cube]");
		say("[NPC] Elle: OMG! Great work collecting my supplies!");
		same("build phase", "Build", get(mc -> Kuudra.phaseName()));
		int[][] piles = {{-98, -113}, {-94, -106}, {-106, -99}, {-98, -99}, {-110, -106}, {-106, -113}};
		for (int i = 0; i < 6; i++)
			cmd("summon armor_stand " + piles[i][0] + " 79 " + piles[i][1] + " {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:{text:\"PROGRESS: " + (i == 0 ? "COMPLETE" : 15 * i + "%") + "\"}}");
		cmd("summon armor_stand -102 82 -106 {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:{text:\"Building Progress 38% (3 Players Helping)\"}}");
		cmd("tp @p -102 78 -96 180 8");
		waitMs(700);
		same("build progress", 38, get(mc -> KuudraSupplies.built));
		shot("kuudra-build");
		cmd("kill @e[type=armor_stand]");
		say("[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!");
		same("then stun", "Stun", get(mc -> Kuudra.phaseName()));
		cmd("fill -106 77 -104 -100 77 -99 minecraft:red_terracotta");
		cmd("fill -99 77 -104 -96 77 -99 minecraft:yellow_terracotta");
		cmd("summon magma_cube -100 70 -145 {Size:29,NoAI:1b,NoGravity:1b,PersistenceRequired:1b,attributes:[{id:\"minecraft:max_health\",base:1000.0d}],Health:630.0f}");
		cmd("tp @p -102 78 -98 180 20");
		waitMs(900);
		check("sees Kuudra", get(mc -> KuudraSupplies.boss != null));
		same("his health", "63%", get(mc -> KuudraSupplies.bossHealth()));
		check("finds the slam floor", get(mc -> Kuudra.danger.size()) > 30);
		check("and a safe spot", get(mc -> Kuudra.safe != null));
		shot("kuudra-slam");
		check("labels on screen", get(mc -> Marks.labelCount() >= 1));
		cmd("tp @p -103 78 -101 180 35");
		waitMs(700);
		check("standing in it", get(mc -> Kuudra.standing != 0));
		shot("kuudra-move");
		say("Bob destroyed one of Kuudra's pods!");
		say("[NPC] Elle: POW! SURELY THAT'S IT! I don't think he has any more in him!");
		say("[NPC] Elle: What just happened!? Is this Kuudra's real lair?");
		same("lair", "Lair", get(mc -> Kuudra.phaseName()));
		say("                               KUUDRA DOWN!");
		check("won", get(mc -> Kuudra.won && Kuudra.endAt > 0));
		waitMs(400);
		check("no slam warnings once it's over", get(mc -> Kuudra.danger.isEmpty()));
		check("best saved under its tier", get(mc -> Config.get().kuudraPbs.containsKey("T5|Total")));
		run(() -> Check.show(Trackers::chat));
		waitMs(300);
		shot("kuudra-done");
	}
}
