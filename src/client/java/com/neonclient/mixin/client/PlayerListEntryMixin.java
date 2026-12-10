package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NameProtectModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client-side only: swaps the local player's tab list name for {@link NameProtectModule}'s version. */
@Mixin(PlayerListEntry.class)
public abstract class PlayerListEntryMixin {
    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void neon$nameProtect(CallbackInfoReturnable<Text> cir) {
        NeonClient neon = NeonClient.getInstance();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (neon == null || mc == null || mc.player == null) {
            return;
        }
        NameProtectModule module = neon.getModuleManager().get(NameProtectModule.class);
        if (module == null || !module.isEnabled()) {
            return;
        }
        PlayerListEntry self = (PlayerListEntry) (Object) this;
        String name = self.getProfile().name();
        if (name != null && name.equals(mc.player.getGameProfile().name())) {
            Text replaced = module.buildName();
            if (replaced != null) {
                cir.setReturnValue(replaced);
            }
        }
    }
}
