package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.RenderCrosshairEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.sound.SoundEvents;

/**
 * Client-only custom dynamic crosshair with vanilla crosshair suppression (automatically hidden
 * on F1, F3, open screens, and Panic) plus optional hitmarker flash and sound.
 */
public class CustomCrosshairModule extends Module {
    private final NumberSetting length = addSetting(new NumberSetting("Length", "Crosshair arm length in pixels", 5.0, 1.0, 14.0, 1.0));
    private final NumberSetting thickness = addSetting(new NumberSetting("Thickness", "Crosshair arm thickness in pixels", 1.0, 1.0, 4.0, 1.0));
    private final NumberSetting gap = addSetting(new NumberSetting("Gap", "Center gap in pixels", 3.0, 0.0, 12.0, 1.0));
    private final BooleanSetting centerDot = addSetting(new BooleanSetting("CenterDot", "Draw a center dot", true));
    private final BooleanSetting outline = addSetting(new BooleanSetting("Outline", "Draw a 1px dark outline around the crosshair", true));
    private final BooleanSetting dynamicGap = addSetting(new BooleanSetting("DynamicGap", "Expand gap slightly while moving or swinging", true));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Crosshair color", 0xFF00E5FF));

    private final BooleanSetting hitmarker = addSetting(new BooleanSetting("Hitmarker", "Flash a diagonal X hitmarker when attacking", true));
    private final ColorSetting hitmarkerColor = addSetting(new ColorSetting("HitmarkerColor", "Hitmarker color", 0xFFFF3344));
    private final BooleanSetting hitmarkerSound = addSetting(new BooleanSetting("HitmarkerSound", "Play a subtle click sound on hit", false));

    private long lastHitMs;

    public CustomCrosshairModule() {
        super("CustomCrosshair", "Dynamic custom crosshair with vanilla suppression and hitmarkers", Category.RENDER);
        hitmarkerColor.visibleWhen(hitmarker::get);
        hitmarkerSound.visibleWhen(hitmarker::get);
    }

    @Override
    protected void onDisable() {
        lastHitMs = 0L;
    }

    @EventHandler
    private void onRenderCrosshair(RenderCrosshairEvent event) {
        event.cancel();
    }

    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (!hitmarker.get()) {
            return;
        }
        if (event.getPacket() instanceof PlayerInteractEntityC2SPacket) {
            lastHitMs = System.currentTimeMillis();
            if (hitmarkerSound.get()) {
                MinecraftClient mc = getMc();
                if (mc != null && mc.player != null) {
                    mc.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.25f, 1.6f);
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        if (!mc.options.getPerspective().isFirstPerson()) {
            return;
        }

        DrawContext ctx = event.getContext();
        int cx = mc.getWindow().getScaledWidth() / 2;
        int cy = mc.getWindow().getScaledHeight() / 2;

        int len = length.getInt();
        int thick = thickness.getInt();
        int halfThick = thick / 2;
        int g = gap.getInt();
        if (dynamicGap.get()) {
            double speed = Math.hypot(mc.player.getVelocity().x, mc.player.getVelocity().z);
            g += (int) Math.min(5, Math.round(speed * 10.0));
            if (mc.player.handSwinging) {
                g += 2;
            }
        }

        int argb = 0xFF000000 | (color.get() & 0xFFFFFF);
        int bg = 0xCC000000;

        // Top, Bottom, Left, Right arms
        drawArm(ctx, cx - halfThick, cy - g - len, thick, len, argb, bg);
        drawArm(ctx, cx - halfThick, cy + g + 1, thick, len, argb, bg);
        drawArm(ctx, cx - g - len, cy - halfThick, len, thick, argb, bg);
        drawArm(ctx, cx + g + 1, cy - halfThick, len, thick, argb, bg);

        if (centerDot.get()) {
            drawArm(ctx, cx - halfThick, cy - halfThick, thick, thick, argb, bg);
        }

        // Hitmarker diagonal flash (180ms decay)
        if (hitmarker.get() && lastHitMs > 0L) {
            long elapsed = System.currentTimeMillis() - lastHitMs;
            if (elapsed < 180L) {
                float alpha = 1.0f - (elapsed / 180.0f);
                int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0f)));
                int hmColor = (a << 24) | (hitmarkerColor.get() & 0xFFFFFF);
                for (int i = 3; i <= 6; i++) {
                    ctx.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, hmColor);
                    ctx.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, hmColor);
                    ctx.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, hmColor);
                    ctx.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, hmColor);
                }
            }
        }
    }

    private void drawArm(DrawContext ctx, int x, int y, int w, int h, int color, int outlineColor) {
        if (outline.get()) {
            ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, outlineColor);
        }
        ctx.fill(x, y, x + w, y + h, color);
    }
}
