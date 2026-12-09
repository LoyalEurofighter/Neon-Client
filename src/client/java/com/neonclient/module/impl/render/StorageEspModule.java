package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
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
 * StorageESP with server-sent NBT/packet tracking first ({@link ChunkDataS2CPacket} and
 * {@link BlockEntityUpdateS2CPacket}), loaded-chunk block-entity fallback (preserving spawner
 * mob names), 3D-projected block wireframe borders, tracers, and an optional rounded Liquid Glass HUD list.
 */
public class StorageEspModule extends Module {
    private final BooleanSetting blockBorders = addSetting(
            new BooleanSetting("BlockBorders", "Render 3D wireframe borders around storage blocks", true)
    );
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Draw tracer lines from crosshair to storage blocks", true)
    );
    private final BooleanSetting hudList = addSetting(
            new BooleanSetting("HudList", "Show nearby storage list overlay", true)
    );
    private final BooleanSetting useServerNbt = addSetting(
            new BooleanSetting("ServerNBT", "Track storage directly from server-sent chunk/block-entity NBT packets", true)
    );
    private final BooleanSetting chunkFallback = addSetting(
            new BooleanSetting("ChunkFallback", "Fallback to loaded chunk block entities for already-loaded chunks", true)
    );
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius for tracking and rendering", 6.0, 1.0, 14.0, 1.0)
    );
    private final NumberSetting maxRendered = addSetting(
            new NumberSetting("MaxRendered", "Maximum storage blocks drawn with borders/tracers per frame", 48.0, 4.0, 128.0, 4.0)
    );
    private final BooleanSetting chests = addSetting(new BooleanSetting("Chests", "Track chests, trapped chests, and barrels", true));
    private final BooleanSetting enderChests = addSetting(new BooleanSetting("EnderChests", "Track ender chests", true));
    private final BooleanSetting shulkers = addSetting(new BooleanSetting("Shulkers", "Track shulker boxes", true));
    private final BooleanSetting spawners = addSetting(new BooleanSetting("Spawners", "Track mob & trial spawners", true));
    private final BooleanSetting hoppers = addSetting(new BooleanSetting("Hoppers", "Track hoppers", false));

    private final Map<BlockPos, StorageEntry> packetEntries = new ConcurrentHashMap<>();
    private final List<StorageEntry> activeEntries = new ArrayList<>();
    private int tickCounter = 0;

    public StorageEspModule() {
        super("StorageESP", "Draws block borders & tracers to storage using server NBT packets + chunk fallback", Category.RENDER);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        packetEntries.clear();
        activeEntries.clear();
        tickCounter = 0;
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!useServerNbt.get()) {
            return;
        }
        if (event.getPacket() instanceof ChunkDataS2CPacket chunkPacket) {
            int cx = chunkPacket.getChunkX();
            int cz = chunkPacket.getChunkZ();
            packetEntries.keySet().removeIf(pos -> (pos.getX() >> 4) == cx && (pos.getZ() >> 4) == cz);
            chunkPacket.getChunkData().getBlockEntities(cx, cz).accept((pos, type, nbt) ->
                    ingestServerBlockEntity(pos, type, nbt)
            );
        } else if (event.getPacket() instanceof BlockEntityUpdateS2CPacket updatePacket) {
            ingestServerBlockEntity(updatePacket.getPos(), updatePacket.getBlockEntityType(), updatePacket.getNbt());
        }
    }

    private void ingestServerBlockEntity(BlockPos pos, BlockEntityType<?> type, NbtCompound nbt) {
        if (pos == null || type == null) {
            return;
        }
        StorageKind kind = classifyType(type);
        if (kind == null) {
            return;
        }
        boolean hasNbtPayload = nbt != null && !nbt.isEmpty();
        String label = kind.label;
        if (kind == StorageKind.SPAWNER && nbt != null) {
            String mob = extractSpawnerMobFromNbt(nbt);
            if (mob != null) {
                label = mob + " Spawner";
            }
        }
        BlockPos immutable = pos.toImmutable();
        packetEntries.put(immutable, new StorageEntry(kind, label, immutable, 0, true, hasNbtPayload));
    }

    private static String extractSpawnerMobFromNbt(NbtCompound nbt) {
        try {
            var spawnData = nbt.getCompound("SpawnData");
            if (spawnData.isPresent()) {
                var entity = spawnData.get().getCompound("entity");
                if (entity.isPresent()) {
                    var idOpt = entity.get().getString("id");
                    if (idOpt.isPresent() && !idOpt.get().isBlank()) {
                        return prettifyEntityId(idOpt.get());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String prettifyEntityId(String rawId) {
        String name = rawId.contains(":") ? rawId.substring(rawId.indexOf(':') + 1) : rawId;
        String[] parts = name.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (++tickCounter < 10) {
            return;
        }
        tickCounter = 0;
        rebuildActiveList();
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || activeEntries.isEmpty()) {
            return;
        }

        DrawContext ctx = event.getContext();
        int scaledW = mc.getWindow().getScaledWidth();
        int scaledH = mc.getWindow().getScaledHeight();
        int centerX = scaledW / 2;
        int centerY = scaledH / 2;

        boolean drawBorders = blockBorders.get();
        boolean drawTracers = tracers.get();
        int limit = Math.min(maxRendered.getInt(), activeEntries.size());

        if (drawBorders || drawTracers) {
            for (int i = 0; i < limit; i++) {
                StorageEntry entry = activeEntries.get(i);
                BlockPos pos = entry.pos;
                int color = entry.kind.color;

                if (drawBorders) {
                    RenderUtils.drawProjectedBox(
                            ctx,
                            pos.getX(), pos.getY(), pos.getZ(),
                            pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0,
                            scaledW, scaledH,
                            color
                    );
                }

                if (drawTracers) {
                    ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            scaledW, scaledH
                    );
                    if (pt != null) {
                        int tracerColor = (color & 0x00FFFFFF) | 0xB8000000;
                        RenderUtils.drawLine(ctx, centerX, centerY, Math.round(pt.x()), Math.round(pt.y()), tracerColor);
                    }
                }
            }
        }

        if (hudList.get()) {
            renderHudList(ctx, mc, scaledH);
        }
    }

    private void renderHudList(DrawContext ctx, MinecraftClient mc, int scaledH) {
        int maxShown = Math.min(8, activeEntries.size());
        int x = 6;
        String header = "StorageESP (" + activeEntries.size() + ")";
        int w = mc.textRenderer.getWidth(header);

        List<String> lines = new ArrayList<>(maxShown);
        for (int i = 0; i < maxShown; i++) {
            StorageEntry e = activeEntries.get(i);
            String src = e.fromServerPacket ? (e.hasNbt ? "[NBT]" : "[PKT]") : "[CHK]";
            String line = e.label + " " + src + " (" + e.pos.getX() + ", " + e.pos.getY() + ", " + e.pos.getZ() + ") " + e.distance + "m";
            lines.add(line);
            w = Math.max(w, mc.textRenderer.getWidth(line));
        }
        w += 14;
        int h = (maxShown + 1) * 11 + 8;
        int y = scaledH - h - 10;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, 0xFFFFAA00, false);
        ctx.drawTextWithShadow(mc.textRenderer, header, x + 7, y + 4, 0xFFF5F8FC);
        int cy = y + 15;
        for (int i = 0; i < maxShown; i++) {
            ctx.drawTextWithShadow(mc.textRenderer, lines.get(i), x + 7, cy, activeEntries.get(i).kind.color);
            cy += 11;
        }
    }

    private void rebuildActiveList() {
        activeEntries.clear();
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }

        ChunkPos center = mc.player.getChunkPos();
        int r = chunkRadius.getInt();

        packetEntries.keySet().removeIf(pos ->
                Math.abs((pos.getX() >> 4) - center.x) > r + 2
                        || Math.abs((pos.getZ() >> 4) - center.z) > r + 2
        );

        Map<BlockPos, StorageEntry> merged = new ConcurrentHashMap<>();

        // 1. Primary: Server-sent NBT/packet entries
        if (useServerNbt.get()) {
            for (StorageEntry entry : packetEntries.values()) {
                if (!isKindEnabled(entry.kind)) continue;
                int dist = distanceTo(mc, entry.pos);
                merged.put(entry.pos, new StorageEntry(entry.kind, entry.label, entry.pos, dist, true, entry.hasNbt));
            }
        }

        // 2. Fallback: Loaded chunk block-entity map (with spawner mob name resolution)
        if (chunkFallback.get()) {
            for (int cx = center.x - r; cx <= center.x + r; cx++) {
                for (int cz = center.z - r; cz <= center.z + r; cz++) {
                    WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        BlockPos pos = be.getPos();
                        if (merged.containsKey(pos)) continue;
                        StorageKind kind = classifyType(be.getType());
                        if (kind == null || !isKindEnabled(kind)) continue;
                        String label = kind.label;
                        if (be instanceof MobSpawnerBlockEntity spawner) {
                            String mob = ChunkFinderModule.spawnerMobName(spawner, mc.world);
                            if (mob != null) {
                                label = mob + " Spawner";
                            }
                        }
                        merged.put(pos, new StorageEntry(kind, label, pos.toImmutable(), distanceTo(mc, pos), false, false));
                    }
                }
            }
        }

        activeEntries.addAll(merged.values());
        activeEntries.sort(Comparator.comparingInt(e -> e.distance));
    }

    private static int distanceTo(MinecraftClient mc, BlockPos pos) {
        return (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)));
    }

    private boolean isKindEnabled(StorageKind kind) {
        return switch (kind) {
            case CHEST, BARREL -> chests.get();
            case ENDER_CHEST -> enderChests.get();
            case SHULKER -> shulkers.get();
            case SPAWNER -> spawners.get();
            case HOPPER -> hoppers.get();
        };
    }

    private static StorageKind classifyType(BlockEntityType<?> type) {
        if (type == BlockEntityType.CHEST || type == BlockEntityType.TRAPPED_CHEST) {
            return StorageKind.CHEST;
        }
        if (type == BlockEntityType.BARREL) {
            return StorageKind.BARREL;
        }
        if (type == BlockEntityType.ENDER_CHEST) {
            return StorageKind.ENDER_CHEST;
        }
        if (type == BlockEntityType.SHULKER_BOX) {
            return StorageKind.SHULKER;
        }
        if (type == BlockEntityType.MOB_SPAWNER || type == BlockEntityType.TRIAL_SPAWNER) {
            return StorageKind.SPAWNER;
        }
        if (type == BlockEntityType.HOPPER) {
            return StorageKind.HOPPER;
        }
        return null;
    }

    @Override
    protected void onDisable() {
        activeEntries.clear();
        packetEntries.clear();
    }

    @Override
    protected void onDisconnect() {
        activeEntries.clear();
        packetEntries.clear();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(activeEntries.size());
    }

    private enum StorageKind {
        CHEST("Chest", 0xFFFFAA00),
        BARREL("Barrel", 0xFFF59E0B),
        ENDER_CHEST("EnderChest", 0xFFC084FC),
        SHULKER("Shulker", 0xFFFF66CC),
        SPAWNER("Spawner", 0xFFFF4444),
        HOPPER("Hopper", 0xFF38BDF8);

        final String label;
        final int color;

        StorageKind(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    private record StorageEntry(StorageKind kind, String label, BlockPos pos, int distance, boolean fromServerPacket, boolean hasNbt) {
    }
}
