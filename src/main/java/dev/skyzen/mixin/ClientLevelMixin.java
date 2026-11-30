package dev.skyzen.mixin;

import dev.skyzen.Fishing;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sounds the server plays go through ClientLevel.playSound. Skyzen watches them while you fish to learn
 * Hypixel's bite sound, and mutes it if you turned that on. require = 0: if this ever stops matching,
 * the game still starts and only the muting is off.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@Inject(method = "playSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZJ)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void skyzen$onServerSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distanceDelay, long seed, CallbackInfo ci) {
		if (Fishing.onLevelSound(x, y, z, sound, pitch)) ci.cancel();
	}
}
