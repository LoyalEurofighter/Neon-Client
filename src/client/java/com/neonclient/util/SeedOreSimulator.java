package com.neonclient.util;

import net.minecraft.registry.BuiltinRegistries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.util.math.random.Xoroshiro128PlusPlusRandom;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Deterministic vanilla Minecraft 1.21.11 seed-based ore simulator using
 * {@link ChunkRandom} + {@link Xoroshiro128PlusPlusRandom} and exact per-biome
 * feature step/index lookups from {@link BuiltinRegistries#createWrapperLookup()}.
 */
public final class SeedOreSimulator {
    private static final Logger LOGGER = LoggerFactory.getLogger("NeonClient/SeedOreSimulator");

    public enum OreType {
        ANCIENT_DEBRIS("Ancient Debris", 0xFFE86A42),
        DIAMOND("Diamond", 0xFF00E5FF),
        GOLD("Gold", 0xFFFACC15),
        IRON("Iron", 0xFFD6DCE5),
        EMERALD("Emerald", 0xFF22C55E),
        LAPIS("Lapis", 0xFF3B82F6),
        REDSTONE("Redstone", 0xFFEF4444),
        NETHER_QUARTZ("Nether Quartz", 0xFFF1F5F9);

        public final String label;
        public final int color;

        OreType(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    public record PredictedOre(BlockPos pos, OreType type) {
    }

    private record OreSpec(
            OreType type,
            int count,
            int rarity,
            int minY,
            int maxY,
            boolean trapezoid,
            int veinSize,
            boolean scattered
    ) {
    }

    private record PlacedOreSpec(OreSpec spec, int step, int index) {
    }

    private static final Map<String, OreSpec> KNOWN_FEATURES = new HashMap<>();
    private static volatile Map<RegistryKey<Biome>, List<PlacedOreSpec>> biomeFeatureCache;

    static {
        // Nether ores (MC 1.18 - 1.21.11)
        KNOWN_FEATURES.put("minecraft:ore_ancient_debris_large",
                new OreSpec(OreType.ANCIENT_DEBRIS, 1, 1, 8, 24, true, 3, true));
        KNOWN_FEATURES.put("minecraft:ore_debris_small",
                new OreSpec(OreType.ANCIENT_DEBRIS, 1, 1, 8, 119, false, 2, true));
        KNOWN_FEATURES.put("minecraft:ore_gold_nether",
                new OreSpec(OreType.GOLD, 10, 1, 10, 117, false, 10, false));
        KNOWN_FEATURES.put("minecraft:ore_gold_deltas",
                new OreSpec(OreType.GOLD, 20, 1, 10, 117, false, 10, false));
        KNOWN_FEATURES.put("minecraft:ore_quartz_nether",
                new OreSpec(OreType.NETHER_QUARTZ, 16, 1, 10, 117, false, 14, false));
        KNOWN_FEATURES.put("minecraft:ore_quartz_deltas",
                new OreSpec(OreType.NETHER_QUARTZ, 32, 1, 10, 117, false, 14, false));

        // Overworld ores (MC 1.20.2 - 1.21.11)
        KNOWN_FEATURES.put("minecraft:ore_diamond",
                new OreSpec(OreType.DIAMOND, 7, 1, -144, 16, true, 4, false));
        KNOWN_FEATURES.put("minecraft:ore_diamond_medium",
                new OreSpec(OreType.DIAMOND, 2, 1, -64, -4, false, 8, false));
        KNOWN_FEATURES.put("minecraft:ore_diamond_large",
                new OreSpec(OreType.DIAMOND, 1, 9, -144, 16, true, 12, false));
        KNOWN_FEATURES.put("minecraft:ore_diamond_buried",
                new OreSpec(OreType.DIAMOND, 4, 1, -144, 16, true, 8, false));
        KNOWN_FEATURES.put("minecraft:ore_gold",
                new OreSpec(OreType.GOLD, 4, 1, -64, 32, true, 9, false));
        KNOWN_FEATURES.put("minecraft:ore_gold_lower",
                new OreSpec(OreType.GOLD, 1, 2, -64, -48, false, 9, false));
        KNOWN_FEATURES.put("minecraft:ore_gold_extra",
                new OreSpec(OreType.GOLD, 50, 1, 32, 256, false, 9, false));
        KNOWN_FEATURES.put("minecraft:ore_iron_upper",
                new OreSpec(OreType.IRON, 90, 1, 80, 384, true, 9, false));
        KNOWN_FEATURES.put("minecraft:ore_iron_middle",
                new OreSpec(OreType.IRON, 10, 1, -24, 56, true, 9, false));
        KNOWN_FEATURES.put("minecraft:ore_iron_small",
                new OreSpec(OreType.IRON, 10, 1, -64, 72, false, 4, false));
        KNOWN_FEATURES.put("minecraft:ore_emerald",
                new OreSpec(OreType.EMERALD, 100, 1, -16, 480, true, 3, false));
        KNOWN_FEATURES.put("minecraft:ore_lapis",
                new OreSpec(OreType.LAPIS, 2, 1, -32, 32, true, 7, false));
        KNOWN_FEATURES.put("minecraft:ore_lapis_buried",
                new OreSpec(OreType.LAPIS, 4, 1, -64, 64, false, 7, false));
        KNOWN_FEATURES.put("minecraft:ore_redstone",
                new OreSpec(OreType.REDSTONE, 4, 1, -64, 15, false, 8, false));
        KNOWN_FEATURES.put("minecraft:ore_redstone_lower",
                new OreSpec(OreType.REDSTONE, 8, 1, -96, -32, true, 8, false));
    }

    private SeedOreSimulator() {
    }

    /**
     * Parses a Minecraft seed string identically to vanilla: numeric 64-bit longs are
     * parsed directly; non-numeric strings fall back to {@link String#hashCode()}.
     */
    public static long parseSeed(String raw) {
        String trimmed = raw.trim();
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException ignored) {
            return trimmed.hashCode();
        }
    }

    /**
     * Predicts ore vein anchor/block positions in the given chunk for the specified
     * world seed, biome, dimension, and enabled ore types.
     */
    public static List<PredictedOre> simulateChunk(
            long worldSeed,
            int chunkX,
            int chunkZ,
            RegistryKey<Biome> biomeKey,
            boolean isNether,
            Set<OreType> enabledTypes
    ) {
        if (enabledTypes == null || enabledTypes.isEmpty()) {
            return Collections.emptyList();
        }
        List<PlacedOreSpec> placements = getPlacementsForBiome(biomeKey, isNether);
        if (placements.isEmpty()) {
            return Collections.emptyList();
        }

        List<PredictedOre> out = new ArrayList<>();
        ChunkRandom random = new ChunkRandom(new Xoroshiro128PlusPlusRandom(0L));
        long populationSeed = random.setPopulationSeed(worldSeed, chunkX << 4, chunkZ << 4);

        int minWorldY = isNether ? 1 : -63;
        int maxWorldY = isNether ? 126 : 319;

        for (PlacedOreSpec placed : placements) {
            OreSpec spec = placed.spec;
            if (!enabledTypes.contains(spec.type)) {
                continue;
            }
            random.setDecoratorSeed(populationSeed, placed.index, placed.step);

            if (spec.rarity > 1 && random.nextFloat() >= 1.0f / spec.rarity) {
                continue;
            }

            for (int c = 0; c < spec.count; c++) {
                int x = (chunkX << 4) + random.nextInt(16);
                int z = (chunkZ << 4) + random.nextInt(16);
                int y = spec.trapezoid
                        ? sampleTrapezoid(random, spec.minY, spec.maxY)
                        : sampleUniform(random, spec.minY, spec.maxY);

                if (y < minWorldY || y > maxWorldY) {
                    continue;
                }

                if (spec.scattered) {
                    // Vanilla ScatteredOreFeature (used by Ancient Debris Large & Small)
                    int count = random.nextInt(spec.veinSize + 1);
                    for (int i = 0; i < count; i++) {
                        int dx = getSpread(random, i);
                        int dy = getSpread(random, i);
                        int dz = getSpread(random, i);
                        int py = y + dy;
                        if (py >= minWorldY && py <= maxWorldY) {
                            out.add(new PredictedOre(new BlockPos(x + dx, py, z + dz), spec.type));
                        }
                    }
                } else {
                    // Standard OreFeature vein center
                    out.add(new PredictedOre(new BlockPos(x, y, z), spec.type));
                }
            }
        }
        return out;
    }

    private static int sampleUniform(ChunkRandom random, int minY, int maxY) {
        if (maxY <= minY) return minY;
        return random.nextInt(maxY - minY + 1) + minY;
    }

    private static int sampleTrapezoid(ChunkRandom random, int minY, int maxY) {
        if (maxY <= minY) return minY;
        int range = maxY - minY;
        int half = range / 2;
        int rem = range - half;
        return minY + random.nextInt(half + 1) + random.nextInt(rem + 1);
    }

    private static int getSpread(ChunkRandom random, int index) {
        int spread = Math.min(index, 7);
        return Math.round((random.nextFloat() - random.nextFloat()) * spread);
    }

    private static List<PlacedOreSpec> getPlacementsForBiome(RegistryKey<Biome> biomeKey, boolean isNether) {
        Map<RegistryKey<Biome>, List<PlacedOreSpec>> cache = getOrBuildBiomeCache();
        if (!cache.isEmpty()) {
            if (biomeKey != null) {
                List<PlacedOreSpec> exact = cache.get(biomeKey);
                if (exact != null && !exact.isEmpty()) {
                    return exact;
                }
            }
            RegistryKey<Biome> fallbackKey = isNether ? BiomeKeys.NETHER_WASTES : BiomeKeys.PLAINS;
            List<PlacedOreSpec> fallback = cache.get(fallbackKey);
            if (fallback != null && !fallback.isEmpty()) {
                return fallback;
            }
        }
        return isNether ? defaultNetherFallback() : defaultOverworldFallback();
    }

    private static Map<RegistryKey<Biome>, List<PlacedOreSpec>> getOrBuildBiomeCache() {
        Map<RegistryKey<Biome>, List<PlacedOreSpec>> local = biomeFeatureCache;
        if (local != null) {
            return local;
        }
        synchronized (SeedOreSimulator.class) {
            if (biomeFeatureCache != null) {
                return biomeFeatureCache;
            }
            Map<RegistryKey<Biome>, List<PlacedOreSpec>> built = new HashMap<>();
            try {
                RegistryWrapper.WrapperLookup lookup = BuiltinRegistries.createWrapperLookup();
                var biomeRegOpt = lookup.getOptional(RegistryKeys.BIOME);
                if (biomeRegOpt.isPresent()) {
                    biomeRegOpt.get().streamEntries().forEach(biomeEntry -> {
                        List<RegistryEntryList<PlacedFeature>> steps = biomeEntry.value().getGenerationSettings().getFeatures();
                        List<PlacedOreSpec> specs = new ArrayList<>();
                        for (int step = 0; step < steps.size(); step++) {
                            RegistryEntryList<PlacedFeature> list = steps.get(step);
                            for (int idx = 0; idx < list.size(); idx++) {
                                RegistryEntry<PlacedFeature> feat = list.get(idx);
                                Optional<RegistryKey<PlacedFeature>> keyOpt = feat.getKey();
                                if (keyOpt.isPresent()) {
                                    OreSpec spec = KNOWN_FEATURES.get(keyOpt.get().getValue().toString());
                                    if (spec != null) {
                                        specs.add(new PlacedOreSpec(spec, step, idx));
                                    }
                                }
                            }
                        }
                        if (!specs.isEmpty()) {
                            built.put(biomeEntry.registryKey(), specs);
                        }
                    });
                }
            } catch (Throwable t) {
                LOGGER.debug("BuiltinRegistries unavailable (e.g. headless test); using fallback ore tables: {}", t.getMessage());
            }
            biomeFeatureCache = built;
            return built;
        }
    }

    private static List<PlacedOreSpec> defaultNetherFallback() {
        int step = GenerationStep.Feature.UNDERGROUND_DECORATION.ordinal();
        return List.of(
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_gold_nether"), step, 13),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_quartz_nether"), step, 14),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_ancient_debris_large"), step, 15),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_debris_small"), step, 16)
        );
    }

    private static List<PlacedOreSpec> defaultOverworldFallback() {
        int step = GenerationStep.Feature.UNDERGROUND_ORES.ordinal();
        return List.of(
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_iron_upper"), step, 11),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_iron_middle"), step, 12),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_iron_small"), step, 13),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_gold"), step, 14),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_gold_lower"), step, 15),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_redstone"), step, 16),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_redstone_lower"), step, 17),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_diamond"), step, 18),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_diamond_medium"), step, 19),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_diamond_large"), step, 20),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_diamond_buried"), step, 21),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_lapis"), step, 22),
                new PlacedOreSpec(KNOWN_FEATURES.get("minecraft:ore_lapis_buried"), step, 23)
        );
    }

    public static Set<OreType> emptyOreSet() {
        return EnumSet.noneOf(OreType.class);
    }
}
