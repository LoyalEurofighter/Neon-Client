package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.misc.ChatSearchModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Adds a Ctrl+F search overlay to {@link ChatScreen} when {@link ChatSearchModule} is enabled. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
    @Unique
    private boolean neon$searchOpen = false;
    @Unique
    private String neon$searchQuery = "";

    protected ChatScreenMixin(Text title) {
        super(title);
    }

    @Unique
    private ChatSearchModule neon$getSearchModule() {
        NeonClient neon = NeonClient.getInstance();
        return neon != null ? neon.getModuleManager().get(ChatSearchModule.class) : null;
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void neon$onKeyPressed(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
        ChatSearchModule mod = neon$getSearchModule();
        if (mod == null || !mod.isEnabled()) {
            neon$searchOpen = false;
            return;
        }
        int key = input.key();
        boolean ctrl = input.hasCtrl();
        if (ctrl && key == GLFW.GLFW_KEY_F) {
            neon$searchOpen = !neon$searchOpen;
            if (!neon$searchOpen) {
                neon$searchQuery = "";
            }
            cir.setReturnValue(true);
            return;
        }
        if (!neon$searchOpen) {
            return;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            neon$searchOpen = false;
            neon$searchQuery = "";
            cir.setReturnValue(true);
        } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!neon$searchQuery.isEmpty()) {
                neon$searchQuery = neon$searchQuery.substring(0, neon$searchQuery.length() - 1);
            }
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean charTyped(CharInput input) {
        ChatSearchModule mod = neon$getSearchModule();
        if (neon$searchOpen && mod != null && mod.isEnabled()) {
            if (input.isValidChar() && neon$searchQuery.length() < 64) {
                neon$searchQuery += input.asString();
            }
            return true;
        }
        return super.charTyped(input);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void neon$renderChatSearch(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ChatSearchModule mod = neon$getSearchModule();
        if (!neon$searchOpen || mod == null || !mod.isEnabled()) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;

        List<String> matches = mod.search(neon$searchQuery, 8);
        int panelW = Math.min(360, this.width - 20);
        int rowH = 12;
        int panelH = 22 + (matches.isEmpty() ? 0 : (matches.size() * rowH + 6));
        int x = 8;
        int y = Math.max(8, this.height - panelH - 34);

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, panelW, panelH, accent, false);
        String bar = "Chat Search (Ctrl+F): " + (neon$searchQuery.isEmpty() ? "_" : neon$searchQuery + "_");
        ctx.drawTextWithShadow(mc.textRenderer, bar, x + 6, y + 6, 0xFFF5F8FC);

        int ry = y + 22;
        for (String line : matches) {
            String trimmed = mc.textRenderer.trimToWidth(line, panelW - 12);
            ctx.drawTextWithShadow(mc.textRenderer, trimmed, x + 6, ry, 0xFFCBD5E1);
            ry += rowH;
        }
    }
}
