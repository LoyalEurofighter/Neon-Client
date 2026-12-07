package com.neonclient.module.impl.combat;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.PacketUtils;
import com.neonclient.util.RotationUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;

/**
 * Tier 4 Combat module: targets nearby entities using {@link FriendManager} filters,
 * 1.9+ attack cooldown pacing, and silent server-side rotation packets via {@link RotationUtils}.
 */
public class KillAuraModule extends Module {
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum target distance in blocks", 3.5, 1.5, 6.0, 0.1)
    );
    private final BooleanSetting players = addSetting(
            new BooleanSetting("Players", "Target players", true)
    );
    private final BooleanSetting hostiles = addSetting(
            new BooleanSetting("Hostiles", "Target hostile mobs", true)
    );
    private final BooleanSetting passives = addSetting(
            new BooleanSetting("Passives", "Target passive mobs", false)
    );
    private final BooleanSetting ignoreFriends = addSetting(
            new BooleanSetting("IgnoreFriends", "Do not attack players in FriendManager", true)
    );
    private final BooleanSetting respectCooldown = addSetting(
            new BooleanSetting("Cooldown", "Wait for 1.9+ attack cooldown before swinging", true)
    );
    private final BooleanSetting silentRotate = addSetting(
            new BooleanSetting("SilentRotate", "Send server-side look packet without snapping client camera", true)
    );

    public KillAuraModule() {
        super("KillAura", "Automatically attacks filtered entities with cooldown pacing and silent rotations", Category.COMBAT);
        setAutoDisableOnDisconnect(true);
        setAutoDisableOnDeath(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        if (respectCooldown.get() && mc.player.getAttackCooldownProgress(0.5f) < 1.0f) {
            return;
        }

        LivingEntity target = findClosestTarget(mc);
        if (target == null) {
            return;
        }

        if (silentRotate.get()) {
            RotationUtils.Rotation rot = RotationUtils.getRotationTo(
                    mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                    target.getX(), target.getY() + target.getHeight() * 0.5, target.getZ()
            );
            PacketUtils.send(new PlayerMoveC2SPacket.LookAndOnGround(
                    rot.yaw(), rot.pitch(), mc.player.isOnGround(), mc.player.horizontalCollision
            ));
        }

        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private LivingEntity findClosestTarget(MinecraftClient mc) {
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        double maxDistSq = range.get() * range.get();

        LivingEntity best = null;
        double bestDistSq = maxDistSq;

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player) {
                continue;
            }
            if (!living.isAlive() || living.isSpectator()) {
                continue;
            }
            if (friends != null && !friends.matchesFilter(
                    entity, players.get(), hostiles.get(), passives.get(), ignoreFriends.get()
            )) {
                continue;
            }
            double distSq = mc.player.squaredDistanceTo(living);
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                best = living;
            }
        }
        return best;
    }

    @Override
    public String getHudSuffix() {
        return String.format("%.1f", range.get());
    }
}
