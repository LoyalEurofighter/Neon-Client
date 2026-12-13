package com.neonclient.command;

import com.neonclient.config.ConfigManager;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ChatSuggestEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.Setting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.KeyNameUtils;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Prefix-based client command processor ({@code .help}, {@code .toggle}, {@code .bind},
 * {@code .set}, {@code .config}, {@code .friend}, {@code .macro}, {@code .storage}, {@code .say}, {@code .panic}).
 */
public class CommandManager {
    public static final String PREFIX = ".";

    private final ModuleManager moduleManager;
    private final ConfigManager configManager;
    private final FriendManager friendManager;
    private final MacroManager macroManager;

    public CommandManager(ModuleManager moduleManager, ConfigManager configManager, FriendManager friendManager) {
        this(moduleManager, configManager, friendManager, new MacroManager());
    }

    public CommandManager(ModuleManager moduleManager, ConfigManager configManager, FriendManager friendManager, MacroManager macroManager) {
        this.moduleManager = Objects.requireNonNull(moduleManager, "moduleManager");
        this.configManager = Objects.requireNonNull(configManager, "configManager");
        this.friendManager = Objects.requireNonNull(friendManager, "friendManager");
        this.macroManager = Objects.requireNonNull(macroManager, "macroManager");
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
            case "macro" -> handleMacro(args);
            case "panic" -> handlePanic();
            case "hud" -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null) {
                    mc.execute(() -> mc.setScreen(new com.neonclient.ui.hud.HudEditorScreen(null)));
                }
            }
            case "gui", "clickgui" -> {
                if (args.length > 0 && args[0].equalsIgnoreCase("reset")) {
                    com.neonclient.ui.clickgui.ClickGuiScreen.resetPanelLayout();
                    ChatUtils.info("Reset ClickGUI panel layout to defaults.");
                } else {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc != null) {
                        mc.execute(() -> mc.setScreen(new com.neonclient.ui.clickgui.ClickGuiScreen(null)));
                    }
                }
            }
            case "calc" -> handleCalc(args);
            case "ping" -> handlePing();
            case "tps" -> handleTps();
            case "storage" -> handleStorage(args);
            case "seed" -> handleSeed(args);
            case "waypoint", "wp" -> handleWaypoint(args);
            case "stash" -> handleStash(args);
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

    private void handleCalc(String[] args) {
        if (args.length == 0) {
            ChatUtils.warn("Usage: .calc <expr> | .calc nether <x> <z> | .calc overworld <x> <z>");
            return;
        }
        if ((args[0].equalsIgnoreCase("nether") || args[0].equalsIgnoreCase("n")) && args.length >= 3) {
            try {
                double x = Double.parseDouble(args[1]);
                double z = Double.parseDouble(args[2]);
                ChatUtils.info(String.format(Locale.ROOT, "Overworld (%.1f, %.1f) -> Nether (%.1f, %.1f)", x, z, x / 8.0, z / 8.0));
            } catch (NumberFormatException e) {
                ChatUtils.error("Invalid coordinates for .calc nether.");
            }
            return;
        }
        if ((args[0].equalsIgnoreCase("overworld") || args[0].equalsIgnoreCase("ow")) && args.length >= 3) {
            try {
                double x = Double.parseDouble(args[1]);
                double z = Double.parseDouble(args[2]);
                ChatUtils.info(String.format(Locale.ROOT, "Nether (%.1f, %.1f) -> Overworld (%.1f, %.1f)", x, z, x * 8.0, z * 8.0));
            } catch (NumberFormatException e) {
                ChatUtils.error("Invalid coordinates for .calc overworld.");
            }
            return;
        }
        String expr = String.join(" ", args);
        try {
            double result = evaluateCalcExpression(expr);
            if (Math.abs(result - Math.rint(result)) < 1e-9) {
                ChatUtils.info(expr + " = " + (long) Math.rint(result));
            } else {
                ChatUtils.info(String.format(Locale.ROOT, "%s = %.4f", expr, result));
            }
        } catch (IllegalArgumentException e) {
            ChatUtils.error("Calc error: " + e.getMessage());
        }
    }

    /** Safe pure-Java arithmetic parser supporting +, -, *, /, ^, parentheses, and unary minus. */
    public static double evaluateCalcExpression(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("Empty expression");
        }
        return new CalcParser(expression).parse();
    }

    private static final class CalcParser {
        private final String s;
        private int pos = 0;

        CalcParser(String s) { this.s = s; }

        double parse() {
            double v = parseExpr();
            skipSpaces();
            if (pos < s.length()) {
                throw new IllegalArgumentException("Unexpected character '" + s.charAt(pos) + "'");
            }
            return v;
        }

        private void skipSpaces() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        private double parseExpr() {
            double v = parseTerm();
            while (true) {
                skipSpaces();
                if (pos < s.length() && s.charAt(pos) == '+') { pos++; v += parseTerm(); }
                else if (pos < s.length() && s.charAt(pos) == '-') { pos++; v -= parseTerm(); }
                else break;
            }
            return v;
        }

        private double parseTerm() {
            double v = parsePower();
            while (true) {
                skipSpaces();
                if (pos < s.length() && s.charAt(pos) == '*') { pos++; v *= parsePower(); }
                else if (pos < s.length() && s.charAt(pos) == '/') {
                    pos++;
                    double d = parsePower();
                    if (d == 0.0) throw new IllegalArgumentException("Division by zero");
                    v /= d;
                } else break;
            }
            return v;
        }

        private double parsePower() {
            double v = parseFactor();
            skipSpaces();
            if (pos < s.length() && s.charAt(pos) == '^') {
                pos++;
                v = Math.pow(v, parsePower());
            }
            return v;
        }

        private double parseFactor() {
            skipSpaces();
            if (pos < s.length() && s.charAt(pos) == '+') { pos++; return parseFactor(); }
            if (pos < s.length() && s.charAt(pos) == '-') { pos++; return -parseFactor(); }
            if (pos < s.length() && s.charAt(pos) == '(') {
                pos++;
                double v = parseExpr();
                skipSpaces();
                if (pos >= s.length() || s.charAt(pos) != ')') {
                    throw new IllegalArgumentException("Missing closing parenthesis");
                }
                pos++;
                return v;
            }
            int start = pos;
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
            if (start == pos) throw new IllegalArgumentException("Expected number at position " + pos);
            return Double.parseDouble(s.substring(start, pos));
        }
    }

    private void handlePing() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.getNetworkHandler() == null) {
            ChatUtils.warn("Not connected to a world.");
            return;
        }
        var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        int ping = entry != null ? entry.getLatency() : 0;
        String brand = mc.getNetworkHandler().getBrand();
        ChatUtils.info("Ping: " + ping + " ms" + (brand != null && !brand.isBlank() ? " | Server: " + brand : ""));
    }

    private void handleTps() {
        com.neonclient.NeonClient neon = com.neonclient.NeonClient.getInstance();
        float tps = (neon != null && neon.getTpsTracker() != null) ? neon.getTpsTracker().getTps() : 20.0f;
        MinecraftClient mc = MinecraftClient.getInstance();
        String brand = (mc != null && mc.getNetworkHandler() != null && mc.getNetworkHandler().getBrand() != null)
                ? mc.getNetworkHandler().getBrand() : "Local";
        ChatUtils.info(String.format(Locale.ROOT, "Server TPS: %.2f | Brand: %s", tps, brand));
    }

    private void handleSeed(String[] args) {
        com.neonclient.module.impl.world.SeedMinerModule miner =
                moduleManager.get(com.neonclient.module.impl.world.SeedMinerModule.class);
        if (miner == null) return;
        if (args.length == 0) {
            Long current = miner.getWorldSeed();
            if (current == null) {
                ChatUtils.info("No seed set. Usage: .seed <number|text|rescan|clear>");
            } else {
                ChatUtils.info("Current SeedMiner seed: " + current + " (run .seed rescan to refresh)");
            }
            return;
        }
        String first = args[0].trim();
        if (first.equalsIgnoreCase("rescan") || first.equalsIgnoreCase("refresh")) {
            miner.rescan(true);
            return;
        }
        if (first.equalsIgnoreCase("clear") || first.equalsIgnoreCase("none")) {
            miner.setWorldSeed(null);
            configManager.scheduleSave();
            ChatUtils.info("Cleared SeedMiner seed.");
            return;
        }
        String rawSeed = String.join(" ", args);
        long parsed = com.neonclient.util.SeedOreSimulator.parseSeed(rawSeed);
        miner.setWorldSeed(parsed);
        configManager.scheduleSave();
        ChatUtils.success("SeedMiner seed set to " + parsed + (miner.isEnabled() ? " (scanning...)" : " (enable SeedMiner to view)"));
    }

    private void handleMacro(String[] args) {
        if (args.length < 1) {
            ChatUtils.warn("Usage: .macro <add|remove|list|run> ...");
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add" -> {
                if (args.length < 4) {
                    ChatUtils.warn("Usage: .macro add <name> <key|none> <command...>");
                    return;
                }
                String name = args[1];
                String keyToken = args[2].trim().toUpperCase(Locale.ROOT);
                KeybindSetting.Keybind bind;
                if (keyToken.equals("NONE") || keyToken.equals("UNBOUND")) {
                    bind = KeybindSetting.Keybind.NONE;
                } else {
                    int keyCode = resolveKeyCode(keyToken);
                    if (keyCode == GLFW.GLFW_KEY_UNKNOWN) {
                        ChatUtils.error("Unknown key: " + args[2]);
                        return;
                    }
                    bind = KeybindSetting.Keybind.key(keyCode);
                }
                String command = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                if (macroManager.add(name, bind, command)) {
                    configManager.scheduleSave();
                    ChatUtils.success("Macro '" + name + "' [" + KeyNameUtils.formatBind(bind) + "] -> " + command);
                } else {
                    ChatUtils.error("Could not add macro.");
                }
            }
            case "remove", "del" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .macro remove <name>");
                    return;
                }
                if (macroManager.remove(args[1])) {
                    configManager.scheduleSave();
                    ChatUtils.success("Removed macro: " + args[1]);
                } else {
                    ChatUtils.warn("Macro not found: " + args[1]);
                }
            }
            case "run" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .macro run <name>");
                    return;
                }
                MacroManager.Macro m = macroManager.getByName(args[1]);
                if (m == null) {
                    ChatUtils.error("Macro not found: " + args[1]);
                    return;
                }
                macroManager.execute(m);
            }
            case "list" -> {
                List<MacroManager.Macro> all = macroManager.getMacros();
                if (all.isEmpty()) {
                    ChatUtils.info("No macros configured. Use .macro add <name> <key> <command> or the MACROS button in ClickGUI.");
                } else {
                    StringBuilder sb = new StringBuilder("Macros (" + all.size() + "): ");
                    for (int i = 0; i < all.size(); i++) {
                        MacroManager.Macro m = all.get(i);
                        if (i > 0) sb.append(", ");
                        sb.append(m.name()).append(" [").append(KeyNameUtils.formatBind(m.keybind())).append("] -> ").append(m.command());
                    }
                    ChatUtils.info(sb.toString());
                }
            }
            default -> ChatUtils.warn("Usage: .macro <add|remove|list|run> ...");
        }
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
        ChatUtils.info("Commands: .help, .gui, .hud, .seed <value|rescan|clear>, .storage <refresh|clear>, "
                + ".macro <add|remove|list|run>, .toggle <module>, .bind <module> <key|none>, "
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

    private static final List<String> COMMAND_NAMES = List.of(
            "help", "toggle", "bind", "set", "config", "profile",
            "friend", "macro", "hud", "gui", "storage", "seed", "waypoint", "stash", "say", "panic"
    );

    private void handleWaypoint(String[] args) {
        MinecraftClient mc = MinecraftClient.getInstance();
        com.neonclient.NeonClient neon = com.neonclient.NeonClient.getInstance();
        com.neonclient.config.WorldScope scope = com.neonclient.config.WorldScope.current(mc);
        if (mc == null || mc.player == null || mc.world == null || neon == null || scope == null) {
            ChatUtils.error("Must be in a world to manage waypoints.");
            return;
        }
        com.neonclient.waypoint.WaypointManager mgr = neon.getWaypointManager();
        mgr.loadForWorld(scope.worldKey());
        if (args.length == 0 || "list".equalsIgnoreCase(args[0])) {
            List<com.neonclient.waypoint.Waypoint> all = mgr.getAll();
            if (all.isEmpty()) {
                ChatUtils.info("No waypoints saved for this world. Usage: .waypoint add <name> [x y z]");
                return;
            }
            for (com.neonclient.waypoint.Waypoint wp : all) {
                ChatUtils.info(wp.name() + " (" + wp.x() + ", " + wp.y() + ", " + wp.z() + ") [" + wp.dimension() + "]");
            }
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .waypoint add <name> [x y z]");
                    return;
                }
                String name = args[1];
                int x = mc.player.getBlockX();
                int y = mc.player.getBlockY();
                int z = mc.player.getBlockZ();
                if (args.length >= 5) {
                    try {
                        x = Integer.parseInt(args[2]);
                        y = Integer.parseInt(args[3]);
                        z = Integer.parseInt(args[4]);
                    } catch (NumberFormatException e) {
                        ChatUtils.error("Invalid coordinates.");
                        return;
                    }
                }
                String dim = mc.world.getRegistryKey().getValue().toString();
                mgr.addOrReplace(scope.worldKey(), new com.neonclient.waypoint.Waypoint(
                        name, x, y, z, dim, com.neonclient.waypoint.WaypointManager.DEFAULT_COLOR, false));
                ChatUtils.success("Saved waypoint '" + name + "' at " + x + ", " + y + ", " + z);
            }
            case "remove", "del" -> {
                if (args.length < 2) {
                    ChatUtils.warn("Usage: .waypoint remove <name>");
                    return;
                }
                if (mgr.remove(scope.worldKey(), args[1])) {
                    ChatUtils.success("Removed waypoint '" + args[1] + "'.");
                } else {
                    ChatUtils.error("Waypoint not found: " + args[1]);
                }
            }
            case "clear" -> {
                mgr.clear(scope.worldKey());
                ChatUtils.warn("Cleared all waypoints for this world.");
            }
            default -> ChatUtils.warn("Usage: .waypoint <add|remove|list|clear>");
        }
    }

    private void handleStash(String[] args) {
        MinecraftClient mc = MinecraftClient.getInstance();
        com.neonclient.NeonClient neon = com.neonclient.NeonClient.getInstance();
        com.neonclient.config.WorldScope scope = com.neonclient.config.WorldScope.current(mc);
        if (mc == null || neon == null || scope == null) {
            ChatUtils.error("Must be in a world to inspect stash logs.");
            return;
        }
        com.neonclient.waypoint.StashLogManager stash = neon.getStashLogManager();
        stash.loadForWorld(scope.worldKey());
        if (args.length == 0 || "list".equalsIgnoreCase(args[0])) {
            List<com.neonclient.waypoint.StashLogManager.StashEntry> all = stash.getAll();
            if (all.isEmpty()) {
                ChatUtils.info("No stashes logged for this world yet.");
                return;
            }
            for (int i = 0; i < all.size(); i++) {
                var e = all.get(i);
                ChatUtils.info("#" + (i + 1) + " XYZ(" + e.blockX() + ", " + e.blockY() + ", " + e.blockZ()
                        + ") chunks=" + e.chunksClustered() + " storage=" + e.storageCount() + " [" + e.summary() + "]");
            }
            return;
        }
        if ("waypoint".equalsIgnoreCase(args[0]) && args.length >= 2) {
            try {
                int idx = Integer.parseInt(args[1]) - 1;
                List<com.neonclient.waypoint.StashLogManager.StashEntry> all = stash.getAll();
                if (idx < 0 || idx >= all.size()) {
                    ChatUtils.error("Invalid stash index.");
                    return;
                }
                var e = all.get(idx);
                String name = "Stash-" + (idx + 1);
                neon.getWaypointManager().addOrReplace(scope.worldKey(),
                        new com.neonclient.waypoint.Waypoint(name, e.blockX(), e.blockY(), e.blockZ(),
                                e.dimension(), 0xFFF59E0B, false));
                ChatUtils.success("Created waypoint '" + name + "' at " + e.blockX() + ", " + e.blockY() + ", " + e.blockZ());
            } catch (NumberFormatException e) {
                ChatUtils.error("Usage: .stash waypoint <index>");
            }
            return;
        }
        if ("clear".equalsIgnoreCase(args[0])) {
            stash.clear(scope.worldKey());
            ChatUtils.warn("Cleared stash log for this world.");
            return;
        }
        ChatUtils.warn("Usage: .stash <list|waypoint <index>|clear>");
    }

    @EventHandler
    public void onChatSuggest(ChatSuggestEvent event) {
        String text = event.getInput();
        int cursor = Math.min(event.getCursor(), text.length());
        String beforeCursor = text.substring(0, cursor);
        if (!beforeCursor.startsWith(PREFIX)) {
            return;
        }
        String body = beforeCursor.substring(PREFIX.length());
        boolean trailingSpace = !body.isEmpty() && Character.isWhitespace(body.charAt(body.length() - 1));
        String trimmed = body.trim();
        String[] tokens = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");

        // Completing the command name itself
        if (tokens.length == 0 || (tokens.length == 1 && !trailingSpace)) {
            String prefix = tokens.length == 0 ? "" : tokens[0].toLowerCase(Locale.ROOT);
            event.setReplaceStart(PREFIX.length());
            for (String cmd : COMMAND_NAMES) {
                if (cmd.startsWith(prefix)) {
                    event.addSuggestion(cmd);
                }
            }
            return;
        }

        String cmd = tokens[0].toLowerCase(Locale.ROOT);
        int argIndex = trailingSpace ? tokens.length : tokens.length - 1;
        String currentToken = trailingSpace ? "" : tokens[tokens.length - 1];
        String lowerToken = currentToken.toLowerCase(Locale.ROOT);
        int replaceStart = trailingSpace ? cursor : cursor - currentToken.length();
        event.setReplaceStart(replaceStart);

        if (argIndex == 1) {
            switch (cmd) {
                case "toggle", "t", "bind", "set" -> suggestModules(event, lowerToken);
                case "config", "profile" -> suggestLiterals(event, lowerToken, List.of("save", "load", "list", "delete"));
                case "friend" -> suggestLiterals(event, lowerToken, List.of("add", "remove", "list"));
                case "macro" -> suggestLiterals(event, lowerToken, List.of("add", "remove", "list", "clear"));
                case "seed" -> suggestLiterals(event, lowerToken, List.of("rescan", "clear"));
                case "storage" -> suggestLiterals(event, lowerToken, List.of("add", "remove", "list"));
                default -> {}
            }
        } else if (argIndex == 2) {
            if ("set".equals(cmd)) {
                Module mod = moduleManager.getByName(tokens[1]);
                if (mod != null) {
                    for (Setting<?> s : mod.getSettings()) {
                        if (s.getName().toLowerCase(Locale.ROOT).startsWith(lowerToken)) {
                            event.addSuggestion(s.getName());
                        }
                    }
                }
            } else if ("config".equals(cmd) || "profile".equals(cmd)) {
                String sub = tokens[1].toLowerCase(Locale.ROOT);
                if ("load".equals(sub) || "delete".equals(sub) || "save".equals(sub)) {
                    for (String profile : configManager.listProfiles()) {
                        if (profile.toLowerCase(Locale.ROOT).startsWith(lowerToken)) {
                            event.addSuggestion(profile);
                        }
                    }
                }
            } else if ("friend".equals(cmd) && "remove".equalsIgnoreCase(tokens[1])) {
                for (String friend : friendManager.getFriends()) {
                    if (friend.toLowerCase(Locale.ROOT).startsWith(lowerToken)) {
                        event.addSuggestion(friend);
                    }
                }
            }
        }
    }

    private void suggestModules(ChatSuggestEvent event, String lowerPrefix) {
        for (Module mod : moduleManager.getAll()) {
            if (mod.getName().toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                event.addSuggestion(mod.getName());
            }
        }
    }

    private static void suggestLiterals(ChatSuggestEvent event, String lowerPrefix, List<String> candidates) {
        for (String c : candidates) {
            if (c.startsWith(lowerPrefix)) {
                event.addSuggestion(c);
            }
        }
    }
}
