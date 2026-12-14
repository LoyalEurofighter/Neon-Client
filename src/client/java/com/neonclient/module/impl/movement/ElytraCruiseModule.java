package com.neonclient.module.impl.movement;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Anticheat-Lab / High-Risk: Elytra pitch-lock cruise assist for long Nether travel,
 * with an optional high-risk Elytra Bounce toggle.
 */
public class ElytraCruiseModule extends Module {
    private final NumberSetting cruisePitch = addSetting(
            new NumberSetting("CruisePitch", "Target pitch angle in degrees while gliding", 2.0, -30.0, 30.0, 0.5)
    );
    private final BooleanSetting bounce = addSetting(
            new BooleanSetting("Bounce", "High-risk: auto-jump on ground contact to sustain Elytra bounce", false)
    );

    public ElytraCruiseModule() {
        super("ElytraCruise", "Pitch-lock cruise assist while gliding (optional high-risk Bounce)", Category.MOVEMENT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        if (mc.player.isGliding()) {
            mc.player.setPitch(cruisePitch.getFloat());
        }
        if (bounce.get() && mc.player.isOnGround() && mc.options.forwardKey.isPressed()) {
            mc.player.jump();
        }
    }
}
