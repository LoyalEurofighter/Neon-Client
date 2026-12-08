package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Krypton-inspired Combat module: clicks at a jittered CPS range while holding attack.
 */
public class AutoClickerModule extends Module {
    private final NumberSetting minCps = addSetting(
            new NumberSetting("MinCPS", "Minimum clicks per second", 8.0, 1.0, 20.0, 1.0)
    );
    private final NumberSetting maxCps = addSetting(
            new NumberSetting("MaxCPS", "Maximum clicks per second", 12.0, 1.0, 20.0, 1.0)
    );
    private final BooleanSetting onlyWhenHolding = addSetting(
            new BooleanSetting("HoldAttack", "Only click while holding left mouse button", true)
    );

    private long nextClickNanos = 0L;

    public AutoClickerModule() {
        super("AutoClicker", "Automatically swings/attacks at configurable CPS with jitter", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.interactionManager == null || mc.currentScreen != null) {
            return;
        }
        if (onlyWhenHolding.get() && !mc.options.attackKey.isPressed()) {
            return;
        }
        long now = System.nanoTime();
        if (now < nextClickNanos) {
            return;
        }

        double lo = Math.min(minCps.get(), maxCps.get());
        double hi = Math.max(minCps.get(), maxCps.get());
        double cps = lo == hi ? lo : ThreadLocalRandom.current().nextDouble(lo, hi);
        nextClickNanos = now + (long) (1_000_000_000.0 / Math.max(1.0, cps));

        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            mc.interactionManager.attackEntity(mc.player, ((EntityHitResult) mc.crosshairTarget).getEntity());
        }
        mc.player.swingHand(Hand.MAIN_HAND);
    }
}
