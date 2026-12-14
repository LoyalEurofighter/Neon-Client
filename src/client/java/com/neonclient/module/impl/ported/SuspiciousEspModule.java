package com.neonclient.module.impl.ported;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.HiddenLightFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BeehiveBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ported from the old Gooba client's "Suspicious ESP": highlights plants that only grow where a player was loading the
 * chunk - full beehives, very tall bamboo, vines and kelp that already reached the surface, and (optionally, only in
 * singleplayer / localhost / LAN / AllowedServers) amethyst light anomalies.
 */
public class SuspiciousEspModule extends Module {
    private final BooleanSetting beehives = addSetting(new BooleanSetting("Beehives", "Beehives / bee nests with full honey", true));
    private final BooleanSetting bamboo = addSetting(new BooleanSetting("Bamboo", "Bamboo columns of 15+ blocks", true));
    private final BooleanSetting kelp = addSetting(new BooleanSetting("Kelp", "Many kelp columns grown to the surface", true));
    private final BooleanSetting vines = addSetting(new BooleanSetting("Vines", "Vine columns of 30+ blocks", true));
    private final BooleanSetting amethyst = addSetting(new BooleanSetting("Amethyst", "Dark pockets in geodes (needs AllowedServers / singleplayer)", false));
    private final NumberSetting rescan = addSetting(new NumberSetting("RescanSeconds", "Seconds before already scanned chunks are checked again", 30.0, 5.0, 300.0, 5.0));
    private final NumberSetting alpha = addSetting(new NumberSetting("Alpha", "Opacity of the highlights", 160.0, 20.0, 255.0, 5.0));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Lines to beehives and amethyst finds", true));
    private final BooleanSetting tags = addSetting(new BooleanSetting("Tags", "Labels on the highlights", true));

    private static final int GOLD = 0xFFD700;
    private static final int PURPLE = 0x9B59B6;
    private static final int KELP = 0x2ECC71;
    private static final int VINE = 0x006400;
    private static final int BAMBOO = 0x7ECB50;

    private record Result(List<BlockPos> hives, boolean bamboo, boolean vines, boolean kelp, List<Box> amethyst) { }

    private final Map<Long, Result> results = new ConcurrentHashMap<>();
    private final Set<Long> scanned = ConcurrentHashMap.newKeySet();
    private ExecutorService scanner;
    private int timer;

    public SuspiciousEspModule() {
        super("SuspiciousESP", "Highlights grown plants and hives that point to a loaded base (ported from the old client)", Category.PORTED);
        Runnable reset = this::reset;
        beehives.onChanged(v -> reset.run());
        bamboo.onChanged(v -> reset.run());
        kelp.onChanged(v -> reset.run());
        vines.onChanged(v -> reset.run());
        amethyst.onChanged(v -> reset.run());
    }

    private void reset() {
        results.clear();
        scanned.clear();
    }

    @Override
    protected void onEnable() {
        reset();
        timer = 0;
        scanner = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Neon-SuspiciousESP");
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
        reset();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        reset();
    }

    private boolean amethystAllowed(MinecraftClient mc) {
        if (!amethyst.get()) return false;
        NeonClient neon = NeonClient.getInstance();
        HiddenLightFinderModule gate = neon == null ? null : neon.getModuleManager().get(HiddenLightFinderModule.class);
        return gate != null && gate.isAllowedHere(mc);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || scanner == null) return;
        if (++timer >= (int) (rescan.get() * 20)) {
            timer = 0;
            scanned.clear();
        }
        ChunkPos here = mc.player.getChunkPos();
        int view = mc.options.getViewDistance().getValue();
        if (timer % 20 == 0) {
            results.keySet().removeIf(k -> {
                ChunkPos p = new ChunkPos(k);
                return Math.abs(p.x - here.x) > view + 2 || Math.abs(p.z - here.z) > view + 2;
            });
            scanned.removeIf(k -> {
                ChunkPos p = new ChunkPos(k);
                return Math.abs(p.x - here.x) > view + 2 || Math.abs(p.z - here.z) > view + 2;
            });
        }
        int budget = 3;
        boolean am = amethystAllowed(mc);
        for (int ring = 0; ring <= view && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++) {
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = here.x + dx;
                    int cz = here.z + dz;
                    long key = ChunkPos.toLong(cx, cz);
                    if (scanned.contains(key) || !mc.world.isChunkLoaded(cx, cz)) continue;
                    WorldChunk chunk = mc.world.getChunk(cx, cz);
                    if (chunk == null || chunk.isEmpty()) continue;
                    scanned.add(key);
                    budget--;
                    ExecutorService ex = scanner;
                    if (ex == null) return;
                    ex.submit(() -> {
                        try {
                            Result r = scan(mc, chunk, cx, cz, am);
                            if (r == null) results.remove(key);
                            else results.put(key, r);
                        } catch (Throwable ignored) {
                            // chunk unloaded while scanning
                        }
                    });
                }
            }
        }
    }

    private static boolean isPlant(BlockState s) {
        return s.isOf(Blocks.BAMBOO) || s.isOf(Blocks.BAMBOO_SAPLING) || s.isOf(Blocks.VINE)
                || s.isOf(Blocks.KELP) || s.isOf(Blocks.KELP_PLANT)
                || s.isOf(Blocks.BEEHIVE) || s.isOf(Blocks.BEE_NEST);
    }

    private Result scan(MinecraftClient mc, WorldChunk chunk, int cx, int cz, boolean am) {
        List<BlockPos> hives = new ArrayList<>();
        boolean bam = false;
        boolean vin = false;
        int kelpCols = 0;
        int kelpTop62 = 0;
        ChunkSection[] sections = chunk.getSectionArray();
        int bottom = chunk.getBottomY();
        boolean any = false;
        for (ChunkSection s : sections) {
            if (s != null && !s.isEmpty() && s.hasAny(SuspiciousEspModule::isPlant)) {
                any = true;
                break;
            }
        }
        if (any) {
            int sx = cx << 4;
            int sz = cz << 4;
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int bambooRun = 0;
                    int vineRun = 0;
                    int kelpMin = -1;
                    int kelpMax = -1;
                    for (int si = 0; si < sections.length; si++) {
                        ChunkSection s = sections[si];
                        boolean has = s != null && !s.isEmpty() && s.hasAny(SuspiciousEspModule::isPlant);
                        if (!has) {
                            bambooRun = 0;
                            vineRun = 0;
                            continue;
                        }
                        for (int yy = 0; yy < 16; yy++) {
                            int y = bottom + (si << 4) + yy;
                            BlockState st = s.getBlockState(x, yy, z);
                            if (beehives.get() && (st.isOf(Blocks.BEEHIVE) || st.isOf(Blocks.BEE_NEST))
                                    && st.get(BeehiveBlock.HONEY_LEVEL) >= 5) {
                                hives.add(new BlockPos(sx + x, y, sz + z));
                            }
                            if (st.isOf(Blocks.BAMBOO) || st.isOf(Blocks.BAMBOO_SAPLING)) {
                                if (++bambooRun >= 15) bam = bamboo.get();
                            } else {
                                bambooRun = 0;
                            }
                            if (st.isOf(Blocks.VINE)) {
                                if (++vineRun >= 30) vin = vines.get();
                            } else {
                                vineRun = 0;
                            }
                            if (st.isOf(Blocks.KELP) || st.isOf(Blocks.KELP_PLANT)) {
                                if (kelpMin < 0) kelpMin = y;
                                kelpMax = y;
                            }
                        }
                    }
                    if (kelp.get() && kelpMin >= 0 && kelpMax - kelpMin + 1 >= 8) {
                        kelpCols++;
                        if (kelpMax == 62) kelpTop62++;
                    }
                }
            }
        }
        boolean kel = kelp.get() && kelpCols >= 10 && (double) kelpTop62 / kelpCols >= 0.6;
        List<Box> am2 = List.of();
        if (am) {
            try {
                am2 = HiddenLightFinderModule.scanGlow(mc, chunk, cx, cz, -64, 64, 12);
            } catch (Throwable ignored) {
                am2 = List.of();
            }
        }
        if (hives.isEmpty() && !bam && !vin && !kel && am2.isEmpty()) return null;
        return new Result(hives, bam, vin, kel, am2);
    }

    private int argb(int rgb) {
        return (rgb & 0xFFFFFF) | ((int) alpha.get().doubleValue() << 24);
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || results.isEmpty()) return;
        for (Map.Entry<Long, Result> e : results.entrySet()) {
            ChunkPos cp = new ChunkPos(e.getKey());
            Result r = e.getValue();
            double x0 = cp.getStartX();
            double z0 = cp.getStartZ();
            if (r.kelp) WorldDraw.box(new Box(x0, 63, z0, x0 + 16, 63.05, z0 + 16), argb(KELP));
            if (r.vines) WorldDraw.box(new Box(x0, 63, z0, x0 + 16, 63.05, z0 + 16), argb(VINE));
            if (r.bamboo) WorldDraw.box(new Box(x0, 63, z0, x0 + 16, 63.05, z0 + 16), argb(BAMBOO));
            for (BlockPos p : r.hives) {
                WorldDraw.box(new Box(p).contract(0.05), argb(GOLD));
                if (tracers.get()) WorldDraw.tracer(mc, false, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, argb(GOLD));
            }
            for (Box b : r.amethyst) {
                WorldDraw.box(b, argb(PURPLE));
                if (tracers.get()) {
                    var c = b.getCenter();
                    WorldDraw.tracer(mc, false, c.x, c.y, c.z, argb(PURPLE));
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || results.isEmpty() || !tags.get()) return;
        Set<String> drawn = new HashSet<>();
        for (Map.Entry<Long, Result> e : results.entrySet()) {
            ChunkPos cp = new ChunkPos(e.getKey());
            Result r = e.getValue();
            double cx = cp.getStartX() + 8.0;
            double cz = cp.getStartZ() + 8.0;
            double dist = Math.sqrt(mc.player.squaredDistanceTo(cx, 63, cz));
            StringBuilder sb = new StringBuilder();
            int color = GOLD;
            if (r.kelp) { sb.append("Kelp "); color = KELP; }
            if (r.vines) { sb.append("Vines "); color = VINE; }
            if (r.bamboo) { sb.append("Bamboo "); color = BAMBOO; }
            if (sb.length() > 0) {
                WorldDraw.tag(event.getContext(), mc, cx, 64, cz, sb.toString().trim() + " (grown)", color | 0xFF000000, dist);
            }
            for (BlockPos p : r.hives) {
                double d = Math.sqrt(mc.player.squaredDistanceTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
                WorldDraw.tag(event.getContext(), mc, p.getX() + 0.5, p.getY() + 1.3, p.getZ() + 0.5, "Full hive", GOLD | 0xFF000000, d);
            }
            if (!r.amethyst.isEmpty()) {
                var c = r.amethyst.get(0).getCenter();
                double d = Math.sqrt(mc.player.squaredDistanceTo(c.x, c.y, c.z));
                WorldDraw.tag(event.getContext(), mc, c.x, c.y + 1.3, c.z, "Hidden amethyst x" + r.amethyst.size(), PURPLE | 0xFF000000, d);
            }
        }
    }

    @Override
    public String getHudSuffix() {
        return results.isEmpty() ? "" : String.valueOf(results.size());
    }
}
