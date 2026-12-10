package com.neonclient.module.impl.client;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/**
 * Client section: settings for the Neon-Client UI itself.
 *
 * <p>{@code GuiScale} resizes the whole ClickGUI (panels, text, toggles) live: drag the slider
 * and the menu grows or shrinks. The module's on/off switch does nothing, the settings are always read.
 */
public class ClientSettingsModule extends Module {
    private final NumberSetting guiScale = addSetting(
            new NumberSetting("GuiScale", "Size of the ClickGUI (1.0 = normal, drag to resize live)", 1.0, 0.6, 2.0, 0.05)
    );
    private final NumberSetting backgroundDim = addSetting(
            new NumberSetting("BackgroundDim", "How dark the screen behind the ClickGUI is", 0.4, 0.0, 0.9, 0.05)
    );

    public ClientSettingsModule() {
        super("ClientSettings", "ClickGUI size and look", Category.CLIENT);
        setDrawn(false);
    }

    public float getScale() {
        return guiScale.getFloat();
    }

    public float getBackgroundDim() {
        return backgroundDim.getFloat();
    }
}
