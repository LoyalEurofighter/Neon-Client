package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Tier 4 Combat module: equips a Totem of Undying to the offhand when below the
 * health threshold (or always in Strict mode), strictly refusing to click slots
 * while any container/GUI screen is open to avoid inventory desyncs.
 */
public class AutoTotemModule extends Module {
    private static final int OFFHAND_SLOT = 45;

    private final BooleanSetting strict = addSetting(
            new BooleanSetting("Strict", "Always keep a totem in offhand regardless of health", false)
    );
    private final NumberSetting healthThreshold = addSetting(
            new NumberSetting("Health", "Equip totem when health + absorption <= this value", 12.0, 2.0, 20.0, 1.0)
    );

    public AutoTotemModule() {
        super("AutoTotem", "Automatically moves a Totem of Undying to offhand safely", Category.COMBAT);
        healthThreshold.visibleWhen(() -> !strict.get());
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        if (mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            return;
        }
        float effectiveHealth = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (!strict.get() && effectiveHealth > healthThreshold.getFloat()) {
            return;
        }

        int invIndex = findTotemInventoryIndex(mc);
        if (invIndex == -1) {
            return;
        }

        int screenSlot = invIndex < 9 ? invIndex + 36 : invIndex;
        // Pick up totem -> place in offhand -> return displaced item (if any)
        if (InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP)) {
            InventoryUtils.safeClickPlayerSlot(OFFHAND_SLOT, 0, SlotActionType.PICKUP);
            if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
                InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP);
            }
        }
    }

    private static int findTotemInventoryIndex(MinecraftClient mc) {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
                return i;
            }
        }
        return -1;
    }
}
