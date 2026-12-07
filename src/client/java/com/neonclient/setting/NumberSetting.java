package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * Numeric setting with {@code min}, {@code max}, and {@code step} clamping.
 */
public class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double step;

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double step) {
        super(name, description, defaultValue);
        if (min > max) {
            throw new IllegalArgumentException("min (" + min + ") > max (" + max + ")");
        }
        if (step < 0) {
            throw new IllegalArgumentException("step must be >= 0");
        }
        this.min = min;
        this.max = max;
        this.step = step;
        this.value = normalize(defaultValue);
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public double getStep() {
        return step;
    }

    public int getInt() {
        return (int) Math.round(get());
    }

    public float getFloat() {
        return get().floatValue();
    }

    @Override
    protected Double normalize(Double candidate) {
        if (candidate == null || Double.isNaN(candidate) || Double.isInfinite(candidate)) {
            return getDefaultValue();
        }
        double clamped = Math.max(min, Math.min(max, candidate));
        if (step > 0.0) {
            double steps = Math.round((clamped - min) / step);
            clamped = min + steps * step;
            // Mitigate floating-point drift (e.g. 0.30000000000000004)
            clamped = Math.round(clamped * 1_000_000.0) / 1_000_000.0;
            clamped = Math.max(min, Math.min(max, clamped));
        }
        return clamped;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(get());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            set(element.getAsDouble());
        }
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        try {
            set(Double.parseDouble(raw.trim()));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
