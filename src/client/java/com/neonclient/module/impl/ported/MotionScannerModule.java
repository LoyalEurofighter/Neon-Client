package com.neonclient.module.impl.ported;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.HiddenLightFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.LightData;
import net.minecraft.network.packet.s2c.play.LightUpdateS2CPacket;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Ported from the old Gooba client's "Motion Scanner". Reads the sky-light data the server sends with chunks:
 * underground sections whose sky light arrives as an explicit all-zero array are unusual, and several of them in
 * neighbouring chunks point to a base. Because this reads light data (information the server may not intend to
 * give), it only runs in singleplayer, on localhost / LAN, or on servers listed in Hidden Light Finder's AllowedServers.
 */
public class MotionScannerModule extends Module {
    private final NumberSetting sensitivity = addSetting(new NumberSetting("Sensitivity", "Suspicious chunks needed next to each other", 1.0, 1.0, 5.0, 1.0));
    private final NumberSetting opacity = addSetting(new NumberSetting("Opacity", "Opacity of the column", 140.0, 10.0, 255.0, 5.0));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Color of the column and tag", 0xFF2882FF));
    private final BooleanSetting chat = addSetting(new BooleanSetting("ChatNotifications", "Chat message on detection", true));
    private final BooleanSetting coords = addSetting(new BooleanSetting("ShowCoords", "Include coordinates in the message", true));
    private final BooleanSetting sound = addSetting(new BooleanSetting("Sound", "Play a sound on detection", true));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Line to every detected chunk", false));
    private final BooleanSetting tags = addSetting(new BooleanSetting("Tags", "Label above detected chunks", true));

    private enum Status { UNKNOWN, EMPTY_MASK, ZEROED, UNIFORM_MAX, NORMAL }

    private record Pending(int cx, int cz, LightData data) { }

    private static final class Snapshot {
        final int sectionCount;
        final int bottomSection;
        final Status[] sky;

        Snapshot(int sectionCount, int bottomSection) {
            this.sectionCount = sectionCount;
            this.bottomSection = bottomSection;
            this.sky = new Status[sectionCount + 2];
            java.util.Arrays.fill(sky, Status.UNKNOWN);
        }
    }

    private final ConcurrentLinkedQueue<Pending> pending = new ConcurrentLinkedQueue<>();
    private final ConcurrentHashMap<Long, Snapshot> snapshots = new ConcurrentHashMap<>();
    private final Set<Long> suspicious = ConcurrentHashMap.newKeySet();
    private final Set<Long> grouped = ConcurrentHashMap.newKeySet();
    private final Set<Long> detected = ConcurrentHashMap.newKeySet();
    private Object lastWorld;

    public MotionScannerModule() {
        super("MotionScanner", "Spots bases from sky-light data in chunk packets (ported; needs AllowedServers / singleplayer)", Category.PORTED);
        coords.visibleWhen(chat::get);
    }

    private boolean allowed(MinecraftClient mc) {
        NeonClient neon = NeonClient.getInstance();
        HiddenLightFinderModule gate = neon == null ? null : neon.getModuleManager().get(HiddenLightFinderModule.class);
        return gate != null && gate.isAllowedHere(mc);
    }

    @Override
    protected void onEnable() {
        reset();
        MinecraftClient mc = getMc();
        if (mc != null && mc.world != null && !allowed(mc)) {
            ChatUtils.warn("Motion Scanner only runs in singleplayer, on localhost / LAN or on AllowedServers (Hidden Light Finder).");
        }
    }

    @Override
    protected void onDisable() {
        reset();
    }

    private void reset() {
        pending.clear();
        snapshots.clear();
        suspicious.clear();
        grouped.clear();
        detected.clear();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        reset();
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (event.getPacket() instanceof ChunkDataS2CPacket p) {
            queue(p.getChunkX(), p.getChunkZ(), p.getLightData());
        } else if (event.getPacket() instanceof LightUpdateS2CPacket p) {
            queue(p.getChunkX(), p.getChunkZ(), p.getData());
        }
    }

    private void queue(int cx, int cz, LightData data) {
        if (data != null && pending.size() < 20000) pending.offer(new Pending(cx, cz, data));
    }

    private static Status classify(byte[] nibbles) {
        if (nibbles == null || nibbles.length != 2048) return Status.UNKNOWN;
        boolean zero = true;
        boolean max = true;
        for (byte b : nibbles) {
            if (b != 0) zero = false;
            if (b != -1) max = false;
            if (!zero && !max) return Status.NORMAL;
        }
        return zero ? Status.ZEROED : (max ? Status.UNIFORM_MAX : Status.NORMAL);
    }

    private static void apply(LightData data, Snapshot snap) {
        BitSet inited = data.getInitedSky();
        BitSet uninited = data.getUninitedSky();
        List<byte[]> nibbles = data.getSkyNibbles();
        int idx = 0;
        for (int j = 0; j < snap.sky.length; j++) {
            if (inited != null && inited.get(j)) {
                byte[] arr = nibbles != null && idx < nibbles.size() ? nibbles.get(idx) : null;
                idx++;
                snap.sky[j] = classify(arr);
            } else if (uninited != null && uninited.get(j)) {
                snap.sky[j] = Status.EMPTY_MASK;
            }
        }
    }

    private static boolean suspiciousSnapshot(Snapshot s) {
        int n = Math.min(s.sectionCount, s.sky.length - 1);
        for (int j = 1; j <= n; j++) {
            int lo = (s.bottomSection + j - 1) * 16;
            int hi = lo + 15;
            if (hi >= -64 && lo <= 184 && hi < 62 && s.sky[j] == Status.ZEROED) return true;
        }
        return false;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null || mc.player == null) {
            pending.clear();
            return;
        }
        if (mc.world != lastWorld) {
            reset();
            lastWorld = mc.world;
        }
        if (!allowed(mc) || mc.player.getY() < 0.0) {
            pending.clear();
            return;
        }
        int sections = mc.world.countVerticalSections();
        int bottom = mc.world.getBottomSectionCoord();
        for (int i = 0; i < 4096; i++) {
            Pending p = pending.poll();
            if (p == null) break;
            long key = ChunkPos.toLong(p.cx, p.cz);
            Snapshot snap = snapshots.get(key);
            if (snap == null || snap.sectionCount != sections || snap.bottomSection != bottom) {
                snap = new Snapshot(sections, bottom);
                snapshots.put(key, snap);
            }
            try {
                apply(p.data, snap);
            } catch (Throwable t) {
                continue;
            }
            if (suspiciousSnapshot(snap)) suspicious.add(key);
        }
        detectGroups(mc);
    }

    private void detectGroups(MinecraftClient mc) {
        Set<Long> left = new HashSet<>(suspicious);
        int need = sensitivity.getInt();
        while (!left.isEmpty()) {
            long start = left.iterator().next();
            List<Long> group = new ArrayList<>();
            ArrayDeque<Long> work = new ArrayDeque<>();
            left.remove(start);
            work.add(start);
            while (!work.isEmpty()) {
                long c = work.removeFirst();
                group.add(c);
                int x = ChunkPos.getPackedX(c);
                int z = ChunkPos.getPackedZ(c);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if ((dx != 0 || dz != 0) && left.remove(ChunkPos.toLong(x + dx, z + dz))) {
                            work.addLast(ChunkPos.toLong(x + dx, z + dz));
                        }
                    }
                }
            }
            if (group.size() < need) continue;
            boolean known = false;
            for (long c : group) {
                if (grouped.contains(c)) {
                    known = true;
                    break;
                }
            }
            grouped.addAll(group);
            if (known) continue;
            long near = nearest(mc, group);
            if (detected.add(near)) notifyDetection(mc, ChunkPos.getPackedX(near), ChunkPos.getPackedZ(near));
        }
    }

    private long nearest(MinecraftClient mc, List<Long> group) {
        ChunkPos here = mc.player.getChunkPos();
        long best = group.get(0);
        double bd = Double.MAX_VALUE;
        for (long c : group) {
            double dx = ChunkPos.getPackedX(c) - here.x;
            double dz = ChunkPos.getPackedZ(c) - here.z;
            double d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    private void notifyDetection(MinecraftClient mc, int cx, int cz) {
        if (sound.get()) mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.2f, 1.2f);
        if (chat.get()) {
            ChatUtils.warn(coords.get()
                    ? String.format("Motion Scanner: base detected near %d, %d", cx * 16 + 8, cz * 16 + 8)
                    : "Motion Scanner: base detected");
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || detected.isEmpty()) return;
        ChunkPos here = mc.player.getChunkPos();
        int argb = (color.get() & 0xFFFFFF) | (opacity.getInt() << 24);
        for (long c : detected) {
            int cx = ChunkPos.getPackedX(c);
            int cz = ChunkPos.getPackedZ(c);
            if (Math.abs(cx - here.x) > 17 || Math.abs(cz - here.z) > 17) continue;
            double x = cx * 16.0;
            double z = cz * 16.0;
            WorldDraw.box(new Box(x, -64, z, x + 16, 320, z + 16), argb);
            if (tracers.get()) WorldDraw.tracer(mc, false, x + 8, mc.player.getY(), z + 8, argb | 0xFF000000);
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || detected.isEmpty() || !tags.get()) return;
        for (long c : detected) {
            double x = ChunkPos.getPackedX(c) * 16.0 + 8;
            double z = ChunkPos.getPackedZ(c) * 16.0 + 8;
            double y = mc.player.getY() + 2;
            double d = Math.sqrt(mc.player.squaredDistanceTo(x, y, z));
            WorldDraw.tag(event.getContext(), mc, x, y, z, "Base (light)", color.get() | 0xFF000000, d);
        }
    }

    @Override
    public String getHudSuffix() {
        return detected.isEmpty() ? "" : String.valueOf(detected.size());
    }
}
