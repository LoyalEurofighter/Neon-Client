package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.mixin.client.MinecraftClientAccessor;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;

/**
 * Tier 2 Player module: reduces right-click item-use cooldown with a configurable
 * tick delay and BlocksOnly filter to avoid spamming pearls, food, or buckets.
 */
public class FastPlaceModule extends Module {
    private final NumberSetting delay = addSetting(
            new NumberSetting("Delay", "Maximum tick delay between placements (0-4)", 0.0, 0.0, 4.0, 1.0)
    );
    private final BooleanSetting blocksOnly = addSetting(
            new BooleanSetting("BlocksOnly", "Only reduce delay when holding a block item", true)
    );

    public FastPlaceModule() {
        super("FastPlace", "Reduces right-click placement cooldown with item filtering", Category.PLAYER);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        if (blocksOnly.get()) {
            ItemStack main = mc.player.getMainHandStack();
            ItemStack off = mc.player.getOffHandStack();
            if (!(main.getItem() instanceof BlockItem) && !(off.getItem() instanceof BlockItem)) {
                return;
            }
        }
        MinecraftClientAccessor accessor = (MinecraftClientAccessor) mc;
        int maxDelay = delay.getInt();
        if (accessor.neon$getItemUseCooldown() > maxDelay) {
            accessor.neon$setItemUseCooldown(maxDelay);
        }
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(delay.getInt());
    }
}
