package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer RNG meter odds. Reads your RNG meter menu (the selected drop, its odds and the XP it needs) and the "RNG Meter -
 * 519,547 Stored XP" line after each boss, then works out:
 * - your chance per boss right now: the menu's odds × (1 + 2 × meter fill), Hypixel's "increases linearly up to 3x";
 * - how many bosses until the meter guarantees it, and the chance it drops on its own before then;
 * - how many bosses you should expect it to take, all things counted;
 * - when it drops: how lucky that was, and for any other drop, how long you went without it and how rare that streak is.
 */
public final class RngMeter {
	/** Slayer XP each drop needs to fill the meter (NEU repo, constants/rngscore.json). Used until you open the menu. */
	static final Map<String, Map<String, Long>> NEED = new HashMap<>();
	static final String[] BOSSES = {"Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"};
	/** Slayer XP per boss by tier, before buffs (when the meter hasn't moved yet to measure it). */
	static final int[] TIER_XP = {5, 25, 100, 500, 1500};

	static final Pattern TITLE = Pattern.compile("^(.+?) RNG Meter$");
	/** "Odds: Insane (0.0042%)", or on your selected drop "Odds: Insane (0.0042% 0.0077%)" (old one struck out). */
	static final Pattern ODDS = Pattern.compile("Odds: (.+?) \\(([\\d.]+)%(?:\\s+([\\d.]+)%)?\\)");
	static final Pattern PROGRESS = Pattern.compile("([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
	static final Pattern CHANGED = Pattern.compile("^You set your (.+?) RNG Meter to drop (.+?)!$");
	/** "RARE DROP! (Overflux Capacitor) (+180% ✯ Magic Find)", "VERY RARE DROP!  (2x Foul Flesh)", "CRAZY RARE DROP!  (Pocket Espresso Machine)". */
	static final Pattern DROP = Pattern.compile("^(?:[A-Z]+ )*DROP!\\s+\\(?(?:([\\d,]+)x )?([^()]+?)\\)?(?:\\s+\\(\\+.*\\))?$");

	private static int ticks;
	/** The meter just paid out: which boss, so the drop message that comes with it isn't counted twice. */
	private static long meterDropAt;

	static {
		NEED.put("Revenant Horror", map("DYE_MATCHA", 75000000L, "FOUL_FLESH", 3093L, "ATTRIBUTE_SHARD_UNDEAD_ESSENCE;1", 36742L, "ZOMBIE_SLAYER_RUNE;1", 7977L, "UNDEAD_CATALYST", 24750L, "SMITE;6", 124370L, "BEHEADED_HORROR", 310925L, "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", 250000L, "REVENANT_CATALYST", 49500L, "SNAKE_RUNE;1", 332250L, "FESTERING_MAGGOT", 367424L, "REVENANT_VISCERA", 3674L, "SCYTHE_BLADE", 489900L, "SEVERED_HAND", 1049785L, "SHARD_OF_THE_SHREDDED", 918562L, "WARDEN_HEART", 3674250L));
		NEED.put("Tarantula Broodfather", map("DYE_BRICK_RED", 75000000L, "TOXIC_ARROW_POISON", 3277L, "BITE_RUNE;1", 7657L, "DARKNESS_WITHIN_RUNE;1", 75430L, "ATTRIBUTE_SHARD_COCOON_CHANCE;1", 70765L, "SPIDER_CATALYST", 24250L, "BANE_OF_ARTHROPODS;6", 120269L, "TARANTULA_CATALYST", 117941L, "FLY_SWATTER", 235883L, "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", 250000L, "VIAL_OF_VENOM", 353825L, "TARANTULA_TALISMAN", 235883L, "DIGESTED_MOSQUITO", 707650L, "TARANTULA_SILK", 3538L, "SHRIVELED_WASP", 353825L, "ENSNARED_SNAIL", 1179416L, "PRIMORDIAL_EYE", 3538250L));
		NEED.put("Sven Packmaster", map("DYE_CELESTE", 75000000L, "HAMSTER_WHEEL", 3000L, "SPIRIT_RUNE;1", 7917L, "CRITICAL;6", 61634L, "FURBALL", 30637L, "RED_CLAW_EGG", 410900L, "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", 250000L, "COUTURE_RUNE;1", 219833L, "OVERFLUX_CAPACITOR", 1232700L, "GRIZZLY_BAIT", 880500L));
		NEED.put("Voidgloom Seraph", map("DYE_BYZANTIUM", 75000000L, "TWILIGHT_ARROW_POISON", 3300L, "ENDERSNAKE_RUNE;1", 9438L, "SUMMONING_EYE", 74250L, "MANA_STEAL;1", 11183L, "TRANSMISSION_TUNER", 22366L, "NULL_ATOM", 10120L, "HAZMAT_ENDERMAN", 32202L, "POCKET_ESPRESSO_MACHINE", 128809L, "SMARTY_PANTS;1", 28338L, "DRAGON_RUNE;1", 75505L, "HANDY_BLOOD_CHALICE", 283380L, "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", 250000L, "SINFUL_DICE", 108992L, "EXCEEDINGLY_RARE_ENDER_ARTIFACT_UPGRADER", 1771125L, "PET_SKIN_ENDERMAN_SLAYER", 302020L, "ETHERWARP_MERGER", 118075L, "JUDGEMENT_CORE", 885562L, "ENCHANT_RUNE;1", 1078642L, "ENDSTONE_IDOL", 3542250L));
		NEED.put("Inferno Demonlord", map("DYE_FLAME", 75000000L, "ENCHANTED_BLAZE_POWDER", 3833L, "LAVATEARS_RUNE;1", 21437L, "WISP_POTION", 16020L, "ARROW_BUNDLE_MAGMA", 5340L, "MANA_DISINTEGRATOR", 11442L, "SCORCHED_BOOKS", 20025L, "KELVIN_INVERTER", 16020L, "CRUDE_GABAGOOL_DISTILLATE", 11955L, "ATTRIBUTE_SHARD_ATTACK_SPEED;1", 9402L, "SCORCHED_POWER_CRYSTAL", 14224L, "ARCHFIEND_DICE", 42675L, "FIRE_ASPECT;3", 37608L, "FIERY_BURST_RUNE;1", 241175L, "FLAWED_OPAL_GEM", 17094L, "ATTRIBUTE_SHARD_SLAYER_DISCOUNT;1", 250000L, "ULTIMATE_REITERATE;1", 26862L, "HIGH_CLASS_ARCHFIEND_DICE", 188040L, "WILSON_ENGINEERING_PLANS", 553058L, "SUBZERO_INVERTER", 553058L));
		NEED.put("Riftstalker Bloodfiend", map("ENCHANTED_BOOK_BUNDLE_QUANTUM", 1687L, "SOULTWIST_RUNE;1", 1912L, "BUBBA_BLISTER", 2250L, "CHOCOLATE_CHIP", 2250L, "GUARDIAN_LUCKY_BLOCK", 3600L, "MCGRUBBER_BURGER", 18450L, "UNFANGED_VAMPIRE_PART", 18450L, "ENCHANTED_BOOK_BUNDLE_THE_ONE", 12525L, "DYE_SANGRIA", 750000L));
	}

	private RngMeter() {
	}

	private static Map<String, Long> map(Object... kv) {
		Map<String, Long> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], (Long) kv[i + 1]);
		return m;
	}

	/** Which slayer a name belongs to: an XP line ("Wolf"), a quest ("Atoned Horror IV"), a boss tag ("Packmaster Soul"). */
	static String bossKey(String s) {
		if (s == null) return "";
		String t = s.toLowerCase(Locale.ROOT);
		if (t.contains("zombie") || t.contains("revenant") || t.contains("atoned")) return "Revenant Horror";
		if (t.contains("spider") || t.contains("tarantula") || t.contains("conjoined") || t.contains("brood")) return "Tarantula Broodfather";
		if (t.contains("wolf") || t.contains("sven") || t.contains("packmaster")) return "Sven Packmaster";
		if (t.contains("enderman") || t.contains("voidgloom")) return "Voidgloom Seraph";
		if (t.contains("blaze") || t.contains("inferno") || t.contains("demonlord")) return "Inferno Demonlord";
		if (t.contains("vampire") || t.contains("bloodfiend") || t.contains("riftstalker")) return "Riftstalker Bloodfiend";
		return "";
	}

	/** The slayer you're doing now. */
	static String current() {
		String k = bossKey(SlayerTracker.questBoss);
		if (k.isEmpty()) k = bossKey(SlayerTracker.bossName);
		if (k.isEmpty()) k = bossKey(SlayerTracker.lastXpType);
		return k;
	}

	static Config.RngInfo info(String key) {
		if (key == null || key.isEmpty()) return null;
		return Config.get().rng.computeIfAbsent(key, k -> new Config.RngInfo());
	}

	// ---------- the numbers ----------

	/** Hypixel: the selected drop's chance "increases linearly up to 3x depending on how close the RNG Meter is to 100%". */
	static double boost(double fill) {
		return 1 + 2 * Math.max(0, Math.min(1, fill));
	}

	/** Base chance per boss as a fraction (the menu's odds, plus your extra Magic Find if you set one). */
	static double base(Config.RngInfo i) {
		return Math.min(1, i.chance / 100.0 * (1 + Config.get().rngMagicFind / 100.0));
	}

	static double fill(Config.RngInfo i) {
		return i.need > 0 && i.stored >= 0 ? Math.min(1, i.stored / (double) i.need) : 0;
	}

	static long gain(Config.RngInfo i) {
		if (i.gain > 0) return i.gain;
		int t = switch (SlayerTracker.questTier) {
			case "I" -> 0;
			case "II" -> 1;
			case "III" -> 2;
			case "IV" -> 3;
			default -> 4;
		};
		return TIER_XP[t];
	}

	/** Bosses until the meter is full (the one after that is guaranteed), or -1 if unknown. */
	static long left(Config.RngInfo i) {
		if (i.need <= 0 || i.stored < 0) return -1;
		long g = gain(i);
		return Math.max(0, (i.need - i.stored + g - 1) / g);
	}

	/** Chance it drops on its own before the meter guarantees it. */
	static double early(Config.RngInfo i) {
		long n = left(i);
		if (n < 0 || i.chance <= 0) return -1;
		double c = base(i), survive = 1;
		long g = gain(i);
		for (long k = 0; k < n && survive > 1e-12; k++) survive *= 1 - Math.min(1, c * boost((i.stored + k * g) / (double) i.need));
		return 1 - survive;
	}

	/** Bosses you should expect it to take from here (meter boost and the guarantee both counted). */
	static double expected(Config.RngInfo i) {
		long n = left(i);
		if (n < 0) return -1;
		double c = i.chance <= 0 ? 0 : base(i), survive = 1, e = 0;
		long g = gain(i);
		for (long k = 0; k <= n && survive > 1e-12; k++) {
			e += survive;   // you kill boss k if it hasn't dropped yet
			survive *= k == n ? 0 : 1 - Math.min(1, c * boost((i.stored + k * g) / (double) i.need));
		}
		return e;
	}

	/** How likely it was to have dropped by the time the meter reached this much (for "how lucky was that"). */
	static double droppedBy(Config.RngInfo i, long storedAtDrop) {
		if (i.need <= 0 || i.chance <= 0) return -1;
		double c = base(i), survive = 1;
		long g = gain(i);
		for (long xp = 0; xp < storedAtDrop && survive > 1e-12; xp += g) survive *= 1 - Math.min(1, c * boost(xp / (double) i.need));
		return 1 - survive;
	}

	// ---------- reading the game ----------

	/** "RNG Meter - 519,547 Stored XP" after a boss (from the slayer tracker), for the slayer named by the XP line before it. */
	static void onMeter(String key, long value) {
		Config.RngInfo i = info(key);
		if (i == null) return;
		long old = i.stored;
		i.stored = value;
		Config c = Config.get();
		if (old >= 0 && value < old) {
			// the meter emptied: the selected drop came (from the meter, or by luck on the way)
			meterDropAt = System.currentTimeMillis();
			String item = i.item.isEmpty() ? "your RNG drop" : i.item;
			double fill = i.need > 0 ? Math.min(1, old / (double) i.need) : -1;
			double by = droppedBy(i, old);
			MutableComponent line = Component.literal("[SZ] RNG METER! ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)
					.append(Component.literal(item + (fill >= 0 ? " at " + pct(fill) + " of the meter" : "")).withStyle(ChatFormatting.LIGHT_PURPLE));
			if (by >= 0 && fill < 0.999) line.append(Component.literal(" · only " + pct(by) + " get it this soon").withStyle(ChatFormatting.GOLD));
			Trackers.chat(line);
			Catches.showTitle("RNG DROP!", item, 0xFFFF55FF, 4000);
			if (!i.item.isEmpty()) record(key, i.item, true);
		} else if (old >= 0 && value > old && value - old < 200_000) {
			i.gain = value - old;
		}
		Config.save();
		if (c.rngChat && !i.item.isEmpty() && i.need > 0 && value >= old) Trackers.chat(Component.literal("[SZ] ").withStyle(ChatFormatting.LIGHT_PURPLE).append(summary(i)));
	}

	/** Chat lines: changing your drop, and any slayer drop. */
	static void onChat(String clean) {
		Matcher m = CHANGED.matcher(clean);
		if (m.matches()) {
			String key = bossKey(m.group(1));
			Config.RngInfo i = info(key);
			if (i == null) return;
			String item = m.group(2).trim();
			if (!item.equals(i.item)) {
				i.item = item;
				Double odds = i.odds.get(item);
				i.chance = odds != null ? odds : 0;
				i.id = idFor(item);
				Long need = i.needs.get(item);
				i.need = need != null ? need : needFor(key, i.id);
				Config.save();
			}
			return;
		}
		m = DROP.matcher(clean);
		if (m.matches() && (SlayerTracker.spawnAt > 0 || System.currentTimeMillis() - SlayerTracker.lastKillAt < 15_000 || SlayerTracker.questActive)) {
			String key = current();
			if (key.isEmpty()) return;
			String item = m.group(2).trim();
			Config.RngInfo i = info(key);
			if (item.equals(i.item) && System.currentTimeMillis() - meterDropAt < 10_000) return;   // already said by the meter line
			record(key, item, false);
		}
	}

	/** A drop: says how many bosses it took and how rare that wait was. */
	private static void record(String key, String item, boolean fromMeter) {
		Config.RngInfo i = info(key);
		long since = i.bosses - i.lastDropAt.getOrDefault(item, 0L);
		i.lastDropAt.put(item, i.bosses);
		i.dropCount.merge(item, 1L, Long::sum);
		Config.save();
		if (fromMeter || !Config.get().rngDropChat) return;
		Double odds = i.odds.get(item);
		MutableComponent line = Component.literal("[SZ] " + item).withStyle(ChatFormatting.GOLD)
				.append(Component.literal(" after " + Trackers.num(Math.max(1, since)) + " boss" + (since == 1 ? "" : "es")).withStyle(ChatFormatting.YELLOW));
		if (odds != null && odds > 0) {
			double c = odds / 100.0;
			double gotBy = 1 - Math.pow(1 - c, Math.max(1, since));
			line.append(Component.literal(" · 1 in " + Trackers.num(Math.round(1 / c)) + (gotBy < 0.5 ? " · luckier than " + pct(1 - gotBy) + " of players" : " · " + pct(gotBy) + " would have had it by now")).withStyle(ChatFormatting.GRAY));
		}
		Trackers.chat(line);
	}

	/** Every boss you kill counts towards "bosses since" for each drop. */
	static void onKill(String key) {
		Config.RngInfo i = info(key);
		if (i == null) return;
		i.bosses++;
	}

	/** Every few ticks: if the RNG meter menu is open, read it. */
	static void tick(Minecraft mc) {
		if (++ticks % 10 != 0) return;
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) return;
		Matcher t = TITLE.matcher(Stonks.clean(s.getTitle().getString()));
		if (!t.matches()) return;
		String key = bossKey(t.group(1));
		if (key.isEmpty()) return;   // the Catacombs and other meters aren't slayer
		List<ItemStack> items = new ArrayList<>();
		for (Slot slot : s.getMenu().slots) if (slot.hasItem() && (mc.player == null || slot.container != mc.player.getInventory())) items.add(slot.getItem());
		readMenu(key, items);
	}

	/** Reads every drop in a slayer's RNG meter menu: odds, XP needed, and which one is selected. */
	static void readMenu(String key, List<ItemStack> items) {
		Config.RngInfo i = info(key);
		boolean any = false, selected = false;
		for (ItemStack st : items) {
			List<String> lore = Stonks.lore(st);
			String name = Stonks.clean(st.getHoverName().getString());
			Double odds = null, now = null;
			long have = -1, need = -1;
			boolean sel = false, progressNext = false;
			for (String l : lore) {
				Matcher o = ODDS.matcher(l);
				if (o.find()) {
					odds = Double.parseDouble(o.group(2));
					if (o.group(3) != null) now = Double.parseDouble(o.group(3));
				}
				if (progressNext || l.contains("Slayer XP")) {
					Matcher p = PROGRESS.matcher(l);
					if (p.find()) {
						have = Math.round(SlayerTracker.num(p.group(1)));
						need = Math.round(SlayerTracker.num(p.group(2)));
					}
				}
				progressNext = l.startsWith("Progress");
				if (l.contains("SELECTED")) sel = true;
			}
			if (odds == null) continue;
			any = true;
			name = name.replaceAll("^Enchanted Book \\((.+)\\)$", "$1");
			i.odds.put(name, odds);
			if (need > 0) i.needs.put(name, need);
			if (sel) {
				selected = true;
				i.item = name;
				i.chance = odds;
				i.id = idFor(name);
				if (need > 0) i.need = need;
				else if (i.need <= 0) i.need = needFor(key, i.id);
				if (have >= 0) i.stored = have;
			}
		}
		if (any && !selected) {
			i.item = "";
			i.chance = 0;
		}
		if (any) Config.save();
	}

	private static String idFor(String name) {
		String id = Prices.idForName(name);
		return id == null ? "" : id;
	}

	private static long needFor(String key, String id) {
		Map<String, Long> m = NEED.get(key);
		if (m == null || id == null || id.isEmpty()) return 0;
		Long v = m.get(id);
		if (v == null) v = m.get(id + ";1");
		return v == null ? 0 : v;
	}

	// ---------- showing it ----------

	/** "Overflux Capacitor · 42.1% · 0.0077%/boss · guaranteed in 476 · 2.6% to drop first". */
	static Component summary(Config.RngInfo i) {
		long n = left(i);
		double e = early(i);
		String text = i.item + " · meter " + pct(fill(i)) + (i.chance > 0 ? " · " + odds(base(i) * boost(fill(i))) + "/boss" : "")
				+ (n >= 0 ? " · guaranteed in " + Trackers.num(n + 1) : "") + (e >= 0 ? " · " + pct(e) + " to drop first" : "");
		return Component.literal(text).withStyle(ChatFormatting.LIGHT_PURPLE);
	}

	static List<Stonks.Line> hudLines() {
		List<Stonks.Line> out = new ArrayList<>();
		Config c = Config.get();
		if (!c.rngHud) return out;
		String key = current();
		Config.RngInfo i = key.isEmpty() ? null : c.rng.get(key);
		if (i == null) return out;
		if (i.item.isEmpty()) {
			if (i.stored >= 0) out.add(new Stonks.Line("RNG meter: no drop selected!", Stonks.RED));
			return out;
		}
		long n = left(i);
		out.add(new Stonks.Line("RNG " + shortName(i.item) + " " + pct(fill(i)) + (n >= 0 ? " · " + Trackers.num(n + 1) + " left" : ""), 0xFFFF55FF));
		double e = early(i);
		if (i.chance > 0) out.add(new Stonks.Line("  " + odds(base(i) * boost(fill(i))) + "/boss" + (e >= 0 ? " · " + pct(e) + " early" : ""), 0xFFDD88EE));
		else out.add(new Stonks.Line("  open the RNG meter menu once for its odds", Stonks.GRAY));
		return out;
	}

	static void show(FabricClientCommandSource src, String which) {
		Config c = Config.get();
		String key = which == null || which.isBlank() ? current() : bossKey(which);
		if (key.isEmpty()) {
			if (c.rng.isEmpty()) {
				src.sendFeedback(Component.literal("[SZ] Open a slayer's RNG Meter menu once (Maddox, or /rng) and Skyzen will work out your odds.").withStyle(ChatFormatting.GRAY));
				return;
			}
			key = c.rng.keySet().iterator().next();
		}
		Config.RngInfo i = info(key);
		src.sendFeedback(Component.literal("[SZ] " + key + " RNG meter").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		if (i.item.isEmpty()) src.sendFeedback(Component.literal("  No drop selected (or the menu hasn't been opened yet).").withStyle(ChatFormatting.RED));
		else {
			src.sendFeedback(Component.literal("  Selected: " + i.item + (i.need > 0 ? " · needs " + Trackers.num(i.need) + " Slayer XP" : "")).withStyle(ChatFormatting.YELLOW));
			if (i.stored >= 0) src.sendFeedback(Component.literal("  Meter: " + Trackers.num(i.stored) + (i.need > 0 ? "/" + Trackers.num(i.need) + " (" + pct(fill(i)) + ")" : "") + " · " + Trackers.num(gain(i)) + " XP a boss" + (i.gain > 0 ? "" : " (guessed from the tier)")).withStyle(ChatFormatting.GRAY));
			if (i.chance > 0) src.sendFeedback(Component.literal("  Chance per boss: " + odds(base(i)) + " base → " + odds(base(i) * boost(fill(i))) + " now (×" + String.format(Locale.ROOT, "%.2f", boost(fill(i))) + " from the meter, up to ×3)").withStyle(ChatFormatting.GRAY));
			long n = left(i);
			if (n >= 0) src.sendFeedback(Component.literal("  Guaranteed on boss " + Trackers.num(n + 1) + " from now" + (sessionRate() > 0 ? " (about " + Skills.duration((long) ((n + 1) / sessionRate() * 3_600_000)) + " at your pace)" : "")).withStyle(ChatFormatting.GOLD));
			double e = early(i), x = expected(i);
			if (e >= 0) src.sendFeedback(Component.literal("  Chance it drops on its own before that: " + pct(e)).withStyle(ChatFormatting.GOLD));
			if (x >= 0 && i.chance > 0) src.sendFeedback(Component.literal("  Expect it in about " + Trackers.num(Math.round(x)) + " bosses, everything counted").withStyle(ChatFormatting.GOLD));
			if (i.chance <= 0) src.sendFeedback(Component.literal("  Open the RNG meter menu once so Skyzen can read the odds.").withStyle(ChatFormatting.DARK_GRAY));
		}
		if (!i.dropCount.isEmpty() || !i.odds.isEmpty()) {
			src.sendFeedback(Component.literal("  Dry streaks (" + Trackers.num(i.bosses) + " bosses counted):").withStyle(ChatFormatting.YELLOW));
			List<Map.Entry<String, Double>> rows = new ArrayList<>(i.odds.entrySet());
			rows.sort((a, b) -> Double.compare(a.getValue(), b.getValue()));
			int shown = 0;
			for (Map.Entry<String, Double> e : rows) {
				if (shown++ >= 8) break;
				long since = i.bosses - i.lastDropAt.getOrDefault(e.getKey(), 0L);
				double streak = Math.pow(1 - e.getValue() / 100.0, since);
				long got = i.dropCount.getOrDefault(e.getKey(), 0L);
				src.sendFeedback(Component.literal("    " + e.getKey() + ": " + Trackers.num(since) + " since" + (got > 0 ? " (had " + got + ")" : "") + " · 1 in " + Trackers.num(Math.round(100 / e.getValue()))
						+ (since > 0 ? " · " + pct(streak) + " go this long without one" : "")).withStyle(streak < 0.2 ? ChatFormatting.RED : ChatFormatting.GRAY));
			}
		}
		src.sendFeedback(Component.literal("  /sz rng mf <n> adds Magic Find the menu doesn't count · /sz rng <boss>").withStyle(ChatFormatting.DARK_GRAY));
	}

	/**
	 * /sz luck: for every slayer whose RNG meter menu you've opened, the drops you've had against the drops you should
	 * have had by now (each drop's odds × bosses counted), as a luck score: 100% is exactly average.
	 */
	static void luck(FabricClientCommandSource src) {
		Config c = Config.get();
		double allGot = 0, allExpected = 0;
		List<String> rows = new ArrayList<>();
		for (Map.Entry<String, Config.RngInfo> e : c.rng.entrySet()) {
			Config.RngInfo i = e.getValue();
			if (i.bosses <= 0 || i.odds.isEmpty()) continue;
			double expected = 0, got = 0;
			String overdue = "";
			double worst = 1;
			for (Map.Entry<String, Double> o : i.odds.entrySet()) {
				double p = o.getValue() / 100.0;
				expected += i.bosses * p;
				got += i.dropCount.getOrDefault(o.getKey(), 0L);
				long since = i.bosses - i.lastDropAt.getOrDefault(o.getKey(), 0L);
				double streak = Math.pow(1 - p, since);
				if (streak < worst && p >= 0.0005) {
					worst = streak;
					overdue = o.getKey() + " (" + Trackers.num(since) + " bosses, " + pct(streak) + " go this long)";
				}
			}
			if (expected <= 0) continue;
			allGot += got;
			allExpected += expected;
			rows.add("  " + e.getKey() + ": " + Math.round(got) + " drops vs " + String.format(Locale.ROOT, "%.1f", expected) + " expected over " + Trackers.num(i.bosses) + " bosses · luck " + Math.round(got * 100 / expected) + "%"
					+ (overdue.isEmpty() || worst > 0.5 ? "" : "\n    Most overdue: " + overdue));
		}
		if (rows.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] Open a slayer's RNG Meter menu once (for the odds) and kill a few bosses, then /sz luck can score your luck.").withStyle(ChatFormatting.GRAY));
			return;
		}
		int score = (int) Math.round(allGot * 100 / allExpected);
		src.sendFeedback(Component.literal("[SZ] Your slayer luck: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(score + "%").withStyle(score >= 100 ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD))
				.append(Component.literal(score >= 130 ? " · blessed" : score >= 100 ? " · lucky" : score >= 70 ? " · a bit unlucky" : " · cursed").withStyle(ChatFormatting.GRAY)));
		for (String r : rows) for (String line : r.split("\n")) src.sendFeedback(Component.literal(line).withStyle(line.contains("overdue") ? ChatFormatting.RED : ChatFormatting.YELLOW));
		src.sendFeedback(Component.literal("  100% = exactly average. Counts drops in each menu (odds as shown there, without the meter boost).").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static double sessionRate() {
		double h = SlayerTracker.sessionHours();
		return h > 1 / 60.0 ? SlayerTracker.kills / h : 0;
	}

	static String text() {
		String key = current();
		Config.RngInfo i = key.isEmpty() ? null : Config.get().rng.get(key);
		if (i == null) {
			for (Map.Entry<String, Config.RngInfo> e : Config.get().rng.entrySet())
				if (!e.getValue().item.isEmpty()) return shortName(e.getValue().item) + " " + pct(fill(e.getValue()));
			return "Open an RNG meter menu once";
		}
		return i.item.isEmpty() ? "No drop selected" : shortName(i.item) + " " + pct(fill(i)) + (left(i) >= 0 ? " · " + Trackers.num(left(i) + 1) + " left" : "");
	}

	static String shortName(String s) {
		return s.length() > 20 ? s.substring(0, 19) + "…" : s;
	}

	static String pct(double f) {
		double p = f * 100;
		if (p >= 10 || p == 0) return String.format(Locale.ROOT, "%.0f%%", p);
		if (p >= 1) return String.format(Locale.ROOT, "%.1f%%", p);
		return String.format(Locale.ROOT, "%.2f%%", p);
	}

	/** 0.000077 → "0.0077% (1 in 13k)". */
	static String odds(double c) {
		if (c <= 0) return "?";
		String p = c * 100 >= 0.1 ? String.format(Locale.ROOT, "%.2f%%", c * 100) : String.format(Locale.ROOT, "%.4f%%", c * 100);
		return p + " (1 in " + Flips.coins(Math.round(1 / c)) + ")";
	}
}
