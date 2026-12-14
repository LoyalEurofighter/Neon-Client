package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * World map overlay: shows the bundled map image (a +-48 000 block square around 0,0) as a minimap in a screen
 * corner and marks where you are. Either the whole map, or a zoomed view that follows you.
 */
public class WorldMapModule extends Module {
    public enum Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    public enum Mode { FULL, ZOOM }

    private static final Identifier MAP = Identifier.of("neon-client", "textures/gui/worldmap.png");
    private static final int TEX = 768;
    /** Half width of the image in blocks (the image covers -HALF..HALF on both axes). */
    private static final double HALF = 48026.0;

    private final EnumSetting<Mode> mode = addSetting(
            new EnumSetting<>("Mode", "FULL = whole map, ZOOM = zoomed view that follows you", Mode.FULL)
    );
    private final NumberSetting zoomSpan = addSetting(
            new NumberSetting("ZoomSpan", "Blocks across the zoomed view", 20000.0, 2000.0, 96000.0, 1000.0)
    );
    private final EnumSetting<Corner> corner = addSetting(
            new EnumSetting<>("Corner", "Where the map sits on the screen", Corner.BOTTOM_LEFT)
    );
    private final NumberSetting offsetX = addSetting(new NumberSetting("OffsetX", "Distance from the screen edge", 8.0, 0.0, 300.0, 1.0));
    private final NumberSetting offsetY = addSetting(new NumberSetting("OffsetY", "Distance from the screen edge", 8.0, 0.0, 300.0, 1.0));
    private final NumberSetting size = addSetting(new NumberSetting("Size", "Map size in pixels", 120.0, 60.0, 300.0, 5.0));
    private final BooleanSetting coords = addSetting(new BooleanSetting("Coords", "Show your X / Z under the map", true));
    private final BooleanSetting overworldOnly = addSetting(
            new BooleanSetting("OverworldOnly", "Only show the map in the Overworld", true)
    );

    public WorldMapModule() {
        super("WorldMap", "Minimap of the world image with your position on it", Category.WIND);
        zoomSpan.visibleWhen(() -> mode.get() == Mode.ZOOM);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.options.hudHidden) {
            return;
        }
        if (overworldOnly.get() && mc.world.getRegistryKey() != World.OVERWORLD) {
            return;
        }
        DrawContext ctx = event.getContext();
        int s = size.getInt();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int ox = offsetX.getInt();
        int oy = offsetY.getInt();
        int x = switch (corner.get()) {
            case TOP_LEFT, BOTTOM_LEFT -> ox;
            default -> sw - s - ox;
        };
        int y = switch (corner.get()) {
            case TOP_LEFT, TOP_RIGHT -> oy;
            default -> sh - s - oy - (coords.get() ? 12 : 0);
        };

        double px = mc.player.getX();
        double pz = mc.player.getZ();
        // pixel position of the player in the 768 x 768 texture
        double tx = (px + HALF) / (2 * HALF) * TEX;
        double tz = (pz + HALF) / (2 * HALF) * TEX;

        int region;
        int u;
        int v;
        if (mode.get() == Mode.ZOOM) {
            region = (int) Math.max(16, Math.min(TEX, zoomSpan.get() / (2 * HALF) * TEX));
            u = (int) Math.max(0, Math.min(TEX - region, Math.round(tx - region / 2.0)));
            v = (int) Math.max(0, Math.min(TEX - region, Math.round(tz - region / 2.0)));
        } else {
            region = TEX;
            u = 0;
            v = 0;
        }

        // frame + map
        ctx.fill(x - 2, y - 2, x + s + 2, y + s + 2, 0xCC0B0D12);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, MAP, x, y, (float) u, (float) v, s, s, region, region, TEX, TEX);

        // player marker (clamped to the edge if you are outside the image)
        double fx = (tx - u) / region * s;
        double fy = (tz - v) / region * s;
        boolean outside = fx < 0 || fy < 0 || fx > s || fy > s;
        int mx = x + (int) Math.max(2, Math.min(s - 2, fx));
        int my = y + (int) Math.max(2, Math.min(s - 2, fy));
        double yaw = Math.toRadians(mc.player.getYaw());
        // navigation arrow pointing the way you are looking (yaw 0 = south = down on the map)
        double fxv = -Math.sin(yaw);
        double fyv = Math.cos(yaw);
        double rxv = Math.cos(yaw);
        double ryv = Math.sin(yaw);
        int fill = outside ? 0xFFFF5555 : 0xFF38BDF8;
        for (int dy = -12; dy <= 12; dy++) {
            for (int dx = -12; dx <= 12; dx++) {
                double fa = dx * fxv + dy * fyv;
                double fb = dx * rxv + dy * ryv;
                int col;
                if (inArrow(fa, fb, 4.4, 8.5, 6.5, 3.0)) {
                    col = fill;
                } else if (inArrow(fa, fb, 6.2, 11.0, 8.8, 4.0)) {
                    col = 0xFF0B0D12;
                } else {
                    continue;
                }
                ctx.fill(mx + dx, my + dy, mx + dx + 1, my + dy + 1, col);
            }
        }

        if (coords.get()) {
            String text = (int) px + ", " + (int) pz + (outside ? " (outside map)" : "");
            ctx.drawTextWithShadow(mc.textRenderer, text, x, y + s + 4, 0xFFE6EAF2);
        }
    }

    /**
     * Arrowhead in (forward, side) coordinates: tip at {@code tip} ahead, the two back corners {@code back} behind
     * and {@code wing} to each side, with a notch {@code notch} behind the centre.
     */
    private static boolean inArrow(double a, double b, double notch, double tip, double back, double wing) {
        // tip (tip,0), left (-back,-wing*2), notch (-notch*0.45,0), right (-back,wing*2)
        double w = wing * 2.0;
        return inTri(a, b, tip, 0, -back, -w, -notch * 0.45, 0) || inTri(a, b, tip, 0, -notch * 0.45, 0, -back, w);
    }

    private static boolean inTri(double px, double py, double ax, double ay, double bx, double by, double cx, double cy) {
        double d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by);
        double d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy);
        double d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay);
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
        boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }
}
