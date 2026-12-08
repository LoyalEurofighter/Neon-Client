package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;

/**
 * Krypton-inspired Misc utility: notifies you in chat when weather changes to Rain or Thunder.
 */
public class WeatherNotifierModule extends Module {
    private boolean wasRaining = false;
    private boolean wasThundering = false;

    public WeatherNotifierModule() {
        super("WeatherNotifier", "Alerts you in chat when Rain or Thunder begins or clears", Category.MISC);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) {
            return;
        }
        boolean raining = mc.world.isRaining();
        boolean thundering = mc.world.isThundering();

        if (thundering && !wasThundering) {
            ChatUtils.warn("Weather changed: Thunderstorm started!");
        } else if (raining && !wasRaining) {
            ChatUtils.info("Weather changed: Rain started.");
        } else if (!raining && wasRaining) {
            ChatUtils.success("Weather cleared.");
        }
        wasRaining = raining;
        wasThundering = thundering;
    }

    @Override
    protected void onDisconnect() {
        wasRaining = false;
        wasThundering = false;
    }
}
