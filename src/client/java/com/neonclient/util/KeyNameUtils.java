package com.neonclient.util;

import com.neonclient.setting.KeybindSetting;
import org.lwjgl.glfw.GLFW;

/**
 * Human-readable formatting for GLFW key and mouse button bindings.
 */
public final class KeyNameUtils {
    private KeyNameUtils() {
    }

    public static String formatBind(KeybindSetting.Keybind bind) {
        if (bind == null || !bind.isBound()) {
            return "NONE";
        }
        if (bind.inputType() == KeybindSetting.InputType.MOUSE) {
            return switch (bind.code()) {
                case GLFW.GLFW_MOUSE_BUTTON_LEFT -> "LMB";
                case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> "RMB";
                case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> "MMB";
                default -> "MB" + (bind.code() + 1);
            };
        }
        int code = bind.code();
        if (code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z) {
            return String.valueOf((char) ('A' + (code - GLFW.GLFW_KEY_A)));
        }
        if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
            return String.valueOf((char) ('0' + (code - GLFW.GLFW_KEY_0)));
        }
        if (code >= GLFW.GLFW_KEY_F1 && code <= GLFW.GLFW_KEY_F25) {
            return "F" + (1 + (code - GLFW.GLFW_KEY_F1));
        }
        return switch (code) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_BACKSPACE -> "BKSP";
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> "`";
            default -> "KEY_" + code;
        };
    }
}
