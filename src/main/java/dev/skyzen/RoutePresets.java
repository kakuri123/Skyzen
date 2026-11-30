package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ready-made foraging routes for Galatea, so you don't have to record your own. They're community routes shared publicly
 * on Waypointer's route library (waypointermod.com), credited to the people who made them.
 */
public final class RoutePresets {
	/** One built-in route. Points are the blocks to land on, in order. */
	record Preset(String name, String author, String about, String island, int[][] points) {
	}

	static final List<Preset> ALL = List.of(
			new Preset("Fig (simple)", "M2AT", "22 fig trees, no big figs. The most used fig route.", "Galatea", new int[][]{
					{-547, 131, -32}, {-544, 123, -10}, {-550, 118, -2}, {-569, 118, 8}, {-560, 112, 25}, {-571, 113, 49}, {-547, 110, 59},
					{-578, 112, 74}, {-620, 118, 60}, {-673, 119, 57}, {-666, 120, 85}, {-685, 132, 71}, {-707, 133, 71}, {-695, 119, 26},
					{-722, 121, 21}, {-725, 122, -15}, {-685, 117, -41}, {-675, 128, -58}, {-640, 116, -44}, {-598, 121, -46}, {-576, 114, -30},
					{-562, 116, -40}}),
			new Preset("Fig (etherwarp)", "scripttkittyy", "M2AT's fig route with spots moved for etherwarping, plus some big trees. 28 points.", "Galatea", new int[][]{
					{-550, 133, -36}, {-544, 123, -10}, {-550, 118, -2}, {-568, 116, 7}, {-560, 112, 25}, {-550, 112, 39}, {-543, 111, 45},
					{-547, 110, 59}, {-568, 113, 49}, {-560, 111, 65}, {-576, 112, 73}, {-586, 112, 84}, {-617, 116, 63}, {-625, 121, 44},
					{-673, 119, 57}, {-666, 119, 84}, {-683, 131, 71}, {-703, 130, 70}, {-695, 119, 26}, {-721, 120, 21}, {-723, 121, -14},
					{-687, 115, -40}, {-675, 126, -56}, {-640, 116, -44}, {-600, 119, -46}, {-591, 125, -43}, {-576, 112, -32}, {-562, 116, -40}}),
			new Preset("Fig (small)", "Kassumi_", "13 points round the plateau and beacon area. No etherwarp needed, just AOTE/AOTV.", "Galatea", new int[][]{
					{-575, 126, 25}, {-558, 112, 30}, {-550, 112, 42}, {-544, 111, 47}, {-548, 110, 60}, {-560, 111, 68}, {-576, 112, 75},
					{-585, 112, 87}, {-621, 116, 57}, {-667, 118, 82}, {-672, 118, 60}, {-625, 121, 44}, {-590, 112, 41}}),
			new Preset("Mangrove", "M2AT", "15+ mangrove trees; each point is the best etherwarp spot on its tree. 20 points.", "Galatea", new int[][]{
					{-604, 95, 48}, {-592, 102, 66}, {-612, 100, 65}, {-628, 102, 76}, {-633, 98, 95}, {-655, 103, 90}, {-651, 100, 55},
					{-671, 94, 31}, {-671, 94, -9}, {-703, 101, -26}, {-728, 103, -28}, {-714, 103, -50}, {-690, 99, -48}, {-687, 97, -26},
					{-672, 94, -32}, {-641, 104, -65}, {-617, 104, -58}, {-647, 94, -45}, {-642, 96, -22}, {-614, 95, 46}}));

	private RoutePresets() {
	}

	static String[] names() {
		String[] out = new String[ALL.size()];
		for (int i = 0; i < out.length; i++) out[i] = ALL.get(i).name();
		return out;
	}

	/** "by M2AT · 22 points" */
	static String blurb(int i) {
		Preset p = ALL.get(Math.floorMod(i, ALL.size()));
		return "by " + p.author() + " · " + p.points().length + " points on " + p.island();
	}

	static Preset find(String name) {
		String n = name.trim().toLowerCase(Locale.ROOT);
		for (Preset p : ALL) if (p.name().toLowerCase(Locale.ROOT).equals(n)) return p;
		for (Preset p : ALL) if (p.name().toLowerCase(Locale.ROOT).contains(n)) return p;
		return null;
	}

	/** Adds the route to your list (keeping your best laps if you've run it before) and turns it on. */
	static Component install(Preset p) {
		Config c = Config.get();
		Config.Route r = Routes.find(p.name());
		if (r == null) {
			r = new Config.Route();
			r.name = p.name();
			c.routes.add(r);
		} else if (r.points.size() != p.points().length) {   // the points changed in an update: old splits don't fit
			r.pbLap = 0;
			r.pbSplits = new ArrayList<>();
		}
		r.island = p.island();
		r.points = new ArrayList<>();
		r.names = new ArrayList<>();
		for (int[] pt : p.points()) {
			r.points.add(pt.clone());
			r.names.add("");
		}
		Config.save();
		Routes.load(r.name);
		return Component.literal("[SZ] \"" + p.name() + "\" by " + p.author() + " is on · " + p.points().length + " points on " + p.island() + ". Go to point 1 (it shows on the island).")
				.withStyle(ChatFormatting.GREEN);
	}

	static Component install(String name) {
		Preset p = find(name);
		if (p == null) return Component.literal("[SZ] No built-in route like \"" + name.trim() + "\". /sz route presets lists them.").withStyle(ChatFormatting.GRAY);
		return install(p);
	}

	static void show(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("[SZ] Built-in foraging routes (/sz route preset <name>)").withStyle(ChatFormatting.GOLD));
		for (Preset p : ALL)
			src.sendFeedback(Component.literal("  " + p.name()).withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(" by " + p.author() + " · " + p.island() + " · " + p.about()).withStyle(ChatFormatting.GRAY)));
		src.sendFeedback(Component.literal("  Shared on waypointermod.com by their makers.").withStyle(ChatFormatting.DARK_GRAY));
	}
}
