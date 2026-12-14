package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** One-shot: /delhome N, a second later /sethome N, then turns itself off. */
public class HomeMacroModule extends Module {
    private final NumberSetting slot = addSetting(new NumberSetting("HomeSlot", "Home number", 1, 1, 5, 1));
    private final BooleanSetting feedback = addSetting(new BooleanSetting("ChatFeedback", "Show a chat message when done", true));
    private int wait = -1;

    public HomeMacroModule() {
        super("HomeMacro", "Runs /delhome and /sethome for one home slot", Category.WIND);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            setEnabled(false);
            return;
        }
        mc.player.networkHandler.sendChatCommand("delhome " + slot.get().intValue());
        wait = 20;
    }

    @Override
    protected void onDisable() {
        wait = -1;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (wait < 0 || mc == null || mc.player == null) return;
        if (--wait > 0) return;
        mc.player.networkHandler.sendChatCommand("sethome " + slot.get().intValue());
        if (feedback.get()) {
            mc.player.sendMessage(Text.literal("§7[§bNeon§7] §fHome " + slot.get().intValue() + " deleted and set."), false);
        }
        wait = -1;
        setEnabled(false);
    }
}
