package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.PacketUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * Tier 2 Player module (bridge to Movement): sends an on-ground packet when falling
 * past the configured threshold, guarding against ladders, water, gliding, and creative mode.
 */
public class NoFallModule extends Module {
    private final NumberSetting minFallDistance = addSetting(
            new NumberSetting("MinFall", "Minimum fall distance in blocks before triggering", 2.5, 1.5, 10.0, 0.5)
    );

    public NoFallModule() {
        super("NoFall", "Sends ground-state packet on falls (great for anticheat NoFall testing)", Category.PLAYER);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        ClientPlayerEntity player = mc.player;
        if (player.getAbilities().creativeMode
                || player.isSpectator()
                || player.isClimbing()
                || player.isTouchingWater()
                || player.isGliding()
                || player.isOnGround()) {
            return;
        }

        if (player.fallDistance >= minFallDistance.getFloat()) {
            PacketUtils.send(new PlayerMoveC2SPacket.OnGroundOnly(true, player.horizontalCollision));
        }
    }
}
