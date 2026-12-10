package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.ui.clickgui.ClickGuiScreen;
import net.minecraft.client.MinecraftClient;

/**
 * Opens the Neon-Client Liquid Glass ClickGUI (open key is set in Options > Controls > Key Binds > Neon Client).
 */
public class ClickGuiModule extends Module {
    public ClickGuiModule() {
        super("ClickGUI", "Opens the interactive module and settings menu", Category.MISC);
        setDrawn(false);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null) {
            mc.setScreen(new ClickGuiScreen(mc.currentScreen));
        }
        // Screen-opening action; keep module state false so re-pressing opens cleanly.
        setEnabled(false);
    }
}
