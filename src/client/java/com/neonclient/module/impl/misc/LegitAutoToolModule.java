/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz, licensed under GPL-3.0-only.
 * Ported to Neon Client (Yarn mappings, Neon settings) and modified. See THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

/**
 * Auto tool that only switches hotbar slots, like a player pressing 1-9: waits a couple of ticks before
 * switching, never swaps to nearly broken tools, picks a tool that breaks the block instantly right away
 * and goes back to your original slot afterwards.
 */
public class LegitAutoToolModule extends Module {
    private final BooleanSetting instaBreak = addSetting(
            new BooleanSetting("InstaBreak", "Switch immediately to a tool that breaks the block instantly", true)
    );
    private final BooleanSetting delayed = addSetting(
            new BooleanSetting("Delay", "Wait 2 ticks before switching (looks more human)", true)
    );

    private BlockPos target;
    private int pending = -1;
    private int delay;
    private int origin = -1;
    private int ourSlot = -1;
    private int returnDelay;

    public LegitAutoToolModule() {
        super("LegitAutoTool", "Auto tool that only switches hotbar slots like a player", Category.WIND);
    }

    @Override
    protected void onEnable() {
        reset();
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (origin != -1 && mc != null && mc.player != null) {
            select(mc.player.getInventory(), origin);
        }
        reset();
    }

    @Override
    protected void onDisconnect() {
        reset();
    }

    private void reset() {
        target = null;
        pending = -1;
        delay = 0;
        origin = -1;
        ourSlot = -1;
        returnDelay = 0;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            reset();
            return;
        }
        PlayerEntity player = mc.player;
        PlayerInventory inv = player.getInventory();
        int selected = inv.getSelectedSlot();
        if (origin != -1 && selected != ourSlot) {
            origin = -1; // the player changed slot themselves
        }
        BlockPos aimed = mc.currentScreen == null && mc.options.attackKey.isPressed() ? aimedBlock(mc) : null;
        BlockState state = aimed == null ? null : mc.world.getBlockState(aimed);
        if (aimed == null || state.isAir()) {
            target = null;
            pending = -1;
            delay = 0;
            giveBack(inv);
            return;
        }
        if (!aimed.equals(target)) {
            target = aimed.toImmutable();
            pending = -1;
            delay = 0;
        }
        if (instaBreak.get()) {
            int instant = instantSlot(mc, state, aimed);
            if (instant != -1) {
                if (instant != selected) {
                    select(inv, instant);
                }
                pending = -1;
                return;
            }
        }
        int best = bestSlot(mc, state, aimed, selected);
        if (best == selected) {
            pending = -1;
            return;
        }
        if (pending != best) {
            pending = best;
            delay = switchDelay();
        }
        if (delay > 0) {
            delay--;
        } else {
            select(inv, best);
            pending = -1;
        }
    }

    private static BlockPos aimedBlock(MinecraftClient mc) {
        HitResult hit = mc.crosshairTarget;
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            return block.getBlockPos();
        }
        return null;
    }

    private int instantSlot(MinecraftClient mc, BlockState state, BlockPos pos) {
        PlayerInventory inv = mc.player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inv.getStack(slot);
            if (!stack.isEmpty() && !nearlyBroken(stack) && breakingDelta(mc, slot, state, pos) >= 1.0f) {
                return slot;
            }
        }
        return -1;
    }

    private int bestSlot(MinecraftClient mc, BlockState state, BlockPos pos, int selected) {
        PlayerInventory inv = mc.player.getInventory();
        ItemStack held = inv.getStack(selected);
        boolean dropHeld = selected == ourSlot && origin != -1 && nearlyBroken(held);
        int best = selected;
        float bestDelta = dropHeld ? -1.0f : breakingDelta(mc, selected, state, pos);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inv.getStack(slot);
            if (slot == selected || stack.isEmpty() || nearlyBroken(stack)) {
                continue;
            }
            float delta = breakingDelta(mc, slot, state, pos);
            if (delta > bestDelta) {
                bestDelta = delta;
                best = slot;
            }
        }
        return best;
    }

    private static boolean nearlyBroken(ItemStack stack) {
        return stack.isDamageable() && stack.getMaxDamage() - stack.getDamage() <= 1;
    }

    /** Fraction of the block broken per tick with the item in {@code slot} (>= 1 means instant). */
    private static float breakingDelta(MinecraftClient mc, int slot, BlockState state, BlockPos pos) {
        float hardness = state.getHardness(mc.world, pos);
        if (hardness == -1.0f) {
            return 0.0f;
        }
        PlayerEntity player = mc.player;
        ItemStack stack = player.getInventory().getStack(slot);
        float speed = stack.getMiningSpeedMultiplier(state);
        boolean correct = !state.isToolRequired() || stack.isSuitableFor(state);
        if (speed > 1.0f) {
            speed += (float) player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.MINING_EFFICIENCY);
        }
        if (player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.HASTE)) {
            speed *= 1.0f + (player.getStatusEffect(net.minecraft.entity.effect.StatusEffects.HASTE).getAmplifier() + 1) * 0.2f;
        }
        if (!player.isOnGround()) {
            speed /= 5.0f;
        }
        return speed / hardness / (correct ? 30 : 100);
    }

    private void select(PlayerInventory inv, int slot) {
        if (origin == -1) {
            origin = inv.getSelectedSlot();
        }
        inv.setSelectedSlot(slot);
        ourSlot = slot;
        returnDelay = switchDelay();
    }

    private int switchDelay() {
        return delayed.get() ? 2 : 0;
    }

    private void giveBack(PlayerInventory inv) {
        if (origin == -1) {
            return;
        }
        if (returnDelay > 0) {
            returnDelay--;
            return;
        }
        int back = origin;
        select(inv, back);
        origin = -1;
    }
}
