package dev.skyzen;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Skyzen trophies: little achievements for things that happen while you play with the mod (a jackpot on the slot
 * machine, a holo drop card, a new route PB, dying from full health in under a second...). Unlocking one slides a
 * trophy in at the top right. /sz trophies lists them all, locked ones included, so you know what to chase.
 */
public final class Trophies {
	record Trophy(String id, String name, String how, int tier) {
	}

	static final String[] TIERS = {"Bronze", "Silver", "Gold"};
	static final int[] TIER_COLOURS = {0xFFCD7F32, 0xFFC9D1E0, 0xFFFFD34D};

	static final List<Trophy> ALL = List.of(
			new Trophy("first_spin", "Pull the Lever", "Watch the slot machine after a real Divan run", 0),
			new Trophy("jackpot", "Jackpot!", "Hit the jackpot on the Crystal Nucleus slot machine", 2),
			new Trophy("card_first", "Collector", "Get your first drop card", 0),
			new Trophy("card_holo", "Holographic", "Get a drop card worth 10M or more", 2),
			new Trophy("crazy", "RNGesus Listens", "Get a CRAZY RARE, INSANE or PRAY TO RNGESUS drop", 1),
			new Trophy("wheel_rare", "Dragon Whisperer", "Land a rare drop on the dragon loot wheel", 2),
			new Trophy("mythic_sc", "Sea Monster", "Catch a mythic sea creature", 2),
			new Trophy("route_pb", "Personal Best", "Beat your best lap on a route", 1),
			new Trophy("stonks", "Stonks", "Get a Stock of Stonks payout logged", 0),
			new Trophy("million", "Seven Figures", "Make 1M profit in one session", 1),
			new Trophy("ten_million", "Big Fish", "Make 10M profit in one session", 2),
			new Trophy("diana_card", "Scratch That Itch", "Scratch your first Diana card", 0),
			new Trophy("diana_card_big", "Greek Gift", "Scratch a card worth 10M or more", 2),
			new Trophy("diana_mythic", "Myth Buster", "Dig up a Manticore or King Minos", 1),
			new Trophy("term_fast", "Terminal Velocity", "Finish a terminal in under 2 seconds", 1),
			new Trophy("p3_mvp", "Carry", "Do the most in P3 (top of the report card)", 1),
			new Trophy("one_shot", "Glass Cannon", "Go from full health to dead in under a second", 0),
			new Trophy("deaths5", "Respawn Speedrun", "Die 5 times in 10 minutes", 0),
			new Trophy("night_owl", "Night Owl", "Still playing at 3am", 0),
			new Trophy("marathon", "Marathon", "Play for 4 hours in one go", 1),
			new Trophy("zen", "Zen Mode", "Turn everything off with the master switch", 0),
			new Trophy("all", "Completionist", "Unlock every other trophy", 2));

	static final long SHOW_FOR = 4800, IN = 300, OUT = 350;
	static final int W = 156, H = 34;
	private static final Deque<Trophy> queue = new ArrayDeque<>();
	private static Trophy showing;
	private static long shownAt;
	private static int ticks;
	/** Trophies unlocked this session (for Session Wrapped). */
	static int sessionUnlocks;

	private Trophies() {
	}

	static Trophy byId(String id) {
		for (Trophy t : ALL) if (t.id().equals(id)) return t;
		return null;
	}

	static boolean has(String id) {
		return Config.get().trophies.containsKey(id);
	}

	static int count() {
		int n = 0;
		for (Trophy t : ALL) if (has(t.id())) n++;
		return n;
	}

	/** Unlocks a trophy (once ever). The note shows the next time the HUD is drawn. */
	static void unlock(String id) {
		Trophy t = byId(id);
		if (t == null || has(id)) return;
		Config c = Config.get();
		c.trophies.put(id, System.currentTimeMillis());
		Config.save();
		sessionUnlocks++;
		synchronized (queue) {
			queue.addLast(t);
		}
		if (!id.equals("all")) {
			boolean every = true;
			for (Trophy x : ALL) if (!x.id().equals("all") && !has(x.id())) every = false;
			if (every) unlock("all");
		}
	}

	/** Every tick: the ones that depend on the clock or the session totals. */
	static void tick() {
		if (++ticks % 40 != 0) return;
		long now = System.currentTimeMillis();
		if (LocalTime.now().getHour() == 3) unlock("night_owl");
		if (now - Session.STARTED >= 4 * 3_600_000L) unlock("marathon");
		double profit = Profit.overall.coins;
		if (profit >= 1_000_000) unlock("million");
		if (profit >= 10_000_000) unlock("ten_million");
	}

	/** /sz trophies */
	static void show(FabricClientCommandSource src) {
		src.sendFeedback(Component.literal("[SZ] Trophies · " + count() + "/" + ALL.size() + " unlocked").withStyle(ChatFormatting.GOLD));
		DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ROOT);
		for (Trophy t : ALL) {
			Long at = Config.get().trophies.get(t.id());
			ChatFormatting tierCol = t.tier() == 2 ? ChatFormatting.GOLD : t.tier() == 1 ? ChatFormatting.WHITE : ChatFormatting.RED;
			if (at != null) {
				String when = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault()).format(f);
				src.sendFeedback(Component.literal("  🏆 ").withStyle(tierCol)
						.append(Component.literal(t.name()).withStyle(ChatFormatting.YELLOW))
						.append(Component.literal(" · " + t.how() + " · " + when).withStyle(ChatFormatting.GRAY)));
			} else {
				src.sendFeedback(Component.literal("  ◇ " + t.name()).withStyle(ChatFormatting.DARK_GRAY)
						.append(Component.literal(" · " + t.how()).withStyle(ChatFormatting.DARK_GRAY)));
			}
		}
	}

	// ---------- drawing ----------

	static void render(GuiGraphicsExtractor g, Font font) {
		long now = System.currentTimeMillis();
		if (showing == null) {
			synchronized (queue) {
				showing = queue.pollFirst();
			}
			if (showing == null) return;
			shownAt = now;
			Trackers.chat(Component.literal("[SZ] Trophy unlocked: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(showing.name()).withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(" · " + showing.how() + " (" + count() + "/" + ALL.size() + ", /sz trophies)").withStyle(ChatFormatting.GRAY)));
			if (!Config.get().trophyToasts) {
				showing = null;
				return;
			}
			Fishing.playAlert(Fishing.soundIndex(showing.tier() == 2 ? "Fanfare" : "Level up"));
		}
		Trophy t = showing;
		long el = now - shownAt;
		int waiting;
		synchronized (queue) {
			waiting = queue.size();
		}
		// several at once: each one gets less time so they don't pile up for minutes
		long showFor = waiting > 1 ? 2400 : SHOW_FOR;
		if (el > showFor + OUT) {
			showing = null;
			return;
		}
		float in = (float) DropCard.easeOutBack(Math.min(1, el / (double) IN), 1.4);
		float alpha = el > showFor ? 1 - (el - showFor) / (float) OUT : 1;
		int w = g.guiWidth();
		float x = w - W - 6, y = 6 - (1 - in) * (H + 12);
		int col = TIER_COLOURS[t.tier()];
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		Hud.panel(g, 0, 0, W, H, 0.95f * alpha, 0x221C12, 0x100D08);
		g.fill(0, 0, W, 1, a(col, alpha));
		g.fill(0, H - 1, W, H, a(DropCard.mix(0xFF000000, col, 0.5f), alpha));
		// the cup, with a little shine on it
		pose.pushMatrix();
		pose.translate(17, H / 2f);
		float wob = el < 900 ? (float) Math.sin(el / 60.0) * (1 - el / 900f) * 0.25f : 0;
		pose.rotate(wob);
		cup(g, col, alpha);
		pose.popMatrix();
		small(g, font, "TROPHY UNLOCKED · " + TIERS[t.tier()].toUpperCase(Locale.ROOT), 33, 5, 0.55f, a(col, alpha));
		small(g, font, t.name(), 33, 12, 0.9f, a(0xFFFFFFFF, alpha));
		String how = t.how();
		while (how.length() > 3 && font.width(how) * 0.55f > W - 38) how = how.substring(0, how.length() - 2);
		if (!how.equals(t.how())) how += "…";
		small(g, font, how, 33, 23, 0.55f, a(0xFF9AA0B4, alpha));
		// a sweep of light across the note when it lands
		if (el > IN && el < IN + 700) {
			float p = (el - IN) / 700f;
			int sx = Math.round(-20 + p * (W + 40));
			for (int s = -3; s <= 3; s++) {
				int bx = sx + s * 3;
				if (bx < 1 || bx + 3 > W - 1) continue;
				g.fill(bx, 1, bx + 3, H - 1, a(0xFFFFFFFF, (1 - Math.abs(s) / 4f) * 0.12f * alpha));
			}
		}
		pose.popMatrix();
	}

	/** A pixel trophy cup centred on (0, 0), about 20 wide. */
	static void cup(GuiGraphicsExtractor g, int col, float alpha) {
		int dark = DropCard.mix(0xFF000000, col, 0.6f), light = DropCard.mix(col, 0xFFFFFFFF, 0.55f), shade = DropCard.mix(0xFF000000, col, 0.8f);
		// handles
		g.fill(-10, -7, -7, -6, a(dark, alpha));
		g.fill(-10, -6, -9, -2, a(dark, alpha));
		g.fill(-9, -3, -6, -2, a(dark, alpha));
		g.fill(7, -7, 10, -6, a(dark, alpha));
		g.fill(9, -6, 10, -2, a(dark, alpha));
		g.fill(6, -3, 9, -2, a(dark, alpha));
		// bowl
		g.fill(-7, -8, 7, -1, a(col, alpha));
		g.fill(-6, -1, 6, 1, a(col, alpha));
		g.fill(-4, 1, 4, 3, a(col, alpha));
		g.fill(3, -8, 7, -1, a(shade, alpha));
		g.fill(2, -1, 6, 1, a(shade, alpha));
		g.fill(-5, -7, -3, -1, a(light, alpha));
		g.fill(-7, -9, 7, -8, a(light, alpha));
		// stem and base
		g.fill(-1, 3, 1, 6, a(dark, alpha));
		g.fill(-5, 6, 5, 8, a(col, alpha));
		g.fill(-6, 8, 6, 9, a(dark, alpha));
	}

	private static void small(GuiGraphicsExtractor g, Font font, String s, float x, float y, float sc, int col) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(sc, sc);
		g.text(font, s, 0, 0, col);
		g.pose().popMatrix();
	}

	private static int a(int col, float alpha) {
		return DropCard.a(col, alpha);
	}
}
