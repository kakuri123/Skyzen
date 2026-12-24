package dev.skyzen;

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
		System.out.println("SKYZEN " + passed + " checks passed, " + failed.size() + " failed");
		if (!failed.isEmpty()) throw new AssertionError("SKYZEN failed: " + String.join(" ; ", failed));
	}

	private void prices() {
		run(() -> {
			Map<String, double[]> bz = new HashMap<>();
			Map<String, Double> bin = new HashMap<>();
			Map<String, String> names = new HashMap<>();
			Object[][] p = {{"POTATO_ITEM", "Potato", 3.0}, {"GRIFFIN_FEATHER", "Griffin Feather", 9_000.0}, {"NURSE_SHARK_TOOTH", "Nurse Shark Tooth", 4_000.0},
					{"FINE_CITRINE_GEM", "Fine Citrine Gemstone", 40_000.0}, {"OVERFLUX_CAPACITOR", "Overflux Capacitor", 21_000_000.0}, {"HAMSTER_WHEEL", "Hamster Wheel", 21_000.0},
					{"COMPACTED_MOONFLOWER", "Compacted Moonflower", 60_000.0}, {"ENCHANTMENT_ULTIMATE_CHIMERA_1", "", 98_000_000.0}, {"DAEDALUS_STICK", "Daedalus Stick", 3_400_000.0},
					{"ENCHANTMENT_CRITICAL_6", "", 300_000.0}, {"SUMMONING_EYE", "Summoning Eye", 700_000.0}, {"STRONG_FRAGMENT", "Strong Dragon Fragment", 9_000.0}};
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
		same("release version", "1.7.0", Updates.version("{\"assets\":[{\"name\":\"skyzen-1.7.0-sources.jar\"},{\"name\":\"skyzen-1.7.0.jar\"}]}"));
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
		ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
		ctx.waitTicks(3);
		check("esc clears the search first", get(mc -> mc.gui.screen() instanceof SettingsScreen s && s.foundCount() == 0));
		// every page opens and scrolls to the end
		for (int[] p : new int[][]{{7, 0}, {8, 0}, {15, 0}, {15, 1}, {16, 0}}) {
			run(() -> screen(Minecraft.getInstance()).show(p[0], p[1] == 1));
			waitMs(500);
			shot("settings-page-" + p[0] + (p[1] == 1 ? "-end" : ""));
		}
		int pages = get(mc -> screen(mc).pageCount());
		same("pages", 20, pages);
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
		run(() -> screen(Minecraft.getInstance()).show(15, false));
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
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(2);
	}

	// ---------- drops ----------

	private void drops() {
		long seq = get(mc -> Catches.seq);
		say("RARE DROP! Potato (+245%\uE01A Magic Find)");
		say("RARE DROP! You dug out a Griffin Feather!");
		say("RARE DROP! Nurse Shark Tooth (+245%\uE01A Magic Find)");
		say("CRAZY RARE DROP! You dropped 2x Compacted Moonflower!");
		same("junk drops stay quiet", seq, get(mc -> Catches.seq));
		same("and get no card", 0, get(mc -> DropCard.sessionCards));
		say("CRAZY RARE DROP! (Overflux Capacitor) (+245%\uE01A Magic Find)");
		same("a real one alerts", seq + 1, get(mc -> Catches.seq));
		same("and gets a card", 1, get(mc -> DropCard.sessionCards));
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
