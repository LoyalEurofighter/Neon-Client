package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.DisconnectEvent;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Client-only fading neon 3D motion trail behind the player rendered via {@link WorldDraw}.
 */
public class BreadcrumbsModule extends Module {
    private final NumberSetting maxPoints = addSetting(
            new NumberSetting("MaxPoints", "Maximum trail vertices to keep", 120.0, 20.0, 400.0, 10.0)
    );
    private final NumberSetting lineWidth = addSetting(
            new NumberSetting("LineWidth", "Trail line width", 2.0, 1.0, 4.0, 0.5)
    );
    private final ColorSetting color = addSetting(
            new ColorSetting("Color", "Trail color", 0xFF00E5FF)
    );

    private final Deque<Vec3d> points = new ArrayDeque<>();

    public BreadcrumbsModule() {
        super("Breadcrumbs", "Renders a smooth fading neon 3D motion trail behind you", Category.RENDER);
    }

    @Override
    protected void onDisable() {
        points.clear();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        points.clear();
    }

    @EventHandler
    private void onDisconnect(DisconnectEvent event) {
        points.clear();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) return;
        Vec3d pos = new Vec3d(mc.player.getX(), mc.player.getY() + 0.08, mc.player.getZ());
        Vec3d last = points.peekLast();
        if (last == null || last.squaredDistanceTo(pos) >= 0.04) {
            points.addLast(pos);
            int limit = maxPoints.getInt();
            while (points.size() > limit) {
                points.pollFirst();
            }
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (points.size() < 2) return;
        int total = points.size();
        int rgb = color.get() & 0x00FFFFFF;
        float width = lineWidth.getFloat();
        Vec3d prev = null;
        int idx = 0;
        for (Vec3d pt : points) {
            if (prev != null) {
                float t = (float) idx / (float) total;
                int alpha = Math.max(24, Math.min(255, Math.round(t * 235.0f)));
                WorldDraw.line(prev, pt, (alpha << 24) | rgb, width);
            }
            prev = pt;
            idx++;
        }
    }
}
