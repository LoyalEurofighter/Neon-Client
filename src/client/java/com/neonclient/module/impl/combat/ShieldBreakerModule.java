package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Krypton-inspired Combat module: automatically swaps to a hotbar Axe when aiming
 * at a blocking player, then restores your previous weapon slot.
 */
public class ShieldBreakerModule extends Module {
    private int previousSlot = -1;

    public ShieldBreakerModule() {
        super("ShieldBreaker", "Auto-swaps to an axe when targeting a blocking player", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }

        boolean targetBlocking = mc.crosshairTarget != null
                && mc.crosshairTarget.getType() == HitResult.Type.ENTITY
                && ((EntityHitResult) mc.crosshairTarget).getEntity() instanceof PlayerEntity target
                && target.isBlocking();

        if (targetBlocking) {
            if (!(mc.player.getMainHandStack().getItem() instanceof AxeItem)) {
                int axeSlot = InventoryUtils.findHotbarSlot(stack -> !stack.isEmpty() && stack.getItem() instanceof AxeItem);
                if (axeSlot != -1) {
                    if (previousSlot == -1) {
                        previousSlot = mc.player.getInventory().getSelectedSlot();
                    }
                    mc.player.getInventory().setSelectedSlot(axeSlot);
                }
            }
        } else if (previousSlot != -1) {
            mc.player.getInventory().setSelectedSlot(previousSlot);
            previousSlot = -1;
        }
    }

    @Override
    protected void onDisable() {
        previousSlot = -1;
    }
}
