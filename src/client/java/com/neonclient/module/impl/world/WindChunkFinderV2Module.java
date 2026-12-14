package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Wind Chunk Finder V2 (ported from the old Gooba client's "Chunk Finder v2").
 *
 * <p>Looks for long vertical columns of diorite, andesite, gravel, sand, dirt or river clay that are walled in by
 * plain stone on all four sides - the footprint of a shaft somebody dug and refilled. Optionally ignores chunks that
 * also contain 1-wide mining tunnels ("NoHoles"). Flagged chunks get a plate, the vein blocks can be outlined and a
 * tag names the block and Y range.
 */
public class WindChunkFinderV2Module extends Module {
    private static final Block[] CANDIDATES = {Blocks.DIORITE, Blocks.ANDESITE, Blocks.GRAVEL, Blocks.SAND, Blocks.DIRT};
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private final NumberSetting scanRadius = addSetting(
            new NumberSetting("ScanRadius", "Chunk radius around you to scan", 24.0, 1.0, 32.0, 1.0));
    private final NumberSetting chunksPerTick = addSetting(
            new NumberSetting("ChunksPerTick", "Chunks handed to the scanner per tick (keeps FPS smooth)", 4.0, 1.0, 32.0, 1.0));
    private final NumberSetting minVein = addSetting(
            new NumberSetting("MinVeinLength", "Shortest column that counts (dirt and sand need at least 5)", 5.0, 2.0, 21.0, 1.0));
    private final BooleanSetting noHoles = addSetting(
            new BooleanSetting("NoHoles", "Ignore chunks that also contain 1-wide mining tunnels", false));
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Print a chat message when a chunk is flagged", true));
    private final ColorSetting color = addSetting(
            new ColorSetting("Color", "Color of the chunk plate, tag and tracer", 0xFF22DD55));
    private final BooleanSetting fill = addSetting(
            new BooleanSetting("ChunkPlate", "Draw a flat plate over every flagged chunk", true));
    private final NumberSetting plateY = addSetting(
            new NumberSetting("PlateY", "Height of the plate", 60.0, -64.0, 320.0, 1.0));
    private final BooleanSetting blockHighlight = addSetting(
            new BooleanSetting("BlockHighlight", "Outline the blocks of the vein", true));
    private final ColorSetting blockColor = addSetting(
            new ColorSetting("BlockColor", "Color of the vein outline", 0xFFFF4422));
    private final BooleanSetting tags = addSetting(
            new BooleanSetting("Tags", "Show a tag with block and Y range", true));
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Line from your crosshair to every flagged chunk", false));

    private record Hit(Block block, List<BlockPos> blocks) { }

    private final Map<Long, Hit> hits = new ConcurrentHashMap<>();
    private final Deque<Long> queue = new ArrayDeque<>();
    private final AtomicInteger active = new AtomicInteger();
    private ExecutorService scanner;
    private ChunkPos lastChunk;

    public WindChunkFinderV2Module() {
        super("WindChunkFinderV2", "Flags chunks with refilled shafts (stone-walled diorite/andesite/gravel/sand/dirt columns)", Category.WIND);
        plateY.visibleWhen(fill::get);
        blockColor.visibleWhen(blockHighlight::get);
        Runnable rescan = this::clear;
        scanRadius.onChanged(v -> rescan.run());
        minVein.onChanged(v -> rescan.run());
        noHoles.onChanged(v -> rescan.run());
    }

    @Override
    protected void onEnable() {
        clear();
        scanner = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Neon-WindChunkFinderV2");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    protected void onDisable() {
        if (scanner != null) {
            scanner.shutdownNow();
            scanner = null;
        }
        clear();
    }

    private void clear() {
        queue.clear();
        hits.clear();
        lastChunk = null;
        active.set(0);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        clear();
    }

    // ---- scheduling --------------------------------------------------------------------------

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || scanner == null) {
            return;
        }
        ChunkPos here = mc.player.getChunkPos();
        if (lastChunk == null || !lastChunk.equals(here) || (queue.isEmpty() && active.get() == 0)) {
            lastChunk = here;
            enqueueAround(mc, here);
        }
        int budget = chunksPerTick.getInt();
        int sent = 0;
        while (sent < budget && active.get() < budget * 2 && !queue.isEmpty()) {
            long key = queue.poll();
            int cx = ChunkPos.getPackedX(key);
            int cz = ChunkPos.getPackedZ(key);
            if (hits.containsKey(key) || !mc.world.isChunkLoaded(cx, cz)) {
                continue;
            }
            WorldChunk chunk = mc.world.getChunk(cx, cz);
            if (chunk == null || chunk.isEmpty()) {
                continue;
            }
            active.incrementAndGet();
            sent++;
            ExecutorService ex = scanner;
            if (ex == null) {
                active.decrementAndGet();
                return;
            }
            ex.submit(() -> {
                try {
                    scan(mc, chunk);
                } catch (Throwable ignored) {
                    // a chunk unloading mid-scan is fine
                } finally {
                    active.decrementAndGet();
                }
            });
        }
    }

    /** Rings outward from the player so the nearest chunks are scanned first. */
    private void enqueueAround(MinecraftClient mc, ChunkPos center) {
        queue.clear();
        int r = scanRadius.getInt();
        for (int ring = 0; ring <= r; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = center.x + dx;
                    int cz = center.z + dz;
                    long key = ChunkPos.toLong(cx, cz);
                    if (!hits.containsKey(key) && mc.world.isChunkLoaded(cx, cz)) {
                        queue.add(key);
                    }
                }
            }
        }
    }

    // ---- scanning (runs on the scanner thread) -----------------------------------------------

    private Block blockAt(MinecraftClient mc, WorldChunk chunk, BlockPos p) {
        if ((p.getX() >> 4) == chunk.getPos().x && (p.getZ() >> 4) == chunk.getPos().z) {
            return chunk.getBlockState(p).getBlock();
        }
        return mc.world == null ? Blocks.AIR : mc.world.getBlockState(p).getBlock();
    }

    private boolean candidateAt(MinecraftClient mc, Block block, BlockPos p) {
        if (mc.world == null) return false;
        if (block == Blocks.CLAY) return isBiome(mc.world.getBiome(p), true);
        if (block == Blocks.SAND) return !isBiome(mc.world.getBiome(p), false) && p.getY() < 50;
        if (block == Blocks.DIRT) return p.getY() < 50;
        for (Block c : CANDIDATES) {
            if (c == block) return true;
        }
        return false;
    }

    private static boolean isBiome(RegistryEntry<Biome> entry, boolean river) {
        try {
            return entry != null && entry.matchesKey(river ? BiomeKeys.RIVER : BiomeKeys.DESERT);
        } catch (Throwable t) {
            return false;
        }
    }

    private void scan(MinecraftClient mc, WorldChunk chunk) {
        ChunkPos cp = chunk.getPos();
        int sx = cp.getStartX();
        int sz = cp.getStartZ();
        int lo = chunk.getBottomY();
        int hi = chunk.getTopYInclusive() + 1;
        List<BlockPos> cand = new ArrayList<>();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int y = lo; y < hi; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    m.set(sx + x, y, sz + z);
                    Block b = chunk.getBlockState(m).getBlock();
                    if (candidateAt(mc, b, m)) cand.add(m.toImmutable());
                }
            }
        }
        if (cand.isEmpty()) return;

        int min = Math.max(2, minVein.getInt());
        Map<BlockPos, Block> cache = new HashMap<>();
        for (BlockPos top : cand) {
            if (Thread.currentThread().isInterrupted()) return;
            Block block = cached(mc, chunk, top, cache);
            if (!candidateAt(mc, block, top) || cached(mc, chunk, top.up(), cache) == block) continue;
            int len = 1;
            for (BlockPos d = top.down(); len <= 21 && cached(mc, chunk, d, cache) == block; d = d.down()) len++;
            int need = (block == Blocks.DIRT || block == Blocks.SAND) ? Math.max(5, min) : min;
            if (len < need) continue;
            boolean walled = true;
            for (int i = 0; i < len && walled; i++) {
                BlockPos at = top.down(i);
                for (Direction dir : SIDES) {
                    if (cached(mc, chunk, at.offset(dir), cache) != Blocks.STONE) {
                        walled = false;
                        break;
                    }
                }
            }
            if (!walled) continue;
            if (noHoles.get() && hasHoles(mc, chunk)) return;
            List<BlockPos> blocks = new ArrayList<>(len);
            for (int i = 0; i < len; i++) blocks.add(top.down(i));
            record(mc, cp, new Hit(block, blocks));
            return;
        }
    }

    private Block cached(MinecraftClient mc, WorldChunk chunk, BlockPos p, Map<BlockPos, Block> cache) {
        return cache.computeIfAbsent(p, k -> blockAt(mc, chunk, k));
    }

    private void record(MinecraftClient mc, ChunkPos cp, Hit hit) {
        if (hits.putIfAbsent(cp.toLong(), hit) != null) return;
        if (chatAlert.get()) {
            BlockPos first = hit.blocks.get(0);
            mc.execute(() -> ChatUtils.warn(String.format("Wind Chunk V2 [%d, %d] - %s column x%d at %d, %d, %d",
                    cp.x, cp.z, hit.block.getName().getString(), hit.blocks.size(),
                    first.getX(), first.getY(), first.getZ())));
        }
    }

    // ---- mining tunnel check -----------------------------------------------------------------

    private boolean open(MinecraftClient mc, WorldChunk chunk, BlockPos p) {
        BlockState st = (p.getX() >> 4) == chunk.getPos().x && (p.getZ() >> 4) == chunk.getPos().z
                ? chunk.getBlockState(p) : mc.world.getBlockState(p);
        VoxelShape shape = st.getCollisionShape(mc.world, p);
        return shape.isEmpty() || !VoxelShapes.fullCube().equals(shape);
    }

    private boolean vertical(MinecraftClient mc, WorldChunk c, BlockPos p) {
        return open(mc, c, p) && !open(mc, c, p.north()) && !open(mc, c, p.south())
                && !open(mc, c, p.east()) && !open(mc, c, p.west());
    }

    private boolean eastWest(MinecraftClient mc, WorldChunk c, BlockPos p) {
        return open(mc, c, p) && open(mc, c, p.east(1)) && open(mc, c, p.east(2))
                && !open(mc, c, p.north()) && !open(mc, c, p.south()) && !open(mc, c, p.east(3)) && !open(mc, c, p.west())
                && !open(mc, c, p.east(1).north()) && !open(mc, c, p.east(1).south())
                && !open(mc, c, p.east(2).north()) && !open(mc, c, p.east(2).south());
    }

    private boolean northSouth(MinecraftClient mc, WorldChunk c, BlockPos p) {
        return open(mc, c, p) && open(mc, c, p.south(1)) && open(mc, c, p.south(2))
                && !open(mc, c, p.east()) && !open(mc, c, p.west()) && !open(mc, c, p.south(3)) && !open(mc, c, p.north())
                && !open(mc, c, p.south(1).east()) && !open(mc, c, p.south(1).west())
                && !open(mc, c, p.south(2).east()) && !open(mc, c, p.south(2).west());
    }

    /** True when the chunk has a 1-wide tunnel (vertical, east-west or north-south) at least 4 blocks tall. */
    private boolean hasHoles(MinecraftClient mc, WorldChunk chunk) {
        int sx = chunk.getPos().getStartX();
        int sz = chunk.getPos().getStartZ();
        int lo = chunk.getBottomY();
        int hi = lo + chunk.getHeight();
        for (int x = sx; x < sx + 16; x++) {
            for (int z = sz; z < sz + 16; z++) {
                int y = lo;
                while (y < hi) {
                    BlockPos p = new BlockPos(x, y, z);
                    int run = 0;
                    for (int kind = 0; kind < 3 && run == 0; kind++) {
                        BlockPos q = p;
                        while (q.getY() < hi && (kind == 0 ? vertical(mc, chunk, q)
                                : kind == 1 ? eastWest(mc, chunk, q) : northSouth(mc, chunk, q))) {
                            q = q.up();
                        }
                        run = q.getY() - y;
                    }
                    if (run >= 4) return true;
                    y += Math.max(1, run);
                }
            }
        }
        return false;
    }

    // ---- drawing -----------------------------------------------------------------------------

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || hits.isEmpty()) return;
        int base = color.get() | 0xFF000000;
        int vein = blockColor.get() | 0xFF000000;
        for (Map.Entry<Long, Hit> e : hits.entrySet()) {
            ChunkPos cp = new ChunkPos(e.getKey());
            double cx = cp.getStartX() + 8.0;
            double cz = cp.getStartZ() + 8.0;
            double py = plateY.get();
            if (fill.get()) {
                WorldDraw.box(new Box(cp.getStartX(), py, cp.getStartZ(), cp.getStartX() + 16.0, py + 0.05, cp.getStartZ() + 16.0), base);
            }
            if (blockHighlight.get()) {
                for (BlockPos p : e.getValue().blocks) {
                    WorldDraw.box(new Box(p), vein);
                }
            }
            if (tracers.get()) {
                WorldDraw.tracer(mc, false, cx, fill.get() ? py : e.getValue().blocks.get(0).getY(), cz, base);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || hits.isEmpty() || !tags.get()) return;
        int argb = color.get() | 0xFF000000;
        for (Map.Entry<Long, Hit> e : hits.entrySet()) {
            ChunkPos cp = new ChunkPos(e.getKey());
            Hit h = e.getValue();
            BlockPos top = h.blocks.get(0);
            BlockPos bottom = h.blocks.get(h.blocks.size() - 1);
            double x = top.getX() + 0.5;
            double z = top.getZ() + 0.5;
            double dist = Math.sqrt(mc.player.squaredDistanceTo(x, top.getY(), z));
            String text = h.block.getName().getString() + " x" + h.blocks.size() + " (Y " + bottom.getY() + ".." + top.getY() + ")";
            WorldDraw.tag(event.getContext(), mc, x, top.getY() + 1.5, z, text, argb, dist);
        }
    }

    @Override
    public String getHudSuffix() {
        return hits.isEmpty() ? "" : String.valueOf(hits.size());
    }
}
