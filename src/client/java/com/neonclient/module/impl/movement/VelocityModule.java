package com.neonclient.module.impl.movement;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.math.Vec3d;

/**
 * Movement module: scales or cancels incoming knockback velocity packets
 * (useful for benchmarking server-side GrimAC / anti-KB checks).
 */
public class VelocityModule extends Module {
    private final NumberSetting horizontal = addSetting(
            new NumberSetting("Horizontal", "Horizontal knockback percentage (0 = none, 100 = vanilla)", 0.0, 0.0, 100.0, 5.0)
    );
    private final NumberSetting vertical = addSetting(
            new NumberSetting("Vertical", "Vertical knockback percentage (0 = none, 100 = vanilla)", 0.0, 0.0, 100.0, 5.0)
    );

    public VelocityModule() {
        super("Velocity", "Scales or cancels incoming knockback velocity packets", Category.MOVEMENT);
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet)) {
            return;
        }
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || packet.getEntityId() != mc.player.getId()) {
            return;
        }

        double hScale = horizontal.get() / 100.0;
        double vScale = vertical.get() / 100.0;
        event.cancel();

        if (hScale > 0.0 || vScale > 0.0) {
            Vec3d incoming = packet.getVelocity();
            mc.execute(() -> {
                if (mc.player != null) {
                    mc.player.setVelocity(incoming.x * hScale, incoming.y * vScale, incoming.z * hScale);
                }
            });
        }
    }

    @Override
    public String getHudSuffix() {
        return horizontal.getInt() + "% " + vertical.getInt() + "%";
    }
}
