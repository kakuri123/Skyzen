package dev.skyzen.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.skyzen.LootWheel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Leaves dragon loot on the ground (and the name tags over it) undrawn until you pick it up, so the loot wheel gets
 * to show you what you got. Only changes what your own screen draws. require = 0: if this stops matching, loot just
 * shows as normal.
 */
@Mixin(EntityRenderer.class)
public abstract class LootHideMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$hideLoot(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity) {
		if (LootWheel.hidden(entity)) cir.setReturnValue(false);
	}
}
