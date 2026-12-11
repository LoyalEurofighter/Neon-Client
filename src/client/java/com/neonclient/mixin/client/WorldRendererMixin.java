package com.neonclient.mixin.client;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.neonclient.NeonClient;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.util.ProjectionUtils;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the active camera position and model-view/projection matrices once per frame
 * for 3D-to-2D world nametag projection.
 */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void neon$captureProjection(
            ObjectAllocator allocator,
            RenderTickCounter tickCounter,
            boolean renderBlockOutline,
            Camera camera,
            Matrix4f positionMatrix,
            Matrix4f projectionMatrix,
            Matrix4f frustumMatrix,
            GpuBufferSlice fog,
            Vector4f fogColor,
            boolean renderSky,
            CallbackInfo ci
    ) {
        if (camera != null && positionMatrix != null && projectionMatrix != null) {
            Vec3d camPos = camera.getCameraPos();
            ProjectionUtils.update(camPos.x, camPos.y, camPos.z, positionMatrix, projectionMatrix);
        }
    }

    /**
     * Runs right before the vanilla debug renderer, i.e. inside the frame's gizmo collector, so everything modules
     * draw through {@code GizmoDrawing} in a {@link Render3DEvent} ends up as real in-world geometry.
     */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/debug/DebugRenderer;render(Lnet/minecraft/client/render/Frustum;DDDF)V"))
    private void neon$render3d(
            ObjectAllocator allocator,
            RenderTickCounter tickCounter,
            boolean renderBlockOutline,
            Camera camera,
            Matrix4f positionMatrix,
            Matrix4f projectionMatrix,
            Matrix4f frustumMatrix,
            GpuBufferSlice fog,
            Vector4f fogColor,
            boolean renderSky,
            CallbackInfo ci
    ) {
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            neon.getEventBus().post(new Render3DEvent(new MatrixStack(), tickCounter.getTickProgress(false)));
        }
    }
}
