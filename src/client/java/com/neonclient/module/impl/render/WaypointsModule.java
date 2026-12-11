package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.config.WorldScope;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.DisconnectEvent;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.WorldDraw;
import com.neonclient.waypoint.Waypoint;
import com.neonclient.waypoint.WaypointManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/**
 * SMP Utility: renders named 3D waypoints with vertical beams, Overworld <-> Nether conversion,
 * distance culling, and automatic Last Death markers persisted per-server/world.
 */
public class WaypointsModule extends Module {
    private final BooleanSetting deathMarker = addSetting(
            new BooleanSetting("DeathMarker", "Automatically save a Last Death waypoint when you die", true)
    );
    private final BooleanSetting netherConvert = addSetting(
            new BooleanSetting("NetherConvert", "Convert Overworld <-> Nether waypoints automatically (8x)", true)
    );
    private final BooleanSetting beams = addSetting(
            new BooleanSetting("Beams", "Draw vertical 3D beacon lines at waypoints", true)
    );
    private final NumberSetting maxDistance = addSetting(
            new NumberSetting("MaxDistance", "Maximum render distance in blocks (0 = unlimited)", 0.0, 0.0, 5000.0, 50.0)
    );

    private boolean wasDead;

    public WaypointsModule() {
        super("Waypoints", "Named 3D waypoints with Overworld/Nether conversion and automatic death markers", Category.RENDER);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        MinecraftClient mc = getMc();
        NeonClient neon = NeonClient.getInstance();
        if (mc == null || neon == null) return;
        WorldScope scope = WorldScope.current(mc);
        if (scope != null) {
            neon.getWaypointManager().loadForWorld(scope.worldKey());
        }
    }

    @EventHandler
    private void onDisconnect(DisconnectEvent event) {
        wasDead = false;
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            neon.getWaypointManager().clearSession();
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        NeonClient neon = NeonClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || neon == null) {
            return;
        }
        WorldScope scope = WorldScope.current(mc);
        if (scope == null) {
            return;
        }
        neon.getWaypointManager().loadForWorld(scope.worldKey());

        boolean dead = mc.player.isDead() || mc.player.getHealth() <= 0.0f;
        if (dead && !wasDead && deathMarker.get()) {
            int dx = mc.player.getBlockX();
            int dy = mc.player.getBlockY();
            int dz = mc.player.getBlockZ();
            String dim = mc.world.getRegistryKey().getValue().toString();
            neon.getWaypointManager().setDeathMarker(scope.worldKey(), dx, dy, dz, dim);
            ChatUtils.warn("Saved Last Death waypoint at " + dx + ", " + dy + ", " + dz + " (" + dim + ")");
        }
        wasDead = dead;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (!beams.get()) return;
        MinecraftClient mc = getMc();
        NeonClient neon = NeonClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || neon == null) return;

        String currentDim = mc.world.getRegistryKey().getValue().toString();
        double limit = maxDistance.get();
        Vec3d playerPos = mc.player.getLerpedPos(event.getTickDelta());

        for (Waypoint wp : neon.getWaypointManager().getAll()) {
            double[] coords = resolveCoords(wp, currentDim);
            if (coords == null) continue;
            double dist = Math.hypot(coords[0] - playerPos.x, coords[2] - playerPos.z);
            if (limit > 0 && dist > limit) continue;
            Vec3d bottom = new Vec3d(coords[0], mc.world.getBottomY(), coords[2]);
            Vec3d top = new Vec3d(coords[0], mc.world.getTopYInclusive(), coords[2]);
            WorldDraw.line(bottom, top, wp.color(), 2.0f);
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        NeonClient neon = NeonClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || neon == null) return;

        String currentDim = mc.world.getRegistryKey().getValue().toString();
        double limit = maxDistance.get();
        double px = mc.player.getX();
        double pz = mc.player.getZ();

        for (Waypoint wp : neon.getWaypointManager().getAll()) {
            double[] coords = resolveCoords(wp, currentDim);
            if (coords == null) continue;
            double dist = Math.hypot(coords[0] - px, coords[2] - pz);
            if (limit > 0 && dist > limit) continue;
            String label = String.format(Locale.ROOT, "%s [%.0fm]", wp.name(), dist);
            WorldDraw.tag(event.getContext(), mc, coords[0], coords[1] + 2.0, coords[2], label, wp.color(), dist);
        }
    }

    private double[] resolveCoords(Waypoint wp, String currentDim) {
        if (netherConvert.get()) {
            return wp.resolveInDimension(currentDim);
        }
        return currentDim.equals(wp.dimension()) ? new double[]{wp.x() + 0.5, wp.y(), wp.z() + 0.5} : null;
    }
}
