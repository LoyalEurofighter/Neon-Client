package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wind Chunk Finder V2: scans every chunk the server sends and keeps a report of what is inside (block entities,
 * containers, spawner mobs, sign text, player-built share, most common blocks). A panel shows the report of the chunk
 * you look at or stand in. Reports are kept after the chunk unloads and cleared when you change world.
 */
public class WindChunkFinderV2Module extends Module {
    private enum PanelPos { TOP_CENTER, TOP_LEFT, TOP_RIGHT, BOTTOM_CENTER, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER_LEFT, CENTER_RIGHT }

    private record Line(String text, int color, int weight) { }

    private static final int ACCENT = 0xFF3B9BFF;

    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "How far around you chunks are scanned (in chunks)", 10.0, 2.0, 24.0, 1.0)
    );
    private final NumberSetting chunksPerTick = addSetting(
            new NumberSetting("ChunksPerTick", "Chunks scanned per tick (lower = smoother)", 4.0, 1.0, 16.0, 1.0)
    );
    private final EnumSetting<PanelPos> position = addSetting(
            new EnumSetting<>("PanelPosition", "Where the info panel sits", PanelPos.CENTER_LEFT)
    );
    private final NumberSetting lookRange = addSetting(
            new NumberSetting("LookRange", "How far the chunk you look at can be (blocks)", 256.0, 16.0, 512.0, 16.0)
    );
    private final BooleanSetting singleplayerTruth = addSetting(
            new BooleanSetting("SingleplayerWorld", "In singleplayer read chunks from the built-in server (everything, even block entities the client is not sent). Ignored on servers", true)
    );
    private final NumberSetting scale = addSetting(new NumberSetting("PanelScale", "Panel size", 1.0, 0.5, 2.0, 0.1));
    private final NumberSetting offsetX = addSetting(new NumberSetting("OffsetX", "Panel X offset", 0.0, -300.0, 300.0, 1.0));
    private final NumberSetting offsetY = addSetting(new NumberSetting("OffsetY", "Panel Y offset", 0.0, -300.0, 300.0, 1.0));

    private final Set<Long> scannedChunks = new HashSet<>();
    private final Map<Long, ChunkReport> reports = new HashMap<>();

    public WindChunkFinderV2Module() {
        super("WindChunkFinderV2", "Reports what is inside every chunk (containers, spawners, signs, player-built share)", Category.WIND);
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        clear();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        ChunkPos center = mc.player.getChunkPos();
        int r = chunkRadius.getInt();
        int budget = chunksPerTick.getInt();
        int done = 0;
        for (int dx = -r; dx <= r && done < budget; dx++) {
            for (int dz = -r; dz <= r && done < budget; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                long key = ChunkPos.toLong(cx, cz);
                if (scannedChunks.contains(key)) {
                    continue;
                }
                WorldChunk chunk = fetchChunk(mc, cx, cz);
                if (chunk == null) {
                    continue;
                }
                scannedChunks.add(key);
                done++;
                reports.put(key, buildReport(chunk, cx, cz));
            }
        }
        if (reports.size() > 6000) {
            reports.keySet().removeIf(k -> {
                ChunkPos p = new ChunkPos(k);
                return Math.abs(p.x - center.x) > 40 || Math.abs(p.z - center.z) > 40;
            });
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.options.hudHidden) {
            return;
        }
        drawChunkInfo(event.getContext(), mc, mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
    }

    /** True when the chunk data comes from the built-in server of a singleplayer world. */
    private boolean useIntegrated(MinecraftClient mc) {
        return singleplayerTruth.get() && mc.isInSingleplayer() && mc.getServer() != null;
    }

    /**
     * Singleplayer: the built-in server holds the full chunk (block entities included, no matter what the client was
     * sent). Otherwise the chunk the client received. Never generates chunks, only reads loaded ones.
     */
    private WorldChunk fetchChunk(MinecraftClient mc, int cx, int cz) {
        if (useIntegrated(mc)) {
            var serverWorld = mc.getServer().getWorld(mc.world.getRegistryKey());
            if (serverWorld != null) {
                WorldChunk chunk = serverWorld.getChunkManager().getWorldChunk(cx, cz);
                if (chunk != null) {
                    return chunk;
                }
            }
        }
        return mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
    }

    private void clear() {
        scannedChunks.clear();
        reports.clear();
    }

    @Override
    protected void onDisable() {
        clear();
    }

    @Override
    protected void onDisconnect() {
        clear();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(reports.size());
    }

    // ---- what is inside a chunk -------------------------------------------------------------------------------

    private record ChunkReport(
            int cx, int cz, long scannedAt,
            int blockEntities,
            Map<String, Integer> containers,
            Map<String, Integer> spawners,
            List<String> signs,
            List<Map.Entry<String, Integer>> topBlocks,
            int playerBuilt,
            int solid
    ) { }

    private static final Set<String> TERRAIN = Set.of(
            "air", "cave_air", "void_air", "stone", "deepslate", "dirt", "grass_block", "water", "lava", "bedrock",
            "netherrack", "gravel", "sand", "sandstone", "tuff", "andesite", "diorite", "granite", "end_stone",
            "calcite", "dripstone_block", "red_sand", "coarse_dirt", "podzol", "mycelium", "snow", "snow_block",
            "ice", "packed_ice", "clay", "terracotta", "mud", "moss_block", "basalt", "blackstone", "magma_block",
            "soul_sand", "soul_soil", "short_grass", "tall_grass", "fern", "seagrass", "kelp", "kelp_plant");
    private static final String[] BUILT_HINTS = {"planks", "glass", "concrete", "wool", "brick", "stairs", "slab", "fence",
            "door", "torch", "lantern", "carpet", "polished", "chiseled", "smooth_", "cut_", "furnace", "crafting_table",
            "bookshelf", "_bed", "rail", "hopper", "piston", "observer", "repeater", "comparator", "redstone_lamp", "tnt",
            "chest", "barrel", "shulker", "sign", "ladder", "iron_block", "gold_block", "diamond_block", "netherite_block",
            "beacon", "anvil", "campfire", "dispenser", "dropper", "lever", "button", "pressure_plate", "tripwire"};

    private ChunkReport buildReport(WorldChunk chunk, int cx, int cz) {
        Map<String, Integer> containers = new HashMap<>();
        Map<String, Integer> spawners = new HashMap<>();
        List<String> signs = new ArrayList<>();
        int beCount = 0;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            beCount++;
            String name = be.getCachedState().getBlock().getName().getString();
            if (be instanceof MobSpawnerBlockEntity spawner) {
                String mob = spawnerMobName(spawner, chunk.getWorld());
                spawners.merge(mob != null ? mob : "Empty", 1, Integer::sum);
            } else if (be instanceof SignBlockEntity sign) {
                StringBuilder text = new StringBuilder();
                for (var line : sign.getFrontText().getMessages(false)) {
                    String t = line.getString().trim();
                    if (!t.isEmpty()) {
                        text.append(text.length() > 0 ? " / " : "").append(t);
                    }
                }
                if (text.length() > 0 && signs.size() < 4) {
                    signs.add(text.toString());
                }
            } else {
                containers.merge(name, 1, Integer::sum);
            }
        }

        Map<Block, Integer> blockCounts = new HashMap<>();
        for (ChunkSection section : chunk.getSectionArray()) {
            if (section == null || section.isEmpty()) {
                continue;
            }
            section.getBlockStateContainer().count((state, n) -> blockCounts.merge(state.getBlock(), n, Integer::sum));
        }
        int built = 0;
        int solid = 0;
        Map<String, Integer> named = new HashMap<>();
        for (Map.Entry<Block, Integer> e : blockCounts.entrySet()) {
            String path = Registries.BLOCK.getId(e.getKey()).getPath();
            if (path.endsWith("air")) {
                continue;
            }
            solid += e.getValue();
            if (TERRAIN.contains(path)) {
                continue;
            }
            boolean isBuilt = false;
            for (String hint : BUILT_HINTS) {
                if (path.contains(hint)) {
                    isBuilt = true;
                    break;
                }
            }
            if (isBuilt) {
                built += e.getValue();
            }
            named.merge(e.getKey().getName().getString(), e.getValue(), Integer::sum);
        }
        List<Map.Entry<String, Integer>> top = new ArrayList<>(named.entrySet());
        top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        if (top.size() > 5) {
            top = new ArrayList<>(top.subList(0, 5));
        }
        return new ChunkReport(cx, cz, System.currentTimeMillis(), beCount, containers, spawners, signs, top, built, solid);
    }

    private static String joinCounts(Map<String, Integer> map, int max) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size() && i < max; i++) {
            sb.append(i > 0 ? ", " : "").append(list.get(i).getKey()).append(' ').append(list.get(i).getValue());
        }
        if (list.size() > max) {
            sb.append(" +").append(list.size() - max);
        }
        return sb.toString();
    }

    private void drawChunkInfo(DrawContext ctx, MinecraftClient mc, int scaledW, int scaledH) {
        int cx = mc.player.getChunkPos().x;
        int cz = mc.player.getChunkPos().z;
        boolean looking = false;
        // Long-range look target: ray through the loaded world, not just arm's reach
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(mc.player.getRotationVec(1.0f).multiply(lookRange.get()));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, end,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        Vec3d at = hit.getType() == HitResult.Type.BLOCK ? hit.getPos() : end;
        int lx = (int) Math.floor(at.x) >> 4;
        int lz = (int) Math.floor(at.z) >> 4;
        if (reports.containsKey(ChunkPos.toLong(lx, lz)) || mc.world.isChunkLoaded(lx, lz)) {
            cx = lx;
            cz = lz;
            looking = true;
        }
        long key = ChunkPos.toLong(cx, cz);
        ChunkReport report = reports.get(key);
        long now = System.currentTimeMillis();
        if (report == null || now - report.scannedAt > 2000) {
            WorldChunk chunk = fetchChunk(mc, cx, cz);
            if (chunk != null) {
                report = buildReport(chunk, cx, cz);
                reports.put(key, report);
            }
        }
        if (report == null) {
            return;
        }
        List<Line> lines = new ArrayList<>();
        int white = 0xFFE6EAF2;
        lines.add(new Line((useIntegrated(mc) ? "Block entities (built-in server): " : "Block entities sent by server: ") + report.blockEntities, white, 0));
        if (!report.containers.isEmpty()) {
            lines.add(new Line("Containers: " + joinCounts(report.containers, 4), 0xFFFFAA00, 0));
        }
        if (!report.spawners.isEmpty()) {
            lines.add(new Line("Spawners: " + joinCounts(report.spawners, 3), 0xFFFF5555, 0));
        }
        for (String sign : report.signs) {
            lines.add(new Line("Sign: " + (sign.length() > 40 ? sign.substring(0, 40) + "..." : sign), 0xFF7DD3FC, 0));
        }
        int pct = report.solid <= 0 ? 0 : Math.round(report.playerBuilt * 100f / report.solid);
        lines.add(new Line("Player-built blocks: " + report.playerBuilt + " (" + pct + "%)", 0xFF4ADE80, 0));
        if (!report.topBlocks.isEmpty()) {
            StringBuilder sb = new StringBuilder("Top: ");
            for (int i = 0; i < report.topBlocks.size(); i++) {
                sb.append(i > 0 ? ", " : "").append(report.topBlocks.get(i).getKey()).append(' ')
                        .append(report.topBlocks.get(i).getValue());
            }
            lines.add(new Line(sb.toString(), 0xFF9CA3AF, 0));
        }
        long ageSec = Math.max(0, (now - report.scannedAt) / 1000);
        String title = "Chunk [" + cx + ", " + cz + "] " + (looking ? "(looking at)" : "(standing in)")
                + "  " + report.solid + " blocks";
        int w = mc.textRenderer.getWidth(title);
        for (Line l : lines) {
            w = Math.max(w, mc.textRenderer.getWidth(l.text));
        }
        int boxW = w + 12;
        int boxH = 14 + 11 * lines.size();
        float sc = scale.get().floatValue();
        float bw = boxW * sc;
        float bh = boxH * sc;
        int margin = 8;
        PanelPos pos = position.get();
        float px = switch (pos) {
            case TOP_LEFT, BOTTOM_LEFT, CENTER_LEFT -> margin;
            case TOP_RIGHT, BOTTOM_RIGHT, CENTER_RIGHT -> scaledW - bw - margin;
            default -> (scaledW - bw) / 2f;
        };
        float py = switch (pos) {
            case BOTTOM_CENTER, BOTTOM_LEFT, BOTTOM_RIGHT -> scaledH - bh - 40;
            case CENTER_LEFT, CENTER_RIGHT -> (scaledH - bh) / 2f;
            default -> margin + 4;
        };
        px += offsetX.get().floatValue();
        py += offsetY.get().floatValue();
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(px, py);
        matrices.scale(sc, sc);
        RenderUtils.drawLiquidGlassAccent(ctx, 0, 0, boxW, boxH, ACCENT, false);
        ctx.drawTextWithShadow(mc.textRenderer, title, 6, 3, 0xFFF5F8FC);
        int ly = 14;
        for (Line l : lines) {
            ctx.drawTextWithShadow(mc.textRenderer, l.text, 6, ly, l.color);
            ly += 11;
        }
        matrices.popMatrix();
    }

    private static String spawnerMobName(MobSpawnerBlockEntity spawner, World world) {
        if (spawner == null || world == null) {
            return null;
        }
        try {
            Entity rendered = spawner.getLogic().getRenderedEntity(world, spawner.getPos());
            if (rendered != null) {
                return rendered.getType().getName().getString();
            }
        } catch (Throwable ignored) {
            // generic label if the spawner entity cannot be created
        }
        return null;
    }
}
