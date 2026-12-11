package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds 1x1 holes (bedrock / obsidian safe holes and plain pits), 1x1 tunnels and diagonal staircases around
 * you and outlines them in the world. Tunnels and staircases are what players dig to move around bases.
 */
public class HoleEspModule extends Module {
    private enum Kind { BEDROCK_HOLE, OBSIDIAN_HOLE, MIXED_HOLE, TUNNEL, STAIRCASE }

    private record Spot(BlockPos pos, Kind kind, int dist) { }

    private final BooleanSetting holes = addSetting(new BooleanSetting("Holes", "1x1 holes (walls on all four sides)", true));
    private final BooleanSetting tunnels = addSetting(new BooleanSetting("Tunnels", "1x1 straight tunnels", true));
    private final BooleanSetting stairs = addSetting(new BooleanSetting("Staircases", "1x1 diagonal staircases", true));
    private final BooleanSetting safeOnly = addSetting(
            new BooleanSetting("SafeHolesOnly", "Only show holes made of bedrock / obsidian", false)
    );
    private final NumberSetting radius = addSetting(
            new NumberSetting("Radius", "Horizontal search radius in blocks", 14.0, 4.0, 32.0, 1.0)
    );
    private final NumberSetting vertical = addSetting(
            new NumberSetting("Vertical", "Vertical search range in blocks", 10.0, 3.0, 24.0, 1.0)
    );
    private final NumberSetting minTunnel = addSetting(
            new NumberSetting("MinLength", "Shortest tunnel / staircase to show (blocks)", 4.0, 2.0, 16.0, 1.0)
    );
    private final NumberSetting maxRendered = addSetting(
            new NumberSetting("MaxRendered", "Most spots drawn at once (closest first)", 64.0, 8.0, 256.0, 8.0)
    );
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Draw lines to the closest spots", false));
    private final BooleanSetting hudList = addSetting(new BooleanSetting("HudList", "Small list of the closest spots", false));
    private final ColorSetting bedrockColor = addSetting(new ColorSetting("BedrockColor", "All-bedrock hole", 0xFF22C55E));
    private final ColorSetting obsidianColor = addSetting(new ColorSetting("ObsidianColor", "Obsidian / bedrock hole", 0xFFA855F7));
    private final ColorSetting mixedColor = addSetting(new ColorSetting("MixedColor", "Hole with other walls", 0xFFEAB308));
    private final ColorSetting tunnelColor = addSetting(new ColorSetting("TunnelColor", "Tunnel", 0xFF38BDF8));
    private final ColorSetting stairColor = addSetting(new ColorSetting("StairColor", "Staircase", 0xFFFB923C));

    private final BooleanSetting autoRescan = addSetting(
            new BooleanSetting("AutoRescan", "Re-check what is still there automatically (found blocks are remembered until a rescan sees them gone)", true)
    );
    private final NumberSetting rescanSeconds = addSetting(
            new NumberSetting("RescanSeconds", "Seconds between automatic rescans", 1.0, 0.25, 60.0, 0.25)
    );

    /** Everything found so far, remembered until a rescan sees the area again and the spot is gone. */
    private final java.util.Map<BlockPos, Kind> memory = new java.util.HashMap<>();
    private boolean forceScan = true;
    private final List<Spot> spots = new ArrayList<>();
    private int tickCounter;

    public HoleEspModule() {
        super("HoleESP", "Outlines 1x1 holes, tunnels and staircases", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        tickCounter = 0;
        forceScan = true;
    }

    @Override
    protected void onDisable() {
        spots.clear();
        memory.clear();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        spots.clear();
        memory.clear();
        forceScan = true;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (!autoRescan.get() && !forceScan) {
            return;
        }
        if (!forceScan && ++tickCounter < Math.max(1, (int) Math.round(rescanSeconds.get() * 20.0))) {
            return;
        }
        tickCounter = 0;
        forceScan = false;
        scan();
    }

    // ---- scanning ---------------------------------------------------------------------------

    private static boolean solid(ClientWorld w, BlockPos p) {
        BlockState s = w.getBlockState(p);
        return !s.isAir() && s.getFluidState().isEmpty() && s.isFullCube(w, p);
    }

    private static boolean open(ClientWorld w, BlockPos p) {
        BlockState s = w.getBlockState(p);
        return s.isAir() || (!s.isFullCube(w, p) && s.getFluidState().isEmpty() && s.getCollisionShape(w, p).isEmpty());
    }

    private static boolean blastResistant(Block b) {
        return b == Blocks.BEDROCK || b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN
                || b == Blocks.ANCIENT_DEBRIS || b == Blocks.NETHERITE_BLOCK || b == Blocks.RESPAWN_ANCHOR;
    }

    private void scan() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        ClientWorld w = mc.world;
        BlockPos origin = mc.player.getBlockPos();
        int r = radius.getInt();
        int v = vertical.getInt();
        int minLen = minTunnel.getInt();
        Set<BlockPos> tunnelCells = new HashSet<>();
        Set<BlockPos> stairCells = new HashSet<>();
        BlockPos.Mutable m = new BlockPos.Mutable();
        List<Spot> found = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!w.isChunkLoaded((origin.getX() + dx) >> 4, (origin.getZ() + dz) >> 4)) {
                    continue;
                }
                for (int dy = -v; dy <= v; dy++) {
                    BlockPos p = origin.add(dx, dy, dz);
                    if (!open(w, p) || !open(w, p.up())) {
                        continue;
                    }
                    BlockPos floorPos = p.down();
                    if (!solid(w, floorPos)) {
                        continue;
                    }
                    boolean n = solid(w, p.north()) && solid(w, p.up().north());
                    boolean s = solid(w, p.south()) && solid(w, p.up().south());
                    boolean e = solid(w, p.east()) && solid(w, p.up().east());
                    boolean wst = solid(w, p.west()) && solid(w, p.up().west());
                    int walls = (n ? 1 : 0) + (s ? 1 : 0) + (e ? 1 : 0) + (wst ? 1 : 0);
                    if (holes.get() && walls == 4) {
                        Block floor = w.getBlockState(floorPos).getBlock();
                        Block bn = w.getBlockState(p.north()).getBlock();
                        Block bs = w.getBlockState(p.south()).getBlock();
                        Block be = w.getBlockState(p.east()).getBlock();
                        Block bw = w.getBlockState(p.west()).getBlock();
                        boolean allResist = blastResistant(floor) && blastResistant(bn) && blastResistant(bs)
                                && blastResistant(be) && blastResistant(bw);
                        boolean allBedrock = floor == Blocks.BEDROCK && bn == Blocks.BEDROCK && bs == Blocks.BEDROCK
                                && be == Blocks.BEDROCK && bw == Blocks.BEDROCK;
                        Kind kind = allBedrock ? Kind.BEDROCK_HOLE : allResist ? Kind.OBSIDIAN_HOLE : Kind.MIXED_HOLE;
                        if (!safeOnly.get() || allResist) {
                            found.add(new Spot(p.toImmutable(), kind, dist(origin, p)));
                        }
                    } else if (walls == 2 && ((n && s) || (e && wst))) {
                        if (tunnels.get() && solid(w, p.up(2))) {
                            tunnelCells.add(p.toImmutable());
                        }
                    }
                }
            }
        }
        if (tunnels.get()) {
            // keep only cells that belong to a straight run of at least minLen cells
            for (BlockPos p : tunnelCells) {
                for (Direction d : new Direction[]{Direction.EAST, Direction.SOUTH}) {
                    if (tunnelCells.contains(p.offset(d.getOpposite()))) {
                        continue; // not the start of a run
                    }
                    int len = 0;
                    BlockPos c = p;
                    while (tunnelCells.contains(c)) {
                        len++;
                        c = c.offset(d);
                    }
                    if (len >= minLen) {
                        BlockPos run = p;
                        for (int i = 0; i < len; i++) {
                            found.add(new Spot(run, Kind.TUNNEL, dist(origin, run)));
                            run = run.offset(d);
                        }
                    }
                }
            }
        }
        if (stairs.get()) {
            findStairs(w, origin, r, v, minLen, stairCells);
            for (BlockPos p : stairCells) {
                found.add(new Spot(p, Kind.STAIRCASE, dist(origin, p)));
            }
        }
        // forget what was remembered inside the area we just looked at (its chunks are loaded), keep the rest
        memory.keySet().removeIf(p -> Math.abs(p.getX() - origin.getX()) <= r
                && Math.abs(p.getZ() - origin.getZ()) <= r
                && Math.abs(p.getY() - origin.getY()) <= v
                && w.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4));
        for (Spot s : found) {
            memory.put(s.pos(), s.kind());
        }
        if (memory.size() > 4000) {
            memory.keySet().removeIf(p -> dist(origin, p) > 160);
        }
        List<Spot> all = new ArrayList<>(memory.size());
        for (var e : memory.entrySet()) {
            all.add(new Spot(e.getKey(), e.getValue(), dist(origin, e.getKey())));
        }
        all.sort(Comparator.comparingInt(Spot::dist));
        spots.clear();
        int limit = maxRendered.getInt();
        for (int i = 0; i < all.size() && i < limit; i++) {
            spots.add(all.get(i));
        }
    }

    /** A staircase is a chain of open 1x2 cells, each one block over and one block up (or down) from the last. */
    private void findStairs(ClientWorld w, BlockPos origin, int r, int v, int minLen, Set<BlockPos> out) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!w.isChunkLoaded((origin.getX() + dx) >> 4, (origin.getZ() + dz) >> 4)) {
                    continue;
                }
                for (int dy = -v; dy <= v; dy++) {
                    BlockPos start = origin.add(dx, dy, dz);
                    if (!stairCell(w, start)) {
                        continue;
                    }
                    for (Direction d : Direction.Type.HORIZONTAL) {
                        for (int rise : new int[]{1, -1}) {
                            BlockPos prev = start.offset(d.getOpposite()).add(0, -rise, 0);
                            if (stairCell(w, prev)) {
                                continue; // not the start of a chain
                            }
                            List<BlockPos> chain = new ArrayList<>();
                            BlockPos c = start;
                            while (stairCell(w, c) && chain.size() < 64) {
                                chain.add(c);
                                c = c.offset(d).add(0, rise, 0);
                            }
                            if (chain.size() >= minLen) {
                                out.addAll(chain);
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean stairCell(ClientWorld w, BlockPos p) {
        return open(w, p) && open(w, p.up()) && solid(w, p.down()) && solid(w, p.up(2));
    }

    private static int dist(BlockPos a, BlockPos b) {
        return (int) Math.round(Math.sqrt(a.getSquaredDistance(b)));
    }

    // ---- drawing ----------------------------------------------------------------------------

    private int colorOf(Kind k) {
        return switch (k) {
            case BEDROCK_HOLE -> bedrockColor.get();
            case OBSIDIAN_HOLE -> obsidianColor.get();
            case MIXED_HOLE -> mixedColor.get();
            case TUNNEL -> tunnelColor.get();
            case STAIRCASE -> stairColor.get();
        };
    }

    private static String label(Kind k) {
        return switch (k) {
            case BEDROCK_HOLE -> "BR";
            case OBSIDIAN_HOLE -> "OB";
            case MIXED_HOLE -> "HOLE";
            case TUNNEL -> "TUNNEL";
            case STAIRCASE -> "STAIRS";
        };
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || spots.isEmpty()) {
            return;
        }
        int tracerShown = 0;
        for (Spot s : spots) {
            int c = colorOf(s.kind);
            BlockPos p = s.pos;
            WorldDraw.box(new Box(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 2, p.getZ() + 1), c);
            if (tracers.get() && tracerShown++ < 8) {
                WorldDraw.tracer(mc, false, p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, WorldDraw.alpha(c, 190));
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || spots.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        if (!hudList.get()) {
            return;
        }
        int shown = Math.min(5, spots.size());
        int x = 6;
        int y = 92;
        int w = 150;
        int h = (shown + 1) * 11 + 6;
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, 0xFF22C55E, false);
        ctx.drawTextWithShadow(mc.textRenderer, "Holes / Tunnels (" + spots.size() + ")", x + 6, y + 4, 0xFF22C55E);
        int cy = y + 15;
        for (int i = 0; i < shown; i++) {
            Spot s = spots.get(i);
            String line = "[" + label(s.kind) + "] " + s.pos.getX() + ", " + s.pos.getY() + ", " + s.pos.getZ() + " (" + s.dist + "m)";
            ctx.drawTextWithShadow(mc.textRenderer, line, x + 6, cy, colorOf(s.kind));
            cy += 11;
        }
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(spots.size());
    }
}
