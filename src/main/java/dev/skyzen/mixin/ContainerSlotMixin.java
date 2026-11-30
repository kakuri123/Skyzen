package dev.skyzen.mixin;

import dev.skyzen.SlotMarks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws Skyzen's slot colours (missing enrichment, NPC pays more, best shop buy) behind each item. Only draws. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerSlotMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"), require = 0)
	private void skyzen$slotColour(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		SlotMarks.draw(graphics, slot);
	}
}
