package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.ClearDespawnModule;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blinks dropped item models near despawn when {@link ClearDespawnModule} is enabled. */
@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void neon$onRenderItem(
            ItemEntityRenderState state,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        NeonClient neon = NeonClient.getInstance();
        if (neon == null || state == null) {
            return;
        }
        ClearDespawnModule mod = neon.getModuleManager().get(ClearDespawnModule.class);
        if (mod != null
                && mod.isEnabled()
                && mod.flashModel.get()
                && ClearDespawnModule.shouldHideForFlash(state.age, mod.flashStartSeconds.get(), mod.urgentSeconds.get())) {
            ci.cancel();
        }
    }
}
