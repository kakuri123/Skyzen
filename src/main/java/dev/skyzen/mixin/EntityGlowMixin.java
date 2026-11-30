package dev.skyzen.mixin;

import dev.skyzen.Slayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the mob Skyzen wants to point out (the possessed Sven wolf) count as glowing, so Minecraft draws its own
 * glowing outline round it, seen through walls. Only on your screen; nothing is sent. require = 0: if this stops
 * matching after an update, the game still starts and there's just no glow.
 */
@Mixin(Entity.class)
public abstract class EntityGlowMixin {
	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$glow(CallbackInfoReturnable<Boolean> cir) {
		if (Slayer.glowColour((Entity) (Object) this) != 0) cir.setReturnValue(true);
	}
}
