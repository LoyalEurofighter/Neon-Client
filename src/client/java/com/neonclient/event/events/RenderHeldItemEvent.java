package com.neonclient.event.events;

import com.neonclient.event.Event;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/**
 * Fired right after {@code matrices.push()} in {@code HeldItemRenderer.renderFirstPersonItem}
 * so ViewModel / hand-tweak modules can translate, scale, or rotate first-person hands & items.
 */
public final class RenderHeldItemEvent extends Event {
    private final Hand hand;
    private final Arm arm;
    private final ItemStack stack;
    private final MatrixStack matrices;
    private final float swingProgress;
    private final float equipProgress;

    public RenderHeldItemEvent(
            Hand hand,
            Arm arm,
            ItemStack stack,
            MatrixStack matrices,
            float swingProgress,
            float equipProgress
    ) {
        this.hand = hand;
        this.arm = arm;
        this.stack = stack;
        this.matrices = matrices;
        this.swingProgress = swingProgress;
        this.equipProgress = equipProgress;
    }

    public Hand getHand() {
        return hand;
    }

    public Arm getArm() {
        return arm;
    }

    public ItemStack getStack() {
        return stack;
    }

    public MatrixStack getMatrices() {
        return matrices;
    }

    public float getSwingProgress() {
        return swingProgress;
    }

    public float getEquipProgress() {
        return equipProgress;
    }
}
