package com.neonclient.module.impl.movement;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerAbilities;

/**
 * Tier 3 Movement module: toggles ability-based flight with configurable fly speed
 * and safely preserves Creative/Spectator flight on disable.
 */
public class FlightModule extends Module {
    private static final float DEFAULT_FLY_SPEED = 0.05f;

    private final NumberSetting speed = addSetting(
            new NumberSetting("Speed", "Horizontal flight speed multiplier", 0.05, 0.01, 0.5, 0.01)
    );

    public FlightModule() {
        super("Flight", "Ability-based flight with Creative/Spectator-safe restoration", Category.MOVEMENT);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        PlayerAbilities abilities = mc.player.getAbilities();
        abilities.allowFlying = true;
        abilities.setFlySpeed(speed.getFloat());
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        PlayerAbilities abilities = mc.player.getAbilities();
        abilities.setFlySpeed(DEFAULT_FLY_SPEED);
        // Never revoke flight if the player is legitimately in Creative or Spectator mode
        if (!abilities.creativeMode && !mc.player.isSpectator()) {
            abilities.allowFlying = false;
            abilities.flying = false;
        }
    }
}
