package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.PacketEvent;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientConnection.class)
public abstract class ClientConnectionMixin {
    @Inject(
            method = "send(Lnet/minecraft/network/packet/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void neon$onPacketSend(Packet<?> packet, @Nullable ChannelFutureListener callbacks, boolean flush, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null) {
            return;
        }
        PacketEvent.Send event = client.getEventBus().post(new PacketEvent.Send(packet));
        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static <T extends PacketListener> void neon$onPacketReceive(Packet<T> packet, PacketListener listener, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null) {
            return;
        }
        PacketEvent.Receive event = client.getEventBus().post(new PacketEvent.Receive(packet));
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
