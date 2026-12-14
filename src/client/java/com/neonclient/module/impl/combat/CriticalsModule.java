package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.EnumSetting;
import com.neonclient.util.PacketUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

/**
 * Combat module: supports Packet (ground-offset packet pair) and MiniJump
 * (subtle client velocity hop) critical-hit modes for anticheat lab benchmarking.
 */
public class CriticalsModule extends Module {
    public enum Mode {
        PACKET("Packet"),
        MINI_JUMP("MiniJump");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final EnumSetting<Mode> mode = addSetting(
            new EnumSetting<>("Mode", "Critical trigger method (Packet offset vs client MiniJump)", Mode.PACKET)
    );

    public CriticalsModule() {
        super("Criticals", "Triggers critical hits via Packet offset or MiniJump when grounded", Category.COMBAT);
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
        if (mode.get() == Mode.MINI_JUMP) {
            Vec3d vel = mc.player.getVelocity();
            mc.player.setVelocity(vel.x, 0.12, vel.z);
            return;
        }

        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        boolean horiz = mc.player.horizontalCollision;

        PacketUtils.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + 0.0625, z, false, horiz));
        PacketUtils.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, horiz));
    }

    @Override
    public String getHudSuffix() {
        return mode.get().toString();
    }
}
