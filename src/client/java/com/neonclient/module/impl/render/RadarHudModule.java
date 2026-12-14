package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import com.neonclient.waypoint.Waypoint;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Compact draggable Liquid Glass radar showing nearby players, friends (green), mobs,
 * and active world waypoints rotated to player yaw (respects F1/F3/Panic).
 */
public class RadarHudModule extends Module {
    public final NumberSetting size = addSetting(new NumberSetting("Size", "Radar box size in pixels", 88.0, 56.0, 140.0, 4.0));
    public final NumberSetting range = addSetting(new NumberSetting("Range", "Radar detection radius in blocks", 64.0, 24.0, 160.0, 8.0));
    public final BooleanSetting players = addSetting(new BooleanSetting("Players", "Show nearby players", true));
    public final BooleanSetting hostiles = addSetting(new BooleanSetting("Hostiles", "Show hostile mobs", true));
    public final BooleanSetting passives = addSetting(new BooleanSetting("Passives", "Show passive mobs", false));
    public final BooleanSetting waypoints = addSetting(new BooleanSetting("Waypoints", "Show saved waypoints", true));

    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "Radar X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "Radar Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0));

    public RadarHudModule() {
        super("RadarHUD", "Compact draggable entity & waypoint radar HUD", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public int getWidgetSize() {
        return size.getInt();
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledWidth() - getWidgetSize() - 8);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledHeight() - getWidgetSize() - 8);
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) return;
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        int s = getWidgetSize();
        int x = resolveX(mc);
        int y = resolveY(mc);
        int cx = x + s / 2;
        int cy = y + s / 2;
        int radius = s / 2 - 4;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, s, s, accent, false);
        // Crosshairs
        ctx.fill(cx, y + 3, cx + 1, y + s - 3, 0x33FFFFFF);
        ctx.fill(x + 3, cy, x + s - 3, cy + 1, 0x33FFFFFF);

        if (mc.player != null && mc.world != null) {
            double maxRange = Math.max(8.0, range.get());
            double yawRad = Math.toRadians(mc.player.getYaw());
            double cos = Math.cos(yawRad);
            double sin = Math.sin(yawRad);
            double px = mc.player.getX();
            double pz = mc.player.getZ();

            FriendManager friends = neon != null ? neon.getFriendManager() : null;
            for (Entity entity : mc.world.getEntities()) {
                if (entity == mc.player || !entity.isAlive()) continue;
                int dotColor = 0;
                if (entity instanceof PlayerEntity p) {
                    if (!players.get()) continue;
                    boolean isFriend = friends != null && friends.isFriend(p.getGameProfile().name());
                    dotColor = isFriend ? 0xFF22C55E : 0xFFEF4444;
                } else if (entity instanceof HostileEntity) {
                    if (!hostiles.get()) continue;
                    dotColor = 0xFFF59E0B;
                } else if (entity instanceof PassiveEntity) {
                    if (!passives.get()) continue;
                    dotColor = 0xFF94A3B8;
                } else {
                    continue;
                }
                plotDot(ctx, cx, cy, radius, entity.getX() - px, entity.getZ() - pz, cos, sin, maxRange, dotColor);
            }

            if (waypoints.get() && neon != null && neon.getWaypointManager() != null) {
                String currentDim = mc.world.getRegistryKey().getValue().toString();
                for (Waypoint wp : neon.getWaypointManager().getAll()) {
                    double[] coords = wp.resolveInDimension(currentDim);
                    if (coords == null) continue;
                    plotDot(ctx, cx, cy, radius, coords[0] - px, coords[2] - pz, cos, sin, maxRange, wp.color());
                }
            }
        } else if (preview) {
            ctx.fill(cx + 12, cy - 10, cx + 15, cy - 7, 0xFF22C55E);
            ctx.fill(cx - 16, cy + 8, cx - 13, cy + 11, 0xFFEF4444);
            ctx.fill(cx + 6, cy + 14, cx + 9, cy + 17, 0xFF00E5FF);
        }

        // Player center dot
        ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
    }

    private static void plotDot(
            DrawContext ctx, int cx, int cy, int radius,
            double dx, double dz, double cos, double sin,
            double maxRange, int color
    ) {
        double rotX = -(dx * cos + dz * sin);
        double rotY = -(dz * cos - dx * sin);
        double scale = radius / maxRange;
        int px = (int) Math.round(rotX * scale);
        int py = (int) Math.round(rotY * scale);
        if (Math.abs(px) > radius || Math.abs(py) > radius) {
            return;
        }
        ctx.fill(cx + px - 1, cy + py - 1, cx + px + 2, cy + py + 2, color);
    }
}
