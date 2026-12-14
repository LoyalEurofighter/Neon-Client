package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;

/** Feature #19: Mini 3D player paper-doll HUD widget rendered via {@link InventoryScreen#drawEntity}. */
public class PaperDollModule extends Module {
    public final NumberSetting scale = addSetting(
            new NumberSetting("Scale", "Paper doll entity scale", 26.0, 14.0, 52.0, 1.0)
    );
    public final BooleanSetting onlyWhenMoving = addSetting(
            new BooleanSetting("OnlyWhenMoving", "Only show while sprinting, sneaking, gliding, or moving", false)
    );
    public final BooleanSetting showBackground = addSetting(
            new BooleanSetting("ShowBackground", "Draw subtle liquid glass backing frame", false)
    );
    public final BooleanSetting mirrorYaw = addSetting(
            new BooleanSetting("MirrorYaw", "Angle the doll toward movement", true)
    );
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", 8.0, 0.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", 150.0, 0.0, 1080.0, 1.0));

    public PaperDollModule() {
        super("PaperDoll", "Compact draggable 3D player model HUD showing pose and armor", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public static int computeBoxWidth(double scale) {
        return Math.max(34, (int) Math.round(scale * 1.9));
    }

    public static int computeBoxHeight(double scale) {
        return Math.max(52, (int) Math.round(scale * 2.75));
    }

    public static boolean shouldShowForActivity(
            boolean onlyWhenMoving,
            boolean sprinting,
            boolean sneaking,
            boolean gliding,
            boolean swimming,
            double horizontalSpeedSq
    ) {
        if (!onlyWhenMoving) {
            return true;
        }
        return sprinting || sneaking || gliding || swimming || horizontalSpeedSq > 1.0E-4;
    }

    public int resolveX(MinecraftClient mc) {
        return Math.max(0, hudX.getInt());
    }

    public int resolveY(MinecraftClient mc) {
        return Math.max(0, hudY.getInt());
    }

    public int getWidgetWidth() {
        return computeBoxWidth(scale.get());
    }

    public int getWidgetHeight() {
        return computeBoxHeight(scale.get());
    }

    public boolean shouldRenderLive(MinecraftClient mc) {
        if (mc == null || mc.player == null) {
            return false;
        }
        var vel = mc.player.getVelocity();
        double hSq = vel.x * vel.x + vel.z * vel.z;
        return shouldShowForActivity(
                onlyWhenMoving.get(),
                mc.player.isSprinting(),
                mc.player.isSneaking(),
                mc.player.isGliding(),
                mc.player.isSwimming(),
                hSq
        );
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null || mc.player == null) {
            return;
        }
        if (!preview && !shouldRenderLive(mc)) {
            return;
        }
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth();
        int h = getWidgetHeight();
        int size = scale.getInt();

        if (showBackground.get()) {
            HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
            int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
        }

        float lookX = mirrorYaw.get() ? (x + w * 0.5f - 28.0f) : (x + w * 0.5f + 16.0f);
        float lookY = y + h * 0.28f;
        try {
            InventoryScreen.drawEntity(ctx, x, y, x + w, y + h, size, 0.0625f, lookX, lookY, mc.player);
        } catch (Throwable ignored) {
            // Skip frame if entity state isn't ready
        }
    }
}
