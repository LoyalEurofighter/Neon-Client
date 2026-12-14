package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Feature #55: Draws the 16-block activation ring and 9x9x9 spawn box around nearby Mob Spawners. */
public class SpawnerRadiusPreviewModule extends Module {
    public static final double ACTIVATION_RADIUS = 16.0;

    public final NumberSetting scanRange = addSetting(new NumberSetting("ScanRange", "Search radius for spawners (blocks)", 24.0, 8.0, 48.0, 2.0));
    public final BooleanSetting showSpawnBox = addSetting(new BooleanSetting("SpawnBox", "Draw 9x3x9 mob spawn volume", true));
    public final BooleanSetting showActivationRing = addSetting(new BooleanSetting("ActivationRing", "Draw 16-block player activation ring", true));
    public final ColorSetting activeColor = addSetting(new ColorSetting("ActiveColor", "Color when player is within 16 blocks", 0xFF22C55E));
    public final ColorSetting inactiveColor = addSetting(new ColorSetting("InactiveColor", "Color when spawner is inactive (>16 blocks)", 0xFFEF4444));

    public SpawnerRadiusPreviewModule() {
        super("SpawnerRadiusPreview", "Draws 16-block activation ring and 9x3x9 spawn box around Mob Spawners", Category.RENDER);
    }

    public static boolean isWithinActivationRange(double dx, double dy, double dz) {
        return (dx * dx + dy * dy + dz * dz) <= (ACTIVATION_RADIUS * ACTIVATION_RADIUS);
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) return;

        int r = scanRange.getInt();
        BlockPos origin = mc.player.getBlockPos();
        int minY = Math.max(mc.world.getBottomY(), origin.getY() - 16);
        int maxY = Math.min(mc.world.getTopYInclusive(), origin.getY() + 16);

        for (int x = origin.getX() - r; x <= origin.getX() + r; x++) {
            for (int z = origin.getZ() - r; z <= origin.getZ() + r; z++) {
                for (int y = minY; y <= maxY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) continue;

                    double cx = x + 0.5;
                    double cy = y + 0.5;
                    double cz = z + 0.5;
                    boolean active = isWithinActivationRange(mc.player.getX() - cx, mc.player.getY() - cy, mc.player.getZ() - cz);
                    int color = active ? activeColor.get() : inactiveColor.get();

                    if (showSpawnBox.get()) {
                        WorldDraw.box(new Box(x - 4.0, y - 1.0, z - 4.0, x + 5.0, y + 2.0, z + 5.0), color);
                    }
                    if (showActivationRing.get()) {
                        int segs = 32;
                        for (int i = 0; i < segs; i++) {
                            double a1 = (Math.PI * 2.0 * i) / segs;
                            double a2 = (Math.PI * 2.0 * (i + 1)) / segs;
                            Vec3d p1 = new Vec3d(cx + Math.cos(a1) * ACTIVATION_RADIUS, cy, cz + Math.sin(a1) * ACTIVATION_RADIUS);
                            Vec3d p2 = new Vec3d(cx + Math.cos(a2) * ACTIVATION_RADIUS, cy, cz + Math.sin(a2) * ACTIVATION_RADIUS);
                            WorldDraw.line(p1, p2, color, 1.5f);
                        }
                    }
                }
            }
        }
    }
}
