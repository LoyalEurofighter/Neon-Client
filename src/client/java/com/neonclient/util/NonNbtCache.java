package com.neonclient.util;

import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared client-side non-NBT observation cache for servers that strip or block
 * item {@code DataComponentTypes} (CONTAINER, BEES) or {@code BlockEntity} NBT (SpawnData).
 */
public final class NonNbtCache {
    private static final int MAX_ENTRIES = 512;
    private static final Pattern BEE_COUNT_PATTERN = Pattern.compile("(?i)(?:bees?\\s*[:=]?\\s*(\\d+)|(\\d+)\\s*bees?)");
    private static final Pattern HONEY_LEVEL_PATTERN = Pattern.compile("(?i)honey(?:\\s*level)?\\s*[:=]?\\s*(\\d+)");

    private static final Map<String, DefaultedList<ItemStack>> SHULKER_SNAPSHOTS = new ConcurrentHashMap<>();
    private static final Map<Long, String> INFERRED_SPAWNER_MOBS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> VILLAGER_TRADE_SUMMARIES = new ConcurrentHashMap<>();
    private static final Map<Long, Integer> OBSERVED_HIVE_BEES = new ConcurrentHashMap<>();

    private NonNbtCache() {}

    public static void clearAll() {
        SHULKER_SNAPSHOTS.clear();
        INFERRED_SPAWNER_MOBS.clear();
        VILLAGER_TRADE_SUMMARIES.clear();
        OBSERVED_HIVE_BEES.clear();
    }

    // ---- 1. Shulker Box Session Cache & Lore Fallback ----

    public static String buildShulkerKey(String blockId, String displayName) {
        String id = blockId == null ? "shulker_box" : blockId.trim().toLowerCase(Locale.ROOT);
        String name = displayName == null ? "" : displayName.trim().toLowerCase(Locale.ROOT);
        return id + "|" + name;
    }

    public static void putShulkerSnapshot(String key, DefaultedList<ItemStack> slots) {
        if (key == null || key.isBlank() || slots == null) return;
        if (SHULKER_SNAPSHOTS.size() >= MAX_ENTRIES) {
            SHULKER_SNAPSHOTS.clear();
        }
        DefaultedList<ItemStack> copy = DefaultedList.ofSize(slots.size(), ItemStack.EMPTY);
        for (int i = 0; i < slots.size(); i++) {
            ItemStack s = slots.get(i);
            copy.set(i, s == null || s.isEmpty() ? ItemStack.EMPTY : s.copy());
        }
        SHULKER_SNAPSHOTS.put(key, copy);
    }

    public static DefaultedList<ItemStack> getShulkerSnapshot(String key) {
        if (key == null || key.isBlank()) return null;
        return SHULKER_SNAPSHOTS.get(key);
    }

    /**
     * Parses non-empty lore lines (used by servers that strip CONTAINER NBT and render contents in lore).
     */
    public static List<String> parseShulkerLoreLines(List<String> rawLore) {
        List<String> out = new ArrayList<>();
        if (rawLore == null) return out;
        for (String line : rawLore) {
            if (line == null) continue;
            String cleaned = line.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
            if (cleaned.isEmpty()) continue;
            if (cleaned.startsWith("---") || cleaned.startsWith("===")) continue;
            out.add(cleaned);
            if (out.size() >= 8) break;
        }
        return out;
    }

    // ---- 2. Spawner Non-NBT Mob Inference ----

    public static void recordInferredSpawnerMob(long blockPosLong, String mobName) {
        if (mobName == null || mobName.isBlank()) return;
        if (INFERRED_SPAWNER_MOBS.size() >= MAX_ENTRIES) {
            INFERRED_SPAWNER_MOBS.clear();
        }
        INFERRED_SPAWNER_MOBS.put(blockPosLong, mobName);
    }

    public static String getInferredSpawnerMob(long blockPosLong) {
        return INFERRED_SPAWNER_MOBS.get(blockPosLong);
    }

    /**
     * Returns true if an entity spawned inside the vanilla 9x3x9 spawner volume around (sx, sy, sz).
     */
    public static boolean isWithinSpawnerVolume(int sx, int sy, int sz, double ex, double ey, double ez) {
        double dx = Math.abs(ex - (sx + 0.5));
        double dz = Math.abs(ez - (sz + 0.5));
        double dy = ey - sy;
        return dx <= 4.5 && dz <= 4.5 && dy >= -1.5 && dy <= 2.5;
    }

    // ---- 3. Villager Trade Memory Cache ----

    public static void putVillagerTradeSummary(UUID villagerUuid, String summary) {
        if (villagerUuid == null || summary == null || summary.isBlank()) return;
        if (VILLAGER_TRADE_SUMMARIES.size() >= MAX_ENTRIES) {
            VILLAGER_TRADE_SUMMARIES.clear();
        }
        VILLAGER_TRADE_SUMMARIES.put(villagerUuid, summary);
    }

    public static String getVillagerTradeSummary(UUID villagerUuid) {
        if (villagerUuid == null) return null;
        return VILLAGER_TRADE_SUMMARIES.get(villagerUuid);
    }

    public static String formatTradeSummary(List<String> offers) {
        if (offers == null || offers.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String offer : offers) {
            if (offer == null || offer.isBlank()) continue;
            if (count > 0) sb.append(" | ");
            sb.append(offer.trim());
            if (++count >= 2) break;
        }
        return sb.toString();
    }

    // ---- 4. Beehive Non-NBT Tracker & Lore Fallback ----

    public static void adjustObservedHiveBees(long blockPosLong, int delta) {
        if (OBSERVED_HIVE_BEES.size() >= MAX_ENTRIES) {
            OBSERVED_HIVE_BEES.clear();
        }
        OBSERVED_HIVE_BEES.compute(blockPosLong, (k, prev) -> {
            int base = prev == null ? 0 : prev;
            return Math.max(0, Math.min(3, base + delta));
        });
    }

    public static int getObservedHiveBees(long blockPosLong) {
        return OBSERVED_HIVE_BEES.getOrDefault(blockPosLong, -1);
    }

    public static int parseBeesFromLore(List<String> rawLore) {
        if (rawLore == null) return -1;
        for (String line : rawLore) {
            if (line == null) continue;
            String cleaned = line.replaceAll("§[0-9a-fk-orA-FK-OR]", "");
            Matcher m = BEE_COUNT_PATTERN.matcher(cleaned);
            if (m.find()) {
                String g = m.group(1) != null ? m.group(1) : m.group(2);
                try {
                    return Math.max(0, Math.min(3, Integer.parseInt(g)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    public static int parseHoneyFromLore(List<String> rawLore) {
        if (rawLore == null) return -1;
        for (String line : rawLore) {
            if (line == null) continue;
            String cleaned = line.replaceAll("§[0-9a-fk-orA-FK-OR]", "");
            Matcher m = HONEY_LEVEL_PATTERN.matcher(cleaned);
            if (m.find()) {
                try {
                    return Math.max(0, Math.min(5, Integer.parseInt(m.group(1))));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }
}
