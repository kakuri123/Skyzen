package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import dev.skyzen.mixin.ContainerScreenAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Skyzen: SkyBlock helper. Links the Skyzen web page to the game (flip alerts you open with one key),
 * tracks Stock of Stonks profit, plays a louder custom fishing bite sound, and has movable HUD boxes.
 * It never clicks, bids or buys anything for you.
 */
public class SkyzenClient implements ClientModInitializer {
	public static final String MOD_ID = "skyzen";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static boolean wasOff;
	/** The last message Skyzen read, so a hidden line isn't read twice. */
	private static Component lastRead;

	private static void read(Component m, boolean overlay) {
		lastRead = m;
		if (off()) return;
		if (!overlay) Check.lines++;
		Catches.onChat(m, overlay);
		Trackers.onChat(m, overlay);
	}

	/** What Zen has to say for itself. */
	private static final String[] ZEN = {
			"oh, hi. You found me. I draw the cards, you do the grinding. Fair's fair.",
			"still here. Somebody has to polish 126 cards.",
			"no, I can't make the drop rates better. I've asked.",
			"there are nine secrets. You've got this one, so stop asking me about the rest.",
			"have you had some water today? Go on. The dragon can wait.",
			"tell Ultron I said hi. And that I've got more cards."};
	private static int ZEN_AT;

	/** The "turn everything off" setting is on. */
	public static boolean off() {
		return Config.get().allOff;
	}
	/** This build's version, from fabric.mod.json (which gets it from gradle.properties). */
	public static final String VERSION = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
			.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	/** The Minecraft version this jar was built for ("26.2"), written into fabric.mod.json by the build. */
	public static final String MINECRAFT = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
			.map(c -> c.getMetadata().getCustomValue("skyzen:minecraft")).map(v -> v.getAsString()).orElse("26.2");
	static final LinkServer SERVER = new LinkServer();
	static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
	/** One key press opens the newest flip. Change it in Options > Controls > Key Binds > Skyzen. */
	static KeyMapping openKey;
	/** Opens the settings window (not bound until you pick a key). */
	static KeyMapping settingsKey;
	/** Opens the trophy binder (no key set to start with). */
	static KeyMapping binderKey;
	/** In a chest or backpack: says what everything in it is worth. */
	static KeyMapping valueKey;
	/** Puts your coordinates in party chat (not bound until you pick a key). */
	static KeyMapping waypointKey;

	@Override
	public void onInitializeClient() {
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> SERVER.start());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> SERVER.stop());

		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyzen.open_latest", InputConstants.KEY_O, CATEGORY));
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyzen.settings", InputConstants.UNKNOWN.getValue(), CATEGORY));
		binderKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyzen.binder", InputConstants.UNKNOWN.getValue(), CATEGORY));
		valueKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyzen.value", InputConstants.KEY_V, CATEGORY));
		waypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyzen.waypoint", InputConstants.UNKNOWN.getValue(), CATEGORY));
		// rare catch alerts read chat (sea creature spawn messages, rare drops, trophy fish...)
		Catches.load();
		// and so do the trackers (Special Zealots, Summoning Eyes, dragon kills, dice, nucleus loot, Kuudra...). Skyzen reads
		// each line before other mods get to it, because one that hides or redraws a line stops everyone after it from
		// seeing it. If a mod still got there first, the "cancelled" event hands the line over.
		Identifier first = Identifier.fromNamespaceAndPath(MOD_ID, "read_first");
		ClientReceiveMessageEvents.ALLOW_GAME.register(first, (m, o) -> {
			read(m, o);
			return true;
		});
		ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(first, Event.DEFAULT_PHASE);
		ClientReceiveMessageEvents.GAME_CANCELED.register((m, o) -> {
			if (m == lastRead) return;
			if (!o) Check.rescued++;
			read(m, o);
		});
		// the chat cleaner runs after every mod's normal chat listeners (Skyzen's and anyone else's), so hiding a line never
		// stops another feature from reading it
		Identifier late = Identifier.fromNamespaceAndPath(MOD_ID, "chat_cleaner");
		ClientReceiveMessageEvents.ALLOW_GAME.register(late, (m, o) -> off() || ChatFilter.onChat(m, o));
		ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(Event.DEFAULT_PHASE, late);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (settingsKey.consumeClick()) client.gui.setScreen(new SettingsScreen());
			while (binderKey.consumeClick()) client.gui.setScreen(new BinderScreen(null));
			if (off()) {   // everything off: drain the other keys and stop here (once, take the route markers away)
				while (openKey.consumeClick()) ;
				while (waypointKey.consumeClick()) ;
				while (valueKey.consumeClick()) ;
				if (!wasOff) {
					Routes.clearMarkers(client);
					Goldor.clearMarkers(client);
					Marks.clear();
					Trophies.unlock("zen");
				}
				wasOff = true;
				return;
			}
			wasOff = false;
			while (openKey.consumeClick()) Flips.openLatest();
			while (waypointKey.consumeClick()) Waypoints.share("");
			while (valueKey.consumeClick()) {
				// outside menus the key does nothing (it's for chests and backpacks)
			}
			Stonks.tick(client);
			Fishing.tick(client);
			Marks.begin();
			Trackers.tick(client);
			Marks.end();
		});

		// movable HUD boxes, the REEL! flash, and the Stonks lines under Richard's menu item
		HudElementRegistry.attachElementAfter(VanillaHudElements.TITLE_AND_SUBTITLE, Identifier.fromNamespaceAndPath(MOD_ID, "hud"), Hud::render);
		ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
			if (off()) return;
			Minecraft mc = Minecraft.getInstance();
			if (Stonks.isStonksMenu(mc) && Stonks.clean(stack.getHoverName().getString()).equals("Stonks Auction")) {
				if (Stonks.read(Stonks.lore(stack))) lines.addAll(Stonks.tooltip());
				return;
			}
			try {
				Values.tooltip(stack, lines);   // lowest BIN / bazaar / NPC price
				SlotMarks.tooltip(stack, lines);   // NPC pays more than the market
				ShopValue.tooltip(stack, lines);   // coins per Bit / Copper / Mote
				Gear.tooltip(stack, lines);   // upgrades left
			} catch (RuntimeException e) {
				LOGGER.debug("[Skyzen] Price tooltip failed", e);
			}
		});
		// inside menus (the auction house, your inventory...), where normal key binds don't fire
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof AbstractContainerScreen<?>)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> {
				if (off() || s.getFocused() instanceof EditBox) return true;
				if (valueKey.matches(key) && s instanceof AbstractContainerScreen<?> menu) {
					Values.showMenu(menu);
					return false;
				}
				// drop guard: Q over a valuable item in your own inventory
				if (client.options.keyDrop.matches(key) && s instanceof ContainerScreenAccessor acc && client.player != null) {
					Slot hovered = acc.skyzen$hoveredSlot();
					if (hovered != null && hovered.hasItem() && hovered.container == client.player.getInventory()
							&& !DropGuard.allowHandDrop(hovered.getItem(), false)) return false;
				}
				if (!openKey.matches(key)) return true;
				Flips.openLatest();
				return false;
			});
		});

		// /sz opens the settings window; /ff (the old name) still lists flips
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			dispatcher.register(commands("sz", true));
			dispatcher.register(commands("ff", false));
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> commands(String root, boolean settingsByDefault) {
		return ClientCommands.literal(root)
				.executes(ctx -> {
					if (settingsByDefault) openScreen(SettingsScreen::new);
					else Flips.showList(ctx.getSource());
					return 1;
				})
				.then(ClientCommands.literal("settings").executes(ctx -> {
					openScreen(SettingsScreen::new);
					return 1;
				}))
				.then(ClientCommands.literal("flips").executes(ctx -> {
					Flips.showList(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("open")
						.then(ClientCommands.argument("number", IntegerArgumentType.integer(1, Flips.MAX_LIST))
								.executes(ctx -> {
									Flips.openNumber(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "number"));
									return 1;
								})))
				.then(ClientCommands.literal("app").executes(ctx -> {
					openApp(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("mute").executes(ctx -> {
					Flips.setMuted(ctx.getSource(), true);
					return 1;
				}))
				.then(ClientCommands.literal("unmute").executes(ctx -> {
					Flips.setMuted(ctx.getSource(), false);
					return 1;
				}))
				.then(ClientCommands.literal("hud").executes(ctx -> {
					openScreen(HudEditorScreen::new);
					return 1;
				}))
				.then(ClientCommands.literal("rare").executes(ctx -> {
					Catches.test();
					ctx.getSource().sendFeedback(Component.literal("[SZ] Test rare catch alert sent (in game and to the alert page).").withStyle(ChatFormatting.GOLD));
					return 1;
				}))
				.then(ClientCommands.literal("alerts").executes(ctx -> {
					openAlerts(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("fishing").executes(ctx -> {
					Fishing.preview();
					ctx.getSource().sendFeedback(Component.literal("[SZ] That's your bite sound. Change it in /sz under Fishing.").withStyle(ChatFormatting.GOLD));
					return 1;
				}))
				.then(ClientCommands.literal("stonks")
						.executes(ctx -> {
							Stonks.showSummary(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("got").then(ClientCommands.argument("stocks", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
							Stonks.setReceived(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "stocks"));
							return 1;
						})))
						.then(ClientCommands.literal("bid").then(ClientCommands.argument("coins", StringArgumentType.word()).executes(ctx -> {
							Stonks.setBid(ctx.getSource(), StringArgumentType.getString(ctx, "coins"));
							return 1;
						})))
						.then(ClientCommands.literal("price").then(ClientCommands.literal("offer").executes(ctx -> {
							Stonks.setPriceMode(ctx.getSource(), "offer");
							return 1;
						})).then(ClientCommands.literal("insta").executes(ctx -> {
							Stonks.setPriceMode(ctx.getSource(), "insta");
							return 1;
						})))
						.then(ClientCommands.literal("test").executes(ctx -> {
							Stonks.testWarning();
							return 1;
						}))
						.then(ClientCommands.literal("clear").then(ClientCommands.literal("confirm").executes(ctx -> {
							Stonks.clear(ctx.getSource());
							return 1;
						}))))
				.then(ClientCommands.literal("zealot")
						.executes(ctx -> {
							Zealots.showSummary(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("reset").executes(ctx -> {
							Zealots.resetSession();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Zealot session reset. Your all-time numbers are kept.").withStyle(ChatFormatting.GOLD));
							return 1;
						}))
						.then(ClientCommands.literal("clear").then(ClientCommands.literal("confirm").executes(ctx -> {
							Zealots.clearAll();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Zealot tracker cleared.").withStyle(ChatFormatting.GOLD));
							return 1;
						}))))
				.then(ClientCommands.literal("gamble")
						.executes(ctx -> {
							Gamble.showSummary(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("clear").then(ClientCommands.literal("confirm").executes(ctx -> {
							Gamble.clearAll();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Gambling tracker cleared.").withStyle(ChatFormatting.GOLD));
							return 1;
						}))))
				.then(ClientCommands.literal("skills")
						.executes(ctx -> {
							Skills.showSummary(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("reset").executes(ctx -> {
							Skills.reset();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Skill session reset.").withStyle(ChatFormatting.GOLD));
							return 1;
						})))
				// /sz sven · /sz glow · /sz record [seconds|stop]
				.then(ClientCommands.literal("sven").executes(ctx -> {
					Slayer.showStatus(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("glow").executes(ctx -> {
					ctx.getSource().sendFeedback(Component.literal("[SZ] " + Slayer.glowTest()).withStyle(ChatFormatting.GOLD));
					return 1;
				}))
				.then(ClientCommands.literal("record")
						.executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("[SZ] " + Recorder.start(180)).withStyle(ChatFormatting.GOLD));
							return 1;
						})
						.then(ClientCommands.literal("stop").executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("[SZ] " + Recorder.stop()).withStyle(ChatFormatting.GOLD));
							return 1;
						}))
						.then(ClientCommands.argument("seconds", IntegerArgumentType.integer(10, 900)).executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("[SZ] " + Recorder.start(IntegerArgumentType.getInteger(ctx, "seconds"))).withStyle(ChatFormatting.GOLD));
							return 1;
						})))
				// /sz slayer · /sz slayer reset · /sz slayer pbs clear
				.then(ClientCommands.literal("slayer")
					.executes(ctx -> {
						SlayerTracker.showSummary(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("reset").executes(ctx -> {
						SlayerTracker.resetSession();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Slayer session reset. Your personal bests are kept.").withStyle(ChatFormatting.GOLD));
						return 1;
					}))
					.then(ClientCommands.literal("pbs").then(ClientCommands.literal("clear").executes(ctx -> {
						SlayerTracker.clearPbs();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Slayer personal bests cleared.").withStyle(ChatFormatting.GOLD));
						return 1;
					}))))
				// /sz highlight · add <name> · remove <name> · clear
				.then(ClientCommands.literal("highlight")
					.executes(ctx -> {
						Highlights.showList(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("add").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Highlights.add(StringArgumentType.getString(ctx, "name")));
						return 1;
					})))
					.then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Highlights.remove(StringArgumentType.getString(ctx, "name")));
						return 1;
					})))
					.then(ClientCommands.literal("clear").executes(ctx -> {
						Config.get().hlCustom.clear();
						Config.save();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Your highlight list is empty now.").withStyle(ChatFormatting.GOLD));
						return 1;
					})))
				// /sz price hyperion · /sz value
				.then(ClientCommands.literal("price").then(ClientCommands.argument("item", StringArgumentType.greedyString()).executes(ctx -> {
					Values.lookup(ctx.getSource(), StringArgumentType.getString(ctx, "item"));
					return 1;
				})))
				.then(ClientCommands.literal("value").executes(ctx -> {
					Values.showInventory(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("chat").executes(ctx -> {
					ChatFilter.showSummary(ctx.getSource());
					return 1;
				}))
				// /sz wp · add [name] · share [note] · remove <n> · clear
				.then(ClientCommands.literal("wp")
					.executes(ctx -> {
						Waypoints.showList(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("add")
						.executes(ctx -> {
							ctx.getSource().sendFeedback(Waypoints.addHere(""));
							return 1;
						})
						.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
							ctx.getSource().sendFeedback(Waypoints.addHere(StringArgumentType.getString(ctx, "name")));
							return 1;
						})))
					.then(ClientCommands.literal("share")
						.executes(ctx -> {
							Waypoints.share("");
							return 1;
						})
						.then(ClientCommands.argument("note", StringArgumentType.greedyString()).executes(ctx -> {
							Waypoints.share(StringArgumentType.getString(ctx, "note"));
							return 1;
						})))
					.then(ClientCommands.literal("remove").then(ClientCommands.argument("number", IntegerArgumentType.integer(1, 99)).executes(ctx -> {
						ctx.getSource().sendFeedback(Waypoints.remove(IntegerArgumentType.getInteger(ctx, "number")));
						return 1;
					})))
					.then(ClientCommands.literal("clear").executes(ctx -> {
						Waypoints.points.clear();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Waypoints cleared.").withStyle(ChatFormatting.GOLD));
						return 1;
					})))
				.then(ClientCommands.literal("dungeon").executes(ctx -> {
					Dungeons.showPbs(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("calc").then(ClientCommands.argument("sum", StringArgumentType.greedyString()).executes(ctx -> {
					ctx.getSource().sendFeedback(Calc.command(StringArgumentType.getString(ctx, "sum")));
					return 1;
				})))
				.then(ClientCommands.literal("session").executes(ctx -> {
					Session.show(ctx.getSource());
					return 1;
				}))
				// 1.4.0: slot machine, drop cards, death recap, trophies, Session Wrapped
				.then(ClientCommands.literal("slots").executes(ctx -> {
					SlotMachine.test();
					ctx.getSource().sendFeedback(Component.literal("[SZ] Test spin on the Crystal Nucleus slot machine. Real ones play after a Divan run.").withStyle(ChatFormatting.GOLD));
					return 1;
				}))
				.then(ClientCommands.literal("nucleus").executes(ctx -> {
					NucleusCard.test();
					ctx.getSource().sendFeedback(Component.literal("[SZ] Test scratch card. Real ones come after a Divan run (/sz → Gambling to pick the card, the slot machine or both).").withStyle(ChatFormatting.GOLD));
					return 1;
				}))
				.then(ClientCommands.literal("card").executes(ctx -> {
					DropCard.test();
					ctx.getSource().sendFeedback(Component.literal("[SZ] Test drop card dealt. Real ones come with rare drops (set the minimum in /sz → Alerts).").withStyle(ChatFormatting.GOLD));
					return 1;
				}))
				.then(ClientCommands.literal("deaths")
					.executes(ctx -> {
						DeathRecap.show(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("test").executes(ctx -> {
						DeathRecap.test();
						return 1;
					})))
				.then(ClientCommands.literal("p3")
					.executes(ctx -> {
						Goldor.show(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("test").executes(ctx -> {
						Goldor.test();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Sample P3 report card and PY crush timer.").withStyle(ChatFormatting.GOLD));
						return 1;
					})))
				.then(ClientCommands.literal("dragons").executes(ctx -> {
					LootWheel.showLog(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("notes").executes(ctx -> {
					Notes.list(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("note")
					.then(ClientCommands.argument("player", StringArgumentType.word())
						.executes(ctx -> {
							Notes.set(ctx.getSource(), StringArgumentType.getString(ctx, "player"), null);
							return 1;
						})
						.then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
							Notes.set(ctx.getSource(), StringArgumentType.getString(ctx, "player"), StringArgumentType.getString(ctx, "text"));
							return 1;
						}))))
				.then(ClientCommands.literal("bedtime")
					.executes(ctx -> {
						ctx.getSource().sendFeedback(Component.literal("[SZ] " + Bedtime.set("", System.currentTimeMillis())).withStyle(ChatFormatting.LIGHT_PURPLE));
						return 1;
					})
					.then(ClientCommands.argument("when", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Component.literal("[SZ] " + Bedtime.set(StringArgumentType.getString(ctx, "when"), System.currentTimeMillis())).withStyle(ChatFormatting.LIGHT_PURPLE));
						return 1;
					})))
				.then(ClientCommands.literal("trophies").executes(ctx -> {
					openScreen(() -> new BinderScreen(null));
					return 1;
				}).then(ClientCommands.literal("list").executes(ctx -> {
					Trophies.show(ctx.getSource());
					return 1;
				})))
				.then(ClientCommands.literal("binder").executes(ctx -> {
					openScreen(() -> new BinderScreen(null));
					return 1;
				}).then(ClientCommands.argument("page", StringArgumentType.greedyString()).suggests((ctx, b) -> {
					for (String s : BinderScreen.pageNames()) if (s.startsWith(b.getRemainingLowerCase())) b.suggest(s);
					return b.buildFuture();
				}).executes(ctx -> {
					int page = BinderScreen.pageFor(StringArgumentType.getString(ctx, "page"));
					openScreen(() -> new BinderScreen(null, page));
					return 1;
				})))
				.then(ClientCommands.literal("packs").executes(ctx -> {
					openScreen(() -> new PackScreen(null));
					return 1;
				}).then(ClientCommands.literal("test").executes(ctx -> {
					openScreen(() -> new PackScreen(null, true));
					return 1;
				})))
				.then(ClientCommands.literal("zen").executes(ctx -> {
					ctx.getSource().sendFeedback(Component.literal("Zen: ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(ZEN[ZEN_AT++ % ZEN.length]).withStyle(ChatFormatting.WHITE)));
					Trophies.unlock("secret_zen");
					return 1;
				}))
				.then(ClientCommands.literal("wrapped").executes(ctx -> {
					ctx.getSource().sendFeedback(Component.literal("[SZ] " + Wrapped.toggle()).withStyle(ChatFormatting.LIGHT_PURPLE));
					return 1;
				}))
				// /sz rng [boss] · /sz rng mf <n>
				.then(ClientCommands.literal("rng")
					.executes(ctx -> {
						RngMeter.show(ctx.getSource(), "");
						return 1;
					})
					.then(ClientCommands.literal("mf").then(ClientCommands.argument("magicfind", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
						Config.get().rngMagicFind = IntegerArgumentType.getInteger(ctx, "magicfind");
						Config.save();
						ctx.getSource().sendFeedback(Component.literal("[SZ] RNG odds now count " + Config.get().rngMagicFind + " extra Magic Find on top of the menu's odds (0 = the menu's odds as they are).").withStyle(ChatFormatting.LIGHT_PURPLE));
						return 1;
					})))
					.then(ClientCommands.argument("boss", StringArgumentType.greedyString()).executes(ctx -> {
						RngMeter.show(ctx.getSource(), StringArgumentType.getString(ctx, "boss"));
						return 1;
					})))
				// /sz route · load/off/record/add/undo/stop/import/export/delete/skip/back/restart
				.then(ClientCommands.literal("route")
					.executes(ctx -> {
						Routes.showList(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("load").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.load(StringArgumentType.getString(ctx, "name")));
						return 1;
					})))
					.then(ClientCommands.literal("off").executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.off());
						return 1;
					}))
					.then(ClientCommands.literal("presets").executes(ctx -> {
						RoutePresets.show(ctx.getSource());
						return 1;
					}))
					.then(ClientCommands.literal("preset")
						.executes(ctx -> {
							RoutePresets.show(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
							ctx.getSource().sendFeedback(RoutePresets.install(StringArgumentType.getString(ctx, "name")));
							return 1;
						})))
					.then(ClientCommands.literal("record").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.startRecording(StringArgumentType.getString(ctx, "name")));
						return 1;
					})))
					.then(ClientCommands.literal("add").executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.addHere());
						return 1;
					}))
					.then(ClientCommands.literal("undo").executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.undo());
						return 1;
					}))
					.then(ClientCommands.literal("stop").executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.stopRecording());
						return 1;
					}))
					.then(ClientCommands.literal("import").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.importClipboard(StringArgumentType.getString(ctx, "name")));
						return 1;
					})))
					.then(ClientCommands.literal("export")
						.executes(ctx -> {
							ctx.getSource().sendFeedback(Routes.exportClipboard(""));
							return 1;
						})
						.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
							ctx.getSource().sendFeedback(Routes.exportClipboard(StringArgumentType.getString(ctx, "name")));
							return 1;
						})))
					.then(ClientCommands.literal("delete").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.delete(StringArgumentType.getString(ctx, "name")));
						return 1;
					})))
					.then(ClientCommands.literal("skip").executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.skip(1));
						return 1;
					}))
					.then(ClientCommands.literal("back").executes(ctx -> {
						ctx.getSource().sendFeedback(Routes.skip(-1));
						return 1;
					}))
					.then(ClientCommands.literal("restart").executes(ctx -> {
						Routes.restart();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Back to point 1; the lap clock starts there.").withStyle(ChatFormatting.GOLD));
						return 1;
					})))
				.then(ClientCommands.literal("luck").executes(ctx -> {
					RngMeter.luck(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("coins").executes(ctx -> {
					CoinLog.show(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("mp").executes(ctx -> {
					Gear.showBag(ctx.getSource());
					return 1;
				}))
				// /sz diana · import · card · reset confirm
				.then(ClientCommands.literal("diana")
					.executes(ctx -> {
						Diana.show(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("import").executes(ctx -> {
						ctx.getSource().sendFeedback(Component.literal("[SZ] " + Diana.startImport()).withStyle(ChatFormatting.GOLD));
						return 1;
					}))
					.then(ClientCommands.literal("card").executes(ctx -> {
						ScratchCard.test();
						return 1;
					}))
					.then(ClientCommands.literal("reset").then(ClientCommands.literal("confirm").executes(ctx -> {
						Diana.reset();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Diana numbers cleared.").withStyle(ChatFormatting.GOLD));
						return 1;
					}))))
				.then(ClientCommands.literal("check").executes(ctx -> {
					Check.show(ctx.getSource()::sendFeedback);
					return 1;
				}))
				.then(ClientCommands.literal("kuudra").executes(ctx -> {
					Kuudra.show(ctx.getSource());
					return 1;
				}))
				.then(ClientCommands.literal("orders")
					.executes(ctx -> {
						BazaarWatch.show(ctx.getSource());
						return 1;
					})
					.then(ClientCommands.literal("clear").executes(ctx -> {
						BazaarWatch.clear();
						ctx.getSource().sendFeedback(Component.literal("[SZ] Stopped watching every bazaar order.").withStyle(ChatFormatting.GOLD));
						return 1;
					})))
				// /sz goal coins 100m · bosses 50 · xp farming 5m · zealots 1000 · clear
				.then(ClientCommands.literal("goal")
					.executes(ctx -> {
						ctx.getSource().sendFeedback(Goals.command(""));
						return 1;
					})
					.then(ClientCommands.argument("goal", StringArgumentType.greedyString()).executes(ctx -> {
						ctx.getSource().sendFeedback(Goals.command(StringArgumentType.getString(ctx, "goal")));
						return 1;
					})))
				// /sz chests · /sz chests clear
				.then(ClientCommands.literal("chests")
						.executes(ctx -> {
							Chests.showList(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("clear").executes(ctx -> {
							Chests.clear();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Forgot the chests saved for this profile.").withStyle(ChatFormatting.GOLD));
							return 1;
						})))
				// /sz wheel · /sz wheel superior: a test spin of the dragon loot wheel
				.then(ClientCommands.literal("wheel")
						.executes(ctx -> {
							LootWheel.test(null);
							return 1;
						})
						.then(ClientCommands.argument("dragon", StringArgumentType.word()).executes(ctx -> {
							LootWheel.test(StringArgumentType.getString(ctx, "dragon"));
							return 1;
						})))
				// /sz sinkers · /sz sinkers pc · /sz sinkers set 12 · /sz sinkers reset
				.then(ClientCommands.literal("sinkers")
						.executes(ctx -> {
							Sinkers.showSummary(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("pc").executes(ctx -> {
							Sinkers.sendToParty();
							return 1;
						}))
						.then(ClientCommands.literal("set").then(ClientCommands.argument("total", IntegerArgumentType.integer(0, 100000)).executes(ctx -> {
							Sinkers.setTotal(IntegerArgumentType.getInteger(ctx, "total"));
							ctx.getSource().sendFeedback(Component.literal("[SZ] Icy Sinker total set to " + Config.get().sinkerTotal + ".").withStyle(ChatFormatting.AQUA));
							return 1;
						})))
						.then(ClientCommands.literal("reset").executes(ctx -> {
							Sinkers.reset();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Frozen Steve count cleared. Your sinker total stays at " + Config.get().sinkerTotal + ".").withStyle(ChatFormatting.AQUA));
							return 1;
						})))
				.then(ClientCommands.literal("profit")
						.executes(ctx -> {
							Profit.showSummary(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("reset").executes(ctx -> {
							Profit.reset();
							ctx.getSource().sendFeedback(Component.literal("[SZ] Profit tracker reset.").withStyle(ChatFormatting.GOLD));
							return 1;
						})))
				// /sz timer 10m Cake · /sz timer repeat 20m Bits · /sz timer remove 2 · /sz timer clear
				.then(ClientCommands.literal("timer")
						.executes(ctx -> {
							Timers.showList(ctx.getSource());
							return 1;
						})
						.then(ClientCommands.literal("remove").then(ClientCommands.argument("which", StringArgumentType.greedyString()).executes(ctx -> {
							ctx.getSource().sendFeedback(Timers.remove(StringArgumentType.getString(ctx, "which")));
							return 1;
						})))
						.then(ClientCommands.literal("clear").executes(ctx -> {
							Timers.clear();
							ctx.getSource().sendFeedback(Component.literal("[SZ] All timers and alarms removed.").withStyle(ChatFormatting.GOLD));
							return 1;
						}))
						.then(ClientCommands.argument("args", StringArgumentType.greedyString()).executes(ctx -> {
							ctx.getSource().sendFeedback(Timers.command("timer", StringArgumentType.getString(ctx, "args")));
							return 1;
						})))
				.then(ClientCommands.literal("timers").executes(ctx -> {
					Timers.showList(ctx.getSource());
					return 1;
				}))
				// /sz alarm 18:30 Jacob · /sz alarm daily 6pm Dark Auction
				.then(ClientCommands.literal("alarm")
						.executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("[SZ] /sz alarm 18:30 Jacob · /sz alarm 6pm · /sz alarm daily 18:55 Dark Auction").withStyle(ChatFormatting.GRAY));
							return 1;
						})
						.then(ClientCommands.argument("args", StringArgumentType.greedyString()).executes(ctx -> {
							ctx.getSource().sendFeedback(Timers.command("alarm", StringArgumentType.getString(ctx, "args")));
							return 1;
						})))
				.then(ClientCommands.literal("last").executes(ctx -> {
					Flips.openLatest();
					return 1;
				}))
				.then(ClientCommands.literal("status").executes(ctx -> {
					Flips.status(ctx.getSource(), SERVER);
					return 1;
				}));
	}

	/** Opens a screen on the next tick, after the chat box has closed (otherwise it would close straight away). */
	private static void openScreen(Supplier<Screen> screen) {
		Minecraft.getInstance().schedule(() -> Minecraft.getInstance().gui.setScreen(screen.get()));
	}

	private static void openApp(FabricClientCommandSource source) {
		if (!SERVER.isRunning()) {
			source.sendError(Component.literal("[SZ] The link is not running. Another program may be using port " + LinkServer.PORT + "."));
			return;
		}
		browse();
		source.sendFeedback(Component.literal("[SZ] Opening Skyzen in your browser: " + url()).withStyle(ChatFormatting.GOLD));
	}

	/** The settings window's "Open page" button. */
	static void openPage() {
		if (SERVER.isRunning()) browse(url());
	}

	/** The second-screen fishing alert page. */
	static void openAlerts() {
		if (SERVER.isRunning()) browse(url() + "alerts");
	}

	private static void openAlerts(FabricClientCommandSource source) {
		if (!SERVER.isRunning()) {
			source.sendError(Component.literal("[SZ] The link is not running. Another program may be using port " + LinkServer.PORT + "."));
			return;
		}
		openAlerts();
		source.sendFeedback(Component.literal("[SZ] Opening the fishing alert page: " + url() + "alerts  Drag it to your other screen, or use Pop out to keep it on top.").withStyle(ChatFormatting.GOLD));
	}

	private static String url() {
		return "http://127.0.0.1:" + LinkServer.PORT + "/";
	}

	static void browse() {
		browse(url());
	}

	static void browse(String url) {
		CompletableFuture.runAsync(() -> Compat.openUri(url)).exceptionally(e -> {
			LOGGER.warn("[Skyzen] Could not open the browser", e);
			return null;
		});
	}
}
