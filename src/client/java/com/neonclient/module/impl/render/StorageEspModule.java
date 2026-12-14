package com.neonclient.module.impl.render;

import com.neonclient.event.events.Render3DEvent;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.setting.BlockColorSetting;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.NonNbtCache;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.WorldDraw;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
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
 *   <li>Renders crisp, non-pixelated GPU-rotated straight tracers, 3D wireframe block borders</li>
 * </ul>
 */
public class StorageEspModule extends Module {
    private final BooleanSetting blockBorders = addSetting(
            new BooleanSetting("BlockBorders", "Render 3D wireframe borders around storage blocks", true)
    );
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Draw straight tracer lines from crosshair to storage blocks", true)
    );
    private final BooleanSetting hudList = addSetting(
            new BooleanSetting("HudList", "Show nearby storage list overlay", false)
    );
    private final BooleanSetting useServerNbt = addSetting(
            new BooleanSetting("ServerNBT", "Track storage directly from server-sent chunk/block-entity NBT packets", true)
    );
    private final BooleanSetting chunkFallback = addSetting(
            new BooleanSetting("ChunkFallback", "Fallback to loaded chunk block entities for already-loaded chunks", true)
    );
    private final BooleanSetting blockStateFallback = addSetting(
            new BooleanSetting("BlockStateFallback", "Scan chunk BlockStates when server strips BlockEntity NBT", true)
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
    private final BlockColorSetting selection = addSetting(new BlockColorSetting(
            "Selection", "Blocks that are highlighted, each with its own color", defaultSelection()));
    private final BooleanSetting storages = addSetting(
            new BooleanSetting("Storages", "Click to choose which blocks are highlighted and their colors", false)
    );

    private static Map<String, Integer> defaultSelection() {
        Map<String, Integer> m = new java.util.LinkedHashMap<>();
        m.put("minecraft:chest", 0xFFFFAA00);
        m.put("minecraft:trapped_chest", 0xFFFF5555);
        m.put("minecraft:ender_chest", 0xFFC084FC);
        m.put("minecraft:barrel", 0xFFF59E0B);
        m.put("minecraft:shulker_box", 0xFFFF66CC);
        for (String d : new String[]{"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"}) {
            m.put("minecraft:" + d + "_shulker_box", 0xFFFF66CC);
        }
        m.put("minecraft:spawner", 0xFFFF4444);
        m.put("minecraft:trial_spawner", 0xFFFF4444);
        return m;
    }

    private int colorOf(String blockId) {
        return selection.colorOf(blockId, 0xFFFFAA00);
    }

    private final BooleanSetting autoRescan = addSetting(
            new BooleanSetting("AutoRescan", "Re-check what is still there automatically (found things are remembered until a rescan sees them gone)", true)
    );
    private final NumberSetting rescanSeconds = addSetting(
            new NumberSetting("RescanSeconds", "Seconds between automatic rescans", 1.0, 0.25, 60.0, 0.25)
    );

    // Persistent map: discovered storage stays pinned until manually refreshed!
    private final Map<BlockPos, StorageEntry> persistentEntries = new ConcurrentHashMap<>();
    private final List<StorageEntry> renderList = new ArrayList<>();
    private int tickCounter = 0;

    public StorageEspModule() {
        super("StorageESP", "Persistent server-NBT storage ESP with tracers & 3D borders (pick blocks and colors with Storages)", Category.RENDER);
        selection.visibleWhen(() -> false);
        storages.onChanged(val -> {
            if (Boolean.TRUE.equals(val)) {
                MinecraftClient mc = getMc();
                if (mc != null) {
                    mc.setScreen(new com.neonclient.ui.StoragePickerScreen(mc.currentScreen, selection));
                }
                storages.set(false);
            }
        });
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
        rebuildRenderList(true);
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
        if (event.getPacket() instanceof EntitySpawnS2CPacket spawnPkt) {
            String mobName = spawnPkt.getEntityType().getName().getString();
            if (mobName != null && !mobName.isBlank()) {
                for (Map.Entry<BlockPos, StorageEntry> e : persistentEntries.entrySet()) {
                    StorageEntry se = e.getValue();
                    if (!se.blockId.endsWith("spawner")) continue;
                    BlockPos p = e.getKey();
                    if (NonNbtCache.isWithinSpawnerVolume(p.getX(), p.getY(), p.getZ(), spawnPkt.getX(), spawnPkt.getY(), spawnPkt.getZ())) {
                        NonNbtCache.recordInferredSpawnerMob(p.asLong(), mobName);
                        if (!se.hasNbt && se.label.equals("Spawner")) {
                            persistentEntries.put(p, new StorageEntry(se.blockId, mobName + "* Spawner", p, se.distance, se.fromServerPacket, false));
                        }
                    }
                }
            }
            return;
        }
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
        String defaultId = defaultIdOf(type);
        if (defaultId == null) return;

        boolean hasNbtPayload = nbt != null && !nbt.isEmpty();
        String label = nameOf(defaultId);
        if (defaultId.endsWith("spawner") && nbt != null) {
            String mob = extractSpawnerMobFromNbt(nbt);
            if (mob != null) {
                label = mob + " Spawner";
            }
        }
        BlockPos immutable = pos.toImmutable();
        persistentEntries.put(immutable, new StorageEntry(defaultId, label, immutable, 0, true, hasNbtPayload));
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
        int interval = autoRescan.get() ? Math.max(1, (int) Math.round(rescanSeconds.get() * 20.0)) : 20;
        if (++tickCounter < interval) {
            return;
        }
        tickCounter = 0;
        rebuildRenderList(autoRescan.get());
    }

    @EventHandler
    private void onWorldChange(com.neonclient.event.events.WorldChangeEvent event) {
        persistentEntries.clear();
        renderList.clear();
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || renderList.isEmpty()) {
            return;
        }
        boolean drawBorders = blockBorders.get();
        boolean drawTracers = tracers.get();
        int limit = Math.min(maxRendered.getInt(), renderList.size());
        for (int i = 0; i < limit; i++) {
            StorageEntry entry = renderList.get(i);
            BlockPos pos = entry.pos;
            int baseColor = colorOf(entry.blockId);
            if (drawBorders) {
                WorldDraw.box(new net.minecraft.util.math.Box(pos), WorldDraw.alpha(baseColor, WorldDraw.fadeAlpha(entry.distance)));
            }
            if (drawTracers && i < 6) { // only the nearest few: a fan of lines is just noise
                int tracerColor = WorldDraw.alpha(baseColor, Math.min(170, WorldDraw.fadeAlpha(entry.distance)));
                WorldDraw.tracer(mc, false, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, tracerColor);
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
        int scaledH = mc.getWindow().getScaledHeight();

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
            ctx.drawTextWithShadow(mc.textRenderer, lines.get(i), x + 7, cy, colorOf(renderList.get(i).blockId));
            cy += 11;
        }
    }

    private void rebuildRenderList(boolean scan) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }

        // Fallback: ingest any selected block with a block entity from loaded chunks
        if (scan && chunkFallback.get()) {
            ChunkPos center = mc.player.getChunkPos();
            int r = chunkRadius.getInt();
            for (int cx = center.x - r; cx <= center.x + r; cx++) {
                for (int cz = center.z - r; cz <= center.z + r; cz++) {
                    WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        BlockPos pos = be.getPos();
                        if (persistentEntries.containsKey(pos)) continue;
                        String id = Registries.BLOCK.getId(mc.world.getBlockState(pos).getBlock()).toString();
                        if (!selection.contains(id)) continue;
                        String label = nameOf(id);
                        if (be instanceof MobSpawnerBlockEntity spawner) {
                            String mob = ChunkFinderModule.spawnerMobName(spawner, mc.world);
                            if (mob == null) {
                                String inferred = NonNbtCache.getInferredSpawnerMob(pos.asLong());
                                if (inferred != null) mob = inferred + "*";
                            }
                            if (mob != null) {
                                label = mob + " Spawner";
                            }
                        }
                        BlockPos immutable = pos.toImmutable();
                        persistentEntries.put(immutable, new StorageEntry(id, label, immutable, 0, false, false));
                    }
                    // Non-NBT BlockState fallback: detects selected storage blocks even if server stripped BlockEntities
                    if (blockStateFallback.get()) {
                        scanChunkBlockStates(chunk);
                    }
                }
            }
        }

        if (scan) {
            // Remembered storages stay forever, also when their chunk unloads. Only a rescan that can see the
            // loaded chunk and finds a different block there removes one.
            persistentEntries.values().removeIf(entry -> {
                WorldChunk chunk = mc.world.getChunkManager().getChunk(
                        entry.pos.getX() >> 4, entry.pos.getZ() >> 4, ChunkStatus.FULL, false);
                if (chunk == null) {
                    return false;
                }
                var state = chunk.getBlockState(entry.pos);
                return !selection.contains(Registries.BLOCK.getId(state.getBlock()).toString());
            });
        }

        renderList.clear();
        for (StorageEntry entry : persistentEntries.values()) {
            // the block in the world is the truth when its chunk is loaded; otherwise use what the packet told us
            var state = mc.world.getBlockState(entry.pos);
            String id = state.isAir() ? entry.blockId : Registries.BLOCK.getId(state.getBlock()).toString();
            if (!selection.contains(id)) continue;
            renderList.add(new StorageEntry(
                    id, entry.label, entry.pos, distanceTo(mc, entry.pos), entry.fromServerPacket, entry.hasNbt
            ));
        }
        renderList.sort(Comparator.comparingInt(e -> e.distance));
    }

    private static String nameOf(String blockId) {
        Identifier id = Identifier.tryParse(blockId);
        if (id != null && Registries.BLOCK.containsId(id)) {
            return Registries.BLOCK.get(id).getName().getString();
        }
        return blockId;
    }

    private static int distanceTo(MinecraftClient mc, BlockPos pos) {
        return (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)));
    }

    /** Block id a block-entity type stands for when its chunk is not loaded (packets only tell us the type). */
    private static String defaultIdOf(BlockEntityType<?> type) {
        if (type == BlockEntityType.CHEST) return "minecraft:chest";
        if (type == BlockEntityType.TRAPPED_CHEST) return "minecraft:trapped_chest";
        if (type == BlockEntityType.FURNACE) return "minecraft:furnace";
        if (type == BlockEntityType.BLAST_FURNACE) return "minecraft:blast_furnace";
        if (type == BlockEntityType.SMOKER) return "minecraft:smoker";
        if (type == BlockEntityType.DISPENSER) return "minecraft:dispenser";
        if (type == BlockEntityType.DROPPER) return "minecraft:dropper";
        if (type == BlockEntityType.BARREL) return "minecraft:barrel";
        if (type == BlockEntityType.ENDER_CHEST) return "minecraft:ender_chest";
        if (type == BlockEntityType.SHULKER_BOX) return "minecraft:shulker_box";
        if (type == BlockEntityType.MOB_SPAWNER) return "minecraft:spawner";
        if (type == BlockEntityType.TRIAL_SPAWNER) return "minecraft:trial_spawner";
        if (type == BlockEntityType.HOPPER) return "minecraft:hopper";
        return null;
    }

    private void scanChunkBlockStates(WorldChunk chunk) {
        ChunkSection[] sections = chunk.getSectionArray();
        int bottomY = chunk.getBottomY();
        int baseX = chunk.getPos().getStartX();
        int baseZ = chunk.getPos().getStartZ();
        for (int sIdx = 0; sIdx < sections.length; sIdx++) {
            ChunkSection sec = sections[sIdx];
            if (sec == null || sec.isEmpty()) continue;
            if (!sec.hasAny(st -> selection.contains(Registries.BLOCK.getId(st.getBlock()).toString()))) {
                continue;
            }
            int baseY = bottomY + (sIdx << 4);
            for (int lx = 0; lx < 16; lx++) {
                for (int ly = 0; ly < 16; ly++) {
                    for (int lz = 0; lz < 16; lz++) {
                        BlockState st = sec.getBlockState(lx, ly, lz);
                        String id = Registries.BLOCK.getId(st.getBlock()).toString();
                        if (!selection.contains(id)) continue;
                        BlockPos pos = new BlockPos(baseX + lx, baseY + ly, baseZ + lz);
                        if (persistentEntries.containsKey(pos)) continue;
                        String label = nameOf(id);
                        if (id.equals("minecraft:spawner")) {
                            String inferred = NonNbtCache.getInferredSpawnerMob(pos.asLong());
                            if (inferred != null) label = inferred + "* Spawner";
                        }
                        persistentEntries.put(pos, new StorageEntry(id, label, pos, 0, false, false));
                    }
                }
            }
        }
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

    private record StorageEntry(String blockId, String label, BlockPos pos, int distance, boolean fromServerPacket, boolean hasNbt) {
    }
}
