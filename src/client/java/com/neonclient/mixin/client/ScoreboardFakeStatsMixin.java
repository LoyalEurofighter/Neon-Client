package com.neonclient.mixin.client;

import com.neonclient.module.impl.misc.FakeStatsModule;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client-side only: lets {@link FakeStatsModule} redraw the sidebar when the server sets it. */
@Mixin(Scoreboard.class)
public abstract class ScoreboardFakeStatsMixin {
    @Inject(method = "setObjectiveSlot", at = @At("HEAD"), cancellable = true)
    private void neon$fakeStats(ScoreboardDisplaySlot slot, ScoreboardObjective objective, CallbackInfo ci) {
        if (FakeStatsModule.redirect((Scoreboard) (Object) this, slot, objective)) {
            ci.cancel();
        }
    }
}
