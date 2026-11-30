package dev.skyzen.mixin;

import dev.skyzen.Routes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skyzen's route markers (invisible shulkers and name-tag armor stands that only exist on your screen) can't be aimed
 * at or pushed, so your crosshair, clicks and etherwarps go straight through them to the block. Armor stands ask
 * LivingEntity too (super.isPickable()), so this covers both.
 */
@Mixin(LivingEntity.class)
public abstract class MarkerLivingMixin {
	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$notPickable(CallbackInfoReturnable<Boolean> cir) {
		if (Routes.isMarker(((Entity) (Object) this).getId())) cir.setReturnValue(false);
	}

	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$notPushable(CallbackInfoReturnable<Boolean> cir) {
		if (Routes.isMarker(((Entity) (Object) this).getId())) cir.setReturnValue(false);
	}
}
