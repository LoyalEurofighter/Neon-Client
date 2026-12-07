package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.movement.TimerModule;
import net.minecraft.client.render.RenderTickCounter;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scales {@code dynamicDeltaTicks} for {@link TimerModule} without using {@code @Redirect}.
 */
@Mixin(RenderTickCounter.Dynamic.class)
public abstract class RenderTickCounterMixin {
    @Shadow
    private float dynamicDeltaTicks;

    @Inject(
            method = "beginRenderTick(J)I",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/render/RenderTickCounter$Dynamic;lastTimeMillis:J",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void neon$scaleDynamicDeltaTicks(long timeMillis, CallbackInfoReturnable<Integer> cir) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            TimerModule timer = client.getModuleManager().get(TimerModule.class);
            if (timer != null && timer.isEnabled()) {
                this.dynamicDeltaTicks *= timer.getMultiplier();
            }
        }
    }
}
