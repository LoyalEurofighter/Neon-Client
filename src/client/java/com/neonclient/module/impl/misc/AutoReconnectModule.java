package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

import java.util.Locale;

/**
 * Automatically reconnects to the last multiplayer server after a non-ban disconnect
 * following a configurable countdown delay.
 */
public class AutoReconnectModule extends Module {
    private final NumberSetting delaySeconds = addSetting(
            new NumberSetting("DelaySec", "Seconds to wait before reconnecting", 5.0, 1.0, 30.0, 1.0)
    );

    private ServerInfo lastServer;
    private long disconnectTimeMs = -1L;
    private boolean hookRegistered = false;

    public AutoReconnectModule() {
        super("AutoReconnect", "Reconnects to the last server after a non-ban disconnect", Category.WIND);
        registerTickHook();
    }

    private void registerTickHook() {
        if (hookRegistered) {
            return;
        }
        hookRegistered = true;
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    @EventHandler
    private void onInGameTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc != null && mc.getCurrentServerEntry() != null) {
            lastServer = mc.getCurrentServerEntry();
            disconnectTimeMs = -1L;
        }
    }

    private void onClientTick(MinecraftClient mc) {
        if (mc == null || !isEnabled()) {
            disconnectTimeMs = -1L;
            return;
        }
        if (mc.getCurrentServerEntry() != null) {
            lastServer = mc.getCurrentServerEntry();
            disconnectTimeMs = -1L;
            return;
        }
        if (!(mc.currentScreen instanceof DisconnectedScreen disconnected) || lastServer == null) {
            disconnectTimeMs = -1L;
            return;
        }

        // Never auto-reconnect after a ban/suspension message
        String title = disconnected.getTitle() == null ? "" : disconnected.getTitle().getString().toLowerCase(Locale.ROOT);
        if (title.contains("banned") || title.contains("suspended") || title.contains("blacklist")) {
            disconnectTimeMs = -1L;
            return;
        }

        long now = System.currentTimeMillis();
        if (disconnectTimeMs < 0L) {
            disconnectTimeMs = now;
            return;
        }

        long waitMs = Math.round(delaySeconds.get() * 1000.0);
        if (now - disconnectTimeMs >= waitMs) {
            disconnectTimeMs = -1L;
            ServerInfo target = lastServer;
            ServerAddress addr = ServerAddress.parse(target.address);
            ConnectScreen.connect(new TitleScreen(), mc, addr, target, false, null);
        }
    }

    @Override
    protected void onDisable() {
        disconnectTimeMs = -1L;
    }
}
