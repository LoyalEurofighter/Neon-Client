package com.neonclient.input;

import com.neonclient.NeonClient;
import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.ui.clickgui.ClickGuiScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;

/**
 * Handles keyboard and mouse module binds with Toggle/Hold support, user macros,
 * and a strict menu guard ({@code mc.currentScreen != null}) so typing in chat/menus
 * never triggers binds accidentally. The vanilla "Open ClickGUI" key (default Right Shift,
 * rebindable in Options > Controls) opens {@link ClickGuiScreen} both in-game and on the Title Screen and cancels
 * the opening keypress so the newly opened screen never immediately self-closes.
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
        if (event.getAction() == GLFW.GLFW_PRESS && tryOpenClickGui(InputUtil.Type.KEYSYM, event.getKey())) {
            // Cancel the GLFW key event so Keyboard.onKey doesn't immediately forward
            // the same Right Shift press into ClickGuiScreen.keyPressed and close it!
            event.cancel();
            return;
        }
        handleInput(KeybindSetting.InputType.KEYBOARD, event.getKey(), event.getAction());
    }

    @EventHandler
    private void onMouseButton(MouseButtonEvent event) {
        if (event.getAction() == GLFW.GLFW_PRESS && event.getButton() > 1
                && tryOpenClickGui(InputUtil.Type.MOUSE, event.getButton())) {
            event.cancel();
            return;
        }
        handleInput(KeybindSetting.InputType.MOUSE, event.getButton(), event.getAction());
    }

    private boolean tryOpenClickGui(InputUtil.Type type, int code) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) {
            return false;
        }
        boolean canOpenHere = (mc.currentScreen == null && mc.player != null && mc.world != null)
                || (mc.currentScreen instanceof TitleScreen);
        if (!canOpenHere) {
            return false;
        }
        // The only open key is the vanilla "Open ClickGUI" binding (Options > Controls > Key Binds).
        if (NeonClient.isOpenGuiKey(type, code)) {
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
        // Strict menu guard: never trigger module keybinds or macros when any screen is open.
        if (mc.currentScreen != null) {
            return;
        }

        for (Module module : moduleManager.getAll()) {
            if (module instanceof ClickGuiModule) {
                continue;
            }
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

        if (action == GLFW.GLFW_PRESS) {
            NeonClient neon = NeonClient.getInstance();
            if (neon != null) {
                MacroManager macroManager = neon.getMacroManager();
                if (macroManager != null) {
                    macroManager.onInput(inputType, code);
                }
            }
        }
    }
}
