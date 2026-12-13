package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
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
    private final StringSetting allowed = addSetting(new StringSetting(
            "AllowedServers", "Addresses this test tool may run on (comma separated). Singleplayer and localhost always work",
            "localhost,127.0.0.1", 200));
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Chunks around you that are checked", 6.0, 2.0, 16.0, 1.0));
    private final NumberSetting minY = addSetting(new NumberSetting("MinY", "Lowest height checked", -64.0, -64.0, 320.0, 8.0));
    private final NumberSetting maxY = addSetting(new NumberSetting("MaxY", "Highest height checked", 64.0, -64.0, 320.0, 8.0));
    private final NumberSetting rescanSeconds = addSetting(new NumberSetting("RescanSeconds", "Seconds between full re-checks of the area", 5.0, 1.0, 60.0, 1.0));
    private final NumberSetting maxShown = addSetting(new NumberSetting("MaxShown", "Most spots drawn at once (nearest first)", 64.0, 8.0, 256.0, 8.0));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Draw lines to the nearest spots", false));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Marker color", 0xFFC084FC));

    private final Map<Long, List<BlockPos>> found = new HashMap<>();
    private final ArrayDeque<Long> queue = new ArrayDeque<>();
    private int sinceFill;
    private boolean warned;

    public HiddenLightFinderModule() {
        super("HiddenLightFinder", "Anti-xray test: marks light sources hidden behind fake blocks (own test server / singleplayer only)", Category.WORLD);
    }

    private boolean allowedHere(MinecraftClient mc) {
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
        if (!allowedHere(mc)) {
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
        found.put(key, scan(mc, chunk, cx, cz));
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
    private List<BlockPos> scan(MinecraftClient mc, WorldChunk chunk, int cx, int cz) {
        List<BlockPos> out = new ArrayList<>();
        ChunkSection[] sections = chunk.getSectionArray();
        BlockPos.Mutable p = new BlockPos.Mutable();
        BlockPos.Mutable n = new BlockPos.Mutable();
        int lo = minY.getInt();
        int hi = maxY.getInt();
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
                            out.add(p.toImmutable());
                        }
                    }
                }
            }
        }
        return out;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || found.isEmpty() || !allowedHere(mc)) {
            return;
        }
        List<BlockPos> all = new ArrayList<>();
        for (List<BlockPos> list : found.values()) {
            all.addAll(list);
        }
        var eye = mc.player.getEyePos();
        all.sort((a, b) -> Double.compare(a.getSquaredDistance(eye), b.getSquaredDistance(eye)));
        int c = color.get();
        for (int i = 0; i < all.size() && i < maxShown.getInt(); i++) {
            BlockPos pos = all.get(i);
            WorldDraw.box(new Box(pos), c);
            if (tracers.get() && i < 6) {
                WorldDraw.tracer(mc, false, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, WorldDraw.alpha(c, 170));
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
        for (List<BlockPos> l : found.values()) {
            n += l.size();
        }
        return String.valueOf(n);
    }
}
