package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, String description, boolean defaultValue) {
        super(name, description, defaultValue);
    }

    @Override
    protected Boolean normalize(Boolean candidate) {
        return candidate != null && candidate;
    }

    public void toggle() {
        set(!get());
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            set(element.getAsBoolean());
        }
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        String lower = raw.trim().toLowerCase();
        if (lower.equals("true") || lower.equals("on") || lower.equals("1")) {
            set(true);
            return true;
        }
        if (lower.equals("false") || lower.equals("off") || lower.equals("0")) {
            set(false);
            return true;
        }
        return false;
    }
}
