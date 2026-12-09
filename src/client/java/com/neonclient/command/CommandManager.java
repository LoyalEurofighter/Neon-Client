package com.neonclient.command;

import com.neonclient.config.ConfigManager;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.Setting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Prefix-based client command processor ({@code .help}, {@code .toggle}, {@code .bind},
 * {@code .set}, {@code .config}, {@code .friend}, {@code .say}, {@code .panic}).
 */
public class CommandManager {
    public static final String PREFIX = ".";

    private final ModuleManager moduleManager;
    private final ConfigManager configManager;
    private final FriendManager friendManager;

    public CommandManager(ModuleManager moduleManager, ConfigManager configManager, FriendManager friendManager) {
        this.moduleManager = Objects.requireNonNull(moduleManager, "moduleManager");
        this.configManager = Objects.requireNonNull(configManager, "configManager");
        this.friendManager = Objects.requireNonNull(friendManager, "friendManager");
    }

    /**
     * Attempts to execute a raw outgoing chat message if it starts with {@link #PREFIX}.
     *
     * @return {@code true} if the message was intercepted as a client command (do not send to server).
     */
    public boolean handleChatMessage(String rawMessage) {
        if (rawMessage == null || !rawMessage.startsWith(PREFIX)) {
            return false;
        }
        String body = rawMessage.substring(PREFIX.length()).trim();
        if (body.isEmpty()) {
            return false;
        }

        String[] parts = body.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        String[] args = Arrays.copyOfRange(parts, 1, parts.length);

        switch (cmd) {
            case "help" -> handleHelp();
            case "toggle", "t" -> handleToggle(args);
            case "bind" -> handleBind(args);
            case "set" -> handleSet(args);
            case "config", "profile" -> handleConfig(args);
            case "friend" -> handleFriend(args);
            case "panic" -> handlePanic();
            case "hud" -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null) {
                    mc.execute(() -> mc.setScreen(new com.neonclient.ui.hud.HudEditorScreen(null)));
                }
            }
            case "gui", "clickgui" -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null) {
                    mc.execute(() -> mc.setScreen(new com.neonclient.ui.clickgui.ClickGuiScreen(null)));
                }
            }
            case "storage" -> handleStorage(args);
            case "say" -> {
                if (args.length == 0) {
                    ChatUtils.warn("Usage: .say <message>");
                } else {
                    String literal = body.substring(cmd.length()).trim();
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc != null && mc.getNetworkHandler() != null) {
                        mc.getNetworkHandler().sendChatMessage(literal);
                    }
                }
            }
            default -> ChatUtils.error("Unknown command '." + cmd + "'. Run .help for commands.");
        }
        return true;
    }

    private void handleStorage(String[] args) {
        com.neonclient.module.impl.render.StorageEspModule esp =
                moduleManager.get(com.neonclient.module.impl.render.StorageEspModule.class);
        if (esp == null) return;
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "refresh";
        if (sub.equals("clear")) {
            esp.clearAll();
        } else {
            esp.manualRefresh();
        }
    }

    private void handleHelp() {
        ChatUtils.info("Commands: .help, .gui, .hud, .storage <refresh|clear>, .toggle <module>, .bind <module> <key|none>, "
                + ".set <module> <setting> <value>, .config <save|load|list|delete> [name], "
                + ".friend <add|remove|list> [name], .say <msg>, .panic");
    }

    private void handleToggle(String[] args) {
        if (args.length < 1) {
            ChatUtils.warn("Usage: .toggle <module>");
            return;
        }
        Module module = moduleManager.getByName(args[0]);
        if (module == null) {
            ChatUtils.error("Module not found: " + args[0]);
            return;
        }
        module.toggle();
        configManager.scheduleSave();
        ChatUtils.info(module.getName() + " is now " + (module.isEnabled() ? "ON" : "OFF"));
    }

    private void handleBind(String[] args) {
        if (args.length < 2) {
            ChatUtils.warn("Usage: .bind <module> <key|none>");
            return;
        }
        Module module = moduleManager.getByName(args[0]);
        if (module == null) {
            ChatUtils.error("Module not found: " + args[0]);
            return;
        }
        String keyToken = args[1].trim().toUpperCase(Locale.ROOT);
        if (keyToken.equals("NONE") || keyToken.equals("UNBOUND")) {
            module.setKeybind(KeybindSetting.Keybind.NONE);
            configManager.scheduleSave();
            ChatUtils.info("Unbound " + module.getName());
            return;
        }

        int keyCode = resolveKeyCode(keyToken);
        if (keyCode == GLFW.GLFW_KEY_UNKNOWN) {
            ChatUtils.error("Unknown key: " + args[1]);
            return;
        }
        module.setKeybind(KeybindSetting.Keybind.key(keyCode, module.getKeybind().mode()));
        configManager.scheduleSave();
        ChatUtils.success("Bound " + module.getName() + " to " + keyToken);
    }

    private void handleSet(String[] args) {
        if (args.length < 3) {
            ChatUtils.warn("Usage: .set <module> <setting> <value>");
            return;
        }
        Module module = moduleManager.getByName(args[0]);
        if (module == null) {
            ChatUtils.error("Module not found: " + args[0]);
            return;
        }
        Setting<?> setting = module.getSetting(args[1]);
        if (setting == null) {
            ChatUtils.error("Setting not found on " + module.getName() + ": " + args[1]);
            return;
        }
        String valueStr = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        if (setting.parseAndSet(valueStr)) {
            configManager.scheduleSave();
            ChatUtils.success(module.getName() + "." + setting.getName() + " = " + setting.get());
        } else {
            ChatUtils.error("Invalid value '" + valueStr + "' for " + setting.getName());
        }
    }

    private void handleConfig(String[] args) {
        if (args.length < 1) {
            ChatUtils.warn("Usage: .config <save|load|list|delete> [name]");
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "save" -> {
                String name = args.length >= 2 ? args[1] : configManager.getActiveProfile();
                if (configManager.saveProfile(name)) {
                    ChatUtils.success("Saved profile '" + configManager.getActiveProfile() + "'");
                } else {
                    ChatUtils.error("Failed to save profile '" + name + "'");
                }
            }
            case "load" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .config load <name>");
                    return;
                }
                if (configManager.loadProfile(args[1])) {
                    ChatUtils.success("Loaded profile '" + configManager.getActiveProfile() + "'");
                } else {
                    ChatUtils.error("Profile not found or unreadable: " + args[1]);
                }
            }
            case "list" -> {
                List<String> profiles = configManager.listProfiles();
                ChatUtils.info("Profiles (active: " + configManager.getActiveProfile() + "): "
                        + (profiles.isEmpty() ? "(none)" : String.join(", ", profiles)));
            }
            case "delete" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .config delete <name>");
                    return;
                }
                if (configManager.deleteProfile(args[1])) {
                    ChatUtils.success("Deleted profile '" + args[1] + "'");
                } else {
                    ChatUtils.error("Could not delete profile '" + args[1] + "'");
                }
            }
            default -> ChatUtils.warn("Usage: .config <save|load|list|delete> [name]");
        }
    }

    private void handleFriend(String[] args) {
        if (args.length < 1) {
            ChatUtils.warn("Usage: .friend <add|remove|list> [name]");
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .friend add <name>");
                    return;
                }
                if (friendManager.add(args[1])) {
                    configManager.scheduleSave();
                    ChatUtils.success("Added friend: " + args[1]);
                } else {
                    ChatUtils.info(args[1] + " is already in your friends list.");
                }
            }
            case "remove", "del" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .friend remove <name>");
                    return;
                }
                if (friendManager.remove(args[1])) {
                    configManager.scheduleSave();
                    ChatUtils.success("Removed friend: " + args[1]);
                } else {
                    ChatUtils.warn(args[1] + " is not in your friends list.");
                }
            }
            case "list" -> {
                Set<String> friends = friendManager.getFriends();
                ChatUtils.info("Friends: " + (friends.isEmpty() ? "(none)" : String.join(", ", friends)));
            }
            default -> ChatUtils.warn("Usage: .friend <add|remove|list> [name]");
        }
    }

    private void handlePanic() {
        moduleManager.disableAll();
        configManager.scheduleSave();
        ChatUtils.warn("Panic triggered: all modules disabled.");
    }

    private static int resolveKeyCode(String token) {
        if (token.length() == 1) {
            char c = token.charAt(0);
            if (c >= 'A' && c <= 'Z') {
                return GLFW.GLFW_KEY_A + (c - 'A');
            }
            if (c >= '0' && c <= '9') {
                return GLFW.GLFW_KEY_0 + (c - '0');
            }
        }
        return switch (token) {
            case "RSHIFT" -> GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "LSHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "RCTRL" -> GLFW.GLFW_KEY_RIGHT_CONTROL;
            case "LCTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "TAB" -> GLFW.GLFW_KEY_TAB;
            case "SPACE" -> GLFW.GLFW_KEY_SPACE;
            case "ENTER" -> GLFW.GLFW_KEY_ENTER;
            default -> GLFW.GLFW_KEY_UNKNOWN;
        };
    }
}
