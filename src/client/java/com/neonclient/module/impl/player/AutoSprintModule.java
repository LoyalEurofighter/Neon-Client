package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.PlayerUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Tier 2 Player module: automatically sprints when moving forward under valid vanilla conditions.
 */
public class AutoSprintModule extends Module {
    private final BooleanSetting pauseWhileUsingItem = addSetting(
            new BooleanSetting("PauseOnUse", "Do not force sprint while eating or drawing a bow", true)
    );

    public AutoSprintModule() {
        super("AutoSprint", "Automatically sprints when moving forward under valid conditions", Category.PLAYER);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        ClientPlayerEntity player = mc.player;

        boolean canSprint = PlayerUtils.isMovingForward(player)
                && PlayerUtils.getFoodLevel(player) > 6
                && !player.isSneaking()
                && !player.horizontalCollision
                && (!pauseWhileUsingItem.get() || !PlayerUtils.isUsingItem(player));

        if (canSprint) {
            player.setSprinting(true);
        }
    }

    @Override
    protected void onDisable() {
        if (!isInGame()) {
            return;
        }
        MinecraftClient mc = getMc();
        if (mc.player != null && !mc.options.sprintKey.isPressed()) {
            mc.player.setSprinting(false);
        }
    }
}
