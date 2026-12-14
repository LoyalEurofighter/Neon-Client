package com.neonclient.module.impl.ported;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Ported from the old Gooba client: tells you when a mob spawner shows up and marks it (box, tracer, beam). */
public class SpawnerNotifierModule extends Module {
    private final BooleanSetting popup = addSetting(new BooleanSetting("HudPopup", "Show a popup at the top of the screen", true));
    private final BooleanSetting chat = addSetting(new BooleanSetting("ChatFeedback", "Print a chat message", true));
    private final BooleanSetting sound = addSetting(new BooleanSetting("Sound", "Play a sound", true));
    private final NumberSetting pitch = addSetting(new NumberSetting("Pitch", "Sound pitch", 1.2, 0.5, 2.0, 0.1));
    private final BooleanSetting esp = addSetting(new BooleanSetting("ESP", "Draw a box on spawners", true));
    private final BooleanSetting tracers = addSetting(new BooleanSetting("Tracers", "Line to every spawner", false));
    private final BooleanSetting beams = addSetting(new BooleanSetting("Beams", "Vertical beam above every spawner", true));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Color of box, tracer and beam", 0xFFFF3B3B));
    private final NumberSetting radius = addSetting(new NumberSetting("ChunkRadius", "Chunk radius to scan", 12.0, 2.0, 32.0, 1.0));

    private final Map<BlockPos, String> spawners = new ConcurrentHashMap<>();
    private final Set<Long> scanned = ConcurrentHashMap.newKeySet();
    private ExecutorService scanner;
    private int pending;
    private String pendingName = "";
    private long flushAt;
    private String popupText = "";
    private long popupUntil;
    private int checkTimer;

    public SpawnerNotifierModule() {
        super("SpawnerNotifier", "Alerts and marks mob spawners as chunks load (ported from the old client)", Category.PORTED);
        beams.visibleWhen(esp::get);
        pitch.visibleWhen(sound::get);
    }

    @Override
    protected void onEnable() {
        spawners.clear();
        scanned.clear();
        pending = 0;
        scanner = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Neon-SpawnerNotifier");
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
        spawners.clear();
        scanned.clear();
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        spawners.clear();
        scanned.clear();
        pending = 0;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || scanner == null) return;
        ChunkPos here = mc.player.getChunkPos();
        int r = radius.getInt();
        int budget = 4;
        for (int ring = 0; ring <= r && budget > 0; ring++) {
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
                            scan(mc, chunk);
                        } catch (Throwable ignored) {
                            // chunk unloaded mid-scan
                        }
                    });
                }
            }
        }
        if (++checkTimer >= 40) {
            checkTimer = 0;
            scanned.removeIf(k -> {
                ChunkPos p = new ChunkPos(k);
                return Math.abs(p.x - here.x) > r + 3 || Math.abs(p.z - here.z) > r + 3;
            });
            spawners.keySet().removeIf(p -> mc.world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)
                    && !mc.world.getBlockState(p).isOf(Blocks.SPAWNER));
        }
        if (pending > 0 && System.currentTimeMillis() >= flushAt) {
            flush(mc);
        }
    }

    private void scan(MinecraftClient mc, WorldChunk chunk) {
        ChunkSection[] sections = chunk.getSectionArray();
        int bottom = chunk.getBottomY();
        int sx = chunk.getPos().getStartX();
        int sz = chunk.getPos().getStartZ();
        for (int si = 0; si < sections.length; si++) {
            ChunkSection s = sections[si];
            if (s == null || s.isEmpty() || !s.hasAny(st -> st.isOf(Blocks.SPAWNER))) continue;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        if (s.getBlockState(x, y, z).isOf(Blocks.SPAWNER)) {
                            BlockPos pos = new BlockPos(sx + x, bottom + (si << 4) + y, sz + z);
                            BlockEntity be = chunk.getBlockEntity(pos);
                            String name = be instanceof MobSpawnerBlockEntity sp ? ChunkFinderModule.spawnerMobName(sp, chunk.getWorld()) : null;
                            if (spawners.putIfAbsent(pos, name == null ? "Spawner" : name) == null) {
                                synchronized (this) {
                                    pending++;
                                    pendingName = name == null ? "Spawner" : name;
                                    flushAt = System.currentTimeMillis() + 600;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private synchronized void flush(MinecraftClient mc) {
        int n = pending;
        String name = pendingName;
        pending = 0;
        String text = n == 1 ? "SPAWNER: " + name.toUpperCase(java.util.Locale.ROOT) : n + " SPAWNERS FOUND";
        if (chat.get()) ChatUtils.warn(n == 1 ? "Spawner found: " + name : n + " spawners found");
        if (sound.get() && mc.player != null) {
            mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.2f, pitch.get().floatValue());
        }
        if (popup.get()) {
            popupText = text;
            popupUntil = System.currentTimeMillis() + 4000;
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || spawners.isEmpty()) return;
        int argb = color.get() | 0xFF000000;
        for (BlockPos p : spawners.keySet()) {
            if (esp.get()) {
                WorldDraw.box(new Box(p), argb);
                if (beams.get()) {
                    WorldDraw.line(new Vec3d(p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5),
                            new Vec3d(p.getX() + 0.5, mc.world.getTopYInclusive() + 1, p.getZ() + 0.5), argb, 2.0f);
                }
            }
            if (tracers.get()) {
                WorldDraw.tracer(mc, false, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, argb);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) return;
        DrawContext ctx = event.getContext();
        if (esp.get()) {
            int argb = color.get() | 0xFF000000;
            Set<String> seen = new HashSet<>();
            for (Map.Entry<BlockPos, String> e : spawners.entrySet()) {
                BlockPos p = e.getKey();
                double d = Math.sqrt(mc.player.squaredDistanceTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
                WorldDraw.tag(ctx, mc, p.getX() + 0.5, p.getY() + 1.4, p.getZ() + 0.5, e.getValue(), argb, d);
            }
        }
        if (popup.get() && System.currentTimeMillis() < popupUntil) {
            int w = mc.textRenderer.getWidth(popupText) + 24;
            int x = (WorldDraw.width(mc) - w) / 2;
            int y = 24;
            ctx.fill(x, y, x + w, y + 20, 0xE0141922);
            ctx.fill(x, y, x + 3, y + 20, color.get() | 0xFF000000);
            ctx.drawTextWithShadow(mc.textRenderer, popupText, x + 12, y + 6, 0xFFF2F5FA);
        }
    }

    @Override
    public String getHudSuffix() {
        return spawners.isEmpty() ? "" : String.valueOf(spawners.size());
    }
}
