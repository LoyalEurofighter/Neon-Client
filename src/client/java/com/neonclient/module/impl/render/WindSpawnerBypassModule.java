package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wind Spawner Bypass: dedicated spawner finder.
 *
 * <p>Collects every mob spawner / trial spawner the server tells the client about (the block-entity
 * data inside chunk packets, plus already-loaded chunks as a fallback), keeps them pinned while the
 * block entity still exists, and draws a 3D box, tracer and nametag (with the mob type) for each.
 * An optional Y waypoint floats above each spawner at a fixed height (default Y 70) with a vertical
 * guide line down to it, so you can find the spot from the surface.
 *
 * <p>It only uses data the server already sent to your client. For singleplayer or your own server.
 */
public class WindSpawnerBypassModule extends Module {
    private final BooleanSetting boxes = addSetting(
            new BooleanSetting("Boxes", "Draw a 3D box around each spawner", true)
    );
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Draw a line from the crosshair to each spawner", true)
    );
    private final BooleanSetting nametags = addSetting(
            new BooleanSetting("Nametags", "Show mob type and distance above each spawner", true)
    );
    private final BooleanSetting waypoint = addSetting(
            new BooleanSetting("Waypoint", "Show a waypoint above each spawner at WaypointY", true)
    );
    private final NumberSetting waypointY = addSetting(
            new NumberSetting("WaypointY", "Y level the waypoint is placed at", 70.0, -64.0, 320.0, 1.0)
    );
    private final BooleanSetting waypointLine = addSetting(
            new BooleanSetting("WaypointLine", "Draw a vertical line from the waypoint down to the spawner", true)
    );
    private final BooleanSetting trialSpawners = addSetting(
            new BooleanSetting("TrialSpawners", "Also track trial spawners", true)
    );
    private final ColorSetting color = addSetting(
            new ColorSetting("Color", "Color of boxes, tracers, nametags and waypoints", 0xFFFF4444)
    );
    private final NumberSetting maxDistance = addSetting(
            new NumberSetting("MaxDistance", "Max distance to show a spawner (0 = unlimited)", 0.0, 0.0, 1024.0, 16.0)
    );
    private final NumberSetting maxRendered = addSetting(
            new NumberSetting("MaxRendered", "Max spawners drawn per frame (nearest first)", 24.0, 4.0, 128.0, 4.0)
    );
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius for the fallback scan", 8.0, 1.0, 16.0, 1.0)
    );
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Announce newly found spawners in chat", true)
    );

    private final BooleanSetting autoRescan = addSetting(
            new BooleanSetting("AutoRescan", "Re-check what is still there automatically (found things are remembered until a rescan sees them gone)", true)
    );
    private final NumberSetting rescanSeconds = addSetting(
            new NumberSetting("RescanSeconds", "Seconds between automatic rescans", 1.0, 0.25, 60.0, 0.25)
    );

    private final Map<BlockPos, Spawner> found = new ConcurrentHashMap<>();
    private final Set<BlockPos> announced = ConcurrentHashMap.newKeySet();
    private final List<Spawner> renderList = new ArrayList<>();
    private int tickCounter;

    public WindSpawnerBypassModule() {
        super("WindSpawnerBypass", "Spawner ESP from server-sent block entities: box, tracer, mob nametag and a Y waypoint", Category.WIND);
        waypointY.visibleWhen(waypoint::get);
        waypointLine.visibleWhen(waypoint::get);
    }

    // ---- data from the server ----------------------------------------------------------------

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof ChunkDataS2CPacket chunkPacket) {
            int cx = chunkPacket.getChunkX();
            int cz = chunkPacket.getChunkZ();
            chunkPacket.getChunkData().getBlockEntities(cx, cz).accept(this::ingest);
        } else if (event.getPacket() instanceof BlockEntityUpdateS2CPacket update) {
            ingest(update.getPos(), update.getBlockEntityType(), update.getNbt());
        }
    }

    private void ingest(BlockPos pos, BlockEntityType<?> type, NbtCompound nbt) {
        if (pos == null || type == null) {
            return;
        }
        boolean trial = type == BlockEntityType.TRIAL_SPAWNER;
        if (type != BlockEntityType.MOB_SPAWNER && !trial) {
            return;
        }
        String mob = trial ? null : mobFromNbt(nbt);
        BlockPos key = pos.toImmutable();
        found.put(key, new Spawner(key, trial, mob, 0));
    }

    private static String mobFromNbt(NbtCompound nbt) {
        if (nbt == null) {
            return null;
        }
        try {
            var spawnData = nbt.getCompound("SpawnData");
            if (spawnData.isPresent()) {
                var entity = spawnData.get().getCompound("entity");
                if (entity.isPresent()) {
                    var id = entity.get().getString("id");
                    if (id.isPresent() && !id.get().isBlank()) {
                        return prettify(id.get());
                    }
                }
            }
        } catch (Throwable ignored) {
            // unknown NBT layout: fall back to a generic label
        }
        return null;
    }

    private static String prettify(String rawId) {
        String name = rawId.contains(":") ? rawId.substring(rawId.indexOf(':') + 1) : rawId;
        StringBuilder sb = new StringBuilder();
        for (String part : name.split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    // ---- bookkeeping -------------------------------------------------------------------------

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        int interval = autoRescan.get() ? Math.max(1, (int) Math.round(rescanSeconds.get() * 20.0)) : 20;
        if (++tickCounter < interval) {
            return;
        }
        tickCounter = 0;
        rebuild(autoRescan.get());
    }

    @EventHandler
    private void onWorldChange(com.neonclient.event.events.WorldChangeEvent event) {
        found.clear();
        announced.clear();
        renderList.clear();
    }

    private void rebuild(boolean scan) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }

        // Fallback: block entities of chunks that are already loaded
        if (scan) {
        ChunkPos center = mc.player.getChunkPos();
        int r = chunkRadius.getInt();
        for (int cx = center.x - r; cx <= center.x + r; cx++) {
            for (int cz = center.z - r; cz <= center.z + r; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos pos = be.getPos();
                    if (found.containsKey(pos)) {
                        continue;
                    }
                    BlockEntityType<?> type = be.getType();
                    if (type == BlockEntityType.MOB_SPAWNER) {
                        String mob = be instanceof MobSpawnerBlockEntity s ? ChunkFinderModule.spawnerMobName(s, mc.world) : null;
                        BlockPos key = pos.toImmutable();
                        found.put(key, new Spawner(key, false, mob, 0));
                    } else if (type == BlockEntityType.TRIAL_SPAWNER) {
                        BlockPos key = pos.toImmutable();
                        found.put(key, new Spawner(key, true, null, 0));
                    }
                }
            }
        }

        // Spawners are remembered forever (also when you walk away and the chunk unloads). Only a rescan that
        // sees the loaded chunk without the spawner removes it.
        found.keySet().removeIf(pos -> {
            WorldChunk chunk = mc.world.getChunkManager().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
            if (chunk == null || chunk.getBlockEntity(pos) != null) {
                return false;
            }
            announced.remove(pos);
            return true;
        });
        }

        double maxDist = maxDistance.get();
        renderList.clear();
        for (Spawner s : found.values()) {
            if (s.trial && !trialSpawners.get()) {
                continue;
            }
            int dist = (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(
                    s.pos.getX() + 0.5, s.pos.getY() + 0.5, s.pos.getZ() + 0.5)));
            if (maxDist > 0.0 && dist > maxDist) {
                continue;
            }
            renderList.add(new Spawner(s.pos, s.trial, s.mob, dist));
            if (chatAlert.get() && announced.add(s.pos)) {
                ChatUtils.warn(String.format("%s at %d, %d, %d", s.label(), s.pos.getX(), s.pos.getY(), s.pos.getZ()));
            }
        }
        renderList.sort(Comparator.comparingInt(Spawner::distance));
    }

    // ---- drawing -----------------------------------------------------------------------------

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || renderList.isEmpty()) {
            return;
        }
        int base = color.get();
        int tracerColor = (base & 0x00FFFFFF) | 0xA0000000;
        int limit = Math.min(maxRendered.getInt(), renderList.size());
        for (int i = 0; i < limit; i++) {
            BlockPos pos = renderList.get(i).pos;
            if (boxes.get()) {
                WorldDraw.box(new net.minecraft.util.math.Box(pos), base);
            }
            if (tracers.get() && i < 6) { // only the nearest few
                WorldDraw.tracer(mc, false, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, tracerColor);
            }
            if (waypoint.get() && waypointLine.get()) {
                WorldDraw.line(new Vec3d(pos.getX() + 0.5, waypointY.get(), pos.getZ() + 0.5),
                        new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), tracerColor, 1.6f);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || renderList.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        int base = color.get();
        int tracerColor = (base & 0x00FFFFFF) | 0xA0000000;
        int limit = Math.min(maxRendered.getInt(), renderList.size());

        // Labels last, farthest first, so near ones stay readable
        for (int i = 0; i < limit; i++) {
            Spawner s = renderList.get(i);
            BlockPos pos = s.pos;
            if (nametags.get()) {
                ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                        pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, w, h);
                if (pt != null && s.distance <= 256) {
                    WorldDraw.tag(ctx, mc, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                            s.label() + " " + s.distance + "m", base, s.distance);
                }
            }
            if (waypoint.get()) {
                // Clamped to the screen edge: the waypoint never disappears, even when it is
                // far above/below you or behind you while you stand next to the spawner.
                ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectClamped(
                        pos.getX() + 0.5, waypointY.get(), pos.getZ() + 0.5, w, h, 80, 44, 20);
                if (pt != null) {
                    String coords = pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
                    drawPill(ctx, mc, pt, "Waypoint: " + s.label() + " " + s.distance + "m", coords, base);
                }
            }
        }
    }

    private static void drawPill(DrawContext ctx, MinecraftClient mc, ProjectionUtils.ScreenPoint pt,
                                 String line1, String line2, int accent) {
        int textW = mc.textRenderer.getWidth(line1);
        if (line2 != null) {
            textW = Math.max(textW, mc.textRenderer.getWidth(line2));
        }
        int boxW = textW + 11;
        int boxH = line2 == null ? 12 : 23;
        int bx = Math.round(pt.x()) - boxW / 2;
        int by = Math.round(pt.y()) - boxH;
        ctx.fill(bx, by, bx + boxW, by + boxH, 0xB80A0E14);
        ctx.fill(bx, by, bx + 2, by + boxH, accent);
        ctx.drawTextWithShadow(mc.textRenderer, line1, bx + 5, by + 2, accent);
        if (line2 != null) {
            ctx.drawTextWithShadow(mc.textRenderer, line2, bx + 5, by + 13, 0xFFF5F8FC);
        }
    }

    // ---- housekeeping ------------------------------------------------------------------------

    @Override
    protected void onEnable() {
        tickCounter = 20;
    }

    @Override
    protected void onDisable() {
        renderList.clear();
    }

    @Override
    protected void onDisconnect() {
        found.clear();
        announced.clear();
        renderList.clear();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(renderList.size());
    }

    private record Spawner(BlockPos pos, boolean trial, String mob, int distance) {
        String label() {
            if (trial) {
                return "Trial Spawner";
            }
            return mob != null ? mob + " Spawner" : "Spawner";
        }
    }
}
