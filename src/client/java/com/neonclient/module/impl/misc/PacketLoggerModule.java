package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.ChatUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tier 0 testing utility: logs outgoing (C2S) and incoming (S2C) packets
 * to the log file and optionally to client chat.
 */
public class PacketLoggerModule extends Module {
    private static final Logger LOGGER = LoggerFactory.getLogger("NeonClient/PacketLogger");

    private final BooleanSetting logSend = addSetting(
            new BooleanSetting("LogC2S", "Log outgoing client-to-server packets", true)
    );
    private final BooleanSetting logReceive = addSetting(
            new BooleanSetting("LogS2C", "Log incoming server-to-client packets", false)
    );
    private final BooleanSetting logToChat = addSetting(
            new BooleanSetting("LogToChat", "Echo packet names to client chat (may be noisy)", false)
    );

    public PacketLoggerModule() {
        super("PacketLogger", "Logs C2S and S2C packets for debugging and anticheat analysis", Category.MISC);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (!logSend.get()) {
            return;
        }
        String name = event.getPacket().getClass().getSimpleName();
        LOGGER.info("[C2S] {}", name);
        if (logToChat.get()) {
            ChatUtils.info("[C2S] " + name);
        }
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!logReceive.get()) {
            return;
        }
        String name = event.getPacket().getClass().getSimpleName();
        LOGGER.info("[S2C] {}", name);
        if (logToChat.get()) {
            ChatUtils.info("[S2C] " + name);
        }
    }
}
