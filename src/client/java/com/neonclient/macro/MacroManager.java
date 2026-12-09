package com.neonclient.macro;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.neonclient.NeonClient;
import com.neonclient.command.CommandManager;
import com.neonclient.setting.KeybindSetting;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Manages user-defined keybind macros that execute client commands ({@code .command}),
 * server commands ({@code /command}), or chat messages. Multiple actions can be chained
 * with {@code ;} (e.g. {@code .storage refresh; /home}).
 */
public class MacroManager {
    private final List<Macro> macros = new CopyOnWriteArrayList<>();

    public List<Macro> getMacros() {
        return Collections.unmodifiableList(macros);
    }

    public boolean add(String name, KeybindSetting.Keybind keybind, String command) {
        if (name == null || name.isBlank() || command == null || command.isBlank()) {
            return false;
        }
        String trimmedName = name.trim();
        remove(trimmedName);
        macros.add(new Macro(
                trimmedName,
                keybind == null ? KeybindSetting.Keybind.NONE : keybind,
                command.trim()
        ));
        return true;
    }

    public boolean remove(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String target = name.trim().toLowerCase(Locale.ROOT);
        return macros.removeIf(m -> m.name().toLowerCase(Locale.ROOT).equals(target));
    }

    public Macro getByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String target = name.trim().toLowerCase(Locale.ROOT);
        for (Macro macro : macros) {
            if (macro.name().toLowerCase(Locale.ROOT).equals(target)) {
                return macro;
            }
        }
        return null;
    }

    public boolean updateKeybind(String name, KeybindSetting.Keybind newKeybind) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String target = name.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < macros.size(); i++) {
            Macro current = macros.get(i);
            if (current.name().toLowerCase(Locale.ROOT).equals(target)) {
                macros.set(i, new Macro(
                        current.name(),
                        newKeybind == null ? KeybindSetting.Keybind.NONE : newKeybind,
                        current.command()
                ));
                return true;
            }
        }
        return false;
    }

    public void setMacros(List<Macro> loaded) {
        macros.clear();
        if (loaded != null) {
            macros.addAll(loaded);
        }
    }

    public void clear() {
        macros.clear();
    }

    /**
     * Triggers all macros bound to the given input type and key/mouse code.
     *
     * @return number of macros executed.
     */
    public int onInput(KeybindSetting.InputType inputType, int code) {
        if (code == KeybindSetting.UNBOUND) {
            return 0;
        }
        int executed = 0;
        for (Macro macro : macros) {
            KeybindSetting.Keybind bind = macro.keybind();
            if (bind != null && bind.isBound() && bind.inputType() == inputType && bind.code() == code) {
                execute(macro);
                executed++;
            }
        }
        return executed;
    }

    /**
     * Executes a single macro's command string (supports {@code ;}-separated chained actions).
     */
    public void execute(Macro macro) {
        if (macro == null || macro.command() == null || macro.command().isBlank()) {
            return;
        }
        NeonClient neon = NeonClient.getInstance();
        CommandManager cmdMgr = neon != null ? neon.getCommandManager() : null;
        MinecraftClient mc = MinecraftClient.getInstance();

        String[] actions = macro.command().split(";");
        for (String raw : actions) {
            String action = raw.trim();
            if (action.isEmpty()) {
                continue;
            }
            if (action.startsWith(CommandManager.PREFIX)) {
                if (cmdMgr != null) {
                    cmdMgr.handleChatMessage(action);
                }
            } else if (action.startsWith("/")) {
                if (mc != null && mc.getNetworkHandler() != null && action.length() > 1) {
                    mc.getNetworkHandler().sendChatCommand(action.substring(1));
                }
            } else {
                if (mc != null && mc.getNetworkHandler() != null) {
                    mc.getNetworkHandler().sendChatMessage(action);
                }
            }
        }
    }

    public JsonArray toJson() {
        JsonArray arr = new JsonArray();
        for (Macro macro : macros) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", macro.name());
            obj.addProperty("command", macro.command());

            KeybindSetting.Keybind kb = macro.keybind();
            JsonObject kbObj = new JsonObject();
            kbObj.addProperty("code", kb.code());
            kbObj.addProperty("inputType", kb.inputType().name());
            kbObj.addProperty("mode", kb.mode().name());
            obj.add("keybind", kbObj);

            arr.add(obj);
        }
        return arr;
    }

    public void fromJson(JsonArray arr) {
        List<Macro> loaded = new ArrayList<>();
        if (arr != null) {
            for (JsonElement elem : arr) {
                if (!elem.isJsonObject()) continue;
                JsonObject obj = elem.getAsJsonObject();
                if (!obj.has("name") || !obj.has("command")) continue;
                String name = obj.get("name").getAsString();
                String command = obj.get("command").getAsString();
                KeybindSetting.Keybind kb = KeybindSetting.Keybind.NONE;
                if (obj.has("keybind") && obj.get("keybind").isJsonObject()) {
                    JsonObject kbObj = obj.getAsJsonObject("keybind");
                    int code = kbObj.has("code") ? kbObj.get("code").getAsInt() : KeybindSetting.UNBOUND;
                    KeybindSetting.InputType type = KeybindSetting.InputType.KEYBOARD;
                    if (kbObj.has("inputType")) {
                        try {
                            type = KeybindSetting.InputType.valueOf(kbObj.get("inputType").getAsString());
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                    KeybindSetting.BindMode mode = KeybindSetting.BindMode.TOGGLE;
                    if (kbObj.has("mode")) {
                        try {
                            mode = KeybindSetting.BindMode.valueOf(kbObj.get("mode").getAsString());
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                    kb = new KeybindSetting.Keybind(code, type, mode);
                }
                if (!name.isBlank() && !command.isBlank()) {
                    loaded.add(new Macro(name, kb, command));
                }
            }
        }
        setMacros(loaded);
    }

    public record Macro(String name, KeybindSetting.Keybind keybind, String command) {
    }
}
