package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.PlayerUtils;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Tier 2 Player module: switches to the fastest hotbar tool when mining a block,
 * skips tools near breaking, never swaps while eating/using an item, and optionally
 * restores the previous hotbar slot afterward.
 */
public class AutoToolModule extends Module {
    private final NumberSetting durabilityThreshold = addSetting(
            new NumberSetting("MinDurability", "Skip damageable tools with <= this remaining durability", 5.0, 0.0, 50.0, 1.0)
    );
    private final BooleanSetting switchBack = addSetting(
            new BooleanSetting("SwitchBack", "Restore previous hotbar slot after stopping mining", true)
    );

    private int previousSlot = -1;

    public AutoToolModule() {
        super("AutoTool", "Automatically selects the fastest hotbar tool when mining", Category.PLAYER);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        if (PlayerUtils.isUsingItem(mc.player)) {
            return;
        }

        boolean mining = mc.options.attackKey.isPressed()
                && mc.crosshairTarget != null
                && mc.crosshairTarget.getType() == HitResult.Type.BLOCK;

        if (!mining) {
            if (switchBack.get() && previousSlot != -1) {
                mc.player.getInventory().setSelectedSlot(previousSlot);
                previousSlot = -1;
            }
            return;
        }

        BlockHitResult hit = (BlockHitResult) mc.crosshairTarget;
        BlockState state = mc.world.getBlockState(hit.getBlockPos());
        if (state.isAir()) {
            return;
        }

        int currentSlot = mc.player.getInventory().getSelectedSlot();
        int bestSlot = findBestToolSlot(mc, state, currentSlot);
        if (bestSlot != currentSlot) {
            if (previousSlot == -1) {
                previousSlot = currentSlot;
            }
            mc.player.getInventory().setSelectedSlot(bestSlot);
        }
    }

    private int findBestToolSlot(MinecraftClient mc, BlockState state, int currentSlot) {
        int bestSlot = currentSlot;
        float bestSpeed = getSafeMiningSpeed(mc.player.getInventory().getStack(currentSlot), state);

        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            float speed = getSafeMiningSpeed(stack, state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private float getSafeMiningSpeed(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) {
            return 1.0f;
        }
        if (stack.isDamageable()) {
            int remaining = stack.getMaxDamage() - stack.getDamage();
            if (remaining <= durabilityThreshold.getInt()) {
                return -1.0f;
            }
        }
        return stack.getMiningSpeedMultiplier(state);
    }

    @Override
    protected void onDisable() {
        previousSlot = -1;
    }

    @Override
    protected void onDisconnect() {
        previousSlot = -1;
    }
}
