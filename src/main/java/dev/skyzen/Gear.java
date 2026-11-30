package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What an item is still missing. Accessories without an enrichment (Legendary and up) or a recombobulator get their slot
 * coloured, weapons and armour list the cheap upgrades left and what they cost to finish, and /sz mp sums up your
 * accessory bag: magical power, what's missing, and which recombobulators give the most power.
 */
public final class Gear {
	static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY SPECIAL", "ULTIMATE", "ADMIN"};
	static final int LEGENDARY = 4, MYTHIC = 5, DIVINE = 6, SPECIAL = 7, VERY_SPECIAL = 8;
	/** Magical power an accessory of each rarity gives (0 where accessories don't come in it). */
	static final int[] MP = {3, 5, 8, 12, 16, 22, 0, 3, 5, 0, 0};
	/** "LEGENDARY ACCESSORY", "a MYTHIC DUNGEON SWORD a" (the a's are the recombobulator's sparkle). */
	static final Pattern RARITY = Pattern.compile("^(?:\\S )?(VERY SPECIAL|COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|ULTIMATE|ADMIN)((?: [A-Z]+)*)(?: \\S)?$");
	static final Pattern BAG = Pattern.compile("^Accessory Bag(?: \\((\\d+)/(\\d+)\\))?$");
	static final Pattern WEAPON = Pattern.compile("^(?:DUNGEON )?(?:SWORD|LONGSWORD|BOW)$");
	static final Pattern ARMOUR = Pattern.compile("^(?:DUNGEON )?(?:HELMET|CHESTPLATE|LEGGINGS|BOOTS)$");
	static final Pattern EQUIPMENT = Pattern.compile("^(?:DUNGEON )?(?:NECKLACE|CLOAK|BELT|GLOVES|BRACELET)$");

	/** What the rarity line says. */
	record Kind(int rarity, String type) {
		boolean accessory() {
			return type.equals("ACCESSORY") || type.equals("DUNGEON ACCESSORY") || type.equals("HATCESSORY");
		}

		boolean weapon() {
			return WEAPON.matcher(type).matches();
		}

		boolean armour() {
			return ARMOUR.matcher(type).matches();
		}

		boolean equipment() {
			return EQUIPMENT.matcher(type).matches();
		}
	}

	/** One item's upgrade state, worked out once per stack. */
	record Info(String id, String name, Kind kind, boolean recombed, boolean enriched, int potatoBooks, boolean artOfWar, boolean artOfPeace) {
		boolean needsEnrichment() {
			return kind != null && kind.accessory() && kind.rarity() >= LEGENDARY && kind.rarity() <= VERY_SPECIAL && !enriched;
		}

		/** Mythic and up are left out: a recombobulated mythic accessory doesn't gain power. */
		boolean needsRecomb() {
			return kind != null && !recombed && recombGain() > 0 && (kind.accessory() || kind.weapon() || kind.armour() || kind.equipment());
		}

		/** Magical power this accessory gives now. */
		int power() {
			return kind == null || !kind.accessory() ? 0 : MP[kind.rarity()];
		}

		/** Extra magical power a recombobulator would give. */
		int recombGain() {
			if (kind == null || recombed) return 0;
			int r = kind.rarity();
			if (!kind.accessory()) return r <= MYTHIC || r == SPECIAL ? 1 : 0;   // weapons and armour: "yes, one more tier"
			if (r < MYTHIC) return MP[r + 1] - MP[r];
			if (r == SPECIAL) return MP[VERY_SPECIAL] - MP[SPECIAL];
			return 0;
		}
	}

	private static final Map<ItemStack, Info> CACHE = new WeakHashMap<>();
	private static long cacheAt;
	/** Accessory bag page → what's on it. */
	static final Map<Integer, List<Info>> bag = new TreeMap<>();
	static int bagPages;
	private static int ticks;

	private Gear() {
	}

	/** Rarity and type from the item's lore (the last line that looks like "EPIC SWORD"), or null. */
	static Kind kind(List<String> lore) {
		for (int i = lore.size() - 1; i >= 0; i--) {
			Matcher m = RARITY.matcher(lore.get(i).strip());
			if (!m.matches()) continue;
			int r = -1;
			for (int k = 0; k < RARITIES.length; k++) if (RARITIES[k].equals(m.group(1))) r = k;
			if (r >= 0) return new Kind(r, m.group(2).strip());
		}
		return null;
	}

	static Info info(ItemStack st) {
		if (st == null || st.isEmpty()) return null;
		long now = System.currentTimeMillis();
		if (now - cacheAt > 2000) {   // stacks get swapped, not changed, but menus re-use a few
			CACHE.clear();
			cacheAt = now;
		}
		Info cached = CACHE.get(st);
		if (cached != null || CACHE.containsKey(st)) return cached;
		Info i = read(st);
		CACHE.put(st, i);
		return i;
	}

	private static Info read(ItemStack st) {
		CompoundTag tag = st.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		String id = tag.getStringOr("id", "");
		if (id.isEmpty()) return null;
		Kind k = kind(Stonks.lore(st));
		if (k == null) return null;
		return new Info(id, Stonks.clean(st.getHoverName().getString()), k, tag.getIntOr("rarity_upgrades", 0) > 0, tag.contains("talisman_enrichment"),
				tag.getIntOr("hot_potato_count", 0), tag.getIntOr("art_of_war_count", 0) > 0, tag.getIntOr("artOfPeaceApplied", 0) > 0);
	}

	// ---------- slot colours ----------

	/** Fill colour for the whole slot (missing enrichment), or 0. */
	static int slotFill(ItemStack st) {
		Config c = Config.get();
		if (!c.enrichHighlight) return 0;
		Info i = info(st);
		return i != null && i.needsEnrichment() ? 0x78000000 | Slayer.RGB[Math.floorMod(c.enrichColour, Slayer.RGB.length)] : 0;
	}

	/** Colour for the thin bar along the top of the slot (accessory with no recombobulator), or 0. */
	static int slotBar(ItemStack st) {
		Config c = Config.get();
		if (!c.recombHighlight) return 0;
		Info i = info(st);
		return i != null && i.kind().accessory() && i.needsRecomb() ? 0xF0000000 | Slayer.RGB[Math.floorMod(c.recombColour, Slayer.RGB.length)] : 0;
	}

	// ---------- tooltip ----------

	/** "Upgrades left" lines under weapons, armour, equipment and accessories. */
	static void tooltip(ItemStack st, List<Component> lines) {
		Config c = Config.get();
		if (!c.upgradeTips) return;
		Info i = info(st);
		if (i == null) return;
		Kind k = i.kind();
		boolean gear = k.weapon() || k.armour(), acc = k.accessory();
		if (!gear && !acc && !k.equipment()) return;
		List<String[]> left = new ArrayList<>();   // {what, cost text}
		double total = 0;
		boolean priced = Prices.ready();
		if (i.needsRecomb()) {
			double p = Prices.buyPrice("RECOMBOBULATOR_3000");
			total += p;
			left.add(new String[]{"Recombobulator" + (acc ? " (+" + i.recombGain() + " MP)" : ""), p > 0 ? Values.coins(p) : ""});
		}
		if (i.needsEnrichment()) {
			Object[] e = Prices.cheapest("TALISMAN_ENRICHMENT_");
			double p = e == null ? 0 : (double) e[0];
			total += p;
			left.add(new String[]{"Enrichment", p > 0 ? "from " + Values.coins(p) : ""});
		}
		if (gear) {
			int hpb = Math.min(10, i.potatoBooks()), fuming = Math.max(0, Math.min(5, i.potatoBooks() - 10));
			if (hpb < 10) {
				double p = Prices.buyPrice("HOT_POTATO_BOOK") * (10 - hpb);
				total += p;
				left.add(new String[]{"Hot Potato Books " + hpb + "/10", p > 0 ? (10 - hpb) + " × " + Values.coins(p / (10 - hpb)) : ""});
			}
			if (fuming < 5) {
				double p = Prices.buyPrice("FUMING_POTATO_BOOK") * (5 - fuming);
				total += p;
				left.add(new String[]{"Fuming Potato Books " + fuming + "/5", p > 0 ? (5 - fuming) + " × " + Values.coins(p / (5 - fuming)) : ""});
			}
			if (k.weapon() && !i.artOfWar()) {
				double p = Prices.buyPrice("THE_ART_OF_WAR");
				total += p;
				left.add(new String[]{"The Art of War", p > 0 ? Values.coins(p) : ""});
			}
			if (k.armour() && !i.artOfPeace()) {
				double p = Prices.buyPrice("THE_ART_OF_PEACE");
				total += p;
				left.add(new String[]{"The Art of Peace", p > 0 ? Values.coins(p) : ""});
			}
		}
		if (left.isEmpty()) {
			lines.add(Component.literal("✔ No cheap upgrades left").withStyle(ChatFormatting.DARK_GREEN));
			return;
		}
		lines.add(Component.literal("Upgrades left:").withStyle(ChatFormatting.GOLD));
		for (String[] l : left)
			lines.add(Component.literal("  ✖ " + l[0]).withStyle(ChatFormatting.RED)
					.append(Component.literal(l[1].isEmpty() ? "" : " · " + l[1]).withStyle(ChatFormatting.GRAY)));
		if (priced && total > 0 && left.size() > 1)
			lines.add(Component.literal("  All of it: ≈ " + Flips.coins(total)).withStyle(ChatFormatting.YELLOW));
	}

	// ---------- accessory bag ----------

	/** Reads the accessory bag page you have open (a few times a second while it's open). */
	static void tick(Minecraft mc) {
		if (++ticks % 10 != 0 || mc.player == null) return;
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) return;
		Matcher m = BAG.matcher(Stonks.clean(s.getTitle().getString()));
		if (!m.matches()) return;
		int page = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
		bagPages = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
		List<Info> found = new ArrayList<>();
		for (Slot slot : s.getMenu().slots) {
			if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
			Info i = info(slot.getItem());
			if (i != null && i.kind().accessory()) found.add(i);
		}
		if (!found.isEmpty() || !bag.containsKey(page)) bag.put(page, found);
	}

	/** Every accessory seen in the bag, one per item ID. */
	static List<Info> bagAccessories() {
		Map<String, Info> byId = new LinkedHashMap<>();
		for (List<Info> l : bag.values()) for (Info i : l) byId.putIfAbsent(i.id(), i);
		return new ArrayList<>(byId.values());
	}

	static String mpText() {
		List<Info> all = bagAccessories();
		if (all.isEmpty()) return "Open your Accessory Bag";
		int mp = 0, enrich = 0, recomb = 0;
		for (Info i : all) {
			mp += i.power();
			if (i.needsEnrichment()) enrich++;
			if (i.needsRecomb()) recomb++;
		}
		return mp + " MP · " + enrich + " need enriching · " + recomb + " no recomb";
	}

	/** /sz mp */
	static void showBag(FabricClientCommandSource src) {
		List<Info> all = bagAccessories();
		if (all.isEmpty()) {
			src.sendFeedback(Component.literal("[SZ] Open your Accessory Bag (every page) and run /sz mp again.").withStyle(ChatFormatting.GRAY));
			return;
		}
		int mp = 0;
		List<Info> enrich = new ArrayList<>(), recomb = new ArrayList<>();
		int[] byRarity = new int[RARITIES.length];
		for (Info i : all) {
			mp += i.power();
			byRarity[i.kind().rarity()]++;
			if (i.needsEnrichment()) enrich.add(i);
			if (i.needsRecomb()) recomb.add(i);
		}
		String pages = bag.size() + (bagPages > 0 ? "/" + bagPages : "") + " page" + (bagPages == 1 ? "" : "s");
		src.sendFeedback(Component.literal("[SZ] Accessory bag · " + all.size() + " accessories (" + pages + " read)").withStyle(ChatFormatting.GOLD));
		src.sendFeedback(Component.literal("  Magical power: ≈ " + mp + " (before family upgrades and the Hegemony/Abicase extras)").withStyle(ChatFormatting.LIGHT_PURPLE));
		StringBuilder r = new StringBuilder();
		for (int k = 0; k < RARITIES.length; k++) if (byRarity[k] > 0) r.append(r.length() == 0 ? "" : " · ").append(byRarity[k]).append(' ').append(pretty(RARITIES[k]));
		src.sendFeedback(Component.literal("  " + r).withStyle(ChatFormatting.GRAY));
		if (bagPages > bag.size()) src.sendFeedback(Component.literal("  Flip through the other pages too, then run this again.").withStyle(ChatFormatting.DARK_GRAY));

		if (enrich.isEmpty()) src.sendFeedback(Component.literal("  ✔ Every Legendary+ accessory has an enrichment").withStyle(ChatFormatting.GREEN));
		else {
			Object[] e = Prices.cheapest("TALISMAN_ENRICHMENT_");
			String cost = e == null ? "" : " · cheapest enrichment " + Values.coins((double) e[0]) + " (" + Flips.coins((double) e[0] * enrich.size()) + " for all)";
			src.sendFeedback(Component.literal("  ✖ " + enrich.size() + " missing an enrichment" + cost).withStyle(ChatFormatting.RED));
			src.sendFeedback(Component.literal("    " + names(enrich, 8)).withStyle(ChatFormatting.GRAY));
		}
		if (recomb.isEmpty()) src.sendFeedback(Component.literal("  ✔ Every accessory that gains power is recombobulated").withStyle(ChatFormatting.GREEN));
		else {
			double each = Prices.buyPrice("RECOMBOBULATOR_3000");
			int gain = 0;
			Map<Integer, List<Info>> byGain = new TreeMap<>((a, b) -> b - a);
			for (Info i : recomb) {
				gain += i.recombGain();
				byGain.computeIfAbsent(i.recombGain(), g -> new ArrayList<>()).add(i);
			}
			src.sendFeedback(Component.literal("  ✖ " + recomb.size() + " not recombobulated · +" + gain + " MP for all" + (each > 0 ? " · " + Flips.coins(each * recomb.size()) : "")).withStyle(ChatFormatting.GOLD));
			for (Map.Entry<Integer, List<Info>> g : byGain.entrySet()) {
				String per = each > 0 ? " · " + Flips.coins(each / g.getKey()) + "/MP" : "";
				src.sendFeedback(Component.literal("    +" + g.getKey() + " MP each (" + g.getValue().size() + ")" + per + ": ").withStyle(ChatFormatting.YELLOW)
						.append(Component.literal(names(g.getValue(), 6)).withStyle(ChatFormatting.GRAY)));
			}
		}
	}

	private static String names(List<Info> l, int max) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < Math.min(max, l.size()); i++) b.append(i == 0 ? "" : ", ").append(l.get(i).name());
		if (l.size() > max) b.append(" +").append(l.size() - max).append(" more");
		return b.toString();
	}

	static String pretty(String rarity) {
		String s = rarity.toLowerCase(Locale.ROOT);
		StringBuilder b = new StringBuilder();
		for (String w : s.split(" ")) b.append(b.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		return b.toString();
	}
}
