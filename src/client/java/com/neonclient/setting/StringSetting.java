package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Free-text setting (edited by clicking its row in the ClickGUI and typing). */
public class StringSetting extends Setting<String> {
    private final int maxLength;

    public StringSetting(String name, String description, String defaultValue, int maxLength) {
        super(name, description, defaultValue == null ? "" : defaultValue);
        this.maxLength = Math.max(1, maxLength);
    }

    public int getMaxLength() {
        return maxLength;
    }

    @Override
    protected String normalize(String candidate) {
        if (candidate == null) {
            return "";
        }
        return candidate.length() > maxLength ? candidate.substring(0, maxLength) : candidate;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            set(element.getAsString());
        }
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        set(raw);
        return true;
    }
}
