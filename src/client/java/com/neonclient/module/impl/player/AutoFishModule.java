package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Anticheat-Lab / High-Risk: automatic fishing with randomized reel/recast delay bounds,
 * rod durability guard, and {@code currentScreen == null} safety guard.
 */
public class AutoFishModule extends Module {
    private final NumberSetting minDelayMs = addSetting(
            new NumberSetting("MinDelayMs", "Minimum randomized reel/recast delay (ms)", 180.0, 50.0, 1000.0, 10.0)
    );
    private final NumberSetting maxDelayMs = addSetting(
            new NumberSetting("MaxDelayMs", "Maximum randomized reel/recast delay (ms)", 420.0, 100.0, 1500.0, 10.0)
    );
    private final NumberSetting minDurability = addSetting(
            new NumberSetting("MinDurability", "Stop fishing when rod remaining durability falls below this", 5.0, 0.0, 64.0, 1.0)
    );

    private long nextActionAtMs;
    private boolean pendingRecast;

    public AutoFishModule() {
        super("AutoFish", "Reels and recasts fishing rod with randomized delays & durability guard", Category.PLAYER);
    }

    @Override
    protected void onDisable() {
        nextActionAtMs = 0L;
        pendingRecast = false;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.interactionManager == null || mc.currentScreen != null) {
            return;
        }
        ItemStack main = mc.player.getMainHandStack();
        if (!main.isOf(Items.FISHING_ROD)) {
            return;
        }
        if (main.isDamageable()) {
            int rem = main.getMaxDamage() - main.getDamage();
            if (rem <= minDurability.getInt()) {
                return;
            }
        }

        long now = System.currentTimeMillis();
        if (now < nextActionAtMs) {
            return;
        }

        FishingBobberEntity bobber = mc.player.fishHook;
        if (pendingRecast && bobber == null) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            mc.player.swingHand(Hand.MAIN_HAND);
            pendingRecast = false;
            nextActionAtMs = now + randomDelayMs();
            return;
        }

        if (bobber != null && bobber.isTouchingWater()) {
            double vy = bobber.getVelocity().y;
            double horiz = Math.hypot(bobber.getVelocity().x, bobber.getVelocity().z);
            if (vy < -0.05 && horiz < 0.02) {
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                pendingRecast = true;
                nextActionAtMs = now + randomDelayMs();
            }
        }
    }

    private long randomDelayMs() {
        long min = minDelayMs.getInt();
        long max = Math.max(min, maxDelayMs.getInt());
        return min == max ? min : ThreadLocalRandom.current().nextLong(min, max + 1);
    }
}
