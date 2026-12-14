package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;

/** Feature #57: Draws red (always spawnable) and yellow (night-only) X markers on blocks where hostile mobs can spawn. */
public class LightLevelOverlayModule extends Module {
    public final NumberSetting radius = addSetting(new NumberSetting("Radius", "Horizontal scan radius (blocks)", 10.0, 4.0, 20.0, 1.0));
    public final ColorSetting alwaysSpawnColor = addSetting(new ColorSetting("AlwaysSpawn", "Marker color when block & sky light are 0", 0xFFFF3333));
    public final ColorSetting nightSpawnColor = addSetting(new ColorSetting("NightSpawn", "Marker color when block light is 0 (night spawn)", 0xFFFACC15));

    public LightLevelOverlayModule() {
        super("LightLevelOverlay", "Marks blocks with red/yellow X overlays where hostile mobs can spawn (light == 0)", Category.RENDER);
    }

    /** Returns 2 = always spawnable (red), 1 = night spawnable (yellow), 0 = safe. */
    public static int classifySpawnRisk(int blockLight, int skyLight) {
        if (blockLight > 0) return 0;
        return skyLight == 0 ? 2 : 1;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) return;

        int r = radius.getInt();
        BlockPos origin = mc.player.getBlockPos();
        int red = alwaysSpawnColor.get();
        int yellow = nightSpawnColor.get();

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -4; dy <= 4; dy++) {
                    BlockPos floorPos = origin.add(dx, dy, dz);
                    BlockPos airPos = floorPos.up();
                    BlockState floor = mc.world.getBlockState(floorPos);
                    if (!floor.isSideSolidFullSquare(mc.world, floorPos, Direction.UP)) continue;
                    if (!mc.world.getBlockState(airPos).isAir()) continue;

                    int blockLight = mc.world.getLightLevel(LightType.BLOCK, airPos);
                    int skyLight = mc.world.getLightLevel(LightType.SKY, airPos);
                    int risk = classifySpawnRisk(blockLight, skyLight);
                    if (risk == 0) continue;

                    int color = risk == 2 ? red : yellow;
                    double y = floorPos.getY() + 1.02;
                    double x1 = floorPos.getX() + 0.2;
                    double x2 = floorPos.getX() + 0.8;
                    double z1 = floorPos.getZ() + 0.2;
                    double z2 = floorPos.getZ() + 0.8;
                    WorldDraw.line(new Vec3d(x1, y, z1), new Vec3d(x2, y, z2), color, 1.6f);
                    WorldDraw.line(new Vec3d(x2, y, z1), new Vec3d(x1, y, z2), color, 1.6f);
                }
            }
        }
    }
}
