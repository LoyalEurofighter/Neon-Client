package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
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
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-performance persistent StorageESP:
 * <ul>
 *   <li>Tracks storage directly from server-sent {@link ChunkDataS2CPacket} & {@link BlockEntityUpdateS2CPacket} NBT data</li>
 *   <li>Falls back to loaded chunk block entities for already-loaded chunks</li>
 *   <li><b>Persistent:</b> once discovered, storage entries stay pinned until manually refreshed
 *       (press {@code RefreshKey}, toggle {@code RefreshNow}, or run {@code .storage refresh})</li>
 *   <li>Renders crisp, non-pixelated GPU-rotated straight tracers, 3D wireframe block borders, and floating nametags</li>
 * </ul>
 */
public class StorageEspModule extends Module {
    private final BooleanSetting blockBorders = addSetting(
            new BooleanSetting("BlockBorders", "Render 3D wireframe borders around storage blocks", true)
    );
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Draw straight tracer lines from crosshair to storage blocks", true)
    );
    private final BooleanSetting nametags = addSetting(
            new BooleanSetting("Nametags", "Show floating nametags above storage blocks & spawners", true)
    );
    private final BooleanSetting spawnerTagsOnly = addSetting(
            new BooleanSetting("SpawnerTagsOnly", "Only show floating nametags on spawners", false)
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
    private final KeybindSetting refreshKey = addSetting(
            new KeybindSetting("RefreshKey", "Keybind to manually clear and rescan StorageESP")
    );
    private final BooleanSetting refreshNow = addSetting(
            new BooleanSetting("RefreshNow", "Click to manually clear and rescan storage cache", false)
    );
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius for fallback scanning", 6.0, 1.0, 14.0, 1.0)
    );
    private final NumberSetting maxRendered = addSetting(
            new NumberSetting("MaxRendered", "Maximum storage blocks drawn with borders/tracers per frame", 32.0, 4.0, 128.0, 4.0)
    );
    private final BooleanSetting chests = addSetting(new BooleanSetting("Chests", "Track chests, trapped chests, and barrels", true));
    private final BooleanSetting enderChests = addSetting(new BooleanSetting("EnderChests", "Track ender chests", true));
    private final BooleanSetting shulkers = addSetting(new BooleanSetting("Shulkers", "Track shulker boxes", true));
    private final BooleanSetting spawners = addSetting(new BooleanSetting("Spawners", "Track mob & trial spawners", true));
    private final BooleanSetting hoppers = addSetting(new BooleanSetting("Hoppers", "Track hoppers", false));

    private final BooleanSetting trappedChests = addSetting(new BooleanSetting("TrappedChests", "Show trapped chests in their own color", true));
    private final BooleanSetting furnaces = addSetting(new BooleanSetting("Furnaces", "Track furnaces, blast furnaces and smokers", false));
    private final BooleanSetting dispensers = addSetting(new BooleanSetting("Dispensers", "Track dispensers and droppers", false));
    private final java.util.Map<StorageKind, com.neonclient.setting.ColorSetting> kindColors = new java.util.EnumMap<>(StorageKind.class);

    {
        for (StorageKind kind : StorageKind.values()) {
            kindColors.put(kind, addSetting(new com.neonclient.setting.ColorSetting(
                    kind.label.replace(" ", "") + "Color", "Color of " + kind.label.toLowerCase() + " boxes, tracers and tags", kind.color)));
        }
    }

    private int colorOf(StorageKind kind) {
        return kindColors.get(kind).get();
    }

    // Persistent map: discovered storage stays pinned until manually refreshed!
    private final Map<BlockPos, StorageEntry> persistentEntries = new ConcurrentHashMap<>();
    private final List<StorageEntry> renderList = new ArrayList<>();
    private int tickCounter = 0;

    public StorageEspModule() {
        super("StorageESP", "Persistent server-NBT storage ESP with straight tracers, nametags & 3D borders", Category.RENDER);
        refreshNow.onChanged(val -> {
            if (Boolean.TRUE.equals(val)) {
                manualRefresh();
                refreshNow.set(false);
            }
        });
    }

    /**
     * Manually clears all pinned entries and immediately rescans currently loaded chunks.
     */
    public void manualRefresh() {
        persistentEntries.clear();
        renderList.clear();
        tickCounter = 20;
        rebuildRenderList();
        ChatUtils.info("StorageESP refreshed (" + persistentEntries.size() + " found in loaded chunks).");
    }

    public void clearAll() {
        persistentEntries.clear();
        renderList.clear();
        ChatUtils.info("StorageESP cache cleared.");
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS || event.getKey() == GLFW.GLFW_KEY_UNKNOWN) {
            return;
        }
        checkRefreshBind(KeybindSetting.InputType.KEYBOARD, event.getKey());
    }

    @EventHandler
    private void onMouseButton(MouseButtonEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        checkRefreshBind(KeybindSetting.InputType.MOUSE, event.getButton());
    }

    private void checkRefreshBind(KeybindSetting.InputType inputType, int code) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        KeybindSetting.Keybind bind = refreshKey.get();
        if (bind.isBound() && bind.inputType() == inputType && bind.code() == code) {
            manualRefresh();
        }
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!useServerNbt.get()) {
            return;
        }
        if (event.getPacket() instanceof ChunkDataS2CPacket chunkPacket) {
            int cx = chunkPacket.getChunkX();
            int cz = chunkPacket.getChunkZ();
            chunkPacket.getChunkData().getBlockEntities(cx, cz).accept((pos, type, nbt) ->
                    ingestServerBlockEntity(pos, type, nbt)
            );
        } else if (event.getPacket() instanceof BlockEntityUpdateS2CPacket updatePacket) {
            ingestServerBlockEntity(updatePacket.getPos(), updatePacket.getBlockEntityType(), updatePacket.getNbt());
        }
    }

    private void ingestServerBlockEntity(BlockPos pos, BlockEntityType<?> type, NbtCompound nbt) {
        if (pos == null || type == null) return;
        StorageKind kind = classifyType(type);
        if (kind == null) return;

        boolean hasNbtPayload = nbt != null && !nbt.isEmpty();
        String label = kind.label;
        if (kind == StorageKind.SPAWNER && nbt != null) {
            String mob = extractSpawnerMobFromNbt(nbt);
            if (mob != null) {
                label = mob + " Spawner";
            }
        }
        BlockPos immutable = pos.toImmutable();
        persistentEntries.put(immutable, new StorageEntry(kind, label, immutable, 0, true, hasNbtPayload));
    }

    private static String extractSpawnerMobFromNbt(NbtCompound nbt) {
        try {
            // Standard MobSpawner uses "SpawnData"; TrialSpawner uses "spawn_data"
            var spawnData = nbt.getCompound("SpawnData");
            if (spawnData.isEmpty()) {
                spawnData = nbt.getCompound("spawn_data");
            }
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
        if (++tickCounter < 20) {
            return;
        }
        tickCounter = 0;
        rebuildRenderList();
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || renderList.isEmpty()) {
            return;
        }

        DrawContext ctx = event.getContext();
        int scaledW = mc.getWindow().getScaledWidth();
        int scaledH = mc.getWindow().getScaledHeight();
        float centerX = scaledW * 0.5f;
        float centerY = scaledH * 0.5f;

        boolean drawBorders = blockBorders.get();
        boolean drawTracers = tracers.get();
        boolean drawNametags = nametags.get();
        boolean spawnersOnly = spawnerTagsOnly.get();
        int limit = Math.min(maxRendered.getInt(), renderList.size());

        if (drawBorders || drawTracers) {
            for (int i = 0; i < limit; i++) {
                StorageEntry entry = renderList.get(i);
                BlockPos pos = entry.pos;
                int color = colorOf(entry.kind);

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
                        RenderUtils.drawLine(ctx, centerX, centerY, pt.x(), pt.y(), tracerColor);
                    }
                }
            }
        }

        // Second pass (farthest-to-nearest) so nametags render crisply on top of tracers & borders
        if (drawNametags) {
            for (int i = limit - 1; i >= 0; i--) {
                StorageEntry entry = renderList.get(i);
                if (spawnersOnly && entry.kind != StorageKind.SPAWNER) {
                    continue;
                }
                BlockPos pos = entry.pos;
                ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                        pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                        scaledW, scaledH
                );
                if (pt == null) {
                    continue;
                }

                String text = entry.label + " " + entry.distance + "m";
                int textW = mc.textRenderer.getWidth(text);
                int padX = 4;
                int boxW = textW + padX * 2 + 2;
                int boxH = 12;
                int bx = Math.round(pt.x()) - boxW / 2;
                int by = Math.round(pt.y()) - boxH;

                // Lightweight crisp dark pill with colored left accent bar
                ctx.fill(bx, by, bx + boxW, by + boxH, 0xB80A0E14);
                ctx.fill(bx, by, bx + 2, by + boxH, colorOf(entry.kind));
                ctx.drawTextWithShadow(mc.textRenderer, text, bx + padX + 1, by + 2, colorOf(entry.kind));
            }
        }

        if (hudList.get()) {
            renderHudList(ctx, mc, scaledH);
        }
    }

    private void renderHudList(DrawContext ctx, MinecraftClient mc, int scaledH) {
        int maxShown = Math.min(8, renderList.size());
        int x = 6;
        String header = "StorageESP (" + renderList.size() + " pinned)";
        int w = mc.textRenderer.getWidth(header);

        List<String> lines = new ArrayList<>(maxShown);
        for (int i = 0; i < maxShown; i++) {
            StorageEntry e = renderList.get(i);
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
            ctx.drawTextWithShadow(mc.textRenderer, lines.get(i), x + 7, cy, colorOf(renderList.get(i).kind));
            cy += 11;
        }
    }

    private void rebuildRenderList() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }

        // Fallback: ingest any loaded chunk block entities not yet pinned from packets
        if (chunkFallback.get()) {
            ChunkPos center = mc.player.getChunkPos();
            int r = chunkRadius.getInt();
            for (int cx = center.x - r; cx <= center.x + r; cx++) {
                for (int cz = center.z - r; cz <= center.z + r; cz++) {
                    WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        BlockPos pos = be.getPos();
                        if (persistentEntries.containsKey(pos)) continue;
                        StorageKind kind = classifyType(be.getType());
                        if (kind == null) continue;
                        String label = kind.label;
                        if (be instanceof MobSpawnerBlockEntity spawner) {
                            String mob = ChunkFinderModule.spawnerMobName(spawner, mc.world);
                            if (mob != null) {
                                label = mob + " Spawner";
                            }
                        }
                        BlockPos immutable = pos.toImmutable();
                        persistentEntries.put(immutable, new StorageEntry(kind, label, immutable, 0, false, false));
                    }
                }
            }
        }

        renderList.clear();
        for (StorageEntry entry : persistentEntries.values()) {
            if (!isKindEnabled(entry.kind)) continue;
            renderList.add(new StorageEntry(
                    entry.kind, entry.label, entry.pos, distanceTo(mc, entry.pos), entry.fromServerPacket, entry.hasNbt
            ));
        }
        renderList.sort(Comparator.comparingInt(e -> e.distance));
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
            case TRAPPED_CHEST -> trappedChests.get();
            case FURNACE -> furnaces.get();
            case DISPENSER -> dispensers.get();
        };
    }

    private static StorageKind classifyType(BlockEntityType<?> type) {
        if (type == BlockEntityType.CHEST) return StorageKind.CHEST;
        if (type == BlockEntityType.TRAPPED_CHEST) return StorageKind.TRAPPED_CHEST;
        if (type == BlockEntityType.FURNACE || type == BlockEntityType.BLAST_FURNACE || type == BlockEntityType.SMOKER) return StorageKind.FURNACE;
        if (type == BlockEntityType.DISPENSER || type == BlockEntityType.DROPPER) return StorageKind.DISPENSER;
        if (type == BlockEntityType.BARREL) return StorageKind.BARREL;
        if (type == BlockEntityType.ENDER_CHEST) return StorageKind.ENDER_CHEST;
        if (type == BlockEntityType.SHULKER_BOX) return StorageKind.SHULKER;
        if (type == BlockEntityType.MOB_SPAWNER || type == BlockEntityType.TRIAL_SPAWNER) return StorageKind.SPAWNER;
        if (type == BlockEntityType.HOPPER) return StorageKind.HOPPER;
        return null;
    }

    @Override
    protected void onEnable() {
        tickCounter = 20;
    }

    @Override
    protected void onDisconnect() {
        // Keep persistent only within a session; clean up on full server disconnect
        persistentEntries.clear();
        renderList.clear();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(renderList.size());
    }

    private enum StorageKind {
        CHEST("Chest", 0xFFFFAA00),
        BARREL("Barrel", 0xFFF59E0B),
        ENDER_CHEST("EnderChest", 0xFFC084FC),
        SHULKER("Shulker", 0xFFFF66CC),
        SPAWNER("Spawner", 0xFFFF4444),
        HOPPER("Hopper", 0xFF38BDF8),
        TRAPPED_CHEST("Trapped Chest", 0xFFFF5555),
        FURNACE("Furnace", 0xFF9CA3AF),
        DISPENSER("Dispenser", 0xFFA3E635);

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
