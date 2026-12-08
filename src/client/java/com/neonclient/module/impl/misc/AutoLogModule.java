package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/**
 * Misc utility module: disconnects cleanly when health drops below the configured threshold.
 */
public class AutoLogModule extends Module {
    private final NumberSetting minHealth = addSetting(
            new NumberSetting("Health", "Disconnect when health <= this value", 6.0, 1.0, 19.0, 0.5)
    );
    private final BooleanSetting onlyWithoutTotem = addSetting(
            new BooleanSetting("NoTotemOnly", "Only disconnect if no Totem of Undying is in offhand", true)
    );

    public AutoLogModule() {
        super("AutoLog", "Automatically disconnects when health falls below threshold", Category.MISC);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.getNetworkHandler() == null) {
            return;
        }
        if (onlyWithoutTotem.get() && mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            return;
        }
        float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (hp <= minHealth.getFloat()) {
            setEnabled(false);
            mc.getNetworkHandler().getConnection().disconnect(
                    Text.literal("[Neon-Client] AutoLog triggered at " + String.format("%.1f", hp) + " HP")
            );
        }
    }
}
