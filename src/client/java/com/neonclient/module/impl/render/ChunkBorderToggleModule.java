package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/** Feature #56: Clean neon chunk-border overlay without full vanilla F3+G visual clutter. */
public class ChunkBorderToggleModule extends Module {
    public final ColorSetting cornerColor = addSetting(new ColorSetting("CornerColor", "Vertical chunk corner pillar color", 0xFFFF3344));
    public final ColorSetting gridColor = addSetting(new ColorSetting("GridColor", "Horizontal sub-chunk ring color", 0xAA00E5FF));
    public final NumberSetting verticalSpan = addSetting(new NumberSetting("VerticalSpan", "Blocks above and below player to render", 24.0, 8.0, 64.0, 4.0));

    public ChunkBorderToggleModule() {
        super("ChunkBorder", "Clean neon chunk-border overlay without full F3+G clutter", Category.RENDER);
    }

    public static int chunkOriginCoord(int blockCoord) {
        return Math.floorDiv(blockCoord, 16) * 16;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) return;

        int minX = chunkOriginCoord((int) Math.floor(mc.player.getX()));
        int minZ = chunkOriginCoord((int) Math.floor(mc.player.getZ()));
        int maxX = minX + 16;
        int maxZ = minZ + 16;

        int py = (int) Math.floor(mc.player.getY());
        int span = verticalSpan.getInt();
        int minY = Math.max(mc.world.getBottomY(), py - span);
        int maxY = Math.min(mc.world.getTopYInclusive(), py + span);

        int cCol = cornerColor.get();
        int gCol = gridColor.get();

        // 4 corner vertical pillars
        WorldDraw.line(new Vec3d(minX, minY, minZ), new Vec3d(minX, maxY, minZ), cCol, 2.0f);
        WorldDraw.line(new Vec3d(maxX, minY, minZ), new Vec3d(maxX, maxY, minZ), cCol, 2.0f);
        WorldDraw.line(new Vec3d(minX, minY, maxZ), new Vec3d(minX, maxY, maxZ), cCol, 2.0f);
        WorldDraw.line(new Vec3d(maxX, minY, maxZ), new Vec3d(maxX, maxY, maxZ), cCol, 2.0f);

        // Horizontal rings every 4 blocks
        int startY = Math.floorDiv(minY, 4) * 4;
        for (int y = startY; y <= maxY; y += 4) {
            WorldDraw.line(new Vec3d(minX, y, minZ), new Vec3d(maxX, y, minZ), gCol, 1.2f);
            WorldDraw.line(new Vec3d(maxX, y, minZ), new Vec3d(maxX, y, maxZ), gCol, 1.2f);
            WorldDraw.line(new Vec3d(maxX, y, maxZ), new Vec3d(minX, y, maxZ), gCol, 1.2f);
            WorldDraw.line(new Vec3d(minX, y, maxZ), new Vec3d(minX, y, minZ), gCol, 1.2f);
        }
    }
}
