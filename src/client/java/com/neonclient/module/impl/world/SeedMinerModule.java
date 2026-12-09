package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.ProjectionUtils;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.SeedOreSimulator;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Seed-based ore predictor & ESP ({@code SeedMiner}):
 * uses a user-configured world seed ({@code .seed <value>}) and vanilla MC 1.21.11
 * {@link SeedOreSimulator} worldgen math to highlight predicted Ancient Debris (Netherite),
 * Diamonds, Emeralds, Gold, Iron, Lapis, Redstone, and Nether Quartz veins with 3D borders,
 * smooth straight tracers, floating nametags, and a bindable {@code RescanKey}.
 */
public class SeedMinerModule extends Module {
    private final NumberSetting chunkRadius = addSetting(
            new NumberSetting("ChunkRadius", "Chunk radius around player to predict ores", 4.0, 1.0, 8.0, 1.0)
    );
    private final KeybindSetting rescanKey = addSetting(
            new KeybindSetting("RescanKey", "Keybind to immediately rescan predicted ores around you")
    );
    private final BooleanSetting rescanNow = addSetting(
            new BooleanSetting("RescanNow", "Click to immediately rescan predicted ores", false)
    );
    private final BooleanSetting blockBorders = addSetting(
            new BooleanSetting("BlockBorders", "Draw 3D wireframe boxes around predicted ores", true)
    );
    private final BooleanSetting tracers = addSetting(
            new BooleanSetting("Tracers", "Draw straight tracer lines to predicted ores", true)
    );
    private final BooleanSetting nametags = addSetting(
            new BooleanSetting("Nametags", "Show floating nametags above predicted ores", true)
    );
    private final BooleanSetting hideMined = addSetting(
            new BooleanSetting("HideMined", "Hide predicted positions that are already air/mined in loaded chunks", true)
    );
    private final BooleanSetting hudSummary = addSetting(
            new BooleanSetting("HudSummary", "Show active seed & nearby predicted ore count", true)
    );
    private final NumberSetting maxRendered = addSetting(
            new NumberSetting("MaxRendered", "Maximum predicted ore targets rendered per frame", 48.0, 8.0, 128.0, 8.0)
    );

    // Per-ore filters
    private final BooleanSetting ancientDebris = addSetting(new BooleanSetting("AncientDebris", "Predict Ancient Debris (Netherite)", true));
    private final BooleanSetting diamonds = addSetting(new BooleanSetting("Diamonds", "Predict Diamond veins", true));
    private final BooleanSetting emeralds = addSetting(new BooleanSetting("Emeralds", "Predict Emerald ores", true));
    private final BooleanSetting gold = addSetting(new BooleanSetting("Gold", "Predict Gold / Nether Gold veins", false));
    private final BooleanSetting iron = addSetting(new BooleanSetting("Iron", "Predict Iron veins", false));
    private final BooleanSetting lapis = addSetting(new BooleanSetting("Lapis", "Predict Lapis Lazuli veins", false));
    private final BooleanSetting redstone = addSetting(new BooleanSetting("Redstone", "Predict Redstone veins", false));
    private final BooleanSetting netherQuartz = addSetting(new BooleanSetting("NetherQuartz", "Predict Nether Quartz veins", false));

    private Long worldSeed = null;
    private RegistryKey<World> lastDimension = null;
    private final Map<Long, List<SeedOreSimulator.PredictedOre>> chunkCache = new ConcurrentHashMap<>();
    private final List<RenderedOre> renderList = new ArrayList<>();
    private int tickCounter = 0;

    public SeedMinerModule() {
        super("SeedMiner", "Predicts Ancient Debris, Diamonds & ores from world seed (.seed <value>)", Category.WORLD);
        rescanNow.onChanged(val -> {
            if (Boolean.TRUE.equals(val)) {
                rescan(true);
                rescanNow.set(false);
            }
        });
        Runnable invalidate = () -> {
            chunkCache.clear();
            tickCounter = 20;
        };
        ancientDebris.onChanged(v -> invalidate.run());
        diamonds.onChanged(v -> invalidate.run());
        emeralds.onChanged(v -> invalidate.run());
        gold.onChanged(v -> invalidate.run());
        iron.onChanged(v -> invalidate.run());
        lapis.onChanged(v -> invalidate.run());
        redstone.onChanged(v -> invalidate.run());
        netherQuartz.onChanged(v -> invalidate.run());
    }

    public Long getWorldSeed() {
        return worldSeed;
    }

    public void setWorldSeed(Long seed) {
        this.worldSeed = seed;
        chunkCache.clear();
        renderList.clear();
        tickCounter = 20;
        if (isEnabled() && seed != null) {
            rebuildRenderList();
        }
    }

    public void rescan(boolean announce) {
        chunkCache.clear();
        renderList.clear();
        tickCounter = 20;
        if (worldSeed == null) {
            if (announce) {
                ChatUtils.warn("SeedMiner has no seed set. Run .seed <seed> first.");
            }
            return;
        }
        rebuildRenderList();
        if (announce) {
            ChatUtils.info("SeedMiner rescanned (" + renderList.size() + " predicted ores in range).");
        }
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS || event.getKey() == GLFW.GLFW_KEY_UNKNOWN) {
            return;
        }
        checkRescanBind(KeybindSetting.InputType.KEYBOARD, event.getKey());
    }

    @EventHandler
    private void onMouseButton(MouseButtonEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        checkRescanBind(KeybindSetting.InputType.MOUSE, event.getButton());
    }

    private void checkRescanBind(KeybindSetting.InputType inputType, int code) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        KeybindSetting.Keybind bind = rescanKey.get();
        if (bind.isBound() && bind.inputType() == inputType && bind.code() == code) {
            rescan(true);
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (worldSeed == null) {
            return;
        }
        if (++tickCounter < 20) {
            return;
        }
        tickCounter = 0;
        rebuildRenderList();
    }

    private void rebuildRenderList() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || worldSeed == null) {
            return;
        }

        RegistryKey<World> dim = mc.world.getRegistryKey();
        if (lastDimension != null && !lastDimension.equals(dim)) {
            chunkCache.clear();
        }
        lastDimension = dim;
        boolean isNether = World.NETHER.equals(dim);

        Set<SeedOreSimulator.OreType> enabled = collectEnabledOres();
        if (enabled.isEmpty()) {
            renderList.clear();
            return;
        }

        ChunkPos center = mc.player.getChunkPos();
        int r = chunkRadius.getInt();

        // Evict out-of-range chunks to keep cache small
        chunkCache.keySet().removeIf(key -> {
            ChunkPos p = new ChunkPos(key);
            return Math.abs(p.x - center.x) > r + 2 || Math.abs(p.z - center.z) > r + 2;
        });

        boolean filterMined = hideMined.get();
        List<RenderedOre> next = new ArrayList<>();

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                long key = ChunkPos.toLong(cx, cz);

                List<SeedOreSimulator.PredictedOre> predicted = chunkCache.computeIfAbsent(key, k -> {
                    BlockPos samplePos = new BlockPos((cx << 4) + 8, isNether ? 16 : -32, (cz << 4) + 8);
                    RegistryKey<Biome> biomeKey = mc.world.getBiome(samplePos).getKey().orElse(null);
                    return SeedOreSimulator.simulateChunk(worldSeed, cx, cz, biomeKey, isNether, enabled);
                });

                for (SeedOreSimulator.PredictedOre ore : predicted) {
                    if (filterMined && mc.world.isChunkLoaded(cx, cz)) {
                        BlockState state = mc.world.getBlockState(ore.pos());
                        if (state.isAir() || !state.getFluidState().isEmpty()) {
                            continue;
                        }
                    }
                    int dist = (int) Math.round(Math.sqrt(
                            mc.player.squaredDistanceTo(ore.pos().getX() + 0.5, ore.pos().getY() + 0.5, ore.pos().getZ() + 0.5)
                    ));
                    next.add(new RenderedOre(ore.pos(), ore.type(), dist));
                }
            }
        }

        next.sort(Comparator.comparingInt(o -> o.distance));
        renderList.clear();
        renderList.addAll(next);
    }

    private Set<SeedOreSimulator.OreType> collectEnabledOres() {
        Set<SeedOreSimulator.OreType> set = SeedOreSimulator.emptyOreSet();
        if (ancientDebris.get()) set.add(SeedOreSimulator.OreType.ANCIENT_DEBRIS);
        if (diamonds.get()) set.add(SeedOreSimulator.OreType.DIAMOND);
        if (emeralds.get()) set.add(SeedOreSimulator.OreType.EMERALD);
        if (gold.get()) set.add(SeedOreSimulator.OreType.GOLD);
        if (iron.get()) set.add(SeedOreSimulator.OreType.IRON);
        if (lapis.get()) set.add(SeedOreSimulator.OreType.LAPIS);
        if (redstone.get()) set.add(SeedOreSimulator.OreType.REDSTONE);
        if (netherQuartz.get()) set.add(SeedOreSimulator.OreType.NETHER_QUARTZ);
        return set;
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

        if (!renderList.isEmpty()) {
            float centerX = scaledW * 0.5f;
            float centerY = scaledH * 0.5f;
            boolean drawBorders = blockBorders.get();
            boolean drawTracers = tracers.get();
            boolean drawTags = nametags.get();
            int limit = Math.min(maxRendered.getInt(), renderList.size());

            if (drawBorders || drawTracers) {
                for (int i = 0; i < limit; i++) {
                    RenderedOre ore = renderList.get(i);
                    BlockPos pos = ore.pos;
                    int color = ore.type.color;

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
                            int tracerColor = (color & 0x00FFFFFF) | 0xA8000000;
                            RenderUtils.drawLine(ctx, centerX, centerY, pt.x(), pt.y(), tracerColor);
                        }
                    }
                }
            }

            if (drawTags) {
                for (int i = limit - 1; i >= 0; i--) {
                    RenderedOre ore = renderList.get(i);
                    BlockPos pos = ore.pos;
                    ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(
                            pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5,
                            scaledW, scaledH
                    );
                    if (pt == null) continue;

                    String text = ore.type.label + " " + ore.distance + "m";
                    int textW = mc.textRenderer.getWidth(text);
                    int boxW = textW + 10;
                    int boxH = 12;
                    int bx = Math.round(pt.x()) - boxW / 2;
                    int by = Math.round(pt.y()) - boxH;

                    ctx.fill(bx, by, bx + boxW, by + boxH, 0xB80A0E14);
                    ctx.fill(bx, by, bx + 2, by + boxH, ore.type.color);
                    ctx.drawTextWithShadow(mc.textRenderer, text, bx + 5, by + 2, ore.type.color);
                }
            }
        }

        if (hudSummary.get()) {
            String line = worldSeed == null
                    ? "SeedMiner: No seed (.seed <value>)"
                    : "SeedMiner [" + worldSeed + "] — " + renderList.size() + " ores";
            int w = mc.textRenderer.getWidth(line) + 12;
            int x = (scaledW - w) / 2;
            int y = 6;
            ctx.fill(x, y, x + w, y + 14, 0xA80A0E14);
            ctx.fill(x, y, x + 2, y + 14, 0xFFE86A42);
            ctx.drawTextWithShadow(mc.textRenderer, line, x + 6, y + 3, 0xFFF1F5F9);
        }
    }

    @Override
    protected void onEnable() {
        tickCounter = 20;
        if (worldSeed == null) {
            ChatUtils.info("SeedMiner enabled. Set your world seed with .seed <seed>");
        }
    }

    @Override
    protected void onDisable() {
        renderList.clear();
    }

    @Override
    public String getHudSuffix() {
        return worldSeed == null ? "NoSeed" : String.valueOf(renderList.size());
    }

    private record RenderedOre(BlockPos pos, SeedOreSimulator.OreType type, int distance) {
    }
}
