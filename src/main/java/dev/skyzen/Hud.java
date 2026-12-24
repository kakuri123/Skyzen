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

	/** A HUD box: its name, where it is, and the example lines shown while you move it. */
	record Element(String name, Supplier<Config.Box> box, Supplier<List<Stonks.Line>> preview) {
	}

	static List<Element> elements() {
		Config c = Config.get();
		return List.of(
				new Element("Flip alerts", () -> c.flips, () -> flipLines(true)),
				new Element("Stonks tracker", () -> c.stonks, () -> Stonks.hudLines(true)),
				new Element("Zealot tracker", () -> c.zealotBox, () -> Zealots.hudLines(true)),
				new Element("Gambling tracker", () -> c.gambleBox, () -> Gamble.hudLines(true)),
				new Element("Skill tracker", () -> c.skillBox, () -> Skills.hudLines(true)),
				new Element("Timers", () -> c.timerBox, () -> Timers.hudLines(true)),
				new Element("Profit", () -> c.profitBox, () -> Profit.hudLines(true)),
				new Element("Best chest", () -> c.chestBox, () -> Chests.hudLines(true)),
				new Element("Slayer", () -> c.slayerBox, () -> SlayerTracker.hudLines(true)),
				new Element("Dungeon splits", () -> c.dungeonBox, () -> Dungeons.hudLines(true)),
				new Element("F7 boss (Storm, P3)", () -> c.goldorBox, () -> Goldor.hudLines(true)),
				new Element("Waypoints", () -> c.wpBox, () -> Waypoints.hudLines(true)),
				new Element("Pet", () -> c.petBox, () -> Pets.hudLines(true)),
				new Element("Route", () -> c.routeBox, () -> Routes.hudLines(true)),
				new Element("Goal", () -> c.goalBox, () -> Goals.hudLines(true)),
				new Element("Coin log", () -> c.coinBox, () -> CoinLog.hudLines(true)),
				new Element("Kuudra", () -> c.kuudraBox, () -> Kuudra.hudLines(true)),
				new Element("Bazaar orders", () -> c.bzBox, () -> BazaarWatch.hudLines(true)),
				new Element("Inventory", () -> c.invBox, () -> InvWatch.hudLines(true)));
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
			if (c.flips.enabled) {
				List<Stonks.Line> lines = flipLines(false);
				if (!lines.isEmpty()) draw(g, mc.font, c.flips, lines, w, h, false, false);
			}
			if (c.stonks.enabled && Stonks.active()) draw(g, mc.font, c.stonks, Stonks.hudLines(false), w, h, false, false);
			if (c.zealotBox.enabled && Zealots.visible()) draw(g, mc.font, c.zealotBox, Zealots.hudLines(false), w, h, false, false);
			if (c.gambleBox.enabled && Gamble.visible()) draw(g, mc.font, c.gambleBox, Gamble.hudLines(false), w, h, false, false);
			if (c.skillBox.enabled && Skills.visible()) draw(g, mc.font, c.skillBox, Skills.hudLines(false), w, h, false, false);
			if (c.timerBox.enabled && Timers.visible()) draw(g, mc.font, c.timerBox, Timers.hudLines(false), w, h, false, false);
			if (c.profitBox.enabled && Profit.visible()) draw(g, mc.font, c.profitBox, Profit.hudLines(false), w, h, false, false);
			if (c.chestBox.enabled && Chests.visible()) draw(g, mc.font, c.chestBox, Chests.hudLines(false), w, h, false, false);
			if (SlayerTracker.visible()) draw(g, mc.font, c.slayerBox, SlayerTracker.hudLines(false), w, h, false, false);
			if (Dungeons.visible()) draw(g, mc.font, c.dungeonBox, Dungeons.hudLines(false), w, h, false, false);
			if (Goldor.visible()) draw(g, mc.font, c.goldorBox, Goldor.hudLines(false), w, h, false, false);
			if (Waypoints.visible()) draw(g, mc.font, c.wpBox, Waypoints.hudLines(false), w, h, false, false);
			if (Pets.visible()) draw(g, mc.font, c.petBox, Pets.hudLines(false), w, h, false, false);
			if (Routes.visible()) draw(g, mc.font, c.routeBox, Routes.hudLines(false), w, h, false, false);
			if (Goals.visible()) draw(g, mc.font, c.goalBox, Goals.hudLines(false), w, h, false, false);
			if (CoinLog.visible()) draw(g, mc.font, c.coinBox, CoinLog.hudLines(false), w, h, false, false);
			if (Kuudra.visible()) draw(g, mc.font, c.kuudraBox, Kuudra.hudLines(false), w, h, false, false);
			if (BazaarWatch.visible()) draw(g, mc.font, c.bzBox, BazaarWatch.hudLines(false), w, h, false, false);
			if (InvWatch.visible()) draw(g, mc.font, c.invBox, InvWatch.hudLines(false), w, h, false, false);
			Routes.drawCompass(g, mc.font);
			Notify.drawLowHealth(g);
		}
		drawFlash(g, mc.font);
		drawRare(g, mc.font);
		LootWheel.render(g, mc.font);
		SlotMachine.render(g, mc.font);
		DropCard.render(g, mc.font);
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
		int[] b = bounds(font, box, lines, screenW, screenH);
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
