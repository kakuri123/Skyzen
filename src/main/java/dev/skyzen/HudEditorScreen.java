package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * /sz hud: where the boxes go. Not every box is up at once, so the bar at the bottom picks a situation (slayer, Diana,
 * Kuudra...) and shows just what you'd have on screen then. Boxes snap to the screen's edges and to each other, with a
 * line showing what they lined up with, and "Tidy up" arranges the lot.
 */
public class HudEditorScreen extends Screen {
	private static final int MARGIN = 4, SNAP = 5, BAR = 40;
	private static String lastWhen = Hud.ANY;

	/** A button in the bar, for clicks. */
	private record Hit(int x, int y, int w, int h, Runnable go) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private String when = lastWhen;
	private boolean showOff;
	private Config.Box dragging, picked;
	private double grabX, grabY;
	/** Lines a dragged box has snapped to: x, or -1; y, or -1. */
	private int lineX = -1, lineY = -1;
	private long tidiedAt;

	public HudEditorScreen() {
		this(null);
	}

	/** parent: the screen to go back to when this closes (the settings screen), or null. */
	public HudEditorScreen(Screen parent) {
		super(Component.literal("Skyzen HUD"));
		this.parent = parent;
	}

	/** The boxes on show: the any-time ones and this situation's, without the ones you've hidden (unless asked). */
	List<Hud.Element> shown() {
		List<Hud.Element> out = new ArrayList<>();
		for (Hud.Element e : Hud.elements()) if ((e.when().equals(Hud.ANY) || e.when().equals(when)) && (showOff || e.box().get().enabled)) out.add(e);
		return out;
	}

	private int[] bounds(Hud.Element e) {
		return Hud.bounds(font, e.box().get(), e.preview().get(), width, height);
	}

	private Hud.Element of(Config.Box box) {
		for (Hud.Element e : Hud.elements()) if (e.box().get() == box) return e;
		return null;
	}

	/** The top-most box under the mouse (boxes drawn later are on top). */
	private Hud.Element at(double mx, double my) {
		if (my >= height - BAR) return null;
		List<Hud.Element> els = shown();
		for (int i = els.size() - 1; i >= 0; i--) {
			int[] b = bounds(els.get(i));
			if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return els.get(i);
		}
		return null;
	}

	// ---------- drawing ----------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		int acc = Hud.accent();
		hits.clear();
		// a faint grid, brighter down the middle
		for (int x = width / 2 % 40; x < width; x += 40) g.fill(x, 0, x + 1, height - BAR, x == width / 2 ? 0x28FFFFFF : 0x0CFFFFFF);
		for (int y = height / 2 % 40; y < height - BAR; y += 40) g.fill(0, y, width, y + 1, y == height / 2 ? 0x28FFFFFF : 0x0CFFFFFF);
		Hud.Element hover = dragging != null ? of(dragging) : at(mouseX, mouseY);
		for (Hud.Element e : shown()) Hud.draw(g, font, e.box().get(), e.preview().get(), width, height, true, hover == e || picked == e.box().get());
		if (dragging != null) {
			if (lineX >= 0) g.fill(lineX, 0, lineX + 1, height - BAR, acc);
			if (lineY >= 0) g.fill(0, lineY, width, lineY + 1, acc);
		}
		if (hover != null) tag(g, hover, acc);
		bar(g, mouseX, mouseY, acc);
	}

	/** The box's name and size, just above it (or below, at the top of the screen). */
	private void tag(GuiGraphicsExtractor g, Hud.Element e, int acc) {
		int[] b = bounds(e);
		String s = e.name() + "  " + Math.round(e.box().get().scale * 100) + "%" + (e.box().get().enabled ? "" : "  hidden");
		int w = font.width(s) + 10, x = Math.max(2, Math.min(b[0], width - w - 2)), y = b[1] >= 16 ? b[1] - 15 : b[1] + b[3] + 3;
		g.nextStratum();
		g.fill(x, y, x + w, y + 13, 0xF01A1628);
		g.fill(x, y + 12, x + w, y + 13, acc);
		g.text(font, s, x + 5, y + 2, 0xFFEDEAF6);
	}

	private void bar(GuiGraphicsExtractor g, int mx, int my, int acc) {
		int top = height - BAR;
		g.nextStratum();
		g.fillGradient(0, top, width, height, 0xF61C1730, 0xF60C0A14);
		g.fill(0, top, width, top + 1, acc);
		int x = 8, y = top + 6;
		for (String w : Hud.WHEN) {
			boolean on = w.equals(when);
			int bw = font.width(w) + 12;
			boolean over = mx >= x && mx < x + bw && my >= y && my < y + 14;
			g.fill(x, y, x + bw, y + 14, on ? Hud.alpha(acc, 0.28f) : over ? 0x30FFFFFF : 0x16FFFFFF);
			if (on) g.fill(x, y + 13, x + bw, y + 14, acc);
			g.text(font, w, x + 6, y + 3, on ? 0xFFFFFFFF : over ? 0xFFEDEAF6 : 0xFF9D97B0);
			hits.add(new Hit(x, y, bw, 14, () -> {
				when = lastWhen = w;
				picked = null;
			}));
			x += bw + 3;
		}
		String[] names = {"Done", "Reset", "Tidy up", showOff ? "Hide hidden" : "Show hidden", Config.get().hudStack ? "Keep apart: on" : "Keep apart: off"};
		Runnable[] go = {this::onClose, this::reset, this::tidy, () -> showOff = !showOff, () -> Config.get().hudStack = !Config.get().hudStack};
		int rx = width - 8, ry = top + 23;
		for (int i = 0; i < names.length; i++) {
			int bw = font.width(names[i]) + 12;
			rx -= bw;
			boolean over = mx >= rx && mx < rx + bw && my >= ry && my < ry + 13, main = i == 0;
			g.fill(rx, ry, rx + bw, ry + 13, main ? over ? 0xFFFFFFFF : acc : over ? 0xFF4A4463 : 0xFF2E2942);
			g.text(font, names[i], rx + 6, ry + 3, main ? 0xFF14101F : 0xFFEDEAF6, !main);
			hits.add(new Hit(rx, ry, bw, 13, go[i]));
			rx -= 4;
		}
		String help = System.currentTimeMillis() - tidiedAt < 2500 ? "Tidied. Drag anything you'd rather have elsewhere." : "Drag to move · scroll to resize · right-click to hide · arrows to nudge · Shift: no snapping";
		if (font.width(help) > rx - 12) help = "Drag · scroll: size · right-click: hide";
		if (font.width(help) < rx - 8) g.text(font, help, 8, ry + 3, 0xFF9D97B0);
	}

	// ---------- tidying ----------

	/** Every box back on at its normal size, neatly laid out. */
	private void reset() {
		Config.resetHud();
		tidy();
	}

	/**
	 * Any-time boxes go down the left side (then across the middle); this situation's boxes, and every other situation's,
	 * go down the right side. Situations share the right side, since only one is on at a time.
	 */
	void tidy() {
		// the right side: every situation's boxes, from the top
		int bottom = height - 60, right = width;   // clear of the hotbar and chat
		for (String w : Hud.WHEN) {
			if (w.equals(Hud.ANY)) continue;
			int y = MARGIN;
			for (Hud.Element e : Hud.elements()) {
				if (!e.when().equals(w) || !e.box().get().enabled) continue;
				int[] b = bounds(e);
				int at = Math.min(y, Math.max(MARGIN, height - BAR - b[3]));
				put(e.box().get(), width - b[2] - MARGIN, at);
				right = Math.min(right, width - b[2] - MARGIN);
				y = at + b[3] + MARGIN;
			}
		}
		// the rest from the left, a little smaller each go until they don't run into the right side
		List<Hud.Element> any = new ArrayList<>();
		for (Hud.Element e : Hud.elements()) if (e.when().equals(Hud.ANY) && e.box().get().enabled) any.add(e);
		any.sort(java.util.Comparator.comparingInt(e -> bounds(e)[1]));
		for (int go = 0; go < 6; go++) {
			if (columns(any, bottom) <= right) break;
			boolean smaller = false;
			for (Hud.Element e : any) {
				Config.Box box = e.box().get();
				if (box.scale > 0.6f) {
					box.scale = Math.round((box.scale - 0.1f) * 10) / 10f;
					smaller = true;
				}
			}
			if (!smaller) break;
		}
		tidiedAt = System.currentTimeMillis();
	}

	/** Puts boxes in columns from the left, and says how far right that got. */
	private int columns(List<Hud.Element> l, int bottom) {
		int x = MARGIN, y = MARGIN, widest = 0;
		for (Hud.Element e : l) {
			int[] b = bounds(e);
			if (y > MARGIN && y + b[3] > bottom) {   // full: start another column next to it
				x += widest + MARGIN;
				widest = 0;
				y = MARGIN;
			}
			put(e.box().get(), x, y);
			y += b[3] + MARGIN;
			widest = Math.max(widest, b[2]);
		}
		return x + widest + MARGIN;
	}

	private void put(Config.Box box, double x, double y) {
		box.x = x / Math.max(1, width);
		box.y = y / Math.max(1, height);
	}

	/** Moves v so the box's near edge, middle or far edge sits on the closest line within reach. {new v, line} (-1: none). */
	static int[] snap(int v, int size, List<Integer> lines) {
		int best = SNAP + 1, to = v, line = -1;
		for (int l : lines) {
			for (int edge : new int[]{0, size / 2, size}) {
				int d = Math.abs(v + edge - l);
				if (d < best) {
					best = d;
					to = l - edge;
					line = l;
				}
			}
		}
		return new int[]{to, line};
	}

	// ---------- input ----------

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		for (Hit h : List.copyOf(hits)) {
			if (h.contains(click.x(), click.y())) {
				h.go().run();
				return true;
			}
		}
		Hud.Element e = at(click.x(), click.y());
		picked = e == null ? null : e.box().get();
		if (e != null && click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int[] b = bounds(e);
			dragging = e.box().get();
			grabX = click.x() - b[0];
			grabY = click.y() - b[1];
			return true;
		}
		if (e != null && click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			e.box().get().enabled = !e.box().get().enabled;
			if (!e.box().get().enabled) showOff = true;   // so it can be brought back with another click
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		Hud.Element e = dragging == null ? null : of(dragging);
		if (e == null) return super.mouseDragged(click, offsetX, offsetY);
		int[] b = bounds(e);
		int x = (int) Math.round(click.x() - grabX), y = (int) Math.round(click.y() - grabY);
		lineX = lineY = -1;
		if (!click.hasShiftDown()) {
			List<Integer> xs = new ArrayList<>(List.of(MARGIN, width / 2, width - MARGIN)), ys = new ArrayList<>(List.of(MARGIN, height / 2, height - MARGIN));
			for (Hud.Element o : shown()) {
				if (o == e || o.box().get() == dragging) continue;
				int[] q = bounds(o);
				xs.add(q[0]);
				xs.add(q[0] + q[2]);
				ys.add(q[1]);
				ys.add(q[1] + q[3]);
				ys.add(q[1] + q[3] + MARGIN);
				ys.add(q[1] - MARGIN);
			}
			int[] sx = snap(x, b[2], xs), sy = snap(y, b[3], ys);
			x = sx[0];
			lineX = sx[1];
			y = sy[0];
			lineY = sy[1];
		}
		put(dragging, Math.max(0, Math.min(x, width - b[2])), Math.max(0, Math.min(y, height - b[3])));
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if (dragging != null) {
			dragging = null;
			lineX = lineY = -1;
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		Hud.Element e = at(mouseX, mouseY);
		if (e != null && verticalAmount != 0) {
			Config.Box box = e.box().get();
			box.scale = Math.max(0.5f, Math.min(2.5f, box.scale + (verticalAmount > 0 ? 0.1f : -0.1f)));
			box.scale = Math.round(box.scale * 10) / 10f;
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		int dx = input.key() == InputConstants.KEY_LEFT ? -1 : input.key() == InputConstants.KEY_RIGHT ? 1 : 0;
		int dy = input.key() == InputConstants.KEY_UP ? -1 : input.key() == InputConstants.KEY_DOWN ? 1 : 0;
		if (picked != null && (dx != 0 || dy != 0)) {
			Hud.Element e = of(picked);
			if (e != null) {
				int[] b = bounds(e);
				int by = input.hasShiftDown() ? 10 : 1;
				put(picked, Math.max(0, Math.min(b[0] + dx * by, width - b[2])), Math.max(0, Math.min(b[1] + dy * by, height - b[3])));
			}
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Config.save();
		if (parent != null) minecraft.gui.setScreen(parent);
		else super.onClose();
	}
}
