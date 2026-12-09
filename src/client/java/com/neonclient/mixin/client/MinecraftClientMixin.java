package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.event.events.DisconnectEvent;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.impl.render.EspModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    @Nullable
    public ClientPlayerEntity player;

    @Shadow
    @Nullable
    public ClientWorld world;

    @Inject(method = "tick", at = @At("HEAD"))
    private void neon$onTickPre(CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null && this.player != null && this.world != null) {
            client.getEventBus().post(InGameTickEvent.Pre.INSTANCE);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void neon$onTickPost(CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null && this.player != null && this.world != null) {
            client.getEventBus().post(InGameTickEvent.Post.INSTANCE);
        }
    }

    @Inject(method = "joinWorld", at = @At("TAIL"))
    private void neon$onJoinWorld(ClientWorld world, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            client.getEventBus().post(new WorldChangeEvent(world));
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;ZZ)V", at = @At("HEAD"))
    private void neon$onDisconnect(Screen disconnectionScreen, boolean transferring, boolean bl, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            client.getEventBus().post(DisconnectEvent.INSTANCE);
        }
    }

    @ModifyReturnValue(method = "hasOutline", at = @At("RETURN"))
    private boolean neon$hasOutline(boolean original, Entity entity) {
        if (original) {
            return true;
        }
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            EspModule esp = client.getModuleManager().get(EspModule.class);
            if (esp != null && esp.shouldOutline(entity)) {
                return true;
            }
        }
        return false;
    }

    @ModifyReturnValue(method = "getWindowTitle", at = @At("RETURN"))
    private String neon$windowTitle(String original) {
        return "Minecraft: Neon Client Edition";
    }
}
