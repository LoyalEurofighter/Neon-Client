package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.entity.Entity;
import net.minecraft.util.Util;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Small helpers for drawing world-space things (boxes, labels, lines) on the 2D overlay. */
public final class WorldDraw {
    private static final java.util.List<int[]> TAKEN = new java.util.ArrayList<>();
    private static long lastTagNs;

    private WorldDraw() {
    }

    /** Opacity for something at this distance: crisp when close, faint (never invisible) when far. */
    public static int fadeAlpha(double dist) {
        double t = Math.max(0.0, Math.min(1.0, (dist - 24.0) / 140.0));
        return (int) Math.round(255.0 - t * 150.0);
    }

    /**
     * Clean floating tag: small dark pill with a colored accent bar, fading with distance. Tags that would sit on
     * top of each other are pushed upwards instead, so close groups stay readable.
     */
    public static void tag(DrawContext ctx, MinecraftClient mc, double x, double y, double z, String text, int color, double dist) {
        ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(x, y, z, width(mc), height(mc));
        if (pt == null) {
            return;
        }
        long now = Util.getMeasuringTimeNano();
        if (now - lastTagNs > 6_000_000L) {
            TAKEN.clear(); // a new frame started
        }
        lastTagNs = now;
        float s = 0.8f;
        int tw = mc.textRenderer.getWidth(text);
        int w = Math.round((tw + 10) * s);
        int h = Math.round(12 * s) + 2;
        int bx = Math.round(pt.x()) - w / 2;
        int by = Math.round(pt.y()) - h;
        for (int guard = 0; guard < 12; guard++) {
            boolean hit = false;
            for (int[] r : TAKEN) {
                if (bx < r[2] && bx + w > r[0] && by < r[3] && by + h > r[1]) {
                    by = r[1] - h - 1;
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                break;
            }
        }
        TAKEN.add(new int[]{bx, by, bx + w, by + h});
        int a = fadeAlpha(dist);
        int bg = ((Math.min(200, a) * 7 / 10) << 24) | 0x0A0E14;
        ctx.fill(bx, by, bx + w, by + h, bg);
        ctx.fill(bx, by, bx + 2, by + h, alpha(color, a));
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(bx + 5 * s, by + 2.0f);
        m.scale(s, s);
        ctx.drawTextWithShadow(mc.textRenderer, text, 0, 0, alpha(color, Math.max(150, a)));
        m.popMatrix();
    }

    public static int width(MinecraftClient mc) {
        return mc.getWindow().getScaledWidth();
    }

    public static int height(MinecraftClient mc) {
        return mc.getWindow().getScaledHeight();
    }

    /** Entity bounding box at the interpolated (smooth) position. */
    public static Box lerpedBox(Entity e, float tickDelta) {
        Vec3d p = e.getLerpedPos(tickDelta);
        double hw = e.getWidth() / 2.0;
        return new Box(p.x - hw, p.y, p.z - hw, p.x + hw, p.y + e.getHeight(), p.z + hw);
    }

    /**
     * Real in-world outline (vanilla gizmo renderer, drawn through walls), like Anubis does. Only call this from a
     * {@code Render3DEvent} handler. Lines get slightly thinner and the fill fainter with distance.
     */
    public static void box(Box b, int argb) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        double d = b.getCenter().distanceTo(cam);
        int a = argb >>> 24;
        if (a < 8) {
            return;
        }
        float width = (float) Math.max(1.2, 2.4 - d / 120.0);
        int fill = (argb & 0x00FFFFFF) | (Math.round(a * 0.14f) << 24);
        GizmoDrawing.box(b, DrawStyle.filledAndStroked(argb, width, fill)).ignoreOcclusion();
    }

    /** Line in world space through walls. Only call this from a {@code Render3DEvent} handler. */
    public static void line(Vec3d from, Vec3d to, int argb, float width) {
        GizmoDrawing.line(from, to, argb, width).ignoreOcclusion();
    }

    /**
     * Tracer from the crosshair (a small ring around it, so lines do not pile up into one point) or from the bottom
     * of the screen to a world point. Only call this from a {@code Render3DEvent} handler.
     */
    public static void tracer(MinecraftClient mc, boolean fromBottom, double x, double y, double z, int argb) {
        Camera cam = mc.gameRenderer.getCamera();
        Vec3d eye = cam.getCameraPos();
        Vec3d fwd = Vec3d.fromPolar(cam.getPitch(), cam.getYaw());
        Vec3d up = Vec3d.fromPolar(cam.getPitch() - 90.0f, cam.getYaw());
        Vec3d target = new Vec3d(x, y, z);
        Vec3d s0 = eye.add(fwd);
        Vec3d start;
        if (fromBottom) {
            start = s0.subtract(up.multiply(0.45));
        } else {
            Vec3d toT = target.subtract(s0);
            Vec3d lateral = toT.subtract(fwd.multiply(toT.dotProduct(fwd)));
            start = lateral.lengthSquared() > 1.0E-6 ? s0.add(lateral.normalize().multiply(0.07)) : s0;
        }
        line(start, target, argb, 1.4f);
    }

    /** Dark pill with text, centered on the point. */
    public static void label(DrawContext ctx, MinecraftClient mc, double x, double y, double z, String text, int color) {
        ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(x, y, z, width(mc), height(mc));
        if (pt == null) {
            return;
        }
        int tw = mc.textRenderer.getWidth(text);
        int bx = Math.round(pt.x()) - tw / 2 - 3;
        int by = Math.round(pt.y()) - 12;
        ctx.fill(bx, by, bx + tw + 6, by + 12, 0xB00A0E14);
        ctx.drawTextWithShadow(mc.textRenderer, text, bx + 3, by + 2, color | 0xFF000000);
    }

    public static int alpha(int rgb, int a) {
        return (rgb & 0x00FFFFFF) | (a << 24);
    }
}
