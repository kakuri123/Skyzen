package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** /sz session: one summary of this play session across every tracker. */
public final class Session {
	static final long STARTED = System.currentTimeMillis();

	private Session() {
	}

	static void show(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		src.sendFeedback(Component.literal("[SZ] This session · " + Skills.duration(now - STARTED) + " played").withStyle(ChatFormatting.GOLD));
		line(src, "Profit", Profit.sessionText());
		if (SlayerTracker.kills > 0 || SlayerTracker.questActive) line(src, "Slayer", SlayerTracker.sessionText()
				+ (SlayerTracker.xp > 0 ? " · " + Trackers.num(Math.round(SlayerTracker.xp)) + " XP" : ""));
		if (Zealots.sessionKills > 0) line(src, "Zealots", Trackers.num(Zealots.sessionKills) + " kills · " + Zealots.sessionEyes + " eyes");
		if (Dungeons.runs > 0) line(src, "Dungeons", Dungeons.runs + " run" + (Dungeons.runs == 1 ? "" : "s") + " timed");
		String skill = Skills.nowText();
		if (skill != null && !skill.isBlank()) line(src, "Training", skill);
		if (Sinkers.enabled() && Config.get().sinkerTotal > 0) line(src, "Icy Sinkers", Sinkers.infoText());
		if (ChatFilter.total() > 0) line(src, "Chat cleaner", Trackers.num(ChatFilter.total()) + " spam lines hidden");
		if (!Waypoints.points.isEmpty()) line(src, "Waypoints", Waypoints.countText());
		if (!CoinLog.totals.isEmpty()) line(src, "Coins", CoinLog.text() + " (/sz coins)");
		if (Waypoints.deaths > 0) line(src, "Deaths", Waypoints.deaths + " (the last one is a waypoint)");
		String rng = RngMeter.text();
		if (!rng.startsWith("Open")) line(src, "RNG meter", rng);
		if (!Config.get().goalKind.isEmpty()) line(src, "Goal", Goals.text());
		if (Kuudra.runs > 0) line(src, "Kuudra", Kuudra.runs + " run" + (Kuudra.runs == 1 ? "" : "s") + " timed" + (Kuudra.dodges > 0 ? " · stepped out of a slam zone " + Kuudra.dodges + (Kuudra.dodges == 1 ? " time" : " times") : ""));
		if (!Config.get().bzOrders.isEmpty()) line(src, "Bazaar orders", Config.get().bzOrders.size() + " watched (/sz orders)");
		if (DropCard.sessionCards > 0) line(src, "Drop cards", DropCard.sessionCards + " dealt · best " + DropCard.sessionBestName + (DropCard.sessionBest > 0 ? " (" + Flips.coins(DropCard.sessionBest) + ")" : ""));
		if (SlotMachine.sessionSpins > 0) line(src, "Slot machine", SlotMachine.sessionSpins + " spin" + (SlotMachine.sessionSpins == 1 ? "" : "s") + (SlotMachine.sessionJackpots > 0 ? " · " + SlotMachine.sessionJackpots + " jackpot" + (SlotMachine.sessionJackpots == 1 ? "" : "s") : ""));
		if (NucleusCard.sessionCards > 0) line(src, "Nucleus cards", NucleusCard.sessionCards + " scratched" + (NucleusCard.sessionJackpots > 0 ? " · " + NucleusCard.sessionJackpots + " jackpot" + (NucleusCard.sessionJackpots == 1 ? "" : "s") : ""));
		if (!DeathRecap.nemesis().isEmpty()) line(src, "Nemesis", DeathRecap.nemesis() + " (/sz deaths)");
		if (Trophies.sessionUnlocks > 0) line(src, "Trophies", Trophies.sessionUnlocks + " new · " + Trophies.count() + "/" + Trophies.ALL.size() + " (/sz binder)");
		if (DropGuard.saved > 0) line(src, "Drop guard", "held back " + DropGuard.saved + " drop" + (DropGuard.saved == 1 ? "" : "s"));
		src.sendFeedback(Component.literal("  /sz wrapped shows it as slides.").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	private static void line(FabricClientCommandSource src, String what, String text) {
		src.sendFeedback(Component.literal("  " + what + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
	}
}
