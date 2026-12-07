package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;

/**
 * Controls the F1/F3-aware in-game HUD overlay and persists draggable element positions.
 */
public class HudModule extends Module {
    public final BooleanSetting watermark = addSetting(
            new BooleanSetting("Watermark", "Show client title and active profile", true)
    );
    public final BooleanSetting arrayList = addSetting(
            new BooleanSetting("ArrayList", "Show enabled modules sorted by width", true)
    );
    public final BooleanSetting coordinates = addSetting(
            new BooleanSetting("Coordinates", "Show XYZ position", true)
    );
    public final BooleanSetting netherCoords = addSetting(
            new BooleanSetting("NetherCoords", "Show Overworld <-> Nether converted coordinates", true)
    );
    public final BooleanSetting fps = addSetting(
            new BooleanSetting("FPS", "Show frames per second", true)
    );
    public final BooleanSetting tpsAndPing = addSetting(
            new BooleanSetting("TpsPing", "Show estimated server TPS and ping", true)
    );
    public final ColorSetting accentColor = addSetting(
            new ColorSetting("AccentColor", "Primary HUD accent color", 0xFF00E5FF)
    );

    // Persisted HUD element anchor offsets (edited via HudEditorScreen)
    public final NumberSetting watermarkX = addSetting(
            new NumberSetting("WatermarkX", "Watermark X offset", 6.0, 0.0, 1920.0, 1.0)
    );
    public final NumberSetting watermarkY = addSetting(
            new NumberSetting("WatermarkY", "Watermark Y offset", 6.0, 0.0, 1080.0, 1.0)
    );
    public final NumberSetting coordsX = addSetting(
            new NumberSetting("CoordsX", "Coordinates X offset", 6.0, 0.0, 1920.0, 1.0)
    );
    public final NumberSetting coordsY = addSetting(
            new NumberSetting("CoordsY", "Coordinates Y offset", 24.0, 0.0, 1080.0, 1.0)
    );
    public final NumberSetting statsX = addSetting(
            new NumberSetting("StatsX", "Stats (FPS/TPS/Ping) X offset", 6.0, 0.0, 1920.0, 1.0)
    );
    public final NumberSetting statsY = addSetting(
            new NumberSetting("StatsY", "Stats (FPS/TPS/Ping) Y offset", 48.0, 0.0, 1080.0, 1.0)
    );

    public HudModule() {
        super("HUD", "Renders watermark, sorted ArrayList, coordinates, FPS, TPS, and ping", Category.RENDER);
        setDrawn(false);
        netherCoords.visibleWhen(coordinates::get);
        // Hide raw coordinate numbers in ClickGUI; use HUD Editor to drag them visually
        watermarkX.visibleWhen(() -> false);
        watermarkY.visibleWhen(() -> false);
        coordsX.visibleWhen(() -> false);
        coordsY.visibleWhen(() -> false);
        statsX.visibleWhen(() -> false);
        statsY.visibleWhen(() -> false);
    }
}
