package com.neonclient.module.impl.combat;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Combat module: automatically attacks the entity under your crosshair when
 * 1.9+ attack cooldown is ready (with optional critical-hit timing).
 */
public class TriggerBotModule extends Module {
    private final BooleanSetting players = addSetting(new BooleanSetting("Players", "Attack players", true));
    private final BooleanSetting hostiles = addSetting(new BooleanSetting("Hostiles", "Attack hostile mobs", true));
    private final BooleanSetting passives = addSetting(new BooleanSetting("Passives", "Attack passive mobs", false));
    private final BooleanSetting ignoreFriends = addSetting(new BooleanSetting("IgnoreFriends", "Skip friends", true));
    private final BooleanSetting onlyCrit = addSetting(new BooleanSetting("OnlyCrit", "Wait until falling for a critical hit", false));

    public TriggerBotModule() {
        super("TriggerBot", "Automatically attacks the entity under your crosshair on cooldown", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.interactionManager == null || mc.currentScreen != null) {
            return;
        }
        if (mc.player.getAttackCooldownProgress(0.5f) < 1.0f) {
            return;
        }
        if (onlyCrit.get() && (mc.player.isOnGround() || mc.player.getVelocity().y >= 0.0)) {
            return;
        }
        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.ENTITY) {
            return;
        }

        Entity target = ((EntityHitResult) mc.crosshairTarget).getEntity();
        if (!(target instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) {
            return;
        }

        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        if (friends != null && !friends.matchesFilter(target, players.get(), hostiles.get(), passives.get(), ignoreFriends.get())) {
            return;
        }

        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(Hand.MAIN_HAND);
    }
}
