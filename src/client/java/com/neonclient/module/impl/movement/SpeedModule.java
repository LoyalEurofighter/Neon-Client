package com.neonclient.module.impl.movement;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.PlayerUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;

/**
 * Tier 3 Movement module: horizontal movement boost with auto-jump and
 * server rubberband ({@link PlayerPositionLookS2CPacket}) cooldown detection.
 */
public class SpeedModule extends Module {
    private final NumberSetting speed = addSetting(
            new NumberSetting("Speed", "Target horizontal speed (blocks/tick)", 0.34, 0.22, 0.80, 0.02)
    );
    private final BooleanSetting autoJump = addSetting(
            new BooleanSetting("AutoJump", "Automatically jump when grounded and moving", true)
    );
    private final BooleanSetting pauseOnRubberband = addSetting(
            new BooleanSetting("RubberbandPause", "Briefly pause boost after a server setback packet", true)
    );

    private volatile int rubberbandCooldownTicks = 0;

    public SpeedModule() {
        super("Speed", "Strafe/hop speed boost with server rubberband detection", Category.MOVEMENT);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (pauseOnRubberband.get() && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            rubberbandCooldownTicks = 15;
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        if (rubberbandCooldownTicks > 0) {
            rubberbandCooldownTicks--;
            return;
        }

        ClientPlayerEntity player = mc.player;
        if (player.isSneaking()
                || player.isTouchingWater()
                || player.isInLava()
                || player.isClimbing()
                || player.getAbilities().flying
                || !PlayerUtils.isMoving(player)) {
            return;
        }

        if (autoJump.get() && player.isOnGround()) {
            player.jump();
        }

        float yawRad = (float) Math.toRadians(player.getYaw());
        double forward = player.forwardSpeed;
        double strafe = player.sidewaysSpeed;
        double len = Math.hypot(forward, strafe);
        if (len < 1e-4) {
            return;
        }
        forward /= len;
        strafe /= len;

        double targetSpeed = speed.get();
        double vx = (-Math.sin(yawRad) * forward + Math.cos(yawRad) * strafe) * targetSpeed;
        double vz = (Math.cos(yawRad) * forward + Math.sin(yawRad) * strafe) * targetSpeed;

        Vec3d vel = player.getVelocity();
        player.setVelocity(vx, vel.y, vz);
    }

    @Override
    protected void onDisconnect() {
        rubberbandCooldownTicks = 0;
    }

    @Override
    public String getHudSuffix() {
        return String.format("%.2f", speed.get());
    }
}
