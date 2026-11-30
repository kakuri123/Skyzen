package dev.skyzen.mixin;

import dev.skyzen.Recorder;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets /sz record save the big text shown in the middle of the screen. Only reads. require = 0. */
@Mixin(Hud.class)
public abstract class HudTitleMixin {
	@Inject(method = "setTitle", at = @At("HEAD"), require = 0)
	private void skyzen$title(Component title, CallbackInfo ci) {
		Recorder.onTitle("TITLE", title);
	}

	@Inject(method = "setSubtitle", at = @At("HEAD"), require = 0)
	private void skyzen$subtitle(Component subtitle, CallbackInfo ci) {
		Recorder.onTitle("SUBTITLE", subtitle);
	}
}
