package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Hotbar-only auto tool switcher with configurable reaction delay, low-durability protection,
 * and automatic return to the previously held slot after mining stops.
 */
public class LegitAutoToolModule extends Module {
    private final NumberSetting switchDelay = addSetting(
            new NumberSetting("DelayTicks", "Ticks to wait while mining before switching tool", 2.0, 0.0, 10.0, 1.0)
    );
    private final BooleanSetting protectLowDurability = addSetting(
            new BooleanSetting("ProtectTools", "Avoid switching to or breaking tools below MinDurability", true)
    );
    private final NumberSetting minDurability = addSetting(
            new NumberSetting("MinDurability", "Minimum remaining durability before guarding a tool", 5.0, 1.0, 50.0, 1.0)
    );
    private final BooleanSetting switchBack = addSetting(
            new BooleanSetting("SwitchBack", "Return to previous hotbar slot after releasing attack", true)
    );

    private int previousSlot = -1;
    private int miningTicks = 0;

    public LegitAutoToolModule() {
        super("LegitAutoTool", "Hotbar-only auto tool switcher with delay and durability guard", Category.WIND);
        minDurability.visibleWhen(protectLowDurability::get);
    }

    public static boolean isBelowDurabilityGuard(int damage, int maxDamage, int minRemaining) {
        if (maxDamage <= 0) return false;
        return (maxDamage - damage) <= Math.max(1, minRemaining);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        if (mc.currentScreen != null || !mc.options.attackKey.isPressed()) {
            miningTicks = 0;
            if (switchBack.get() && previousSlot >= 0 && previousSlot < 9) {
                mc.player.getInventory().setSelectedSlot(previousSlot);
                previousSlot = -1;
            }
            return;
        }

        if (!(mc.crosshairTarget instanceof BlockHitResult bhr) || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockState state = mc.world.getBlockState(bhr.getBlockPos());
        if (state.isAir() || state.getHardness(mc.world, bhr.getBlockPos()) < 0.0f) {
            return;
        }

        if (++miningTicks < switchDelay.getInt()) {
            return;
        }

        int current = mc.player.getInventory().getSelectedSlot();
        ItemStack currentStack = mc.player.getInventory().getStack(current);
        boolean currentGuarded = isNearlyBroken(currentStack);
        int bestSlot = current;
        float bestSpeed = currentGuarded ? -1.0f : scoreSlot(currentStack, state);

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (isNearlyBroken(stack)) {
                continue;
            }
            float speed = scoreSlot(stack, state);
            if (speed > bestSpeed + 0.05f) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }

        if (bestSlot != current) {
            if (previousSlot == -1) {
                previousSlot = current;
            }
            mc.player.getInventory().setSelectedSlot(bestSlot);
        }
    }

    private float scoreSlot(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) {
            return 1.0f;
        }
        float multiplier = stack.getMiningSpeedMultiplier(state);
        if (stack.isSuitableFor(state)) {
            multiplier += 1.0f;
        }
        return multiplier;
    }

    private boolean isNearlyBroken(ItemStack stack) {
        if (!protectLowDurability.get() || stack == null || !stack.isDamageable()) {
            return false;
        }
        return isBelowDurabilityGuard(stack.getDamage(), stack.getMaxDamage(), minDurability.getInt());
    }

    @Override
    protected void onDisable() {
        previousSlot = -1;
        miningTicks = 0;
    }
}
