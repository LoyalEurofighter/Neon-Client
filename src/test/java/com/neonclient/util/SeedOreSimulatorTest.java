package com.neonclient.util;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeedOreSimulatorTest {

    @Test
    void parsesNumericAndTextSeedsLikeVanilla() {
        assertEquals(123456789012345L, SeedOreSimulator.parseSeed("123456789012345"));
        assertEquals(-42L, SeedOreSimulator.parseSeed(" -42 "));
        assertEquals("neon".hashCode(), SeedOreSimulator.parseSeed("neon"));
    }

    @Test
    void predictsDeterministicAncientDebrisAndDiamonds() {
        long seed = 424242424242L;
        EnumSet<SeedOreSimulator.OreType> netherOres = EnumSet.of(SeedOreSimulator.OreType.ANCIENT_DEBRIS);
        List<SeedOreSimulator.PredictedOre> run1 =
                SeedOreSimulator.simulateChunk(seed, 0, 0, null, true, netherOres);
        List<SeedOreSimulator.PredictedOre> run2 =
                SeedOreSimulator.simulateChunk(seed, 0, 0, null, true, netherOres);

        assertEquals(run1, run2);
        // Across a 5x5 Nether chunk area, Ancient Debris should always be predicted deterministically
        int totalDebris = 0;
        for (int cx = -2; cx <= 2; cx++) {
            for (int cz = -2; cz <= 2; cz++) {
                List<SeedOreSimulator.PredictedOre> ores =
                        SeedOreSimulator.simulateChunk(seed, cx, cz, null, true, netherOres);
                totalDebris += ores.size();
                for (SeedOreSimulator.PredictedOre ore : ores) {
                    assertEquals(SeedOreSimulator.OreType.ANCIENT_DEBRIS, ore.type());
                    assertTrue(ore.pos().getY() >= 1 && ore.pos().getY() <= 126);
                }
            }
        }
        assertTrue(totalDebris > 0, "Expected predicted Ancient Debris veins across 25 Nether chunks");

        EnumSet<SeedOreSimulator.OreType> overworldOres = EnumSet.of(SeedOreSimulator.OreType.DIAMOND);
        List<SeedOreSimulator.PredictedOre> diamonds =
                SeedOreSimulator.simulateChunk(seed, 3, -4, null, false, overworldOres);
        assertFalse(diamonds.isEmpty(), "Expected predicted Diamond veins in Overworld chunk");
        assertEquals(diamonds, SeedOreSimulator.simulateChunk(seed, 3, -4, null, false, overworldOres));
    }
}
