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

/** While freecam is on, your movement keys fly the camera; the real player stands still (or keeps walking). */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputFreecamMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void neon$freecamNoMove(CallbackInfo ci) {
        FreecamModule freecam = FreecamModule.active;
        if (freecam == null) {
            return;
        }
        boolean[] w = freecam.walkState();
        if (w == null) {
            this.playerInput = new PlayerInput(false, false, false, false, false, false, false);
            this.movementVector = Vec2f.ZERO;
            return;
        }
        this.playerInput = new PlayerInput(w[0], w[1], w[2], w[3], w[4], w[5], w[6]);
        float ahead = (w[0] ? 1.0f : 0.0f) - (w[1] ? 1.0f : 0.0f);
        float side = (w[2] ? 1.0f : 0.0f) - (w[3] ? 1.0f : 0.0f);
        this.movementVector = new Vec2f(side, ahead).normalize();
    }
}
