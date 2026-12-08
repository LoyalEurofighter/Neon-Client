package com.neonclient.module.impl.combat;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RotationUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

/**
 * Combat module: smoothly rotates camera toward the closest target within FOV and range.
 */
public class AimAssistModule extends Module {
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum target distance", 4.5, 2.0, 7.0, 0.25)
    );
    private final NumberSetting fov = addSetting(
            new NumberSetting("FOV", "Maximum angle from crosshair in degrees", 60.0, 10.0, 180.0, 5.0)
    );
    private final NumberSetting speed = addSetting(
            new NumberSetting("Speed", "Max rotation step per tick (degrees)", 6.0, 1.0, 25.0, 0.5)
    );
    private final BooleanSetting players = addSetting(new BooleanSetting("Players", "Assist on players", true));
    private final BooleanSetting hostiles = addSetting(new BooleanSetting("Hostiles", "Assist on hostile mobs", false));
    private final BooleanSetting ignoreFriends = addSetting(new BooleanSetting("IgnoreFriends", "Skip friends", true));

    public AimAssistModule() {
        super("AimAssist", "Smoothly guides crosshair toward nearby targets within FOV", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        double maxDistSq = range.get() * range.get();
        float maxFov = fov.getFloat();

        LivingEntity best = null;
        float bestAngle = maxFov;
        RotationUtils.Rotation bestRot = null;

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive() || living.isSpectator()) {
                continue;
            }
            if (friends != null && !friends.matchesFilter(entity, players.get(), hostiles.get(), false, ignoreFriends.get())) {
                continue;
            }
            if (mc.player.squaredDistanceTo(living) > maxDistSq) {
                continue;
            }
            RotationUtils.Rotation rot = RotationUtils.getRotationTo(
                    mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                    living.getX(), living.getY() + living.getHeight() * 0.65, living.getZ()
            );
            float yawDiff = Math.abs(RotationUtils.angleDifference(mc.player.getYaw(), rot.yaw()));
            if (yawDiff < bestAngle) {
                bestAngle = yawDiff;
                best = living;
                bestRot = rot;
            }
        }

        if (best != null && bestRot != null) {
            float step = speed.getFloat();
            mc.player.setYaw(RotationUtils.smoothAngle(mc.player.getYaw(), bestRot.yaw(), step));
            float newPitch = RotationUtils.smoothAngle(mc.player.getPitch(), bestRot.pitch(), step * 0.7f);
            mc.player.setPitch(RotationUtils.clampPitch(newPitch));
        }
    }
}
