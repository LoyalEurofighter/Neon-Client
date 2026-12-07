package com.neonclient.input;

import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.ui.clickgui.ClickGuiScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;

/**
 * Handles keyboard and mouse module binds with Toggle/Hold support and a strict
 * menu guard ({@code mc.currentScreen != null}) so typing in chat/menus never
 * toggles modules accidentally. {@code Right Shift} (or the configured ClickGUI bind)
 * can also open the module UI from the Title Screen for testing.
 */
public class KeybindManager {
    private final ModuleManager moduleManager;

    public KeybindManager(EventBus eventBus, ModuleManager moduleManager) {
        this.moduleManager = Objects.requireNonNull(moduleManager, "moduleManager");
        Objects.requireNonNull(eventBus, "eventBus").subscribe(this);
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (event.getKey() == GLFW.GLFW_KEY_UNKNOWN) {
            return;
        }
        if (event.getAction() == GLFW.GLFW_PRESS && tryToggleClickGuiOnTitleScreen(event.getKey())) {
            return;
        }
        handleInput(KeybindSetting.InputType.KEYBOARD, event.getKey(), event.getAction());
    }

    @EventHandler
    private void onMouseButton(MouseButtonEvent event) {
        handleInput(KeybindSetting.InputType.MOUSE, event.getButton(), event.getAction());
    }

    private boolean tryToggleClickGuiOnTitleScreen(int keyCode) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || !(mc.currentScreen instanceof TitleScreen)) {
            return false;
        }
        ClickGuiModule guiMod = moduleManager.get(ClickGuiModule.class);
        boolean matchesBind = guiMod != null
                && guiMod.getKeybind().isBound()
                && guiMod.getKeybind().inputType() == KeybindSetting.InputType.KEYBOARD
                && guiMod.getKeybind().code() == keyCode;
        if (matchesBind || keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            mc.setScreen(new ClickGuiScreen(mc.currentScreen));
            return true;
        }
        return false;
    }

    private void handleInput(KeybindSetting.InputType inputType, int code, int action) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        // Strict menu guard: never trigger module keybinds when any screen is open.
        if (mc.currentScreen != null) {
            return;
        }

        for (Module module : moduleManager.getAll()) {
            KeybindSetting.Keybind bind = module.getKeybind();
            if (!bind.isBound() || bind.inputType() != inputType || bind.code() != code) {
                continue;
            }
            if (bind.mode() == KeybindSetting.BindMode.TOGGLE) {
                if (action == GLFW.GLFW_PRESS) {
                    module.toggle();
                }
            } else if (bind.mode() == KeybindSetting.BindMode.HOLD) {
                if (action == GLFW.GLFW_PRESS) {
                    module.setEnabled(true);
                } else if (action == GLFW.GLFW_RELEASE) {
                    module.setEnabled(false);
                }
            }
        }
    }
}
