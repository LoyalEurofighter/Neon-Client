package com.neonclient.waypoint;

import com.google.gson.JsonObject;

import java.util.Objects;

/**
 * Named 3D waypoint persisted per-server/world via {@link com.neonclient.config.WorldDataStore}.
 */
public record Waypoint(
        String name,
        int x,
        int y,
        int z,
        String dimension,
        int color,
        boolean deathMarker
) {
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String NETHER = "minecraft:the_nether";
    public static final String END = "minecraft:the_end";

    public Waypoint {
        name = Objects.requireNonNull(name, "name").trim();
        dimension = (dimension == null || dimension.isBlank()) ? OVERWORLD : dimension;
    }

    /**
     * Converts this waypoint's X/Z into {@code currentDimension} (Overworld <-> Nether 8x scaling),
     * or returns {@code null} if it belongs to an incompatible dimension (e.g. The End).
     */
    public double[] resolveInDimension(String currentDimension) {
        if (currentDimension == null || currentDimension.equals(dimension)) {
            return new double[]{x + 0.5, y, z + 0.5};
        }
        if (OVERWORLD.equals(dimension) && NETHER.equals(currentDimension)) {
            return new double[]{x / 8.0 + 0.5, y, z / 8.0 + 0.5};
        }
        if (NETHER.equals(dimension) && OVERWORLD.equals(currentDimension)) {
            return new double[]{x * 8.0 + 0.5, y, z * 8.0 + 0.5};
        }
        return null;
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("name", name);
        obj.addProperty("x", x);
        obj.addProperty("y", y);
        obj.addProperty("z", z);
        obj.addProperty("dimension", dimension);
        obj.addProperty("color", color);
        obj.addProperty("deathMarker", deathMarker);
        return obj;
    }

    public static Waypoint fromJson(JsonObject obj) {
        if (obj == null || !obj.has("name")) {
            return null;
        }
        String name = obj.get("name").getAsString();
        int x = obj.has("x") ? obj.get("x").getAsInt() : 0;
        int y = obj.has("y") ? obj.get("y").getAsInt() : 64;
        int z = obj.has("z") ? obj.get("z").getAsInt() : 0;
        String dim = obj.has("dimension") ? obj.get("dimension").getAsString() : OVERWORLD;
        int color = obj.has("color") ? obj.get("color").getAsInt() : 0xFF00E5FF;
        boolean death = obj.has("deathMarker") && obj.get("deathMarker").getAsBoolean();
        return new Waypoint(name, x, y, z, dim, color, death);
    }
}
