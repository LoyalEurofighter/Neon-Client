package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Feature #23: Draggable WASD / Space / LMB / RMB keystrokes overlay. */
public class KeystrokesHudModule extends Module {
    private static final int KEY_SIZE = 20;
    private static final int GAP = 2;

    public final BooleanSetting showMouseButtons = addSetting(new BooleanSetting("ShowMouseButtons", "Show LMB / RMB row", true));
    public final BooleanSetting showSpace = addSetting(new BooleanSetting("ShowSpace", "Show Spacebar row", true));
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", 6.0, 0.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", 230.0, 0.0, 1080.0, 1.0));

    public KeystrokesHudModule() {
        super("KeystrokesHUD", "Draggable WASD, Space, LMB, and RMB live keystrokes overlay", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public int resolveX(MinecraftClient mc) { return Math.max(0, hudX.getInt()); }
    public int resolveY(MinecraftClient mc) { return Math.max(0, hudY.getInt()); }

    public int getWidgetWidth() {
        return KEY_SIZE * 3 + GAP * 2;
    }

    public int getWidgetHeight() {
        int h = KEY_SIZE * 2 + GAP;
        if (showMouseButtons.get()) h += GAP + 16;
        if (showSpace.get()) h += GAP + 14;
        return h;
    }

    private static void drawKey(DrawContext ctx, MinecraftClient mc, int x, int y, int w, int h, String label, boolean pressed, int accent) {
        int bg = pressed ? ((accent & 0x00FFFFFF) | 0xCC000000) : 0xAA0C1018;
        int border = pressed ? (accent | 0xFF000000) : 0x55FFFFFF;
        ctx.fill(x, y, x + w, y + h, bg);
        RenderUtils.drawBorder(ctx, x, y, w, h, border);
        int tw = mc.textRenderer.getWidth(label);
        ctx.drawTextWithShadow(mc.textRenderer, label, x + (w - tw) / 2, y + (h - 8) / 2, pressed ? 0xFFFFFFFF : 0xFFE2E8F0);
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null || mc.options == null) return;
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        int x = resolveX(mc);
        int y = resolveY(mc);
        int fullW = getWidgetWidth();

        boolean wDown = preview || mc.options.forwardKey.isPressed();
        boolean aDown = !preview && mc.options.leftKey.isPressed();
        boolean sDown = !preview && mc.options.backKey.isPressed();
        boolean dDown = !preview && mc.options.rightKey.isPressed();
        boolean lmbDown = !preview && mc.options.attackKey.isPressed();
        boolean rmbDown = !preview && mc.options.useKey.isPressed();
        boolean spDown = !preview && mc.options.jumpKey.isPressed();

        drawKey(ctx, mc, x + KEY_SIZE + GAP, y, KEY_SIZE, KEY_SIZE, "W", wDown, accent);
        int row2Y = y + KEY_SIZE + GAP;
        drawKey(ctx, mc, x, row2Y, KEY_SIZE, KEY_SIZE, "A", aDown, accent);
        drawKey(ctx, mc, x + KEY_SIZE + GAP, row2Y, KEY_SIZE, KEY_SIZE, "S", sDown, accent);
        drawKey(ctx, mc, x + (KEY_SIZE + GAP) * 2, row2Y, KEY_SIZE, KEY_SIZE, "D", dDown, accent);

        int curY = row2Y + KEY_SIZE + GAP;
        if (showMouseButtons.get()) {
            int halfW = (fullW - GAP) / 2;
            drawKey(ctx, mc, x, curY, halfW, 16, "LMB", lmbDown, accent);
            drawKey(ctx, mc, x + halfW + GAP, curY, fullW - halfW - GAP, 16, "RMB", rmbDown, accent);
            curY += 16 + GAP;
        }
        if (showSpace.get()) {
            drawKey(ctx, mc, x, curY, fullW, 14, "───", spDown, accent);
        }
    }
}
