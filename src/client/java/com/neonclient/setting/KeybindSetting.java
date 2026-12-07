package com.neonclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Keybind setting supporting both GLFW keyboard keys and mouse buttons, plus Toggle vs Hold modes.
 */
public class KeybindSetting extends Setting<KeybindSetting.Keybind> {
    public static final int UNBOUND = -1;

    public enum InputType {
        KEYBOARD,
        MOUSE
    }

    public enum BindMode {
        TOGGLE,
        HOLD
    }

    public record Keybind(int code, InputType inputType, BindMode mode) {
        public static final Keybind NONE = new Keybind(UNBOUND, InputType.KEYBOARD, BindMode.TOGGLE);

        public boolean isBound() {
            return code != UNBOUND;
        }

        public static Keybind key(int glfwKey) {
            return new Keybind(glfwKey, InputType.KEYBOARD, BindMode.TOGGLE);
        }

        public static Keybind key(int glfwKey, BindMode mode) {
            return new Keybind(glfwKey, InputType.KEYBOARD, mode);
        }

        public static Keybind mouse(int glfwButton, BindMode mode) {
            return new Keybind(glfwButton, InputType.MOUSE, mode);
        }
    }

    public KeybindSetting(String name, String description, Keybind defaultValue) {
        super(name, description, defaultValue == null ? Keybind.NONE : defaultValue);
    }

    public KeybindSetting(String name, String description) {
        this(name, description, Keybind.NONE);
    }

    @Override
    protected Keybind normalize(Keybind candidate) {
        return candidate == null ? Keybind.NONE : candidate;
    }

    @Override
    public JsonElement toJson() {
        Keybind kb = get();
        JsonObject obj = new JsonObject();
        obj.addProperty("code", kb.code());
        obj.addProperty("inputType", kb.inputType().name());
        obj.addProperty("mode", kb.mode().name());
        return obj;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return;
        }
        JsonObject obj = element.getAsJsonObject();
        int code = obj.has("code") ? obj.get("code").getAsInt() : UNBOUND;
        InputType inputType = InputType.KEYBOARD;
        if (obj.has("inputType")) {
            try {
                inputType = InputType.valueOf(obj.get("inputType").getAsString());
            } catch (IllegalArgumentException ignored) {
            }
        }
        BindMode mode = BindMode.TOGGLE;
        if (obj.has("mode")) {
            try {
                mode = BindMode.valueOf(obj.get("mode").getAsString());
            } catch (IllegalArgumentException ignored) {
            }
        }
        set(new Keybind(code, inputType, mode));
    }

    @Override
    public boolean parseAndSet(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim().toLowerCase();
        if (trimmed.equals("none") || trimmed.equals("unbound")) {
            set(Keybind.NONE);
            return true;
        }
        try {
            int code = Integer.parseInt(trimmed);
            set(new Keybind(code, InputType.KEYBOARD, get().mode()));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
