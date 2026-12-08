package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.PacketUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * Combat module: sends a small ground-offset packet pair before entity interaction
 * when standing on the ground to test server-side critical-hit validation.
 */
public class CriticalsModule extends Module {
    public CriticalsModule() {
        super("Criticals", "Sends micro-hop packets on entity attack when grounded", Category.COMBAT);
    }

    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (!(event.getPacket() instanceof PlayerInteractEntityC2SPacket)) {
            return;
        }
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || !mc.player.isOnGround() || mc.player.isTouchingWater() || mc.player.isInLava()) {
            return;
        }
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        boolean horiz = mc.player.horizontalCollision;

        PacketUtils.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + 0.0625, z, false, horiz));
        PacketUtils.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, horiz));
    }
}
