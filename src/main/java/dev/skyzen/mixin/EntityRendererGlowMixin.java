package dev.skyzen.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.skyzen.Slayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Colours the glowing outline of the mob Skyzen points out (otherwise it would be white). Same spot RenderChest uses
 * to recolour glowing mobs. require = 0: if this stops matching, the outline is just white.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererGlowMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
	private void skyzen$glowColour(CallbackInfo ci, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) EntityRenderState state) {
		int colour = Slayer.glowColour(entity);
		if (colour != 0) state.outlineColor = ARGB.opaque(colour);
	}
}
