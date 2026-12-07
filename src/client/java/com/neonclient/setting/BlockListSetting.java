package com.neonclient.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Stores a set of block registry identifiers (e.g. {@code minecraft:diamond_ore})
 * for modules like Xray, Nuker, and Storage ESP.
 */
public class BlockListSetting extends Setting<Set<String>> {
    public BlockListSetting(String name, String description, String... defaultBlockIds) {
        super(name, description, normalizeIds(Arrays.asList(defaultBlockIds)));
    }

    private static Set<String> normalizeIds(Collection<String> raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw != null) {
            for (String id : raw) {
                String normalized = normalizeSingle(id);
                if (normalized != null) {
                    out.add(normalized);
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private static String normalizeSingle(String id) {
        if (id == null) {
            return null;
        }
        String trimmed = id.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.contains(":") ? trimmed : "minecraft:" + trimmed;
    }

    @Override
    protected Set<String> normalize(Set<String> candidate) {
        return normalizeIds(candidate);
    }

    public boolean contains(String blockId) {
        String norm = normalizeSingle(blockId);
        return norm != null && get().contains(norm);
    }

    public void add(String blockId) {
        String norm = normalizeSingle(blockId);
        if (norm == null || get().contains(norm)) {
            return;
        }
        Set<String> updated = new LinkedHashSet<>(get());
        updated.add(norm);
        set(updated);
    }

    public void remove(String blockId) {
        String norm = normalizeSingle(blockId);
        if (norm == null || !get().contains(norm)) {
            return;
        }
        Set<String> updated = new LinkedHashSet<>(get());
        updated.remove(norm);
        set(updated);
    }

    @Override
    public JsonElement toJson() {
        JsonArray array = new JsonArray();
        for (String id : get()) {
            array.add(id);
        }
        return array;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return;
        }
        Set<String> loaded = new LinkedHashSet<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
                loaded.add(item.getAsString());
            }
        }
        set(loaded);
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            set(Collections.emptySet());
            return true;
        }
        String[] parts = trimmed.split(",");
        set(normalizeIds(Arrays.asList(parts)));
        return true;
    }
}
