package com.neonclient.event.events;

import com.neonclient.event.Event;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Fired during 3D world rendering (after entities/world geometry).
 */
public final class Render3DEvent extends Event {
    private final MatrixStack matrices;
    private final float tickDelta;

    public Render3DEvent(MatrixStack matrices, float tickDelta) {
        this.matrices = matrices;
        this.tickDelta = tickDelta;
    }

    public MatrixStack getMatrices() {
        return matrices;
    }

    public float getTickDelta() {
        return tickDelta;
    }
}
