package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Misc module (#64): performs subtle, randomized anti-AFK inputs (micro-look jitter,
 * optional sneak tap, or jump) after the player has been stationary for a configurable interval.
 */
public class AntiAfkModule extends Module {
    private final NumberSetting minIntervalSec = addSetting(
            new NumberSetting("MinInterval", "Minimum seconds between anti-AFK actions", 30.0, 10.0, 180.0, 5.0)
    );
    private final NumberSetting maxIntervalSec = addSetting(
            new NumberSetting("MaxInterval", "Maximum seconds between anti-AFK actions", 60.0, 15.0, 300.0, 5.0)
    );
    private final BooleanSetting lookJitter = addSetting(
            new BooleanSetting("LookJitter", "Apply a subtle randomized yaw nudge", true)
    );
    private final BooleanSetting sneakTap = addSetting(
            new BooleanSetting("SneakTap", "Briefly tap sneak on each interval", true)
    );
    private final BooleanSetting jump = addSetting(
            new BooleanSetting("Jump", "Jump once when grounded on each interval", false)
    );

    private long nextActionMs = 0L;
    private int sneakReleaseTicks = 0;
    private double lastX = Double.NaN;
    private double lastZ = Double.NaN;

    public AntiAfkModule() {
        super("AntiAfk", "Performs subtle randomized micro-actions while idle", Category.MISC);
        setAutoDisableOnDisconnect(true);
    }

    @Override
    protected void onEnable() {
        scheduleNext(System.currentTimeMillis());
        sneakReleaseTicks = 0;
        lastX = Double.NaN;
        lastZ = Double.NaN;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }

        if (sneakReleaseTicks > 0) {
            sneakReleaseTicks--;
            if (sneakReleaseTicks == 0) {
                mc.options.sneakKey.setPressed(false);
            }
        }

        if (mc.currentScreen != null) {
            return;
        }

        long now = System.currentTimeMillis();
        double x = mc.player.getX();
        double z = mc.player.getZ();
        if (!Double.isNaN(lastX)) {
            double movedSq = (x - lastX) * (x - lastX) + (z - lastZ) * (z - lastZ);
            if (movedSq > 0.0025) {
                // Player is actively moving; push back next anti-AFK trigger
                scheduleNext(now);
            }
        }
        lastX = x;
        lastZ = z;

        if (now < nextActionMs) {
            return;
        }

        if (lookJitter.get()) {
            float deltaYaw = (float) ((ThreadLocalRandom.current().nextDouble() - 0.5) * 10.0);
            mc.player.setYaw(mc.player.getYaw() + deltaYaw);
        }
        if (sneakTap.get()) {
            mc.options.sneakKey.setPressed(true);
            sneakReleaseTicks = 4;
        }
        if (jump.get() && mc.player.isOnGround()) {
            mc.player.jump();
        }
        scheduleNext(now);
    }

    private void scheduleNext(long nowMs) {
        long delayMs = computeNextDelayMs(
                minIntervalSec.getInt(),
                maxIntervalSec.getInt(),
                ThreadLocalRandom.current().nextDouble()
        );
        nextActionMs = nowMs + delayMs;
    }

    public static long computeNextDelayMs(int minSec, int maxSec, double random01) {
        int lo = Math.max(5, Math.min(minSec, maxSec));
        int hi = Math.max(lo, Math.max(minSec, maxSec));
        double clamped = Math.max(0.0, Math.min(1.0, random01));
        return Math.round((lo + (hi - lo) * clamped) * 1000.0);
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc != null && sneakReleaseTicks > 0) {
            mc.options.sneakKey.setPressed(false);
        }
        sneakReleaseTicks = 0;
        nextActionMs = 0L;
    }
}
