package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Sends chat messages / commands one after another when switched on. Separate lines with the | symbol. */
public class ChatMacroModule extends Module {
    private final StringSetting lines = addSetting(new StringSetting("Messages", "Messages or /commands, separated by |", "", 256));
    private final NumberSetting delay = addSetting(new NumberSetting("DelayTicks", "Ticks between messages", 20, 5, 200, 1));
    private final List<String> queue = new ArrayList<>();
    private int index;
    private int ticks;

    public ChatMacroModule() {
        super("ChatMacro", "Sends the configured chat lines / commands in order", Category.WIND);
    }

    @Override
    protected void onEnable() {
        queue.clear();
        for (String part : lines.get().split("\\|")) {
            if (!part.isBlank()) queue.add(part.trim());
        }
        index = 0;
        ticks = 0;
        MinecraftClient mc = getMc();
        if (queue.isEmpty()) {
            if (mc != null && mc.player != null) mc.player.sendMessage(Text.literal("§8[§6CM§8] §cNo messages configured!"), false);
            setEnabled(false);
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) return;
        if (index >= queue.size()) {
            setEnabled(false);
            return;
        }
        if (++ticks < delay.get()) return;
        ticks = 0;
        String text = queue.get(index++);
        if (text.startsWith("/")) {
            mc.player.networkHandler.sendChatCommand(text.substring(1));
        } else {
            mc.player.networkHandler.sendChatMessage(text);
        }
    }
}
