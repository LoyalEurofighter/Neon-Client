package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Repeats /tpahere or /tpa to one player. */
public class AutoTpahereModule extends Module {
    public enum Mode { TPAHERE, TPA }

    private final StringSetting player = addSetting(new StringSetting("PlayerName", "Who to send the request to", "", 16));
    private final EnumSetting<Mode> mode = addSetting(new EnumSetting<>("Mode", "/tpahere or /tpa", Mode.TPAHERE));
    private final NumberSetting interval = addSetting(new NumberSetting("IntervalSec", "Seconds between requests", 15.5, 5.0, 60.0, 0.5));
    private int ticks;

    public AutoTpahereModule() {
        super("AutoTpahere", "Automatically sends /tpahere or /tpa to one player", Category.WIND);
    }

    private void send(MinecraftClient mc) {
        String name = player.get().trim();
        if (name.isEmpty() || mc.player == null) return;
        mc.player.networkHandler.sendChatCommand((mode.get() == Mode.TPAHERE ? "tpahere " : "tpa ") + name);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        ticks = 0;
        if (mc == null || mc.player == null) return;
        if (player.get().trim().isEmpty()) {
            mc.player.sendMessage(Text.literal("§7[§bAutoTpahere§7] §cNo player name set."), false);
            setEnabled(false);
            return;
        }
        send(mc);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) return;
        if (++ticks >= (int) (interval.get() * 20)) {
            ticks = 0;
            send(mc);
        }
    }
}
