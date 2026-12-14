package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.EntityCullingModule;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skips rendering distant/culled entities when {@link EntityCullingModule} is enabled. */
@Mixin(EntityRenderManager.class)
public class EntityRenderManagerMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void neon$cullEntity(
            E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir
    ) {
        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return;
        EntityCullingModule mod = neon.getModuleManager().get(EntityCullingModule.class);
        if (mod != null && mod.shouldCull(entity, x, y, z)) {
            cir.setReturnValue(false);
        }
    }
}
