package dev.skyzen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Scratching a nucleus card by hand: the geode in the middle of the screen, and the drill wherever your mouse is. Hold the
 * button and rub the crystals off. Space lets the drill do the rest, and closing it early (Esc) does too, at the side of
 * the screen, so a card is never lost.
 */
public class NucleusScreen extends Screen {
	private final long openedAt = System.currentTimeMillis();

	public NucleusScreen() {
		super(Component.literal("Skyzen geode"));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		float in = Math.min(1, (System.currentTimeMillis() - openedAt) / 260f);
		g.fillGradient(0, 0, width, height, DropCard.a(0xFF0E0820, 0.5f * in), DropCard.a(0xFF060312, 0.78f * in));
		NucleusCard.paint(g, font, width, height, true, mouseX, mouseY);
		String hint = NucleusCard.hint();
		g.nextStratum();
		if (!hint.isEmpty()) g.centeredText(font, hint, width / 2, height - 14, DropCard.a(0xFFF3E8FF, in));
		if (!NucleusCard.done()) {
			TrophyCard.left(g, font, "Space: let the drill do it", 6, height - 20, 0.75f, DropCard.a(0xFF8E88A6, in));
			TrophyCard.left(g, font, "Esc: put it to the side", 6, height - 11, 0.75f, DropCard.a(0xFF8E88A6, in));
		}
	}

	@Override
	public void tick() {
		if (!NucleusCard.busy()) super.onClose();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (NucleusCard.done()) onClose();
		else if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) NucleusCard.grinding = true;
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) NucleusCard.grinding = false;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_SPACE) {
			if (NucleusCard.done()) onClose();
			else NucleusCard.drillItself();
			return true;
		}
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** However it closes (Esc, a click, or Hypixel opening something else). */
	@Override
	public void removed() {
		NucleusCard.putAway();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
