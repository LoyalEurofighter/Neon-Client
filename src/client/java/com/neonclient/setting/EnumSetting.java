package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Objects;

public class EnumSetting<E extends Enum<E>> extends Setting<E> {
    private final Class<E> enumClass;
    private final E[] constants;

    public EnumSetting(String name, String description, E defaultValue) {
        super(name, description, Objects.requireNonNull(defaultValue, "defaultValue"));
        this.enumClass = defaultValue.getDeclaringClass();
        this.constants = enumClass.getEnumConstants();
    }

    public E[] getValues() {
        return constants.clone();
    }

    public void cycle() {
        int next = (get().ordinal() + 1) % constants.length;
        set(constants[next]);
    }

    @Override
    protected E normalize(E candidate) {
        return candidate == null ? getDefaultValue() : candidate;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get().name());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            parseAndSet(element.getAsString());
        }
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        for (E constant : constants) {
            if (constant.name().equalsIgnoreCase(trimmed)) {
                set(constant);
                return true;
            }
        }
        return false;
    }
}
