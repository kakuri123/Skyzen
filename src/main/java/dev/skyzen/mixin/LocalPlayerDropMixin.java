package dev.skyzen.mixin;

import dev.skyzen.DropGuard;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drop guard: the first Q on a valuable item in your hand is held back (press again to drop it). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerDropMixin {
	@Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$dropGuard(boolean all, CallbackInfoReturnable<Boolean> cir) {
		if (!DropGuard.allowHandDrop(((LocalPlayer) (Object) this).getMainHandItem(), all)) cir.setReturnValue(false);
	}
}
