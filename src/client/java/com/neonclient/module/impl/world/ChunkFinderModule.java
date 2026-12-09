package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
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
 * Wind SUS Chunk finder.
 *
 * <p>Scans chunks the server has sent us (block entities + block states) for the things a base or
 * farm is made of: storage, hoppers, crafters, droppers/dispensers, furnaces, spawners, signs and
 * redstone parts (pistons, observers, repeaters, comparators, note blocks), plus overgrown
 * amethyst/plants. Flagged chunks get a floating "Wind SUS Chunk" label that lists WHY the chunk
 * was flagged. By default only blocks at or below {@code MaxY} (Y 0) are checked, so surface
 * builds are ignored.
 */
public class ChunkFinderModule extends Module {
    private static final String TITLE = "Wind SUS Chunk";
    private static final int AMETHYST_COLOR = 0xFFC084FC;
    private static final int PLANT_COLOR = 0xFF22C55E;

    // ---- scan / performance ------------------------------------------------------------------
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Loaded chunk radius to scan around player", 8.0, 2.0, 16.0, 1.0)
    );
    private final NumberSetting chunksPerTick = addSetting(
            new NumberSetting("ChunksPerTick", "Max unscanned chunks analyzed per tick (keeps FPS smooth)", 2.0, 1.0, 8.0, 1.0)
    );

    // ---- height filter -----------------------------------------------------------------------
    private final BooleanSetting undergroundOnly = addSetting(
            new BooleanSetting("UndergroundOnly", "Only check blocks at or below MaxY (ignores surface builds)", true)
    );
    private final NumberSetting maxY = addSetting(
            new NumberSetting("MaxY", "Highest Y that is still checked (default 0)", 0.0, -64.0, 320.0, 1.0)
    );

    // ---- what to look for --------------------------------------------------------------------
    private final BooleanSetting detectStorage = addSetting(
            new BooleanSetting("Storage", "Chest, Trapped Chest, Barrel, Shulker Box, Ender Chest", true)
    );
    private final BooleanSetting detectFarm = addSetting(
            new BooleanSetting("FarmParts", "Hopper, Dispenser, Dropper, Crafter, Furnace, Smoker, Blast Furnace, Brewing Stand, Jukebox, Beacon", true)
    );
    private final BooleanSetting detectRedstone = addSetting(
            new BooleanSetting("Redstone", "Piston, Sticky Piston, Observer, Repeater, Comparator, Note Block", true)
    );
    private final BooleanSetting detectSpawners = addSetting(
            new BooleanSetting("Spawners", "Spawner and Trial Spawner", true)
    );
    private final BooleanSetting detectSigns = addSetting(
            new BooleanSetting("Signs", "Signs and Hanging Signs", true)
    );
    private final NumberSetting minBlocks = addSetting(
            new NumberSetting("MinBlocks", "Total detected parts needed to flag a chunk", 3.0, 1.0, 64.0, 1.0)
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

    // ---- look --------------------------------------------------------------------------------
    private final ColorSetting color = addSetting(
            new ColorSetting("Color", "Accent/text color of the Wind SUS Chunk label", 0xFFF59E0B)
    );
    private final BooleanSetting reasonColors = addSetting(
            new BooleanSetting("ReasonColors", "Color each reason line by its type instead of using Color", false)
    );
    private final BooleanSetting detailed = addSetting(
            new BooleanSetting("Detailed", "Show the top block types per reason, e.g. Farm x14 (Hopper 9, Crafter 3)", true)
    );
    private final NumberSetting maxReasonLines = addSetting(
            new NumberSetting("MaxReasonLines", "Max reason lines under the title", 4.0, 1.0, 8.0, 1.0)
    );
    private final NumberSetting tagHeightOffset = addSetting(
            new NumberSetting("TagHeight", "Blocks above the detected feature Y to float the label", 12.0, 2.0, 48.0, 2.0)
    );
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Announce newly discovered Wind SUS Chunks in chat", true)
    );

    private final Set<Long> scannedChunks = new HashSet<>();
    private final Map<Long, SusChunk> susChunks = new HashMap<>();
    private int evictTimer;

    public ChunkFinderModule() {
        super("ChunkFinder", "Wind SUS Chunk: flags chunks with farm/base parts sent by the server", Category.WORLD);
        maxY.visibleWhen(undergroundOnly::get);
        minAmethystClusters.visibleWhen(detectAmethyst::get);
        color.visibleWhen(() -> !reasonColors.get());

        // Rescan when detection criteria change (look-only settings do not need a rescan)
        Runnable rescan = this::clearCache;
        undergroundOnly.onChanged(v -> rescan.run());
        maxY.onChanged(v -> rescan.run());
        detectStorage.onChanged(v -> rescan.run());
        detectFarm.onChanged(v -> rescan.run());
        detectRedstone.onChanged(v -> rescan.run());
        detectSpawners.onChanged(v -> rescan.run());
        detectSigns.onChanged(v -> rescan.run());
        minBlocks.onChanged(v -> rescan.run());
        detectAmethyst.onChanged(v -> rescan.run());
        minAmethystClusters.onChanged(v -> rescan.run());
        detectOvergrownPlants.onChanged(v -> rescan.run());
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

        // Evict far-away chunks so memory stays bounded (and they get rescanned on return)
        if (++evictTimer >= 20) {
            evictTimer = 0;
            susChunks.entrySet().removeIf(entry -> {
                SusChunk c = entry.getValue();
                return Math.abs(c.cx - center.x) > r + 4 || Math.abs(c.cz - center.z) > r + 4;
            });
            scannedChunks.removeIf(key -> {
                ChunkPos p = new ChunkPos(key);
                return Math.abs(p.x - center.x) > r + 4 || Math.abs(p.z - center.z) > r + 4;
            });
        }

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
                                "%s [%d, %d] (XYZ: %d, %d, %d) — %s",
                                TITLE, cx, cz, cx * 16 + 8, (int) result.featureY, cz * 16 + 8, result.summary()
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

        // Sort farthest-first so closer labels render cleanly on top
        List<SusChunk> sorted = new ArrayList<>(susChunks.values());
        sorted.sort(Comparator.comparingDouble((SusChunk c) ->
                mc.player.squaredDistanceTo(c.worldX, c.featureY, c.worldZ)).reversed());

        double heightBoost = tagHeightOffset.get();
        int maxLines = maxReasonLines.getInt();
        boolean perReason = reasonColors.get();
        int baseColor = color.get();

        for (SusChunk chunk : sorted) {
            double tagY = Math.max(chunk.featureY + heightBoost, mc.player.getY() + 4.0);
            ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                    chunk.worldX, tagY, chunk.worldZ, scaledW, scaledH
            );
            if (pt == null) {
                continue;
            }

            int dist = (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(chunk.worldX, chunk.featureY, chunk.worldZ)));
            String title = TITLE + " [" + chunk.cx + ", " + chunk.cz + "] " + dist + "m";

            // Reason lines (trimmed to MaxReasonLines, rest collapsed into "+N more")
            List<Line> shown = new ArrayList<>();
            List<Line> all = chunk.lines;
            if (all.size() <= maxLines) {
                shown.addAll(all);
            } else {
                shown.addAll(all.subList(0, Math.max(0, maxLines - 1)));
                shown.add(new Line("+" + (all.size() - shown.size()) + " more", baseColor, 0));
            }

            int accent = perReason && !all.isEmpty() ? all.get(0).color : baseColor;

            int w = mc.textRenderer.getWidth(title);
            for (Line line : shown) {
                w = Math.max(w, mc.textRenderer.getWidth(line.text));
            }
            w += 12;
            int h = 14 + 11 * shown.size();
            int x = Math.round(pt.x() - w / 2.0f);
            int y = Math.round(pt.y() - h);

            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
            ctx.drawTextWithShadow(mc.textRenderer, title, x + 6, y + 3, 0xFFF5F8FC);
            int ly = y + 14;
            for (Line line : shown) {
                int lineColor = perReason ? line.color : baseColor;
                ctx.drawTextWithShadow(mc.textRenderer, line.text, x + 6, ly, lineColor);
                ly += 11;
            }

            // Downward indicator pip pointing toward the marked chunk
            int midX = Math.round(pt.x());
            ctx.fill(midX - 1, y + h, midX + 2, y + h + 3, accent);
        }
    }

    private SusChunk analyzeChunk(WorldChunk chunk, int cx, int cz) {
        final boolean limitY = undergroundOnly.get();
        final int yCap = maxY.getInt();

        int[] counts = new int[Part.values().length];
        Map<String, Integer> spawnerTypes = new HashMap<>();
        int amethystClusters = 0;
        int buddingAmethyst = 0;
        int kelpBlocks = 0;
        int dripstoneBlocks = 0;
        int caveVineBlocks = 0;

        double sumY = 0.0;
        int ySamples = 0;

        // 1. Block entities: this is exactly the data the server sent for this chunk
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            int y = be.getPos().getY();
            if (limitY && y > yCap) {
                continue;
            }
            Part part = partOf(be.getCachedState().getBlock());
            if (part == null || !part.viaBlockEntity || !isEnabled(part.group)) {
                continue;
            }
            counts[part.ordinal()]++;
            if (part == Part.SPAWNER && be instanceof MobSpawnerBlockEntity spawner) {
                String mob = spawnerMobName(spawner, chunk.getWorld());
                spawnerTypes.merge(mob != null ? mob : "Empty", 1, Integer::sum);
            } else if (part == Part.TRIAL_SPAWNER) {
                spawnerTypes.merge("Trial", 1, Integer::sum);
            }
            sumY += y;
            ySamples++;
        }

        // 2. Block-state scan for parts without block entities (redstone) and overgrown features
        boolean needSectionScan = detectRedstone.get() || detectAmethyst.get() || detectOvergrownPlants.get();
        if (needSectionScan) {
            ChunkSection[] sections = chunk.getSectionArray();
            int bottomY = chunk.getBottomY();

            for (int sIdx = 0; sIdx < sections.length; sIdx++) {
                ChunkSection section = sections[sIdx];
                if (section == null || section.isEmpty()) {
                    continue;
                }
                int sectionBaseY = bottomY + (sIdx << 4);
                if (limitY && sectionBaseY > yCap) {
                    continue; // whole section is above the height limit
                }
                for (int y = 0; y < 16; y++) {
                    int worldY = sectionBaseY + y;
                    if (limitY && worldY > yCap) {
                        break;
                    }
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            Block b = section.getBlockState(x, y, z).getBlock();
                            if (b == Blocks.AIR || b == Blocks.CAVE_AIR || b == Blocks.STONE
                                    || b == Blocks.DEEPSLATE || b == Blocks.DIRT || b == Blocks.WATER
                                    || b == Blocks.NETHERRACK || b == Blocks.TUFF || b == Blocks.GRAVEL
                                    || b == Blocks.BEDROCK) {
                                continue;
                            }
                            if (detectRedstone.get()) {
                                Part part = partOf(b);
                                if (part != null && !part.viaBlockEntity && part.group == Group.REDSTONE) {
                                    counts[part.ordinal()]++;
                                    sumY += worldY;
                                    ySamples++;
                                    continue;
                                }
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

        // 3. Turn counts into reasons
        List<Line> lines = new ArrayList<>();

        int[] groupSum = new int[Group.values().length];
        int total = 0;
        for (Part part : Part.values()) {
            groupSum[part.group.ordinal()] += counts[part.ordinal()];
            total += counts[part.ordinal()];
        }
        if (total >= minBlocks.getInt()) {
            for (Group group : Group.values()) {
                int sum = groupSum[group.ordinal()];
                if (sum > 0) {
                    String text = group == Group.SPAWNER
                            ? spawnerGroupLine(sum, spawnerTypes)
                            : groupLine(group, sum, counts);
                    lines.add(new Line(text, group.color, sum));
                }
            }
        }

        boolean hasOvergrownAmethyst = detectAmethyst.get()
                && amethystClusters >= minAmethystClusters.getInt()
                && (buddingAmethyst > 0 || amethystClusters >= minAmethystClusters.getInt() * 2);
        if (hasOvergrownAmethyst) {
            lines.add(new Line("Overgrown Amethyst x" + amethystClusters, AMETHYST_COLOR, amethystClusters));
        }

        if (detectOvergrownPlants.get()) {
            if (kelpBlocks >= 48) {
                lines.add(new Line("Overgrown Kelp x" + kelpBlocks, PLANT_COLOR, kelpBlocks));
            } else if (dripstoneBlocks >= 28) {
                lines.add(new Line("Overgrown Dripstone x" + dripstoneBlocks, PLANT_COLOR, dripstoneBlocks));
            } else if (caveVineBlocks >= 24) {
                lines.add(new Line("Overgrown Vines x" + caveVineBlocks, PLANT_COLOR, caveVineBlocks));
            }
        }

        if (lines.isEmpty()) {
            return null;
        }
        lines.sort(Comparator.comparingInt((Line l) -> l.weight).reversed());

        double featureY = ySamples > 0 ? (sumY / ySamples) : 64.0;
        return new SusChunk(cx, cz, cx * 16 + 8.0, featureY, cz * 16 + 8.0, List.copyOf(lines));
    }

    /** "Spawner x1 (Zombie)" or "Spawner x3 (Cave Spider 2, Skeleton 1)" when Detailed is on. */
    private String spawnerGroupLine(int sum, Map<String, Integer> spawnerTypes) {
        StringBuilder sb = new StringBuilder(Group.SPAWNER.label).append(" x").append(sum);
        if (!detailed.get() || spawnerTypes.isEmpty()) {
            return sb.toString();
        }
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(spawnerTypes.entrySet());
        entries.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed()
                .thenComparing(Map.Entry::getKey));
        sb.append(" (");
        for (int i = 0; i < entries.size() && i < 3; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            Map.Entry<String, Integer> entry = entries.get(i);
            sb.append(entry.getKey());
            if (sum > 1) {
                sb.append(' ').append(entry.getValue());
            }
        }
        if (entries.size() > 3) {
            sb.append(", +").append(entries.size() - 3);
        }
        return sb.append(')').toString();
    }

    /** Returns the localized mob name for a mob spawner (e.g. "Zombie", "Cave Spider"), or null if empty/unavailable. */
    public static String spawnerMobName(MobSpawnerBlockEntity spawner, World world) {
        if (spawner == null || world == null) {
            return null;
        }
        try {
            Entity rendered = spawner.getLogic().getRenderedEntity(world, spawner.getPos());
            if (rendered != null) {
                return rendered.getType().getName().getString();
            }
        } catch (Throwable ignored) {
            // Fall back to generic label if entity instantiation fails on a modded/corrupt spawner
        }
        return null;
    }

    /** "Farm x14 (Hopper 9, Crafter 3, Dropper 2)" or just "Farm x14" when Detailed is off. */
    private String groupLine(Group group, int sum, int[] counts) {
        StringBuilder sb = new StringBuilder(group.label).append(" x").append(sum);
        if (!detailed.get()) {
            return sb.toString();
        }
        List<Part> parts = new ArrayList<>();
        for (Part part : Part.values()) {
            if (part.group == group && counts[part.ordinal()] > 0) {
                parts.add(part);
            }
        }
        parts.sort(Comparator.comparingInt((Part p) -> counts[p.ordinal()]).reversed());
        sb.append(" (");
        for (int i = 0; i < parts.size() && i < 3; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(parts.get(i).label).append(' ').append(counts[parts.get(i).ordinal()]);
        }
        if (parts.size() > 3) {
            sb.append(", +").append(parts.size() - 3);
        }
        return sb.append(')').toString();
    }

    private boolean isEnabled(Group group) {
        return switch (group) {
            case STORAGE -> detectStorage.get();
            case FARM -> detectFarm.get();
            case REDSTONE -> detectRedstone.get();
            case SPAWNER -> detectSpawners.get();
            case SIGNS -> detectSigns.get();
        };
    }

    // ---- block classification ----------------------------------------------------------------

    private enum Group {
        STORAGE("Storage", 0xFFF59E0B),
        FARM("Farm", 0xFF38BDF8),
        REDSTONE("Redstone", 0xFFEF4444),
        SPAWNER("Spawner", 0xFFA855F7),
        SIGNS("Signs", 0xFFE5E7EB);

        final String label;
        final int color;

        Group(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    /** One detectable block type. {@code viaBlockEntity} parts are found in the server-sent block entity list. */
    private enum Part {
        CHEST("Chest", Group.STORAGE, true),
        TRAPPED_CHEST("Trapped Chest", Group.STORAGE, true),
        BARREL("Barrel", Group.STORAGE, true),
        SHULKER_BOX("Shulker", Group.STORAGE, true),
        ENDER_CHEST("Ender Chest", Group.STORAGE, true),

        HOPPER("Hopper", Group.FARM, true),
        DISPENSER("Dispenser", Group.FARM, true),
        DROPPER("Dropper", Group.FARM, true),
        CRAFTER("Crafter", Group.FARM, true),
        FURNACE("Furnace", Group.FARM, true),
        SMOKER("Smoker", Group.FARM, true),
        BLAST_FURNACE("Blast Furnace", Group.FARM, true),
        BREWING_STAND("Brewing Stand", Group.FARM, true),
        JUKEBOX("Jukebox", Group.FARM, true),
        BEACON("Beacon", Group.FARM, true),

        NOTE_BLOCK("Note Block", Group.REDSTONE, false),
        PISTON("Piston", Group.REDSTONE, false),
        STICKY_PISTON("Sticky Piston", Group.REDSTONE, false),
        OBSERVER("Observer", Group.REDSTONE, false),
        REPEATER("Repeater", Group.REDSTONE, false),
        COMPARATOR("Comparator", Group.REDSTONE, false),

        SPAWNER("Spawner", Group.SPAWNER, true),
        TRIAL_SPAWNER("Trial Spawner", Group.SPAWNER, true),

        SIGN("Sign", Group.SIGNS, true);

        final String label;
        final Group group;
        final boolean viaBlockEntity;

        Part(String label, Group group, boolean viaBlockEntity) {
            this.label = label;
            this.group = group;
            this.viaBlockEntity = viaBlockEntity;
        }
    }

    private static Map<Block, Part> partMap;

    /** Built lazily so the block registry is guaranteed to be ready. */
    private static Map<Block, Part> partMap() {
        if (partMap == null) {
            Map<Block, Part> m = new HashMap<>();
            m.put(Blocks.CHEST, Part.CHEST);
            m.put(Blocks.TRAPPED_CHEST, Part.TRAPPED_CHEST);
            m.put(Blocks.BARREL, Part.BARREL);
            m.put(Blocks.ENDER_CHEST, Part.ENDER_CHEST);
            m.put(Blocks.HOPPER, Part.HOPPER);
            m.put(Blocks.DISPENSER, Part.DISPENSER);
            m.put(Blocks.DROPPER, Part.DROPPER);
            m.put(Blocks.CRAFTER, Part.CRAFTER);
            m.put(Blocks.FURNACE, Part.FURNACE);
            m.put(Blocks.SMOKER, Part.SMOKER);
            m.put(Blocks.BLAST_FURNACE, Part.BLAST_FURNACE);
            m.put(Blocks.BREWING_STAND, Part.BREWING_STAND);
            m.put(Blocks.JUKEBOX, Part.JUKEBOX);
            m.put(Blocks.BEACON, Part.BEACON);
            m.put(Blocks.NOTE_BLOCK, Part.NOTE_BLOCK);
            m.put(Blocks.PISTON, Part.PISTON);
            m.put(Blocks.STICKY_PISTON, Part.STICKY_PISTON);
            m.put(Blocks.OBSERVER, Part.OBSERVER);
            m.put(Blocks.REPEATER, Part.REPEATER);
            m.put(Blocks.COMPARATOR, Part.COMPARATOR);
            m.put(Blocks.SPAWNER, Part.SPAWNER);
            m.put(Blocks.TRIAL_SPAWNER, Part.TRIAL_SPAWNER);
            partMap = m;
        }
        return partMap;
    }

    private static Part partOf(Block block) {
        Part part = partMap().get(block);
        if (part != null) {
            return part;
        }
        if (block instanceof ShulkerBoxBlock) {
            return Part.SHULKER_BOX;
        }
        if (block instanceof AbstractSignBlock) { // covers standing, wall and hanging signs
            return Part.SIGN;
        }
        return null;
    }

    // ---- housekeeping ------------------------------------------------------------------------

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

    private record Line(String text, int color, int weight) {
    }

    private record SusChunk(
            int cx,
            int cz,
            double worldX,
            double featureY,
            double worldZ,
            List<Line> lines
    ) {
        String summary() {
            List<String> texts = new ArrayList<>(lines.size());
            for (Line line : lines) {
                texts.add(line.text);
            }
            return String.join(" | ", texts);
        }
    }
}
