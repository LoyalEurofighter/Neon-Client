package com.neonclient.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-Java unit tests for {@link NonNbtCache} non-NBT fallbacks:
 * Shulker lore/key helpers, Spawner volume mob inference, Villager trade memory,
 * and Beehive bee/honey lore & observation tracking.
 */
class NonNbtCacheTest {
    @AfterEach
    void cleanup() {
        NonNbtCache.clearAll();
    }

    @Test
    void shulkerKeyAndLoreParserHandleStrippedNbt() {
        assertEquals("minecraft:purple_shulker_box|pvp kit",
                NonNbtCache.buildShulkerKey("minecraft:purple_shulker_box", "  PvP Kit "));

        List<String> parsed = NonNbtCache.parseShulkerLoreLines(List.of(
                "§7---",
                "§bDiamond x64",
                "§eTotem of Undying x3",
                "   "
        ));
        assertEquals(List.of("Diamond x64", "Totem of Undying x3"), parsed);
    }

    @Test
    void spawnerVolumeInferenceWorksWithoutNbt() {
        assertTrue(NonNbtCache.isWithinSpawnerVolume(100, 40, -20, 102.0, 41.0, -18.5));
        assertFalse(NonNbtCache.isWithinSpawnerVolume(100, 40, -20, 112.0, 40.0, -20.0));

        NonNbtCache.recordInferredSpawnerMob(42L, "Skeleton");
        assertEquals("Skeleton", NonNbtCache.getInferredSpawnerMob(42L));
    }

    @Test
    void villagerTradeMemoryFormatsAndPersists() {
        UUID id = UUID.randomUUID();
        String summary = NonNbtCache.formatTradeSummary(List.of("Mending (12 em)", "Unbreaking 3 (18 em)", "Bookshelf (9 em)"));
        assertEquals("Mending (12 em) | Unbreaking 3 (18 em)", summary);

        NonNbtCache.putVillagerTradeSummary(id, summary);
        assertEquals(summary, NonNbtCache.getVillagerTradeSummary(id));
    }

    @Test
    void beehiveTrackerAndLoreParserWorkWithoutBeesComponent() {
        assertEquals(-1, NonNbtCache.getObservedHiveBees(99L));
        NonNbtCache.adjustObservedHiveBees(99L, 2);
        assertEquals(2, NonNbtCache.getObservedHiveBees(99L));
        NonNbtCache.adjustObservedHiveBees(99L, 5);
        assertEquals(3, NonNbtCache.getObservedHiveBees(99L));

        assertEquals(2, NonNbtCache.parseBeesFromLore(List.of("§7Bees: 2/3", "§6Honey Level: 5")));
        assertEquals(5, NonNbtCache.parseHoneyFromLore(List.of("§7Bees: 2/3", "§6Honey Level: 5")));
    }
}
