package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BeaconBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BrewingStandBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnchantingTableBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Scans loaded chunks incrementally (skipping empty sections) for signs of long-loaded
 * or player-modified chunks—such as overgrown amethyst clusters/buds, overgrown kelp/dripstone,
 * and player storage/workstation block entities—and renders 3D-projected floating nametags
 * directly above each marked sus chunk.
 */
public class ChunkFinderModule extends Module {
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius to scan around player", 8.0, 2.0, 16.0, 1.0)
    );
    private final NumberSetting chunksPerTick = addSetting(
            new NumberSetting("ChunksPerTick", "Max unscanned chunks analyzed per tick (keeps FPS smooth)", 2.0, 1.0, 8.0, 1.0)
    );
    private final BooleanSetting detectAmethyst = addSetting(
            new BooleanSetting("OvergrownAmethyst", "Flag chunks with overgrown amethyst clusters/buds", true)
    );
    private final NumberSetting minAmethystClusters = addSetting(
            new NumberSetting("MinAmethyst", "Minimum amethyst clusters/buds to mark chunk as overgrown", 4.0, 1.0, 32.0, 1.0)
    );
    private final BooleanSetting detectOvergrownPlants = addSetting(
            new BooleanSetting("OvergrownPlants", "Flag chunks with overgrown kelp, dripstone, or cave vines", true)
    );
    private final BooleanSetting detectStorage = addSetting(
            new BooleanSetting("BaseStorage", "Flag chunks with player chests, barrels, shulkers, hoppers, or stations", true)
    );
    private final NumberSetting minStorage = addSetting(
            new NumberSetting("MinStorage", "Minimum storage/workstation block entities to flag", 2.0, 1.0, 12.0, 1.0)
    );
    private final NumberSetting tagHeightOffset = addSetting(
            new NumberSetting("TagHeight", "Blocks above the detected feature Y to float the nametag", 12.0, 2.0, 48.0, 2.0)
    );
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Announce newly discovered sus chunks in chat", true)
    );

    private final Set<Long> scannedChunks = new HashSet<>();
    private final Map<Long, SusChunk> susChunks = new HashMap<>();

    public ChunkFinderModule() {
        super("ChunkFinder", "Marks sus chunks (overgrown amethyst, plants, storage) with floating nametags", Category.WORLD);
        minAmethystClusters.visibleWhen(detectAmethyst::get);
        minStorage.visibleWhen(detectStorage::get);

        // Rescan when detection criteria change
        detectAmethyst.onChanged(v -> clearCache());
        minAmethystClusters.onChanged(v -> clearCache());
        detectOvergrownPlants.onChanged(v -> clearCache());
        detectStorage.onChanged(v -> clearCache());
        minStorage.onChanged(v -> clearCache());
    }

    @EventHandler
    private void onWorldChange(WorldChangeEvent event) {
        clearCache();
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
        int scannedThisTick = 0;

        // Evict far-away chunks so memory stays bounded
        susChunks.entrySet().removeIf(entry -> {
            SusChunk c = entry.getValue();
            return Math.abs(c.cx - center.x) > r + 4 || Math.abs(c.cz - center.z) > r + 4;
        });

        for (int dx = -r; dx <= r && scannedThisTick < budget; dx++) {
            for (int dz = -r; dz <= r && scannedThisTick < budget; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                long key = ChunkPos.toLong(cx, cz);
                if (scannedChunks.contains(key)) {
                    continue;
                }
                WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                scannedChunks.add(key);
                scannedThisTick++;

                SusChunk result = analyzeChunk(chunk, cx, cz);
                if (result != null) {
                    susChunks.put(key, result);
                    if (chatAlert.get()) {
                        ChatUtils.warn(String.format(
                                "Sus Chunk [%d, %d] (XYZ: %d, %d, %d) — %s",
                                cx, cz, cx * 16 + 8, (int) result.featureY, cz * 16 + 8, result.reasonSummary
                        ));
                    }
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || susChunks.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        int scaledW = mc.getWindow().getScaledWidth();
        int scaledH = mc.getWindow().getScaledHeight();

        // Sort farthest-first so closer chunk nametags render cleanly on top
        List<SusChunk> sorted = new ArrayList<>(susChunks.values());
        sorted.sort(Comparator.comparingDouble((SusChunk c) ->
                mc.player.squaredDistanceTo(c.worldX, c.featureY, c.worldZ)).reversed());

        double heightBoost = tagHeightOffset.get();

        for (SusChunk chunk : sorted) {
            double tagY = Math.max(chunk.featureY + heightBoost, mc.player.getY() + 4.0);
            ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                    chunk.worldX, tagY, chunk.worldZ, scaledW, scaledH
            );
            if (pt == null) {
                continue;
            }

            int dist = (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(chunk.worldX, chunk.featureY, chunk.worldZ)));
            String title = "SUS CHUNK [" + chunk.cx + ", " + chunk.cz + "] " + dist + "m";
            String details = chunk.reasonSummary;

            int w = Math.max(mc.textRenderer.getWidth(title), mc.textRenderer.getWidth(details)) + 12;
            int h = 25;
            int x = Math.round(pt.x() - w / 2.0f);
            int y = Math.round(pt.y() - h);

            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, chunk.accentColor, false);
            ctx.drawTextWithShadow(mc.textRenderer, title, x + 6, y + 3, 0xFFF5F8FC);
            ctx.drawTextWithShadow(mc.textRenderer, details, x + 6, y + 14, chunk.accentColor);

            // Downward indicator pip pointing toward the marked chunk
            int midX = Math.round(pt.x());
            ctx.fill(midX - 1, y + h, midX + 2, y + h + 3, chunk.accentColor);
        }
    }

    private SusChunk analyzeChunk(WorldChunk chunk, int cx, int cz) {
        int amethystClusters = 0;
        int buddingAmethyst = 0;
        int kelpBlocks = 0;
        int dripstoneBlocks = 0;
        int caveVineBlocks = 0;
        int storageCount = 0;

        double sumY = 0.0;
        int ySamples = 0;

        // 1. Fast block-entity check for player bases / storage
        if (detectStorage.get()) {
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                if (isPlayerBaseBlockEntity(be)) {
                    storageCount++;
                    sumY += be.getPos().getY();
                    ySamples++;
                }
            }
        }

        // 2. Fast section scan (skipping empty air/void sections)
        if (detectAmethyst.get() || detectOvergrownPlants.get()) {
            ChunkSection[] sections = chunk.getSectionArray();
            int bottomY = chunk.getBottomY();

            for (int sIdx = 0; sIdx < sections.length; sIdx++) {
                ChunkSection section = sections[sIdx];
                if (section == null || section.isEmpty()) {
                    continue;
                }
                int sectionBaseY = bottomY + (sIdx << 4);
                for (int y = 0; y < 16; y++) {
                    int worldY = sectionBaseY + y;
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            Block b = section.getBlockState(x, y, z).getBlock();
                            if (b == Blocks.AIR || b == Blocks.STONE || b == Blocks.DEEPSLATE
                                    || b == Blocks.DIRT || b == Blocks.WATER || b == Blocks.NETHERRACK) {
                                continue;
                            }
                            if (detectAmethyst.get()) {
                                if (b == Blocks.BUDDING_AMETHYST) {
                                    buddingAmethyst++;
                                    sumY += worldY;
                                    ySamples++;
                                } else if (b == Blocks.AMETHYST_CLUSTER
                                        || b == Blocks.LARGE_AMETHYST_BUD
                                        || b == Blocks.MEDIUM_AMETHYST_BUD) {
                                    amethystClusters++;
                                    sumY += worldY;
                                    ySamples++;
                                }
                            }
                            if (detectOvergrownPlants.get()) {
                                if (b == Blocks.KELP || b == Blocks.KELP_PLANT) {
                                    kelpBlocks++;
                                } else if (b == Blocks.POINTED_DRIPSTONE) {
                                    dripstoneBlocks++;
                                } else if (b == Blocks.CAVE_VINES || b == Blocks.CAVE_VINES_PLANT) {
                                    caveVineBlocks++;
                                }
                            }
                        }
                    }
                }
            }
        }

        List<String> reasons = new ArrayList<>(3);
        int accent = 0xFFFF3344;

        boolean hasOvergrownAmethyst = detectAmethyst.get()
                && amethystClusters >= minAmethystClusters.getInt()
                && (buddingAmethyst > 0 || amethystClusters >= minAmethystClusters.getInt() * 2);
        if (hasOvergrownAmethyst) {
            reasons.add("Overgrown Amethyst x" + amethystClusters);
            accent = 0xFFC084FC; // Amethyst purple
        }

        boolean hasOvergrownPlants = detectOvergrownPlants.get()
                && (kelpBlocks >= 48 || dripstoneBlocks >= 28 || caveVineBlocks >= 24);
        if (hasOvergrownPlants) {
            if (kelpBlocks >= 48) {
                reasons.add("Overgrown Kelp (" + kelpBlocks + ")");
            } else if (dripstoneBlocks >= 28) {
                reasons.add("Overgrown Dripstone (" + dripstoneBlocks + ")");
            } else {
                reasons.add("Overgrown Vines (" + caveVineBlocks + ")");
            }
            if (!hasOvergrownAmethyst) {
                accent = 0xFF22C55E; // Emerald green
            }
        }

        boolean hasStorage = detectStorage.get() && storageCount >= minStorage.getInt();
        if (hasStorage) {
            reasons.add("Storage x" + storageCount);
            accent = 0xFFF59E0B; // Amber highlight for player storage
        }

        if (reasons.isEmpty()) {
            return null;
        }

        double featureY = ySamples > 0 ? (sumY / ySamples) : 64.0;
        return new SusChunk(cx, cz, cx * 16 + 8.0, featureY, cz * 16 + 8.0, String.join(" | ", reasons), accent);
    }

    private static boolean isPlayerBaseBlockEntity(BlockEntity be) {
        return be instanceof ChestBlockEntity
                || be instanceof BarrelBlockEntity
                || be instanceof ShulkerBoxBlockEntity
                || be instanceof EnderChestBlockEntity
                || be instanceof HopperBlockEntity
                || be instanceof AbstractFurnaceBlockEntity
                || be instanceof BrewingStandBlockEntity
                || be instanceof EnchantingTableBlockEntity
                || be instanceof BeaconBlockEntity;
    }

    private void clearCache() {
        scannedChunks.clear();
        susChunks.clear();
    }

    @Override
    protected void onDisable() {
        clearCache();
    }

    @Override
    protected void onDisconnect() {
        clearCache();
    }

    @Override
    public String getHudSuffix() {
        return String.valueOf(susChunks.size());
    }

    private record SusChunk(
            int cx,
            int cz,
            double worldX,
            double featureY,
            double worldZ,
            String reasonSummary,
            int accentColor
    ) {
    }
}
