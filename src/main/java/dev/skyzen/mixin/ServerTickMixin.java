package dev.skyzen.mixin;

import dev.skyzen.Ticks;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts server ticks: Hypixel sends a ping packet every tick. Only looks at the packet, never changes or cancels it.
 * require = 0: if this ever stops matching, boss timers just count the game's own ticks instead.
 */
@Mixin(Connection.class)
public abstract class ServerTickMixin {
	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), require = 0)
	private void skyzen$serverTick(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (packet instanceof ClientboundPingPacket ping && ping.getId() != 0) Ticks.onServerTick();
	}
}
