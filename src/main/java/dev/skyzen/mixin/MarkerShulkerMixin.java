package dev.skyzen.mixin;

import dev.skyzen.Routes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shulkers are solid like a block; Skyzen's marker shulkers aren't, so you never bump into one. */
@Mixin(Shulker.class)
public abstract class MarkerShulkerMixin {
	@Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$notSolid(Entity other, CallbackInfoReturnable<Boolean> cir) {
		if (Routes.isMarker(((Entity) (Object) this).getId())) cir.setReturnValue(false);
	}
}
