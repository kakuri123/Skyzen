package dev.skyzen;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The movable HUD boxes (newest flips, Stonks tracker) and the fishing "REEL!" flash. Move them with /sz hud. */
public final class Hud {
	static final int PAD = 5, LINE = 10, HEAD = 13;
	public static final int[] ACCENTS = {0xFFFFB347, 0xFF4FD1C5, 0xFF7C9CFF, 0xFFFF6B9A, 0xFF8EE06E, 0xFFB58CFF};
	public static final String[] ACCENT_NAMES = {"Amber", "Teal", "Blue", "Pink", "Green", "Purple"};

	private Hud() {
	}

	/** A HUD box: its name, what you're doing when it shows, where it is, and the example lines shown while you move it. */
	record Element(String name, String when, Supplier<Config.Box> box, Supplier<List<Stonks.Line>> preview) {
	}

	/** What the layout window can show: the boxes that can be up at any time, and the ones for one activity. */
	static final String ANY = "Any time";
	static final List<String> WHEN = List.of(ANY, "Slayer", "Diana", "The End", "Kuudra", "Dungeons", "Routes");

	static List<Element> elements() {
		Config c = Config.get();
		return List.of(
				new Element("Flip alerts", ANY, () -> c.flips, () -> flipLines(true)),
				new Element("Stonks tracker", ANY, () -> c.stonks, () -> Stonks.hudLines(true)),
				new Element("Zealot tracker", "The End", () -> c.zealotBox, () -> Zealots.hudLines(true)),
				new Element("Gambling tracker", "The End", () -> c.gambleBox, () -> Gamble.hudLines(true)),
				new Element("Skill tracker", ANY, () -> c.skillBox, () -> Skills.hudLines(true)),
				new Element("Timers", ANY, () -> c.timerBox, () -> Timers.hudLines(true)),
				new Element("Profit", ANY, () -> c.profitBox, () -> Profit.hudLines(true)),
				new Element("Best chest", ANY, () -> c.chestBox, () -> Chests.hudLines(true)),
				new Element("Slayer", "Slayer", () -> c.slayerBox, () -> SlayerTracker.hudLines(true)),
				new Element("Dungeon splits", "Dungeons", () -> c.dungeonBox, () -> Dungeons.hudLines(true)),
				new Element("F7 boss (Storm, P3)", "Dungeons", () -> c.goldorBox, () -> Goldor.hudLines(true)),
				new Element("Waypoints", ANY, () -> c.wpBox, () -> Waypoints.hudLines(true)),
				new Element("Pet", ANY, () -> c.petBox, () -> Pets.hudLines(true)),
				new Element("Route", "Routes", () -> c.routeBox, () -> Routes.hudLines(true)),
				new Element("Goal", ANY, () -> c.goalBox, () -> Goals.hudLines(true)),
				new Element("Coin log", ANY, () -> c.coinBox, () -> CoinLog.hudLines(true)),
				new Element("Kuudra", "Kuudra", () -> c.kuudraBox, () -> Kuudra.hudLines(true)),
				new Element("Diana", "Diana", () -> c.dianaBox, () -> Diana.hudLines(true)),
				new Element("Bazaar orders", ANY, () -> c.bzBox, () -> BazaarWatch.hudLines(true)),
				new Element("Inventory", ANY, () -> c.invBox, () -> InvWatch.hudLines(true)));
	}

	public static int accent() {
		return ACCENTS[Math.floorMod(Config.get().accent, ACCENTS.length)];
	}

	/** Replaces the alpha of an ARGB colour. */
	static int alpha(int color, float a) {
		return (Math.max(0, Math.min(255, Math.round(a * 255))) << 24) | (color & 0xFFFFFF);
	}

	/** Called by Fabric every frame while playing. */
	public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || SkyzenClient.off()) return;
		var screen = mc.gui.screen();
		if (!(screen instanceof HudEditorScreen) && !(screen instanceof SettingsScreen)) {
			Config c = Config.get();
			int w = g.guiWidth(), h = g.guiHeight();
			Marks.render(g, mc.font);   // under the boxes
			long now = System.currentTimeMillis();
			if (now - builtAt >= 50 || now < builtAt || w != builtW || h != builtH) {   // what they say changes 20 times a second at most
				builtAt = now;
				builtW = w;
				builtH = h;
				collect(c);
				at = place(mc.font, showing, w, h, c.hudStack);
			}
			for (int i = 0; i < showing.size(); i++) draw(g, mc.font, showing.get(i).box(), showing.get(i).lines(), w, h, false, false, at.get(i));
			Routes.drawCompass(g, mc.font);
			Notify.drawLowHealth(g);
		}
		drawFlash(g, mc.font);
		drawRare(g, mc.font);
		LootWheel.render(g, mc.font);
		SlotMachine.render(g, mc.font);
		DropCard.render(g, mc.font);
		ScratchCard.render(g, mc.font);
		NucleusCard.render(g, mc.font);
		DeathRecap.render(g, mc.font);
		Goldor.render(g, mc.font);
		Wrapped.render(g, mc.font);
		Bedtime.render(g, mc.font);
		Trophies.render(g, mc.font);
	}

	/** Rare catch title: big name in its rarity colour, with a smaller line under it (fades out). */
	static void drawRare(GuiGraphicsExtractor g, Font font) {
		long left = Catches.titleUntil - System.currentTimeMillis();
		if (left <= 0) return;
		float a = Math.min(1f, left / 600f);
		int cx = g.guiWidth() / 2, y = g.guiHeight() / 4;
		String t = Catches.titleText, sub = Catches.titleSub;
		int tw = Math.round(font.width(t) * 2.5f), sw = font.width(sub);
		int w = Math.max(tw, sw) + 24, h = 46;
		panel(g, cx - w / 2, y - 6, w, h, 0.75f * a, 0x1C2030, 0x10131C);
		g.fill(cx - w / 2 + 1, y - 6, cx + w / 2 - 1, y - 5, alpha(Catches.titleColor, a));
		g.pose().pushMatrix();
		g.pose().translate(cx, y);
		g.pose().scale(2.5f, 2.5f);
		g.centeredText(font, t, 0, 0, alpha(Catches.titleColor, a));
		g.pose().popMatrix();
		g.centeredText(font, sub, cx, y + 26, alpha(0xE8EAF0, a));
	}

	/** Everything that should be up right now. */
	private static void collect(Config c) {
		showing.clear();
		if (c.flips.enabled) {
			List<Stonks.Line> lines = flipLines(false);
			if (!lines.isEmpty()) showing.add(new Showing(c.flips, lines));
		}
		if (c.stonks.enabled && Stonks.active()) showing.add(new Showing(c.stonks, Stonks.hudLines(false)));
		if (c.zealotBox.enabled && Zealots.visible()) showing.add(new Showing(c.zealotBox, Zealots.hudLines(false)));
		if (c.gambleBox.enabled && Gamble.visible()) showing.add(new Showing(c.gambleBox, Gamble.hudLines(false)));
		if (c.skillBox.enabled && Skills.visible()) showing.add(new Showing(c.skillBox, Skills.hudLines(false)));
		if (c.timerBox.enabled && Timers.visible()) showing.add(new Showing(c.timerBox, Timers.hudLines(false)));
		if (c.profitBox.enabled && Profit.visible()) showing.add(new Showing(c.profitBox, Profit.hudLines(false)));
		if (c.chestBox.enabled && Chests.visible()) showing.add(new Showing(c.chestBox, Chests.hudLines(false)));
		if (SlayerTracker.visible()) showing.add(new Showing(c.slayerBox, SlayerTracker.hudLines(false)));
		if (Dungeons.visible()) showing.add(new Showing(c.dungeonBox, Dungeons.hudLines(false)));
		if (Goldor.visible()) showing.add(new Showing(c.goldorBox, Goldor.hudLines(false)));
		if (Waypoints.visible()) showing.add(new Showing(c.wpBox, Waypoints.hudLines(false)));
		if (Pets.visible()) showing.add(new Showing(c.petBox, Pets.hudLines(false)));
		if (Routes.visible()) showing.add(new Showing(c.routeBox, Routes.hudLines(false)));
		if (Goals.visible()) showing.add(new Showing(c.goalBox, Goals.hudLines(false)));
		if (CoinLog.visible()) showing.add(new Showing(c.coinBox, CoinLog.hudLines(false)));
		if (Diana.visible()) showing.add(new Showing(c.dianaBox, Diana.hudLines(false)));
		if (Kuudra.visible()) showing.add(new Showing(c.kuudraBox, Kuudra.hudLines(false)));
		if (BazaarWatch.visible()) showing.add(new Showing(c.bzBox, BazaarWatch.hudLines(false)));
		if (InvWatch.visible()) showing.add(new Showing(c.invBox, InvWatch.hudLines(false)));
	}

	/** A box that's up right now. */
	record Showing(Config.Box box, List<Stonks.Line> lines) {
	}

	private static final List<Showing> showing = new ArrayList<>();
	private static List<int[]> at = List.of();
	private static long builtAt;
	private static int builtW, builtH;

	/**
	 * Where each box goes. With stacking on, a box that would cover one above it slides down until it's clear (or up, if
	 * there's no room below), so two that happen to be up together stay readable without moving either by hand.
	 */
	static List<int[]> place(Font font, List<Showing> boxes, int w, int h, boolean stack) {
		List<int[]> at = new ArrayList<>();
		for (Showing s : boxes) at.add(bounds(font, s.box(), s.lines(), w, h));
		if (!stack) return at;
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < at.size(); i++) order.add(i);
		order.sort(java.util.Comparator.comparingInt((Integer i) -> at.get(i)[1]).thenComparingInt(i -> i));
		List<int[]> done = new ArrayList<>();
		for (int i : order) {
			int[] b = at.get(i);
			int want = b[1], down = clear(b, done, h, 1), y = down;
			if (y < 0) y = clear(b, done, h, -1);
			b[1] = y < 0 ? want : y;   // nowhere free: leave it where you put it
			done.add(b);
		}
		return at;
	}

	/** The nearest height going down (1) or up (-1) where b touches none of the others, or -1. */
	private static int clear(int[] b, List<int[]> others, int h, int dir) {
		int y = b[1];
		for (int tries = 0; tries <= others.size(); tries++) {
			int[] hit = null;
			for (int[] o : others) if (b[0] < o[0] + o[2] + 2 && o[0] < b[0] + b[2] + 2 && y < o[1] + o[3] + 3 && o[1] < y + b[3] + 3) hit = o;
			if (hit == null) return y;
			y = dir > 0 ? hit[1] + hit[3] + 3 : hit[1] - b[3] - 3;
			if (y < 0 || y + b[3] > h) return -1;
		}
		return -1;
	}

	/** Big "REEL!" in the middle of the screen right after a bite (fades out). */
	static void drawFlash(GuiGraphicsExtractor g, Font font) {
		long left = Fishing.flashUntil - System.currentTimeMillis();
		if (left <= 0) return;
		float a = Math.min(1f, left / 400f);
		g.pose().pushMatrix();
		g.pose().translate(g.guiWidth() / 2f, g.guiHeight() / 2f - 30);
		g.pose().scale(3f, 3f);
		g.centeredText(font, "REEL!", 0, 0, alpha(0xFF5555, a));
		g.pose().popMatrix();
	}

	static List<Stonks.Line> flipLines(boolean preview) {
		List<Stonks.Line> out = new ArrayList<>();
		List<Flips.Shown> recent = Flips.forHud(3);
		if (recent.isEmpty() && !preview) return out;
		out.add(new Stonks.Line("New flips · press " + Flips.keyName().getString(), Stonks.GOLD));
		if (recent.isEmpty()) {
			out.add(new Stonks.Line("[Lvl 100] Blue Whale  +1.82M  20s", Stonks.WHITE));
			out.add(new Stonks.Line("Juju Shortbow  +3.33M  1m", Stonks.WHITE));
			return out;
		}
		long now = System.currentTimeMillis();
		for (Flips.Shown s : recent)
			out.add(new Stonks.Line(s.name() + "  " + (s.profit() > 0 ? "+" + Flips.coins(s.profit()) : "") + "  " + age(now - s.at()), Stonks.WHITE));
		return out;
	}

	private static String age(long ms) {
		long s = Math.max(0, ms / 1000);
		return s < 60 ? s + "s" : (s / 60) + "m";
	}

	/** Size of a box before scaling. The first line is the header. */
	static int[] size(Font font, List<Stonks.Line> lines) {
		int width = 70;
		for (int i = 0; i < lines.size(); i++) width = Math.max(width, font.width(lines.get(i).text()) + (i == 0 ? 8 : 0));
		int body = Math.max(0, lines.size() - 1);
		return new int[]{width + PAD * 2, PAD + HEAD + (body > 0 ? 3 + body * LINE : 0) + PAD - 2};
	}

	/** Where a box sits on screen after scaling: x, y, width, height. Kept fully on screen. */
	static int[] bounds(Font font, Config.Box box, List<Stonks.Line> lines, int screenW, int screenH) {
		int[] s = size(font, lines);
		int bw = Math.round(s[0] * box.scale), bh = Math.round(s[1] * box.scale);
		int x = (int) Math.round(box.x * screenW), y = (int) Math.round(box.y * screenH);
		x = Math.max(0, Math.min(x, screenW - bw));
		y = Math.max(0, Math.min(y, screenH - bh));
		return new int[]{x, y, bw, bh};
	}

	/** A panel with a 1px cut on each corner, a soft shadow and a slight top-to-bottom gradient. */
	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity, int top, int bottom) {
		int sh = alpha(0x000000, 0.35f * opacity);
		g.fill(x + 2, y + h, x + w + 1, y + h + 2, sh);
		g.fill(x + w, y + 2, x + w + 2, y + h, sh);
		int t = alpha(top, opacity), b = alpha(bottom, opacity);
		g.fill(x + 1, y, x + w - 1, y + 1, t);
		g.fillGradient(x, y + 1, x + w, y + h - 1, t, b);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, b);
	}

	static int[] draw(GuiGraphicsExtractor g, Font font, Config.Box box, List<Stonks.Line> lines, int screenW, int screenH, boolean editing, boolean hovered) {
		return draw(g, font, box, lines, screenW, screenH, editing, hovered, bounds(font, box, lines, screenW, screenH));
	}

	private static int[] draw(GuiGraphicsExtractor g, Font font, Config.Box box, List<Stonks.Line> lines, int screenW, int screenH, boolean editing, boolean hovered, int[] b) {
		int[] s = size(font, lines);
		Config c = Config.get();
		boolean off = editing && !box.enabled;
		float op = off ? 0.35f : c.hudOpacity;
		int acc = off ? 0xFF777777 : accent();
		g.pose().pushMatrix();
		g.pose().translate(b[0], b[1]);
		g.pose().scale(box.scale, box.scale);
		panel(g, 0, 0, s[0], s[1], op, 0x1C2030, 0x10131C);
		// accent bar on top, header text, thin divider
		g.fill(1, 0, s[0] - 1, 1, acc);
		if (!lines.isEmpty()) {
			g.fill(PAD, PAD + 2, PAD + 3, PAD + 5, acc);
			g.text(font, lines.get(0).text(), PAD + 7, PAD, acc);
			if (lines.size() > 1) g.fill(PAD, PAD + HEAD - 2, s[0] - PAD, PAD + HEAD - 1, alpha(acc, 0.3f));
		}
		for (int i = 1; i < lines.size(); i++) {
			Stonks.Line l = lines.get(i);
			g.text(font, l.text(), PAD, PAD + HEAD + 1 + (i - 1) * LINE, off ? 0xFF777777 : l.color());
		}
		if (editing && hovered) g.outline(0, 0, s[0], s[1], alpha(acc, 0.9f));
		g.pose().popMatrix();
		return b;
	}
}
