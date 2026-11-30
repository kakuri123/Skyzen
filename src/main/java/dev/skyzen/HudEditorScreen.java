package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * /sz hud: drag the boxes to move them, scroll over one to resize it, right-click to hide or show it,
 * R to put everything back. Saved when you close the screen.
 */
public class HudEditorScreen extends Screen {
	private Config.Box dragging;
	private double grabX, grabY;
	private final Screen parent;

	public HudEditorScreen() {
		this(null);
	}

	/** parent: the screen to go back to when this closes (the settings screen), or null. */
	public HudEditorScreen(Screen parent) {
		super(Component.literal("Skyzen HUD"));
		this.parent = parent;
	}

	private List<Stonks.Line> linesFor(Config.Box box) {
		for (Hud.Element e : Hud.elements()) if (e.box().get() == box) return e.preview().get();
		return List.of();
	}

	private String nameOf(Config.Box box) {
		for (Hud.Element e : Hud.elements()) if (e.box().get() == box) return e.name();
		return "";
	}

	/** The top-most box under the mouse (boxes drawn later are on top). */
	private Config.Box boxAt(double mx, double my) {
		List<Hud.Element> els = Hud.elements();
		for (int i = els.size() - 1; i >= 0; i--) {
			Config.Box box = els.get(i).box().get();
			int[] b = Hud.bounds(font, box, els.get(i).preview().get(), width, height);
			if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return box;
		}
		return null;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		Config.Box hover = dragging != null ? dragging : boxAt(mouseX, mouseY);
		for (Hud.Element e : Hud.elements()) Hud.draw(graphics, font, e.box().get(), e.preview().get(), width, height, true, hover == e.box().get());
		int y = 6;   // instructions along the top, out of the way of the boxes
		graphics.centeredText(font, "Drag a box to move it", width / 2, y, 0xFFFFFFFF);
		graphics.centeredText(font, "Scroll over it to resize · Right-click to hide or show it", width / 2, y + 12, 0xFFAAAAAA);
		graphics.centeredText(font, "R resets everything · Esc saves and closes", width / 2, y + 24, 0xFFAAAAAA);
		if (hover != null) {
			String info = nameOf(hover) + " · " + Math.round(hover.scale * 100) + "%" + (hover.enabled ? "" : " · hidden");
			graphics.centeredText(font, info, width / 2, y + 44, 0xFF55FFFF);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		Config.Box box = boxAt(click.x(), click.y());
		if (box != null && click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int[] b = Hud.bounds(font, box, linesFor(box), width, height);
			dragging = box;
			grabX = click.x() - b[0];
			grabY = click.y() - b[1];
			return true;
		}
		if (box != null && click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			box.enabled = !box.enabled;
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		if (dragging != null) {
			int[] b = Hud.bounds(font, dragging, linesFor(dragging), width, height);
			double x = Math.max(0, Math.min(click.x() - grabX, width - b[2]));
			double y = Math.max(0, Math.min(click.y() - grabY, height - b[3]));
			dragging.x = x / Math.max(1, width);
			dragging.y = y / Math.max(1, height);
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if (dragging != null) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		Config.Box box = boxAt(mouseX, mouseY);
		if (box != null && verticalAmount != 0) {
			box.scale = Math.max(0.5f, Math.min(2.5f, box.scale + (verticalAmount > 0 ? 0.1f : -0.1f)));
			box.scale = Math.round(box.scale * 10) / 10f;
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (input.key() == InputConstants.KEY_R) {
			Config.resetHud();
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
