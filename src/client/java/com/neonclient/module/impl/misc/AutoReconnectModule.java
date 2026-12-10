/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz, licensed under GPL-3.0-only.
 * Ported to Neon Client (Yarn mappings, Neon settings) and modified. See THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

import java.util.Locale;

/** Reconnects to the last multiplayer server after an unexpected disconnect (not after a ban). */
public class AutoReconnectModule extends Module {
    private final NumberSetting delay = addSetting(
            new NumberSetting("Delay", "Seconds before reconnecting", 5.0, 3.0, 60.0, 1.0)
    );

    private ServerInfo lastServer;
    private Screen activeScreen;
    private ButtonWidget reconnectButton;
    private int ticksLeft;
    private boolean heldScreen;

    public AutoReconnectModule() {
        super("AutoReconnect", "Reconnects to the last server after an unexpected disconnect", Category.WIND);
        ScreenEvents.AFTER_INIT.register(this::onScreenInit);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        ServerInfo server = mc.isInSingleplayer() ? null : mc.getCurrentServerEntry();
        lastServer = server == null || server.isLocal() || server.isRealm() ? null : server;
    }

    private void onScreenInit(MinecraftClient client, Screen screen, int width, int height) {
        if (screen instanceof TitleScreen || screen instanceof MultiplayerScreen) {
            lastServer = null;
            return;
        }
        if (!(screen instanceof DisconnectedScreen) || lastServer == null) {
            return;
        }
        ServerInfo server = lastServer;
        if (screen == activeScreen) {
            Screens.getButtons(screen).remove(reconnectButton);
        } else {
            activeScreen = screen;
            ticksLeft = Math.round(delay.get().floatValue() * 20.0f);
            heldScreen = isBan(screen);
        }
        boolean auto = isEnabled() && !heldScreen;
        ButtonWidget button = ButtonWidget.builder(label(auto, ticksLeft), btn -> {
            btn.active = false;
            reconnect(client, server);
        }).dimensions(width - 160, height - 30, 150, 20).build();
        reconnectButton = button;
        Screens.getButtons(screen).add(button);
        if (auto) {
            ScreenEvents.afterTick(screen).register(s -> {
                ticksLeft--;
                if (ticksLeft <= 0) {
                    button.active = false;
                    reconnect(client, server);
                    return;
                }
                button.setMessage(label(true, ticksLeft));
            });
        }
    }

    private static boolean isBan(Screen screen) {
        String reason = screen.getNarratedTitle().getString().toLowerCase(Locale.ROOT);
        return reason.contains("banned") || reason.contains("blacklisted");
    }

    private void reconnect(MinecraftClient client, ServerInfo server) {
        ServerAddress address = ServerAddress.parse(server.address);
        ConnectScreen.connect(new MultiplayerScreen(new TitleScreen()), client, address, server, false, null);
    }

    private static Text label(boolean auto, int ticksLeft) {
        return Text.literal(auto ? String.format(Locale.ROOT, "Reconnect (%.1f)", ticksLeft / 20.0) : "Reconnect");
    }
}
