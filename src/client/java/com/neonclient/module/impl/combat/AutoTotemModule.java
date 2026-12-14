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
    private final BooleanSetting strictInventory = addSetting(
            new BooleanSetting("StrictInventory", "Pace inventory clicks across ticks and pause while moving for strict anticheats", false)
    );
    private final NumberSetting delayTicks = addSetting(
            new NumberSetting("DelayTicks", "Ticks between inventory clicks in StrictInventory mode", 2.0, 0.0, 6.0, 1.0)
    );
    private final NumberSetting healthThreshold = addSetting(
            new NumberSetting("Health", "Equip totem when health + absorption <= this value", 12.0, 2.0, 20.0, 1.0)
    );

    private int pendingStage = 0; // 0 = idle, 1 = place in offhand, 2 = return displaced item
    private int pendingSourceSlot = -1;
    private int cooldownTicks = 0;

    public AutoTotemModule() {
        super("AutoTotem", "Automatically moves a Totem of Undying to offhand safely", Category.COMBAT);
        healthThreshold.visibleWhen(() -> !strict.get());
        delayTicks.visibleWhen(strictInventory::get);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            resetPending();
            return;
        }
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        if (strictInventory.get() && pendingStage > 0) {
            if (isPlayerMoving(mc)) {
                return;
            }
            if (pendingStage == 1) {
                InventoryUtils.safeClickPlayerSlot(OFFHAND_SLOT, 0, SlotActionType.PICKUP);
                if (!mc.player.currentScreenHandler.getCursorStack().isEmpty() && pendingSourceSlot >= 0) {
                    pendingStage = 2;
                    cooldownTicks = delayTicks.getInt();
                } else {
                    resetPending();
                    cooldownTicks = delayTicks.getInt();
                }
            } else if (pendingStage == 2) {
                if (!mc.player.currentScreenHandler.getCursorStack().isEmpty() && pendingSourceSlot >= 0) {
                    InventoryUtils.safeClickPlayerSlot(pendingSourceSlot, 0, SlotActionType.PICKUP);
                }
                resetPending();
                cooldownTicks = delayTicks.getInt();
            }
            return;
        }

        if (mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            return;
        }
        float effectiveHealth = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (!shouldEquipTotem(strict.get(), effectiveHealth, healthThreshold.getFloat())) {
            return;
        }
        if (strictInventory.get() && isPlayerMoving(mc)) {
            return;
        }

        int invIndex = findTotemInventoryIndex(mc);
        if (invIndex == -1) {
            return;
        }

        int screenSlot = invIndex < 9 ? invIndex + 36 : invIndex;
        if (strictInventory.get() && delayTicks.getInt() > 0) {
            if (InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP)) {
                pendingSourceSlot = screenSlot;
                pendingStage = 1;
                cooldownTicks = delayTicks.getInt();
            }
            return;
        }

        // Fast single-tick swap: pick up totem -> place in offhand -> return displaced item (if any)
        if (InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP)) {
            InventoryUtils.safeClickPlayerSlot(OFFHAND_SLOT, 0, SlotActionType.PICKUP);
            if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
                InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP);
            }
            cooldownTicks = delayTicks.getInt();
        }
    }

    public static boolean shouldEquipTotem(boolean strictAlways, float effectiveHealth, float threshold) {
        return strictAlways || effectiveHealth <= threshold;
    }

    private static boolean isPlayerMoving(MinecraftClient mc) {
        return Math.abs(mc.player.getVelocity().x) > 0.02 || Math.abs(mc.player.getVelocity().z) > 0.02;
    }

    private void resetPending() {
        pendingStage = 0;
        pendingSourceSlot = -1;
    }

    @Override
    protected void onDisable() {
        resetPending();
        cooldownTicks = 0;
    }

    @Override
    public String getHudSuffix() {
        return strictInventory.get() ? "StrictInv" : (strict.get() ? "Strict" : "");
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
