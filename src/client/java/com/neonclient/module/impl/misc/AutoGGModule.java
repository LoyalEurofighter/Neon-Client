package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ChatReceiveEvent;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;

/** Feature #39: Sends a configurable delayed "gg" message when a match-end chat trigger is detected. */
public class AutoGGModule extends Module {
    private static final List<String> DEFAULT_TRIGGERS = List.of(
            "1st killer",
            "winner -",
            "reward summary",
            "game over",
            "victory!",
            "defeat!",
            "won the game",
            "has won the match"
    );

    public final StringSetting message = addSetting(
            new StringSetting("Message", "Message sent on match end", "gg", 40)
    );
    public final NumberSetting delayTicks = addSetting(
            new NumberSetting("DelayTicks", "Ticks to wait before sending (20 ticks = 1s)", 16.0, 2.0, 80.0, 2.0)
    );
    public final NumberSetting cooldownSeconds = addSetting(
            new NumberSetting("CooldownSec", "Minimum seconds between AutoGG sends", 15.0, 5.0, 60.0, 1.0)
    );
    public final StringSetting customTrigger = addSetting(
            new StringSetting("CustomTrigger", "Optional extra trigger phrase", "", 60)
    );

    private int pendingTicks = -1;
    private long lastSentMs = 0L;

    public AutoGGModule() {
        super("AutoGG", "Automatically sends a delayed 'gg' on match-end chat triggers", Category.MISC);
    }

    @Override
    protected void onDisable() {
        pendingTicks = -1;
    }

    @Override
    protected void onDisconnect() {
        pendingTicks = -1;
        lastSentMs = 0L;
    }

    public static boolean matchesEndTrigger(String rawLine, String customTrigger) {
        if (rawLine == null || rawLine.isBlank()) return false;
        String low = rawLine.toLowerCase(Locale.ROOT);
        // Avoid triggering on normal player chat formatted like "<Player> game over"
        if (low.trim().startsWith("<")) return false;
        for (String trigger : DEFAULT_TRIGGERS) {
            if (low.contains(trigger)) {
                return true;
            }
        }
        if (customTrigger != null && !customTrigger.isBlank()) {
            return low.contains(customTrigger.trim().toLowerCase(Locale.ROOT));
        }
        return false;
    }

    @EventHandler
    private void onChatReceive(ChatReceiveEvent event) {
        Text msg = event.getMessage();
        if (msg == null || pendingTicks >= 0) return;
        long now = System.currentTimeMillis();
        if (now - lastSentMs < (long) (cooldownSeconds.get() * 1000.0)) {
            return;
        }
        if (matchesEndTrigger(msg.getString(), customTrigger.get())) {
            pendingTicks = Math.max(1, delayTicks.getInt());
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent event) {
        if (pendingTicks < 0) return;
        pendingTicks--;
        if (pendingTicks == 0) {
            pendingTicks = -1;
            MinecraftClient mc = getMc();
            if (mc != null && mc.player != null && mc.player.networkHandler != null) {
                String out = message.get().trim();
                if (!out.isEmpty()) {
                    mc.player.networkHandler.sendChatMessage(out);
                    lastSentMs = System.currentTimeMillis();
                }
            }
        }
    }
}
