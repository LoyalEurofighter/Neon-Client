package com.neonclient.setting;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Typed setting attached to a {@link com.neonclient.module.Module}.
 */
public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final T defaultValue;
    protected T value;
    private BooleanSupplier visibility = () -> true;
    private final List<Consumer<T>> changeListeners = new ArrayList<>();

    protected Setting(String name, String description, T defaultValue) {
        this.name = Objects.requireNonNull(name, "name");
        this.description = description == null ? "" : description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    public T get() {
        return value;
    }

    public void set(T newValue) {
        T normalized = normalize(newValue);
        if (Objects.equals(this.value, normalized)) {
            return;
        }
        this.value = normalized;
        for (Consumer<T> listener : changeListeners) {
            listener.accept(this.value);
        }
    }

    public void reset() {
        set(defaultValue);
    }

    protected T normalize(T candidate) {
        return candidate;
    }

    public Setting<T> visibleWhen(BooleanSupplier predicate) {
        this.visibility = Objects.requireNonNull(predicate, "predicate");
        return this;
    }

    public boolean isVisible() {
        return visibility.getAsBoolean();
    }

    public Setting<T> onChanged(Consumer<T> listener) {
        this.changeListeners.add(Objects.requireNonNull(listener, "listener"));
        return this;
    }

    public abstract JsonElement toJson();

    public abstract void fromJson(JsonElement element);

    /**
     * Parses a user-supplied CLI string (e.g. from {@code .set}) and updates the setting.
     *
     * @return true if parsing succeeded and the setting was updated.
     */
    public abstract boolean parseAndSet(String raw);
}
