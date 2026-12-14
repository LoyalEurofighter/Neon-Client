package com.neonclient.module.impl.client;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/**
 * Client section: settings for the Neon-Client UI itself.
 *
 * <p>{@code GuiSize} (1-10) resizes the whole ClickGUI (panels, text, toggles) live: drag the slider
 * and the menu grows or shrinks. The module's on/off switch does nothing, the settings are always read.
 */
public class ClientSettingsModule extends Module {
    private final NumberSetting guiScale = addSetting(
            new NumberSetting("GuiSize", "Size of the ClickGUI from 1 (smallest) to 10 (normal), drag to resize live", 10.0, 1.0, 10.0, 1.0)
    );
    private final NumberSetting backgroundDim = addSetting(
            new NumberSetting("BackgroundDim", "How dark the screen behind the ClickGUI is", 0.4, 0.0, 0.9, 0.05)
    );

    public ClientSettingsModule() {
        super("ClientSettings", "ClickGUI size and look", Category.CLIENT);
        setDrawn(false);
    }

    public float getScale() {
        // 1 -> 0.30x (smallest), 10 -> 1.00x (normal)
        return 0.30f + (guiScale.getFloat() - 1.0f) * (0.70f / 9.0f);
    }

    public float getBackgroundDim() {
        return backgroundDim.getFloat();
    }
}
