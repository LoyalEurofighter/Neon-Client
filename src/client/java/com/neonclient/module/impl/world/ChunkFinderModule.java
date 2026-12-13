package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.WorldChangeEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.EnumSetting;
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
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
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
 * redstone parts (pistons, observers, repeaters, comparators, note blocks). Flagged chunks get a floating "Wind SUS Chunk" label that lists WHY the chunk
 * was flagged. By default only blocks at or below {@code MaxY} (Y 0) are checked, so surface
 * builds are ignored.
 */
public class ChunkFinderModule extends Module {
    private static final String TITLE = "Wind SUS Chunk";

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
    // ---- look --------------------------------------------------------------------------------
    private final ColorSetting color = addSetting(
            new ColorSetting("Color", "Color of the chunk fill, outline and label", 0xFF00E5FF)
    );
    private final EnumSetting<InfoDisplay> infoDisplay = addSetting(
            new EnumSetting<>("InfoDisplay", "WORLD_LABEL: floating label | SCREEN_PANEL: info box on your screen for the chunk you look at | BOTH", InfoDisplay.SCREEN_PANEL)
    );
    private final EnumSetting<PanelPos> panelPosition = addSetting(
            new EnumSetting<>("PanelPosition", "Where the screen info box sits", PanelPos.TOP_CENTER)
    );
    private final NumberSetting panelScale = addSetting(
            new NumberSetting("PanelScale", "Size of the screen info box", 0.9, 0.4, 2.0, 0.05)
    );
    private final NumberSetting panelOffsetX = addSetting(
            new NumberSetting("PanelOffsetX", "Move the info box horizontally (pixels)", 0.0, -400.0, 400.0, 1.0)
    );
    private final NumberSetting panelOffsetY = addSetting(
            new NumberSetting("PanelOffsetY", "Move the info box vertically (pixels)", 0.0, -300.0, 300.0, 1.0)
    );
    private final NumberSetting lookAngle = addSetting(
            new NumberSetting("LookAngle", "How close (degrees) the crosshair must be to a chunk to show its info", 12.0, 2.0, 45.0, 1.0)
    );
    private final BooleanSetting showLabel = addSetting(
            new BooleanSetting("Label", "Show the info label (reasons) above each flagged chunk", true)
    );
    private final NumberSetting labelScale = addSetting(
            new NumberSetting("LabelScale", "Max label size (shrinks with distance, never grows)", 0.7, 0.3, 1.5, 0.05)
    );
    private final BooleanSetting fill = addSetting(
            new BooleanSetting("ChunkFill", "Draw a translucent filled square over each flagged chunk", true)
    );
    private final NumberSetting fillOpacity = addSetting(
            new NumberSetting("FillOpacity", "Opacity of the chunk fill", 0.35, 0.05, 0.9, 0.05)
    );
    private final EnumSetting<FillPlane> fillPlane = addSetting(
            new EnumSetting<>("FillPlane", "Height of the fill: SURFACE (FillY), FEATURE (where parts were found) or PLAYER", FillPlane.SURFACE)
    );
    private final NumberSetting fillY = addSetting(
            new NumberSetting("FillY", "Y level of the fill in SURFACE mode", 63.0, -64.0, 320.0, 1.0)
    );
    private final BooleanSetting outline = addSetting(
            new BooleanSetting("ChunkOutline", "Draw an outline around the filled chunk", true)
    );
    private final NumberSetting maxFilled = addSetting(
            new NumberSetting("MaxFilled", "Max number of nearest chunks to fill (performance)", 12.0, 1.0, 64.0, 1.0)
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
            new NumberSetting("TagHeight", "Blocks above the detected feature Y where the label is pinned", 10.0, 0.0, 48.0, 1.0)
    );
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Announce newly discovered Wind SUS Chunks in chat", true)
    );

    private final BooleanSetting chunkInfo = addSetting(
            new BooleanSetting("ChunkInfo", "Panel with what is inside the chunk you look at (or stand in): containers, spawners, signs, top blocks", true)
    );
    private final EnumSetting<PanelPos> chunkInfoPos = addSetting(
            new EnumSetting<>("ChunkInfoPos", "Where the chunk info panel sits", PanelPos.CENTER_LEFT)
    );

    private final Set<Long> scannedChunks = new HashSet<>();
    /** What was found inside every scanned chunk. Kept when the chunk unloads, cleared on world change. */
    private final Map<Long, ChunkReport> reports = new HashMap<>();
    private final Map<Long, SusChunk> susChunks = new HashMap<>();
    private int evictTimer;

    public ChunkFinderModule() {
        super("ChunkFinder", "Wind SUS Chunk: flags chunks with farm/base parts sent by the server", Category.WIND);
        maxY.visibleWhen(undergroundOnly::get);
        panelPosition.visibleWhen(() -> infoDisplay.get() != InfoDisplay.WORLD_LABEL);
        panelScale.visibleWhen(() -> infoDisplay.get() != InfoDisplay.WORLD_LABEL);
        panelOffsetX.visibleWhen(() -> infoDisplay.get() != InfoDisplay.WORLD_LABEL);
        panelOffsetY.visibleWhen(() -> infoDisplay.get() != InfoDisplay.WORLD_LABEL);
        lookAngle.visibleWhen(() -> infoDisplay.get() != InfoDisplay.WORLD_LABEL);
        labelScale.visibleWhen(() -> infoDisplay.get() != InfoDisplay.SCREEN_PANEL);
        tagHeightOffset.visibleWhen(() -> infoDisplay.get() != InfoDisplay.SCREEN_PANEL);
        fillOpacity.visibleWhen(fill::get);
        fillPlane.visibleWhen(fill::get);
        fillY.visibleWhen(() -> fill.get() && fillPlane.get() == FillPlane.SURFACE);
        maxFilled.visibleWhen(fill::get);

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
                reports.put(key, buildReport(chunk, cx, cz));
                if (reports.size() > 6000) {
                    reports.keySet().removeIf(k -> {
                        ChunkPos p = new ChunkPos(k);
                        return Math.abs(p.x - center.x) > 40 || Math.abs(p.z - center.z) > 40;
                    });
                }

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

    private enum InfoDisplay { WORLD_LABEL, SCREEN_PANEL, BOTH }

    private enum PanelPos { TOP_CENTER, TOP_LEFT, TOP_RIGHT, BOTTOM_CENTER, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER_LEFT, CENTER_RIGHT }

    private record InfoBox(String title, List<Line> lines, int w, int h, int accent, boolean perReason, int baseColor) {
    }

    private InfoBox buildBox(MinecraftClient mc, SusChunk chunk, int dist) {
        int baseColor = color.get();
        boolean perReason = reasonColors.get();
        int maxLines = maxReasonLines.getInt();
        String title = TITLE + " [" + chunk.cx + ", " + chunk.cz + "] " + dist + "m";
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
        return new InfoBox(title, shown, w + 12, 14 + 11 * shown.size(), accent, perReason, baseColor);
    }

    private void drawBox(DrawContext ctx, MinecraftClient mc, InfoBox box, int x, int y) {
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, box.w, box.h, box.accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, box.title, x + 6, y + 3, 0xFFF5F8FC);
        int ly = y + 14;
        for (Line line : box.lines) {
            int lineColor = box.perReason ? line.color : box.baseColor;
            ctx.drawTextWithShadow(mc.textRenderer, line.text, x + 6, ly, lineColor);
            ly += 11;
        }
    }

    /** The flagged chunk the crosshair is on: ground hit first, otherwise the closest direction within LookAngle. */
    private SusChunk findLookedChunk(MinecraftClient mc) {
        var eye = mc.player.getEyePos();
        var look = mc.player.getRotationVec(1.0f);
        if (look.y < -0.02) {
            double planeY = fillPlane.get() == FillPlane.SURFACE ? fillY.get() : mc.player.getY() - 2.0;
            double t = (planeY - eye.y) / look.y;
            if (t > 0 && t < 400) {
                int cx = (int) Math.floor((eye.x + look.x * t) / 16.0);
                int cz = (int) Math.floor((eye.z + look.z * t) / 16.0);
                SusChunk hit = susChunks.get(ChunkPos.toLong(cx, cz));
                if (hit != null) {
                    return hit;
                }
            }
        }
        double minCos = Math.cos(Math.toRadians(lookAngle.get()));
        double best = minCos;
        SusChunk found = null;
        for (SusChunk c : susChunks.values()) {
            double dx = c.worldX - eye.x, dy = c.featureY - eye.y, dz = c.worldZ - eye.z;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1.0) {
                continue;
            }
            double cos = (dx * look.x + dy * look.y + dz * look.z) / len;
            if (cos > best) {
                best = cos;
                found = c;
            }
        }
        return found;
    }

    private void drawInfoPanel(DrawContext ctx, MinecraftClient mc, int scaledW, int scaledH) {
        SusChunk chunk = findLookedChunk(mc);
        if (chunk == null) {
            return;
        }
        int dist = (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(chunk.worldX, chunk.featureY, chunk.worldZ)));
        InfoBox box = buildBox(mc, chunk, dist);
        float s = panelScale.get().floatValue();
        float bw = box.w * s;
        float bh = box.h * s;
        int margin = 8;
        PanelPos pos = panelPosition.get();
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
        px += panelOffsetX.get().floatValue();
        py += panelOffsetY.get().floatValue();
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(px, py);
        matrices.scale(s, s);
        drawBox(ctx, mc, box, 0, 0);
        matrices.popMatrix();
    }

    private enum FillPlane { SURFACE, FEATURE, PLAYER }

    private void drawChunkFills(DrawContext ctx, MinecraftClient mc, List<SusChunk> farthestFirst, int scaledW, int scaledH) {
        int alpha = (int) Math.round(Math.max(0.05, Math.min(0.9, fillOpacity.get())) * 255.0);
        int rgb = color.get() & 0xFFFFFF;
        int fillColor = (alpha << 24) | rgb;
        int edgeColor = 0xFF000000 | rgb;
        int from = Math.max(0, farthestFirst.size() - maxFilled.getInt());
        for (int i = from; i < farthestFirst.size(); i++) {
            SusChunk c = farthestFirst.get(i);
            double y = switch (fillPlane.get()) {
                case SURFACE -> fillY.get();
                case FEATURE -> c.featureY;
                case PLAYER -> mc.player.getY();
            };
            double x0 = c.cx * 16.0, z0 = c.cz * 16.0, x1 = x0 + 16.0, z1 = z0 + 16.0;
            float[] poly = ProjectionUtils.projectPolygon(
                    new double[]{x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1}, scaledW, scaledH);
            if (poly == null) {
                continue;
            }
            RenderUtils.fillConvexPolygon(ctx, poly, scaledW, scaledH, fillColor);
            if (outline.get()) {
                int n = poly.length / 2;
                for (int k = 0; k < n; k++) {
                    int j = (k + 1) % n;
                    float ax = Math.max(-2000f, Math.min(2000f, poly[k * 2]));
                    float ay = Math.max(-2000f, Math.min(2000f, poly[k * 2 + 1]));
                    float bx = Math.max(-2000f, Math.min(2000f, poly[j * 2]));
                    float by = Math.max(-2000f, Math.min(2000f, poly[j * 2 + 1]));
                    RenderUtils.drawLine(ctx, ax, ay, bx, by, edgeColor);
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        DrawContext ctx = event.getContext();
        int scaledW = mc.getWindow().getScaledWidth();
        int scaledH = mc.getWindow().getScaledHeight();
        if (chunkInfo.get() && !mc.options.hudHidden) {
            drawChunkInfo(ctx, mc, scaledW, scaledH);
        }
        if (susChunks.isEmpty()) {
            return;
        }

        // Sort farthest-first so closer labels render cleanly on top
        List<SusChunk> sorted = new ArrayList<>(susChunks.values());
        sorted.sort(Comparator.comparingDouble((SusChunk c) ->
                mc.player.squaredDistanceTo(c.worldX, c.featureY, c.worldZ)).reversed());

        if (fill.get()) {
            drawChunkFills(ctx, mc, sorted, scaledW, scaledH);
        }

        if (infoDisplay.get() != InfoDisplay.WORLD_LABEL) {
            drawInfoPanel(ctx, mc, scaledW, scaledH);
        }
        if (!showLabel.get() || infoDisplay.get() == InfoDisplay.SCREEN_PANEL) {
            return;
        }

        double heightBoost = tagHeightOffset.get();
        for (SusChunk chunk : sorted) {
            double tagY = chunk.featureY + heightBoost;
            ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                    chunk.worldX, tagY, chunk.worldZ, scaledW, scaledH
            );
            if (pt == null) {
                continue;
            }
            int dist = (int) Math.round(Math.sqrt(mc.player.squaredDistanceTo(chunk.worldX, chunk.featureY, chunk.worldZ)));
            InfoBox box = buildBox(mc, chunk, dist);
            // Max size = LabelScale; only ever shrinks with distance (never grows when far away)
            float s = (float) (labelScale.get() * Math.max(0.5, Math.min(1.0, 48.0 / Math.max(1, dist))));
            var matrices = ctx.getMatrices();
            matrices.pushMatrix();
            matrices.translate(pt.x(), pt.y());
            matrices.scale(s, s);
            int y = -box.h - 3;
            drawBox(ctx, mc, box, -box.w / 2, y);
            ctx.fill(-1, y + box.h, 2, y + box.h + 3, box.accent);
            matrices.popMatrix();
        }
    }

    private SusChunk analyzeChunk(WorldChunk chunk, int cx, int cz) {
        final boolean limitY = undergroundOnly.get();
        final int yCap = maxY.getInt();

        int[] counts = new int[Part.values().length];
        Map<String, Integer> spawnerTypes = new HashMap<>();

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

        // 2. Block-state scan for redstone parts (they have no block entity)
        boolean needSectionScan = detectRedstone.get();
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
        if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            cx = hit.getBlockPos().getX() >> 4;
            cz = hit.getBlockPos().getZ() >> 4;
        }
        long key = ChunkPos.toLong(cx, cz);
        ChunkReport report = reports.get(key);
        long now = System.currentTimeMillis();
        if (report == null || now - report.scannedAt > 2000) {
            WorldChunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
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
        lines.add(new Line("Block entities: " + report.blockEntities, white, 0));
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
        String title = "Chunk [" + cx + ", " + cz + "]" + (susChunks.containsKey(key) ? "  (SUS)" : "");
        int w = mc.textRenderer.getWidth(title);
        for (Line l : lines) {
            w = Math.max(w, mc.textRenderer.getWidth(l.text));
        }
        InfoBox box = new InfoBox(title, lines, w + 12, 14 + 11 * lines.size(), color.get(), true, color.get());
        float sc = panelScale.get().floatValue();
        float bw = box.w * sc;
        float bh = box.h * sc;
        int margin = 8;
        PanelPos pos = chunkInfoPos.get();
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
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(px, py);
        matrices.scale(sc, sc);
        drawBox(ctx, mc, box, 0, 0);
        matrices.popMatrix();
    }

    private void clearCache() {
        scannedChunks.clear();
        susChunks.clear();
        reports.clear();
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
