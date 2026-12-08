package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;

/**
 * Krypton-inspired Combat module: switches main hand to a hotbar Totem of Undying
 * when offhand totem pops or health falls below threshold (double-hand totem safety).
 */
public class AutoDoubleHandModule extends Module {
    private final NumberSetting healthThreshold = addSetting(
            new NumberSetting("Health", "Switch main hand to totem when health <= this", 8.0, 2.0, 18.0, 1.0)
    );

    private boolean hadOffhandTotem = false;

    public AutoDoubleHandModule() {
        super("AutoDoubleHand", "Selects a hotbar totem when offhand pops or health is low", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }

        boolean hasOffhand = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
        boolean popped = hadOffhandTotem && !hasOffhand;
        hadOffhandTotem = hasOffhand;

        float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if ((popped || hp <= healthThreshold.getFloat()) && !mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            int slot = InventoryUtils.findHotbarItem(Items.TOTEM_OF_UNDYING);
            if (slot != -1) {
                mc.player.getInventory().setSelectedSlot(slot);
            }
        }
    }

    @Override
    protected void onDisconnect() {
        hadOffhandTotem = false;
    }
}
