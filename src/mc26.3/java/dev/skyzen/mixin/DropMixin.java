package dev.skyzen.mixin;

import dev.skyzen.DropGuard;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drop guard: the drop key goes through here with the item still in your hand. (26.3 moved it from LocalPlayer.) */
@Mixin(MultiPlayerGameMode.class)
public abstract class DropMixin {
	@Inject(method = "dropItem(Lnet/minecraft/client/player/LocalPlayer;Z)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$dropGuard(LocalPlayer player, boolean all, CallbackInfo ci) {
		if (!DropGuard.allowHandDrop(player.getMainHandItem(), all)) ci.cancel();
	}
}
