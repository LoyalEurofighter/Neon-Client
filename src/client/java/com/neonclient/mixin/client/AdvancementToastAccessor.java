package com.neonclient.mixin.client;

import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.client.toast.AdvancementToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes private {@code advancement} field on {@link AdvancementToast} for chat redirect. */
@Mixin(AdvancementToast.class)
public interface AdvancementToastAccessor {
    @Accessor("advancement")
    AdvancementEntry neon$getAdvancement();
}
