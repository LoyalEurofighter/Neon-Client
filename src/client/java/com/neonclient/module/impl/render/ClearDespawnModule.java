package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;

import java.util.Locale;

/** Feature #20: ClearDespawn blinks dropped items before despawn and shows an optional countdown tag. */
public class ClearDespawnModule extends Module {
    public static final double DESPAWN_TICKS = 6000.0;

    public final NumberSetting flashStartSeconds = addSetting(
            new NumberSetting("FlashStartSeconds", "Begin warning flashes/timer when fewer seconds remain", 20.0, 5.0, 60.0, 1.0)
    );
    public final NumberSetting urgentSeconds = addSetting(
            new NumberSetting("UrgentSeconds", "Rapid urgent blink below this many seconds", 5.0, 1.0, 15.0, 1.0)
    );
    public final BooleanSetting flashModel = addSetting(
            new BooleanSetting("FlashModel", "Blink the 3D dropped item model near despawn", true)
    );
    public final BooleanSetting showTimerLabel = addSetting(
            new BooleanSetting("ShowTimerLabel", "Display remaining despawn seconds above items", true)
    );
    public final NumberSetting labelRange = addSetting(
            new NumberSetting("LabelRange", "Maximum range for countdown labels (blocks)", 16.0, 4.0, 48.0, 2.0)
    );

    public ClearDespawnModule() {
        super("ClearDespawn", "Blinks dropped items and displays countdown timers before 5-minute despawn", Category.RENDER);
    }

    public static double computeRemainingSeconds(float ageTicks) {
        if (ageTicks < 0f) {
            return DESPAWN_TICKS / 20.0;
        }
        return Math.max(0.0, (DESPAWN_TICKS - ageTicks) / 20.0);
    }

    public static boolean shouldHideForFlash(float ageTicks, double flashStartSeconds, double urgentSeconds) {
        if (ageTicks < 0f) {
            return false;
        }
        double remaining = computeRemainingSeconds(ageTicks);
        if (remaining > flashStartSeconds) {
            return false;
        }
        int tick = Math.max(0, (int) ageTicks);
        if (remaining <= urgentSeconds) {
            return (tick / 2) % 2 == 0;
        }
        return (tick / 6) % 2 == 0;
    }

    public static String formatCountdown(double remainingSeconds) {
        if (remainingSeconds < 10.0) {
            return String.format(Locale.ROOT, "%.1fs", Math.max(0.0, remainingSeconds));
        }
        return Math.round(remainingSeconds) + "s";
    }

    public static int selectTimerColor(double remainingSeconds, double urgentSeconds) {
        if (remainingSeconds <= urgentSeconds) {
            return 0xFFFF4444;
        }
        return 0xFFF59E0B;
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (!showTimerLabel.get()) {
            return;
        }
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }

        double maxDistSq = labelRange.get() * labelRange.get();
        double warnLimit = flashStartSeconds.get();
        double urgentLimit = urgentSeconds.get();
        float tickDelta = event.getTickCounter().getTickProgress(true);

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof ItemEntity item)) {
                continue;
            }
            if (entity.squaredDistanceTo(mc.player) > maxDistSq) {
                continue;
            }
            int itemAge = item.getItemAge();
            if (itemAge == Short.MIN_VALUE || itemAge < 0) {
                continue; // Never-despawning item
            }
            float ageTicks = Math.max(itemAge, item.age);
            double remaining = computeRemainingSeconds(ageTicks);
            if (remaining > warnLimit) {
                continue;
            }
            var pos = entity.getLerpedPos(tickDelta);
            WorldDraw.label(
                    event.getContext(),
                    mc,
                    pos.x,
                    pos.y + 0.55,
                    pos.z,
                    formatCountdown(remaining),
                    selectTimerColor(remaining, urgentLimit)
            );
        }
    }
}
