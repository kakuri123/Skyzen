package dev.skyzen;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * SkyBlock items drawn the way they look in game: heads with Hypixel's skin on them, leather armour in its dye colour.
 * Each also carries its SkyBlock ID, so texture packs that retexture by ID (FurfSky and the like) draw their version.
 * Skins and colours are Hypixel's, as listed in the NotEnoughUpdates item repo.
 */
public final class SkyItems {
	/** Skin hashes on textures.minecraft.net. */
	static final String ENDER_DRAGON_PET = "aec3ff563290b13ff3bcc36898af7eaa988b6cc18dc254147f58374afe9b21b9";
	static final String PEARLESCENT_DYE = "5396ecd3b0f9f2d64397f9c0cea4e30e278aea77bd887236302843879aa4645d";
	static final Map<String, String> DRAGON_HELMET = Map.of(
			"SUPERIOR", "1e0329f42192ee7c1a0c704f82dbbbe7c00fbfa3f020c1067a208630b991b988",
			"STRONG", "78bc6551beb2148d939b69925140d2379fe0fab6e7d31f65df50b59e9f77a0e4",
			"WISE", "5797c77ccee3c04c3deed770595ea83ea1e84c9a4629b753af5d351c0cc11a74",
			"UNSTABLE", "605fc4e2b68c45059afef3999e9a95aa3d8943597a7894e569397d6cf5d1672a",
			"YOUNG", "a0e81ed07dfb0244d56f4d5f2b37553ec026fb4796f0fb0c57a8eb264983e1e0",
			"OLD", "524c4da6ab27e9c93fbf49ea1b1fefaefbe2d4c0c8b222e2ff6b18179fb5addf",
			"PROTECTOR", "1f1a1ccbb024ed1d28471bc4b3c28d093277161a3871d2699d68e5d2c387964",
			"HOLY", "99cc8ba26793218f6f6491947a1837fd52878701f33f76bbe2883a45aba8ab8f");
	/** Dye colours: chestplate, leggings, boots. */
	static final Map<String, int[]> DRAGON_DYE = Map.of(
			"SUPERIOR", new int[]{0xF2DF11, 0xF2DF11, 0xF25D18},
			"STRONG", new int[]{0xD91E41, 0xE09419, 0xF0D124},
			"WISE", new int[]{0x29F0E9, 0x29F0E9, 0x29F0E9},
			"UNSTABLE", new int[]{0xB212E3, 0xB212E3, 0xB212E3},
			"YOUNG", new int[]{0xDDE4F0, 0xDDE4F0, 0xDDE4F0},
			"OLD", new int[]{0xF0E6AA, 0xF0E6AA, 0xF0E6AA},
			"PROTECTOR", new int[]{0x99978B, 0x99978B, 0x99978B},
			"HOLY", new int[]{0x47D147, 0x47D147, 0x47D147});

	private static final Map<String, ResolvableProfile> PROFILES = new HashMap<>();

	private SkyItems() {
	}

	/** A vanilla item tagged with a SkyBlock ID (and pet info for pets). */
	static ItemStack tagged(Item base, String id, String petInfo) {
		ItemStack st = new ItemStack(base);
		if (id != null) {
			CompoundTag tag = new CompoundTag();
			tag.putString("id", id);
			if (petInfo != null) tag.putString("petInfo", petInfo);
			st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}
		return st;
	}

	/** A player head wearing the skin with this hash. Falls back to a plain head if the skin can't be set. */
	static ItemStack head(String skin, String id, String petInfo) {
		ItemStack st = tagged(Items.PLAYER_HEAD, id, petInfo);
		try {
			ResolvableProfile p = PROFILES.computeIfAbsent(skin, SkyItems::profile);
			if (p != null) st.set(DataComponents.PROFILE, p);
		} catch (RuntimeException e) {
			SkyzenClient.LOGGER.debug("[Skyzen] Couldn't put a skin on a head", e);
		}
		return st;
	}

	private static ResolvableProfile profile(String skin) {
		String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + skin + "\"}}}";
		String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
		PropertyMap props = ExtraCodecs.PROPERTY_MAP.parse(JsonOps.INSTANCE, JsonParser.parseString("[{\"name\":\"textures\",\"value\":\"" + value + "\"}]")).getOrThrow();
		return ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(skin.getBytes(StandardCharsets.UTF_8)), "skyzen", props));
	}

	/**
	 * An item that uses one of Hypixel's own models ("hypixel_skyblock:item/..."), as the server sends them. The model
	 * only exists while Hypixel's resource pack is loaded; without it the plain base item is drawn instead of the
	 * missing-model checkerboard.
	 */
	static ItemStack modelled(Item base, String id, String hypixelModel) {
		ItemStack st = tagged(base, id, null);
		if (hasHypixelModel(hypixelModel)) st.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("hypixel_skyblock", hypixelModel));
		return st;
	}

	private static final Map<String, Boolean> HAS_MODEL = new HashMap<>();
	private static long modelsCheckedAt;

	static boolean hasHypixelModel(String path) {
		long now = System.currentTimeMillis();
		if (now - modelsCheckedAt > 15_000) {   // packs change when you join or leave Hypixel
			HAS_MODEL.clear();
			modelsCheckedAt = now;
		}
		return HAS_MODEL.computeIfAbsent(path, p -> {
			try {
				return Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath("hypixel_skyblock", "items/" + p + ".json")).isPresent();
			} catch (RuntimeException e) {
				return false;
			}
		});
	}

	/** Hypixel model paths that don't follow the usual "item/uncategorized/<id>" pattern. */
	static final Map<String, String> MODEL_PATHS = Map.of(
			"DIVAN_ALLOY", "item/uncategorized/divans_alloy",
			"GOBLIN_EGG", "item/island_relevant/mining_3/goblins/eggs/goblin_egg",
			"PICKONIMBUS", "item/uncategorized/pickonimbus_2000",
			"MITHRIL_ORE", "item/uncategorized/mithril",
			"ENCHANTED_MITHRIL", "item/uncategorized/mithril",
			"TITANIUM_ORE", "item/uncategorized/titanium",
			"ENCHANTED_TITANIUM", "item/uncategorized/titanium");
	static final java.util.regex.Pattern GEM = java.util.regex.Pattern.compile("^(ROUGH|FLAWED|FINE|FLAWLESS|PERFECT)_([A-Z]+)_GEM$");
	private static final Map<String, ItemStack> BY_ID = new HashMap<>();

	/**
	 * Any SkyBlock item by ID, as close to how it looks in game as we can get without the item itself: Hypixel's own
	 * model when its resource pack is loaded (gemstones, most Crystal Hollows loot, reforge stones...), otherwise a
	 * vanilla look-alike (gemstones as amethyst shards, the rest as paper, like Hypixel without its pack).
	 */
	static ItemStack forId(String id) {
		if (id == null || id.isEmpty()) return tagged(Items.PAPER, null, null);
		long now = System.currentTimeMillis();
		if (now - modelsCheckedAt > 15_000) BY_ID.clear();   // follows the pack being loaded or not
		return BY_ID.computeIfAbsent(id, SkyItems::look);
	}

	/** Hypixel's own picture for an item is loaded (it comes with the server's resource pack). */
	static boolean pictured(String id) {
		java.util.regex.Matcher g = GEM.matcher(id);
		if (g.matches()) return true;
		return hasHypixelModel(MODEL_PATHS.getOrDefault(id, "item/uncategorized/" + id.toLowerCase(java.util.Locale.ROOT)));
	}

	/** Which gemstone this is and whether Hypixel's picture of it is loaded: "JADE" if it isn't, "" if it is or it's no gemstone. */
	static String bareGem(String id) {
		java.util.regex.Matcher g = GEM.matcher(id);
		if (!g.matches()) return "";
		String colour = g.group(2).toLowerCase(java.util.Locale.ROOT);
		return hasHypixelModel("item/collections/gemstone/" + colour + "/" + id.toLowerCase(java.util.Locale.ROOT)) ? "" : g.group(2);
	}

	private static ItemStack look(String id) {
		java.util.regex.Matcher g = GEM.matcher(id);
		String path;
		if (g.matches()) {
			String colour = g.group(2).toLowerCase(java.util.Locale.ROOT);
			path = colour.equals("opal") ? "item/slayer/blaze/gemstones/" + id.toLowerCase(java.util.Locale.ROOT)
					: "item/collections/gemstone/" + colour + "/" + id.toLowerCase(java.util.Locale.ROOT);
		} else path = MODEL_PATHS.getOrDefault(id, "item/uncategorized/" + id.toLowerCase(java.util.Locale.ROOT));
		Item base = g.matches() ? Items.AMETHYST_SHARD : Items.PAPER;
		return modelled(base, id, path);
	}

	/** Leather armour in a dye colour. */
	static ItemStack leather(Item base, int rgb, String id) {
		ItemStack st = tagged(base, id, null);
		st.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
		return st;
	}

	static String petInfo(String type, String tier) {
		return "{\"type\":\"" + type + "\",\"tier\":\"" + tier + "\"}";
	}

	/** A dragon armour piece as Hypixel draws it: the helmet is a head, the rest is dyed leather. */
	static ItemStack dragonArmour(String dragon, String piece) {
		String t = dragon.toUpperCase(java.util.Locale.ROOT), p = piece.toUpperCase(java.util.Locale.ROOT), id = t + "_DRAGON_" + p;
		if (p.equals("HELMET")) {
			String skin = DRAGON_HELMET.get(t);
			return skin == null ? tagged(Items.DRAGON_HEAD, id, null) : head(skin, id, null);
		}
		int[] dye = DRAGON_DYE.getOrDefault(t, new int[]{0xA06540, 0xA06540, 0xA06540});
		return switch (p) {
			case "CHESTPLATE" -> leather(Items.LEATHER_CHESTPLATE, dye[0], id);
			case "LEGGINGS" -> leather(Items.LEATHER_LEGGINGS, dye[1], id);
			default -> leather(Items.LEATHER_BOOTS, dye[2], id);
		};
	}

	static ItemStack enderDragonPet(String tier) {
		return head(ENDER_DRAGON_PET, "PET", petInfo("ENDER_DRAGON", tier));
	}
}
