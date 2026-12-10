package com.neonclient.mixin.client;

import com.neonclient.module.impl.render.FreecamModule;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While freecam is on, your movement keys fly the camera; the real player stands still. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputFreecamMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void neon$freecamNoMove(CallbackInfo ci) {
        if (FreecamModule.active != null) {
            this.playerInput = new PlayerInput(false, false, false, false, false, false, false);
            this.movementVector = Vec2f.ZERO;
        }
    }
}
