package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.world.XrayModule;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Conflict-free MixinExtras hook for {@link XrayModule}.
 */
@Mixin(Block.class)
public abstract class BlockMixin {
    @ModifyReturnValue(method = "shouldDrawSide", at = @At("RETURN"))
    private static boolean neon$xrayShouldDrawSide(boolean original, BlockState state, BlockState otherState, Direction side) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            XrayModule xray = client.getModuleManager().get(XrayModule.class);
            if (xray != null && xray.isEnabled()) {
                return xray.isVisibleBlock(state.getBlock());
            }
        }
        return original;
    }
}
