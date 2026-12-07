package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * ARGB color setting supporting {@code #RRGGBB} and {@code #AARRGGBB} hex strings.
 */
public class ColorSetting extends Setting<Integer> {
    public ColorSetting(String name, String description, int defaultArgb) {
        super(name, description, defaultArgb);
    }

    public int getAlpha() {
        return (get() >>> 24) & 0xFF;
    }

    public int getRed() {
        return (get() >>> 16) & 0xFF;
    }

    public int getGreen() {
        return (get() >>> 8) & 0xFF;
    }

    public int getBlue() {
        return get() & 0xFF;
    }

    public String toHexString() {
        return String.format("#%08X", get());
    }

    @Override
    protected Integer normalize(Integer candidate) {
        return candidate == null ? getDefaultValue() : candidate;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(toHexString());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return;
        }
        if (element.getAsJsonPrimitive().isNumber()) {
            set(element.getAsInt());
        } else if (element.getAsJsonPrimitive().isString()) {
            parseAndSet(element.getAsString());
        }
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        String hex = raw.trim();
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        } else if (hex.startsWith("0x") || hex.startsWith("0X")) {
            hex = hex.substring(2);
        }
        try {
            if (hex.length() == 6) {
                int rgb = Integer.parseUnsignedInt(hex, 16);
                set(0xFF000000 | rgb);
                return true;
            }
            if (hex.length() == 8) {
                int argb = Integer.parseUnsignedInt(hex, 16);
                set(argb);
                return true;
            }
        } catch (NumberFormatException ignored) {
            return false;
        }
        return false;
    }
}
