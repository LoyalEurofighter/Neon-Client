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
            double nx = scaleComponent(incoming.x, horizontal.get());
            double ny = scaleComponent(incoming.y, vertical.get());
            double nz = scaleComponent(incoming.z, horizontal.get());
            mc.execute(() -> {
                if (mc.player != null) {
                    mc.player.setVelocity(nx, ny, nz);
                }
            });
        }
    }

    public static double scaleComponent(double component, double percent) {
        double clamped = Math.max(0.0, Math.min(100.0, percent));
        return component * (clamped / 100.0);
    }

    @Override
    public String getHudSuffix() {
        return horizontal.getInt() + "% " + vertical.getInt() + "%";
    }
}
