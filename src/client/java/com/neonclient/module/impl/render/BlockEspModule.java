package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BlockListSetting;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Highlights chosen blocks; blocks that touch each other are merged into one box. */
public class BlockEspModule extends Module {
    private final BlockListSetting blocks = addSetting(new BlockListSetting(
            "Blocks", "Blocks to highlight (ids, e.g. minecraft:diamond_ore)",
            "minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:ancient_debris"));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Box color", 0xFF55FFFF));
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Search radius in blocks", 24.0, 8.0, 40.0, 4.0)
    );
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Draw a line to each highlighted group", false));
    private final NumberSetting maxBlocks = addSetting(
            new NumberSetting("MaxBlocks", "Stop collecting after this many blocks", 1500.0, 100.0, 5000.0, 100.0)
    );

    private final BooleanSetting autoRescan = addSetting(
            new BooleanSetting("AutoRescan", "Re-check what is still there automatically (found blocks are remembered until a rescan sees them gone)", true)
    );
    private final NumberSetting rescanSeconds = addSetting(
            new NumberSetting("RescanSeconds", "Seconds between automatic rescans", 1.0, 0.25, 60.0, 0.25)
    );

    private final Set<BlockPos> known = new HashSet<>();
    private boolean forceScan = true;
    private final List<Box> groups = new ArrayList<>();
    private int ticks;

    public BlockEspModule() {
        super("BlockESP", "Highlights chosen blocks; touching blocks merge into one shape", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        ticks = 0;
        forceScan = true;
    }

    @Override
    protected void onDisable() {
        groups.clear();
        known.clear();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        groups.clear();
        known.clear();
        forceScan = true;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (!autoRescan.get() && !forceScan) {
            return;
        }
        if (!forceScan && ++ticks < Math.max(1, (int) Math.round(rescanSeconds.get() * 20.0))) {
            return;
        }
        ticks = 0;
        forceScan = false;
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        int r = range.getInt();
        BlockPos origin = mc.player.getBlockPos();
        int limit = maxBlocks.getInt();
        Set<BlockPos> hits = new HashSet<>();
        BlockPos.Mutable m = new BlockPos.Mutable();
        int minY = Math.max(mc.world.getBottomY(), origin.getY() - r);
        int maxY = Math.min(mc.world.getBottomY() + mc.world.getHeight() - 1, origin.getY() + r);
        outer:
        for (int x = origin.getX() - r; x <= origin.getX() + r; x++) {
            for (int z = origin.getZ() - r; z <= origin.getZ() + r; z++) {
                if (!mc.world.isChunkLoaded(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    m.set(x, y, z);
                    BlockState state = mc.world.getBlockState(m);
                    if (state.isAir()) {
                        continue;
                    }
                    if (blocks.contains(Registries.BLOCK.getId(state.getBlock()).toString())) {
                        hits.add(m.toImmutable());
                        if (hits.size() >= limit) {
                            break outer;
                        }
                    }
                }
            }
        }
        // Found blocks are remembered forever (also outside the search range / unloaded chunks); a rescan only
        // forgets one when it can see its chunk and the block is gone.
        known.removeIf(p -> mc.world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)
                && !blocks.contains(Registries.BLOCK.getId(mc.world.getBlockState(p).getBlock()).toString()));
        known.addAll(hits);
        if (known.size() > 20000) {
            known.removeIf(p -> p.getSquaredDistance(origin) > 96.0 * 96.0);
        }
        // merge touching blocks (shared face) into groups; each group is drawn as one box
        List<Box> merged = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos start : known) {
            if (!seen.add(start)) {
                continue;
            }
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            int minX = start.getX(), minYY = start.getY(), minZ = start.getZ();
            int maxX = minX, maxYY = minYY, maxZ = minZ;
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                minX = Math.min(minX, p.getX());
                maxX = Math.max(maxX, p.getX());
                minYY = Math.min(minYY, p.getY());
                maxYY = Math.max(maxYY, p.getY());
                minZ = Math.min(minZ, p.getZ());
                maxZ = Math.max(maxZ, p.getZ());
                for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values()) {
                    BlockPos n = p.offset(d);
                    if (known.contains(n) && seen.add(n)) {
                        queue.add(n);
                    }
                }
            }
            merged.add(new Box(minX, minYY, minZ, maxX + 1, maxYY + 1, maxZ + 1));
        }
        groups.clear();
        groups.addAll(merged);
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        int c = color.get();
        for (Box b : groups) {
            WorldDraw.box(b, c);
            if (tracers.get()) {
                WorldDraw.tracer(mc, false, b.getCenter().x, b.getCenter().y, b.getCenter().z, WorldDraw.alpha(c, 180));
            }
        }
    }
}
