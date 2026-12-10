package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** A set of block ids where every selected block has its own ARGB color. Edited with the storage picker screen. */
public class BlockColorSetting extends Setting<Map<String, Integer>> {
    public BlockColorSetting(String name, String description, Map<String, Integer> defaults) {
        super(name, description, normalizeMap(defaults));
    }

    private static String normalizeId(String id) {
        if (id == null) {
            return null;
        }
        String t = id.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) {
            return null;
        }
        return t.contains(":") ? t : "minecraft:" + t;
    }

    private static Map<String, Integer> normalizeMap(Map<String, Integer> raw) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (raw != null) {
            for (Map.Entry<String, Integer> e : raw.entrySet()) {
                String id = normalizeId(e.getKey());
                if (id != null && e.getValue() != null) {
                    out.put(id, 0xFF000000 | e.getValue());
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    @Override
    protected Map<String, Integer> normalize(Map<String, Integer> candidate) {
        return normalizeMap(candidate);
    }

    public boolean contains(String blockId) {
        return get().containsKey(blockId);
    }

    public int colorOf(String blockId, int fallback) {
        Integer c = get().get(blockId);
        return c == null ? fallback : c;
    }

    @Override
    public JsonElement toJson() {
        JsonObject obj = new JsonObject();
        for (Map.Entry<String, Integer> e : get().entrySet()) {
            obj.addProperty(e.getKey(), String.format("#%06X", e.getValue() & 0xFFFFFF));
        }
        return obj;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return;
        }
        Map<String, Integer> loaded = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
            try {
                String hex = e.getValue().getAsString().replace("#", "");
                loaded.put(e.getKey(), (int) Long.parseLong(hex, 16));
            } catch (RuntimeException ignored) {
                // skip a broken entry
            }
        }
        set(loaded);
    }

    @Override
    public boolean parseAndSet(String raw) {
        return false; // edited only through the picker
    }
}
