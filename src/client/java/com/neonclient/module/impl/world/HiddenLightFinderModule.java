package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.LightType;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Anti-xray test tool. A server's anti-xray changes the BLOCKS it sends, but the light data it sends still
 * describes the real world. A block that looks like plain stone yet carries block light that no visible block
 * explains (the light is at its brightest right there) is a hidden light source, for example an amethyst cluster in a
 * geode. This module marks those spots so you can check whether your own anti-cheat leaks them.
 *
 * <p>It only runs in singleplayer, on localhost / LAN addresses, or on servers you list in {@code AllowedServers}.
 * Own implementation of the idea; no code from other clients.
 */
public class HiddenLightFinderModule extends Module {
    public enum Method { LIGHT_PEAKS, PALETTE, GEODE_GLOW }

    private final EnumSetting<Method> method = addSetting(new EnumSetting<>("Method",
            "LIGHT_PEAKS = light sources the blocks do not explain, PALETTE = block types the section lists but does not show, GEODE_GLOW = the dim glow edge of a geode",
            Method.LIGHT_PEAKS));
    private final NumberSetting minCells = addSetting(
            new NumberSetting("MinCells", "GEODE_GLOW: glow cells a chunk needs before it counts", 12.0, 1.0, 100.0, 1.0)
    );
    private final StringSetting allowed = addSetting(new StringSetting(
            "AllowedServers", "Addresses this test tool may run on (comma separated). Singleplayer and localhost always work",
            "localhost,127.0.0.1", 200));
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Chunks around you that are checked", 6.0, 2.0, 16.0, 1.0));
    private final NumberSetting minY = addSetting(new NumberSetting("MinY", "Lowest height checked", -64.0, -64.0, 320.0, 8.0));
    private final NumberSetting maxY = addSetting(new NumberSetting("MaxY", "Highest height checked", 64.0, -64.0, 320.0, 8.0));
    private final NumberSetting rescanSeconds = addSetting(new NumberSetting("RescanSeconds", "Seconds between full re-checks of the area", 5.0, 1.0, 60.0, 1.0));
    private final NumberSetting maxShown = addSetting(new NumberSetting("MaxShown", "Most spots drawn at once (nearest first)", 64.0, 8.0, 256.0, 8.0));
    private final BooleanSetting tags = addSetting(new BooleanSetting("Tags", "Show a tag with the reason on the nearest spots", true));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Draw lines to the nearest spots", false));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Marker color", 0xFFC084FC));

    private final Map<Long, List<Box>> found = new HashMap<>();
    private final ArrayDeque<Long> queue = new ArrayDeque<>();
    private int sinceFill;
    private boolean warned;

    public HiddenLightFinderModule() {
        super("HiddenLightFinder", "Anti-xray test: marks what a server leaks past anti-xray via light / palette data (own test server / singleplayer only)", Category.WORLD);
        minCells.visibleWhen(() -> method.get() == Method.GEODE_GLOW);
        method.onChanged(v -> {
            found.clear();
            queue.clear();
        });
    }

    /** Singleplayer, localhost/LAN or a server listed in AllowedServers. Also used by ChunkFinder. */
    public boolean isAllowedHere(MinecraftClient mc) {
        if (mc.isInSingleplayer()) {
            return true;
        }
        ServerInfo info = mc.getCurrentServerEntry();
        if (info == null) {
            return false;
        }
        String host = info.address.toLowerCase(Locale.ROOT).trim();
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) {
            host = host.substring(0, colon);
        }
        if (host.equals("localhost") || host.startsWith("127.") || host.equals("::1")
                || host.startsWith("192.168.") || host.startsWith("10.")) {
            return true;
        }
        for (String part : allowed.get().toLowerCase(Locale.ROOT).split("[,;\\s]+")) {
            if (!part.isEmpty() && part.equals(host)) {
                return true;
            }
        }
        return false;
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        found.clear();
        queue.clear();
        warned = false;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        if (!isAllowedHere(mc)) {
            if (!warned) {
                warned = true;
                ChatUtils.warn("HiddenLightFinder only runs in singleplayer, on localhost/LAN or on servers in AllowedServers.");
            }
            return;
        }
        ChunkPos center = mc.player.getChunkPos();
        int r = range.getInt();
        if (queue.isEmpty() && ++sinceFill >= Math.max(1, (int) Math.round(rescanSeconds.get() * 20.0))) {
            sinceFill = 0;
            List<Long> order = new ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    order.add(ChunkPos.toLong(center.x + dx, center.z + dz));
                }
            }
            order.sort((a, b) -> Integer.compare(dist2(a, center), dist2(b, center)));
            queue.addAll(order);
        }
        // one chunk per tick keeps this cheap
        Long key = queue.poll();
        if (key == null) {
            return;
        }
        int cx = ChunkPos.getPackedX(key);
        int cz = ChunkPos.getPackedZ(key);
        WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null) {
            return;
        }
        found.put(key, switch (method.get()) {
            case PALETTE -> scanPalette(chunk, cx, cz);
            case GEODE_GLOW -> scanGlow(mc, chunk, cx, cz, minY.getInt(), maxY.getInt(), minCells.getInt());
            default -> scan(mc, chunk, cx, cz, minY.getInt(), maxY.getInt());
        });
    }

    private static int dist2(long key, ChunkPos c) {
        int dx = ChunkPos.getPackedX(key) - c.x;
        int dz = ChunkPos.getPackedZ(key) - c.z;
        return dx * dx + dz * dz;
    }

    /**
     * A hidden source: the block shown here emits no light itself, yet the light value here is at least 1 and no
     * neighbour is as bright or brighter. (Light spreads downhill from a source, so lit blocks that only receive
     * light always have a brighter neighbour.)
     */
    static List<Box> scan(MinecraftClient mc, WorldChunk chunk, int cx, int cz, int lo, int hi) {
        List<Box> out = new ArrayList<>();
        ChunkSection[] sections = chunk.getSectionArray();
        BlockPos.Mutable p = new BlockPos.Mutable();
        BlockPos.Mutable n = new BlockPos.Mutable();
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            int baseY = chunk.getBottomY() + (i << 4);
            if (section == null || section.isEmpty() || baseY + 15 < lo || baseY > hi) {
                continue;
            }
            for (int y = 0; y < 16; y++) {
                int wy = baseY + y;
                if (wy < lo || wy > hi) {
                    continue;
                }
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.getLuminance() > 0) {
                            continue;
                        }
                        p.set(cx * 16 + x, wy, cz * 16 + z);
                        int light = mc.world.getLightLevel(LightType.BLOCK, p);
                        if (light <= 0) {
                            continue;
                        }
                        boolean peak = true;
                        for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values()) {
                            n.set(p, d);
                            if (mc.world.getLightLevel(LightType.BLOCK, n) >= light) {
                                peak = false;
                                break;
                            }
                        }
                        if (peak) {
                            out.add(new Box(p.toImmutable()));
                        }
                    }
                }
            }
        }
        return out;
    }

    private static boolean isBud(BlockState state) {
        var b = state.getBlock();
        return b == net.minecraft.block.Blocks.SMALL_AMETHYST_BUD || b == net.minecraft.block.Blocks.MEDIUM_AMETHYST_BUD
                || b == net.minecraft.block.Blocks.LARGE_AMETHYST_BUD || b == net.minecraft.block.Blocks.AMETHYST_CLUSTER;
    }

    /**
     * PALETTE: a section's palette (the list of block types it uses) can still name block types that the shown block
     * data no longer contains. If it names amethyst buds / clusters but none are shown, they were hidden.
     */
    static List<Box> scanPalette(WorldChunk chunk, int cx, int cz) {
        List<Box> out = new ArrayList<>();
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            if (section == null || section.isEmpty() || !section.hasAny(HiddenLightFinderModule::isBud)) {
                continue;
            }
            int[] shown = {0};
            section.getBlockStateContainer().count((state, n) -> {
                if (isBud(state)) {
                    shown[0] += n;
                }
            });
            if (shown[0] > 0) {
                continue; // really there and visible, nothing hidden
            }
            int baseY = chunk.getBottomY() + (i << 4);
            out.add(new Box(cx * 16, baseY, cz * 16, cx * 16 + 16, baseY + 16, cz * 16 + 16));
        }
        return out;
    }

    /**
     * GEODE_GLOW: the rim of a geode's inside shows as air with no light, next to air at light 4 (large buds), where
     * nothing around is brighter than 4. Enough of those cells in one chunk make a hit.
     */
    public static List<Box> scanGlow(MinecraftClient mc, WorldChunk chunk, int cx, int cz, int yLo, int yHi, int minCells) {
        List<Box> cells = new ArrayList<>();
        ChunkSection[] sections = chunk.getSectionArray();
        BlockPos.Mutable p = new BlockPos.Mutable();
        BlockPos.Mutable n = new BlockPos.Mutable();
        int lo = Math.max(-58, yLo);
        int hi = Math.min(30, yHi);
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            int baseY = chunk.getBottomY() + (i << 4);
            if (section == null || section.isEmpty() || baseY + 15 < lo || baseY > hi) {
                continue;
            }
            for (int y = 0; y < 16; y++) {
                int wy = baseY + y;
                if (wy < lo || wy > hi) {
                    continue;
                }
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (!section.getBlockState(x, y, z).isAir()) {
                            continue;
                        }
                        p.set(cx * 16 + x, wy, cz * 16 + z);
                        if (mc.world.getLightLevel(LightType.BLOCK, p) != 0) {
                            continue;
                        }
                        int brightest = 0;
                        boolean litOpen = false;
                        boolean tooBright = false;
                        for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values()) {
                            n.set(p, d);
                            int v = mc.world.getLightLevel(LightType.BLOCK, n);
                            if (v > 4) {
                                tooBright = true;
                                break;
                            }
                            brightest = Math.max(brightest, v);
                            if (v == 4 && mc.world.getBlockState(n).isAir()) {
                                litOpen = true;
                            }
                        }
                        if (!tooBright && brightest == 4 && litOpen && cells.size() < 200) {
                            cells.add(new Box(p.toImmutable()));
                        }
                    }
                }
            }
        }
        return cells.size() >= minCells ? cells : new ArrayList<>();
    }

    private static String reason(Method m) {
        return switch (m) {
            case PALETTE -> "Hidden amethyst (palette)";
            case GEODE_GLOW -> "Hidden geode (glow)";
            default -> "Hidden light source";
        };
    }

    /** Pill tags that say why a spot is flagged (same look as the other ESP tags). */
    @EventHandler
    private void onRender2D(com.neonclient.event.events.Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || found.isEmpty() || !isAllowedHere(mc) || !tags.get()) {
            return;
        }
        List<Box> all = new ArrayList<>();
        for (List<Box> list : found.values()) {
            all.addAll(list);
        }
        var eye = mc.player.getEyePos();
        all.sort((a, b) -> Double.compare(a.getCenter().squaredDistanceTo(eye), b.getCenter().squaredDistanceTo(eye)));
        String text = reason(method.get());
        int c = color.get();
        for (int i = 0; i < all.size() && i < 12 && i < maxShown.getInt(); i++) {
            Box b = all.get(i);
            var ctr = b.getCenter();
            double dist = Math.sqrt(ctr.squaredDistanceTo(eye));
            WorldDraw.tag(event.getContext(), mc, ctr.x, b.maxY + 0.4, ctr.z, text, c, dist);
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || found.isEmpty() || !isAllowedHere(mc)) {
            return;
        }
        List<Box> all = new ArrayList<>();
        for (List<Box> list : found.values()) {
            all.addAll(list);
        }
        var eye = mc.player.getEyePos();
        all.sort((a, b) -> Double.compare(a.getCenter().squaredDistanceTo(eye), b.getCenter().squaredDistanceTo(eye)));
        int c = color.get();
        for (int i = 0; i < all.size() && i < maxShown.getInt(); i++) {
            Box b = all.get(i);
            WorldDraw.box(b, c);
            if (tracers.get() && i < 6) {
                WorldDraw.tracer(mc, false, b.getCenter().x, b.getCenter().y, b.getCenter().z, WorldDraw.alpha(c, 170));
            }
        }
    }

    @Override
    protected void onDisable() {
        found.clear();
        queue.clear();
        warned = false;
    }

    @Override
    public String getHudSuffix() {
        int n = 0;
        for (List<Box> l : found.values()) {
            n += l.size();
        }
        return String.valueOf(n);
    }
}
