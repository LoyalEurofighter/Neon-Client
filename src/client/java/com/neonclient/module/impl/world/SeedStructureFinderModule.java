package com.neonclient.module.impl.world;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.ProjectionUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Experimental World module (#65): deterministic seed-based structure locator extending
 * {@link SeedMinerModule}'s configured world seed ({@code .seed <value>}) to predict
 * nearest Strongholds, Nether Fortresses, Bastion Remnants, Ancient Cities, and Trial Chambers.
 */
public class SeedStructureFinderModule extends Module {
    public enum StructureType {
        STRONGHOLD("Stronghold", 0xFF55FFAA, true, 0, 0, 0),
        ANCIENT_CITY("Ancient City", 0xFF38BDF8, true, 24, 8, 20083232),
        TRIAL_CHAMBER("Trial Chamber", 0xFFFF9933, true, 34, 12, 94251327),
        NETHER_FORTRESS("Nether Fortress", 0xFFFF5555, false, 27, 4, 30084232),
        BASTION_REMNANT("Bastion Remnant", 0xFFFFD700, false, 27, 4, 30084232);

        public final String displayName;
        public final int argb;
        public final boolean overworld;
        public final int spacing;
        public final int separation;
        public final int salt;

        StructureType(String displayName, int argb, boolean overworld, int spacing, int separation, int salt) {
            this.displayName = displayName;
            this.argb = argb;
            this.overworld = overworld;
            this.spacing = spacing;
            this.separation = separation;
            this.salt = salt;
        }
    }

    public record PredictedStructure(StructureType type, int blockX, int blockZ, double distanceBlocks) {}

    private final NumberSetting searchRadiusChunks = addSetting(
            new NumberSetting("RadiusChunks", "Search radius in chunks (64 = 1024 blocks)", 64.0, 16.0, 192.0, 16.0)
    );
    private final BooleanSetting scanNow = addSetting(
            new BooleanSetting("ScanNow", "Click to scan and print nearest structures to chat", false)
    );
    private final BooleanSetting strongholds = addSetting(
            new BooleanSetting("Strongholds", "Locate Overworld Stronghold rings", true)
    );
    private final BooleanSetting ancientCities = addSetting(
            new BooleanSetting("AncientCities", "Locate Overworld Ancient Cities", true)
    );
    private final BooleanSetting trialChambers = addSetting(
            new BooleanSetting("TrialChambers", "Locate Overworld Trial Chambers", true)
    );
    private final BooleanSetting fortresses = addSetting(
            new BooleanSetting("Fortresses", "Locate Nether Fortresses", true)
    );
    private final BooleanSetting bastions = addSetting(
            new BooleanSetting("Bastions", "Locate Nether Bastion Remnants", true)
    );
    private final BooleanSetting showHud = addSetting(
            new BooleanSetting("ShowHud", "Display nearest predicted structures on HUD", true)
    );
    private final BooleanSetting show3DLabels = addSetting(
            new BooleanSetting("Show3DLabels", "Render floating 3D distance tags toward predicted structures", true)
    );

    private final List<PredictedStructure> results = new ArrayList<>();
    private int tickCounter = 0;

    public SeedStructureFinderModule() {
        super("SeedStructureFinder", "Predicts nearest Strongholds, Bastions, Fortresses & Chambers from .seed", Category.WORLD);
        scanNow.onChanged(val -> {
            if (Boolean.TRUE.equals(val)) {
                rescan(true);
                scanNow.set(false);
            }
        });
    }

    @Override
    protected void onEnable() {
        tickCounter = 40;
        rescan(false);
    }

    @Override
    protected void onDisable() {
        results.clear();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (++tickCounter >= 40) {
            tickCounter = 0;
            rescan(false);
        }
    }

    public void rescan(boolean announce) {
        results.clear();
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        NeonClient client = NeonClient.getInstance();
        SeedMinerModule seedMiner = client != null && client.getModuleManager() != null
                ? client.getModuleManager().get(SeedMinerModule.class) : null;
        Long seed = seedMiner != null ? seedMiner.getWorldSeed() : null;
        if (seed == null) {
            if (announce) {
                ChatUtils.warn("SeedStructureFinder requires a seed. Run .seed <value> first.");
            }
            return;
        }

        RegistryKey<World> dim = mc.world.getRegistryKey();
        boolean isOverworld = dim == World.OVERWORLD;
        boolean isNether = dim == World.NETHER;
        if (!isOverworld && !isNether) {
            return;
        }

        int px = mc.player.getBlockX();
        int pz = mc.player.getBlockZ();
        int radiusChunks = searchRadiusChunks.getInt();

        List<PredictedStructure> found = new ArrayList<>();
        if (isOverworld) {
            if (strongholds.get()) {
                found.addAll(locateStrongholds(seed, px, pz, radiusChunks * 16));
            }
            if (ancientCities.get()) {
                found.addAll(locateGridStructures(seed, px, pz, radiusChunks, StructureType.ANCIENT_CITY));
            }
            if (trialChambers.get()) {
                found.addAll(locateGridStructures(seed, px, pz, radiusChunks, StructureType.TRIAL_CHAMBER));
            }
        } else {
            if (fortresses.get()) {
                found.addAll(locateGridStructures(seed, px, pz, radiusChunks, StructureType.NETHER_FORTRESS));
            }
            if (bastions.get()) {
                found.addAll(locateGridStructures(seed, px, pz, radiusChunks, StructureType.BASTION_REMNANT));
            }
        }

        found.sort(Comparator.comparingDouble(PredictedStructure::distanceBlocks));
        int limit = Math.min(8, found.size());
        for (int i = 0; i < limit; i++) {
            results.add(found.get(i));
        }

        if (announce) {
            if (results.isEmpty()) {
                ChatUtils.info("No predicted structures within " + (radiusChunks * 16) + " blocks.");
            } else {
                ChatUtils.info("Nearest predicted structures (" + results.size() + "):");
                for (int i = 0; i < Math.min(5, results.size()); i++) {
                    PredictedStructure s = results.get(i);
                    ChatUtils.info("  " + s.type().displayName + " @ " + s.blockX() + ", " + s.blockZ()
                            + " (" + Math.round(s.distanceBlocks()) + "m)");
                }
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null || mc.options.hudHidden
                || mc.getDebugHud().shouldShowDebugHud()) {
            return;
        }
        if (results.isEmpty()) {
            return;
        }

        DrawContext ctx = event.getContext();
        int scaledW = mc.getWindow().getScaledWidth();
        int scaledH = mc.getWindow().getScaledHeight();

        if (show3DLabels.get()) {
            double labelY = mc.player.getY() + 8.0;
            for (int i = 0; i < Math.min(5, results.size()); i++) {
                PredictedStructure s = results.get(i);
                ProjectionUtils.ScreenPoint pos = ProjectionUtils.projectToScreen(
                        s.blockX() + 0.5, labelY, s.blockZ() + 0.5, scaledW, scaledH);
                if (pos == null) {
                    continue;
                }
                String label = s.type().displayName + " " + Math.round(s.distanceBlocks()) + "m";
                int w = mc.textRenderer.getWidth(label) + 6;
                int x = Math.round(pos.x()) - w / 2;
                int y = Math.round(pos.y()) - 6;
                ctx.fill(x, y, x + w, y + 12, 0xA0101420);
                ctx.drawTextWithShadow(mc.textRenderer, label, x + 3, y + 2, s.type().argb);
            }
        }

        if (showHud.get()) {
            int x = 6;
            int y = 96;
            int shown = Math.min(5, results.size());
            int panelW = 190;
            int panelH = 14 + shown * 11;
            ctx.fill(x, y, x + panelW, y + panelH, 0x99101420);
            ctx.drawTextWithShadow(mc.textRenderer, "Structure Finder", x + 4, y + 3, 0xFF38BDF8);
            for (int i = 0; i < shown; i++) {
                PredictedStructure s = results.get(i);
                String line = s.type().displayName + " " + s.blockX() + "," + s.blockZ()
                        + " (" + Math.round(s.distanceBlocks()) + "m)";
                ctx.drawTextWithShadow(mc.textRenderer, line, x + 4, y + 14 + i * 11, s.type().argb);
            }
        }
    }

    /**
     * Vanilla MC 1.21 concentric-ring Stronghold placement approximation (128 strongholds, 8 rings).
     */
    public static List<PredictedStructure> locateStrongholds(long seed, int playerX, int playerZ, int maxDistBlocks) {
        List<PredictedStructure> out = new ArrayList<>();
        Random rng = new Random(seed);
        double angle = rng.nextDouble() * Math.PI * 2.0;
        int ring = 0;
        int countInRing = 0;
        int spread = 3;
        int distance = 32;

        for (int i = 0; i < 128; i++) {
            double distChunks = (4 * distance + distance * ring * 6) + (rng.nextDouble() - 0.5) * distance * 2.5;
            int chunkX = (int) Math.round(Math.cos(angle) * distChunks);
            int chunkZ = (int) Math.round(Math.sin(angle) * distChunks);
            int bx = (chunkX << 4) + 8;
            int bz = (chunkZ << 4) + 8;
            double d = Math.hypot(bx - playerX, bz - playerZ);
            if (d <= maxDistBlocks) {
                out.add(new PredictedStructure(StructureType.STRONGHOLD, bx, bz, d));
            }
            angle += (Math.PI * 2.0) / spread;
            if (++countInRing == spread) {
                ring++;
                countInRing = 0;
                spread += 2 * spread / (ring + 1);
                spread = Math.min(spread, 128 - (i + 1));
                angle += rng.nextDouble() * Math.PI * 2.0;
            }
        }
        return out;
    }

    /**
     * Vanilla MC 1.21 linear-grid region structure placement formula.
     */
    public static List<PredictedStructure> locateGridStructures(long seed, int playerX, int playerZ, int radiusChunks, StructureType type) {
        List<PredictedStructure> out = new ArrayList<>();
        if (type.spacing <= 0) {
            return out;
        }
        int centerChunkX = playerX >> 4;
        int centerChunkZ = playerZ >> 4;
        int minRegX = Math.floorDiv(centerChunkX - radiusChunks, type.spacing);
        int maxRegX = Math.floorDiv(centerChunkX + radiusChunks, type.spacing);
        int minRegZ = Math.floorDiv(centerChunkZ - radiusChunks, type.spacing);
        int maxRegZ = Math.floorDiv(centerChunkZ + radiusChunks, type.spacing);
        int bound = Math.max(1, type.spacing - type.separation);
        double maxDistBlocks = radiusChunks * 16.0;

        for (int rx = minRegX; rx <= maxRegX; rx++) {
            for (int rz = minRegZ; rz <= maxRegZ; rz++) {
                long regionSeed = (long) rx * 341873128712L + (long) rz * 132897987541L + seed + type.salt;
                Random rng = new Random(regionSeed);
                int ox = rng.nextInt(bound);
                int oz = rng.nextInt(bound);
                // Nether Fortress & Bastion share the 27/4/30084232 region grid (40% fortress, 60% bastion)
                if (type == StructureType.NETHER_FORTRESS || type == StructureType.BASTION_REMNANT) {
                    boolean isFortress = rng.nextInt(5) < 2;
                    if ((type == StructureType.NETHER_FORTRESS) != isFortress) {
                        continue;
                    }
                }
                int chunkX = rx * type.spacing + ox;
                int chunkZ = rz * type.spacing + oz;
                int bx = (chunkX << 4) + 8;
                int bz = (chunkZ << 4) + 8;
                double d = Math.hypot(bx - playerX, bz - playerZ);
                if (d <= maxDistBlocks) {
                    out.add(new PredictedStructure(type, bx, bz, d));
                }
            }
        }
        return out;
    }
}
