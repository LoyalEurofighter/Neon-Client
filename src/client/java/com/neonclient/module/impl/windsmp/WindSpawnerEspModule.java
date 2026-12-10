package com.neonclient.module.impl.windsmp;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wind SMP spawner ESP: pins every mob/trial spawner the server sends us and keeps its marker
 * (box, tracer, label) on screen at any distance - including right next to or inside the block.
 * Markers are only removed by {@code Clear}/disconnect, never by walking up to them.
 */
public class WindSpawnerEspModule extends Module {
    private final BooleanSetting blockBorders = addSetting(
            new BooleanSetting("BlockBorders", "Draw a wireframe box around each spawner", true)
    );
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Draw a line from the crosshair to each spawner", true)
    );
    private final BooleanSetting nametags = addSetting(
            new BooleanSetting("Nametags", "Show the mob type and distance above each spawner", true)
    );
    private final ColorSetting color = addSetting(
            new ColorSetting("Color", "Color of the spawner markers", 0xFFFF3344)
    );
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius scanned for spawners", 10.0, 1.0, 24.0, 1.0)
    );
    private final BooleanSetting clearNow = addSetting(
            new BooleanSetting("Clear", "Click to remove all pinned spawner markers", false)
    );

    private final Map<BlockPos, String> pinned = new ConcurrentHashMap<>();
    private int tick;

    public WindSpawnerEspModule() {
        super("WindSpawnerESP", "Wind SMP: persistent spawner markers that stay visible at every distance", Category.WIND_SMP);
        clearNow.onChanged(v -> {
            if (Boolean.TRUE.equals(v)) {
                pinned.clear();
                clearNow.set(false);
            }
        });
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (event.getPacket() instanceof ChunkDataS2CPacket packet) {
            packet.getChunkData().getBlockEntities(packet.getChunkX(), packet.getChunkZ())
                    .accept((pos, type, nbt) -> pin(pos, type, "Spawner"));
        } else if (event.getPacket() instanceof BlockEntityUpdateS2CPacket packet) {
            pin(packet.getPos(), packet.getBlockEntityType(), "Spawner");
        }
    }

    private void pin(BlockPos pos, BlockEntityType<?> type, String label) {
        if (pos != null && (type == BlockEntityType.MOB_SPAWNER || type == BlockEntityType.TRIAL_SPAWNER)) {
            pinned.putIfAbsent(pos.toImmutable(), label);
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || ++tick < 20) {
            return;
        }
        tick = 0;
        ChunkPos center = mc.player.getChunkPos();
        int r = chunkRadius.getInt();
        for (int cx = center.x - r; cx <= center.x + r; cx++) {
            for (int cz = center.z - r; cz <= center.z + r; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be.getType() != BlockEntityType.MOB_SPAWNER && be.getType() != BlockEntityType.TRIAL_SPAWNER) {
                        continue;
                    }
                    String label = "Spawner";
                    if (be instanceof MobSpawnerBlockEntity spawner) {
                        String mob = ChunkFinderModule.spawnerMobName(spawner, mc.world);
                        if (mob != null) label = mob + " Spawner";
                    }
                    pinned.put(be.getPos().toImmutable(), label);
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || pinned.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        int argb = color.get() | 0xFF000000;
        int tracerColor = (argb & 0x00FFFFFF) | 0xB8000000;

        // Distance is intentionally never used to hide a marker (no arrival / fade-out logic).
        List<Map.Entry<BlockPos, String>> entries = new ArrayList<>(pinned.entrySet());
        entries.sort(Comparator.comparingDouble((Map.Entry<BlockPos, String> e) -> dist2(mc, e.getKey())).reversed());

        for (Map.Entry<BlockPos, String> e : entries) {
            BlockPos pos = e.getKey();
            if (blockBorders.get()) {
                RenderUtils.drawProjectedBox(ctx, pos.getX(), pos.getY(), pos.getZ(),
                        pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0, w, h, argb);
            }
            if (tracers.get()) {
                ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, w, h);
                if (pt != null) {
                    RenderUtils.drawLine(ctx, w * 0.5f, h * 0.5f, pt.x(), pt.y(), tracerColor);
                }
            }
            if (nametags.get()) {
                ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                        pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, w, h);
                if (pt != null) {
                    String text = e.getValue() + " " + (int) Math.round(Math.sqrt(dist2(mc, pos))) + "m";
                    int boxW = mc.textRenderer.getWidth(text) + 10;
                    int bx = Math.round(pt.x()) - boxW / 2;
                    int by = Math.round(pt.y()) - 12;
                    ctx.fill(bx, by, bx + boxW, by + 12, 0xB80A0E14);
                    ctx.fill(bx, by, bx + 2, by + 12, argb);
                    ctx.drawTextWithShadow(mc.textRenderer, text, bx + 5, by + 2, argb);
                }
            }
        }
    }

    private static double dist2(MinecraftClient mc, BlockPos pos) {
        return mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        pinned.clear();
    }

    @Override
    protected void onDisconnect() {
        pinned.clear();
    }

    @Override
    protected void onEnable() {
        tick = 20;
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(pinned.size());
    }
}
