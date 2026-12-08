package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Krypton-inspired Render/BaseFinding module: caches nearby 1x1 obsidian/bedrock
 * safe holes every 10 ticks and displays the closest holes in a Liquid Glass overlay.
 */
public class HoleEspModule extends Module {
    private final NumberSetting radius = addSetting(
            new NumberSetting("Radius", "Horizontal search radius in blocks", 8.0, 4.0, 14.0, 1.0)
    );

    private final List<HoleEntry> holes = new ArrayList<>();
    private int tickCounter = 0;

    public HoleEspModule() {
        super("HoleESP", "Locates nearby 1x1 bedrock/obsidian safe holes", Category.RENDER);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        holes.clear();
        tickCounter = 0;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (++tickCounter < 10) {
            return;
        }
        tickCounter = 0;
        refreshHoles();
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || holes.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        int maxShown = Math.min(5, holes.size());
        int x = 6;
        int y = 92;
        int w = 148;
        int h = (maxShown + 1) * 11 + 6;
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, 0xFF22C55E, false);
        ctx.drawTextWithShadow(mc.textRenderer, "Safe Holes (" + holes.size() + ")", x + 6, y + 4, 0xFF22C55E);

        int cy = y + 15;
        for (int i = 0; i < maxShown; i++) {
            HoleEntry entry = holes.get(i);
            String tag = entry.bedrock ? "[BR]" : "[OB]";
            String line = tag + " " + entry.pos.getX() + ", " + entry.pos.getY() + ", " + entry.pos.getZ() + " (" + entry.dist + "m)";
            ctx.drawTextWithShadow(mc.textRenderer, line, x + 6, cy, entry.bedrock ? 0xFF22C55E : 0xFFA855F7);
            cy += 11;
        }
    }

    private void refreshHoles() {
        holes.clear();
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        BlockPos origin = mc.player.getBlockPos();
        int r = radius.getInt();

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    BlockPos p = origin.add(dx, dy, dz);
                    if (!mc.world.getBlockState(p).isAir() || !mc.world.getBlockState(p.up()).isAir()) {
                        continue;
                    }
                    Block floor = mc.world.getBlockState(p.down()).getBlock();
                    if (!isBlastResistant(floor)) continue;

                    Block n = mc.world.getBlockState(p.north()).getBlock();
                    Block s = mc.world.getBlockState(p.south()).getBlock();
                    Block e = mc.world.getBlockState(p.east()).getBlock();
                    Block w = mc.world.getBlockState(p.west()).getBlock();

                    if (isBlastResistant(n) && isBlastResistant(s) && isBlastResistant(e) && isBlastResistant(w)) {
                        boolean allBedrock = floor == Blocks.BEDROCK && n == Blocks.BEDROCK
                                && s == Blocks.BEDROCK && e == Blocks.BEDROCK && w == Blocks.BEDROCK;
                        int dist = (int) Math.round(Math.sqrt(origin.getSquaredDistance(p)));
                        holes.add(new HoleEntry(p, dist, allBedrock));
                    }
                }
            }
        }
        holes.sort(Comparator.comparingInt(h -> h.dist));
    }

    private static boolean isBlastResistant(Block b) {
        return b == Blocks.BEDROCK || b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN || b == Blocks.ANCIENT_DEBRIS;
    }

    @Override
    protected void onDisable() {
        holes.clear();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(holes.size());
    }

    private record HoleEntry(BlockPos pos, int dist, boolean bedrock) {
    }
}
