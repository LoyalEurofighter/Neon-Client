package com.neonclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.neonclient.friend.FriendManager;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.setting.Setting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Crash-proof JSON config & named-profile persistence with:
 * <ul>
 *   <li>{@code schemaVersion} for future migrations</li>
 *   <li>Atomic writes ({@code .tmp} -> target) with {@code .bak} backup</li>
 *   <li>Automatic {@code .bak} fallback on corrupt JSON</li>
 *   <li>Debounced auto-save and JVM shutdown hook</li>
 * </ul>
 */
public class ConfigManager {
    public static final int SCHEMA_VERSION = 1;
    public static final String DEFAULT_PROFILE = "default";

    private static final Logger LOGGER = LoggerFactory.getLogger("NeonClient/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path configDir;
    private final Path profilesDir;
    private final ModuleManager moduleManager;
    private final FriendManager friendManager;
    private final MacroManager macroManager;
    private final Set<String> favoriteModules = new LinkedHashSet<>();

    private String activeProfile = DEFAULT_PROFILE;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "NeonClient-ConfigAutoSave");
        t.setDaemon(true);
        return t;
    });
    private ScheduledFuture<?> pendingSave;

    public ConfigManager(Path configDir, ModuleManager moduleManager, FriendManager friendManager) {
        this(configDir, moduleManager, friendManager, new MacroManager());
    }

    public ConfigManager(Path configDir, ModuleManager moduleManager, FriendManager friendManager, MacroManager macroManager) {
        this.configDir = Objects.requireNonNull(configDir, "configDir");
        this.profilesDir = configDir.resolve("profiles");
        this.moduleManager = Objects.requireNonNull(moduleManager, "moduleManager");
        this.friendManager = Objects.requireNonNull(friendManager, "friendManager");
        this.macroManager = Objects.requireNonNull(macroManager, "macroManager");
    }

    public String getActiveProfile() {
        return activeProfile;
    }

    public Path getProfilePath(String profileName) {
        String safe = sanitizeProfileName(profileName);
        return profilesDir.resolve(safe + ".json");
    }

    public synchronized boolean save() {
        return saveProfile(activeProfile);
    }

    public synchronized boolean saveProfile(String profileName) {
        String safe = sanitizeProfileName(profileName);
        Path target = profilesDir.resolve(safe + ".json");
        Path tmp = profilesDir.resolve(safe + ".json.tmp");
        Path bak = profilesDir.resolve(safe + ".json.bak");

        try {
            Files.createDirectories(profilesDir);
            String json = GSON.toJson(serializeState());
            Files.writeString(tmp, json, StandardCharsets.UTF_8);

            if (Files.exists(target)) {
                Files.copy(target, bak, StandardCopyOption.REPLACE_EXISTING);
            }

            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }

            activeProfile = safe;
            return true;
        } catch (IOException e) {
            LOGGER.error("Failed to save profile '{}'", safe, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
            return false;
        }
    }

    public synchronized boolean load() {
        return loadProfile(activeProfile);
    }

    public synchronized boolean loadProfile(String profileName) {
        String safe = sanitizeProfileName(profileName);
        Path target = profilesDir.resolve(safe + ".json");
        Path bak = profilesDir.resolve(safe + ".json.bak");

        if (tryLoadFile(target)) {
            activeProfile = safe;
            return true;
        }

        if (Files.exists(bak)) {
            LOGGER.warn("Primary config '{}' was missing or corrupt; attempting recovery from backup '{}'", target, bak);
            if (tryLoadFile(bak)) {
                activeProfile = safe;
                saveProfile(safe);
                return true;
            }
        }
        return false;
    }

    /**
     * Reads and consumes a one-shot {@code launcher-profile.json} override dropped by the Neon Client Launcher.
     * Resolves profile names case-insensitively against seeded/custom profiles on disk and loads it if valid.
     *
     * @return the resolved profile name that was loaded, or {@code null} if no override existed.
     */
    public synchronized String consumeLauncherProfileOverride() {
        Path overrideFile = configDir.resolve("launcher-profile.json");
        if (!Files.exists(overrideFile)) {
            return null;
        }
        String requested = null;
        try {
            String raw = Files.readString(overrideFile, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed != null && parsed.isJsonObject()) {
                JsonObject obj = parsed.getAsJsonObject();
                if (obj.has("activeProfile") && obj.get("activeProfile").isJsonPrimitive()) {
                    requested = obj.get("activeProfile").getAsString();
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to read launcher profile override '{}'", overrideFile, e);
        } finally {
            try {
                Files.deleteIfExists(overrideFile);
            } catch (IOException ignored) {
            }
        }

        if (requested == null || requested.isBlank()) {
            return null;
        }
        String sanitized = sanitizeProfileName(requested);
        String resolved = sanitized;
        for (String existing : listProfiles()) {
            if (existing.equalsIgnoreCase(requested.trim()) || existing.equalsIgnoreCase(sanitized)) {
                resolved = existing;
                break;
            }
        }
        if (loadProfile(resolved)) {
            LOGGER.info("Loaded Neon Client launcher profile override '{}'", resolved);
            return resolved;
        }
        return null;
    }

    private boolean tryLoadFile(Path file) {
        if (!Files.exists(file)) {
            return false;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed == null || !parsed.isJsonObject()) {
                LOGGER.warn("Config file '{}' is not a valid JSON object", file);
                return false;
            }
            deserializeState(parsed.getAsJsonObject());
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load config file '{}'", file, e);
            return false;
        }
    }

    public synchronized List<String> listProfiles() {
        if (!Files.exists(profilesDir)) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(profilesDir)) {
            stream.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length()))
                    .sorted()
                    .forEach(names::add);
        } catch (IOException e) {
            LOGGER.error("Failed to list profiles in '{}'", profilesDir, e);
        }
        return names;
    }

    public synchronized boolean deleteProfile(String profileName) {
        String safe = sanitizeProfileName(profileName);
        if (safe.equals(DEFAULT_PROFILE)) {
            return false;
        }
        Path target = profilesDir.resolve(safe + ".json");
        Path bak = profilesDir.resolve(safe + ".json.bak");
        try {
            boolean deleted = Files.deleteIfExists(target);
            Files.deleteIfExists(bak);
            if (deleted && activeProfile.equals(safe)) {
                activeProfile = DEFAULT_PROFILE;
            }
            return deleted;
        } catch (IOException e) {
            LOGGER.error("Failed to delete profile '{}'", safe, e);
            return false;
        }
    }

    /**
     * Debounces auto-save so rapid UI tweaks coalesce into a single atomic write.
     */
    public synchronized void scheduleSave() {
        if (pendingSave != null && !pendingSave.isDone()) {
            pendingSave.cancel(false);
        }
        pendingSave = scheduler.schedule(this::save, 500, TimeUnit.MILLISECONDS);
    }

    public void registerShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            save();
            scheduler.shutdownNow();
        }, "NeonClient-ConfigShutdown"));
    }

    public void shutdown() {
        scheduler.shutdownNow();
    }

    private JsonObject serializeState() {
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SCHEMA_VERSION);

        JsonArray friendsArray = new JsonArray();
        for (String friend : friendManager.getFriends()) {
            friendsArray.add(friend);
        }
        root.add("friends", friendsArray);
        root.add("macros", macroManager.toJson());

        JsonArray favArray = new JsonArray();
        for (String fav : favoriteModules) {
            favArray.add(fav);
        }
        root.add("favorites", favArray);

        com.neonclient.module.impl.world.SeedMinerModule seedMiner =
                moduleManager.get(com.neonclient.module.impl.world.SeedMinerModule.class);
        if (seedMiner != null && seedMiner.getWorldSeed() != null) {
            root.addProperty("seedMinerSeed", seedMiner.getWorldSeed());
        }

        JsonObject modulesObj = new JsonObject();
        for (Module module : moduleManager.getAll()) {
            JsonObject modObj = new JsonObject();
            modObj.addProperty("enabled", module.isEnabled());
            modObj.addProperty("drawn", module.isDrawn());
            modObj.add("keybind", module.getKeybindSetting().toJson());

            JsonObject settingsObj = new JsonObject();
            for (Setting<?> setting : module.getSettings()) {
                settingsObj.add(setting.getName(), setting.toJson());
            }
            modObj.add("settings", settingsObj);
            modulesObj.add(module.getName(), modObj);
        }
        root.add("modules", modulesObj);
        return root;
    }

    private void deserializeState(JsonObject root) {
        // Schema version check (reserved for future migrations)
        int version = root.has("schemaVersion") ? root.get("schemaVersion").getAsInt() : 1;
        if (version > SCHEMA_VERSION) {
            LOGGER.warn("Loading config with newer schemaVersion {} (supported: {})", version, SCHEMA_VERSION);
        }

        if (root.has("friends") && root.get("friends").isJsonArray()) {
            List<String> loadedFriends = new ArrayList<>();
            for (JsonElement elem : root.getAsJsonArray("friends")) {
                if (elem.isJsonPrimitive() && elem.getAsJsonPrimitive().isString()) {
                    loadedFriends.add(elem.getAsString());
                }
            }
            friendManager.setFriends(loadedFriends);
        }

        if (root.has("macros") && root.get("macros").isJsonArray()) {
            macroManager.fromJson(root.getAsJsonArray("macros"));
        }

        if (root.has("favorites") && root.get("favorites").isJsonArray()) {
            favoriteModules.clear();
            for (JsonElement elem : root.getAsJsonArray("favorites")) {
                if (elem.isJsonPrimitive() && elem.getAsJsonPrimitive().isString()) {
                    String s = elem.getAsString().trim();
                    if (!s.isEmpty()) {
                        favoriteModules.add(s.toLowerCase(Locale.ROOT));
                    }
                }
            }
        }

        com.neonclient.module.impl.world.SeedMinerModule seedMiner =
                moduleManager.get(com.neonclient.module.impl.world.SeedMinerModule.class);
        if (seedMiner != null && root.has("seedMinerSeed") && root.get("seedMinerSeed").isJsonPrimitive()) {
            try {
                seedMiner.setWorldSeed(root.get("seedMinerSeed").getAsLong());
            } catch (Exception ignored) {
            }
        }

        if (root.has("modules") && root.get("modules").isJsonObject()) {
            JsonObject modulesObj = root.getAsJsonObject("modules");
            for (Module module : moduleManager.getAll()) {
                if (!modulesObj.has(module.getName())) {
                    continue;
                }
                JsonElement modElem = modulesObj.get(module.getName());
                if (!modElem.isJsonObject()) {
                    continue;
                }
                JsonObject modObj = modElem.getAsJsonObject();

                if (modObj.has("drawn") && modObj.get("drawn").isJsonPrimitive()) {
                    module.setDrawn(modObj.get("drawn").getAsBoolean());
                }
                if (modObj.has("keybind")) {
                    module.getKeybindSetting().fromJson(modObj.get("keybind"));
                }
                if (modObj.has("settings") && modObj.get("settings").isJsonObject()) {
                    JsonObject settingsObj = modObj.getAsJsonObject("settings");
                    for (Setting<?> setting : module.getSettings()) {
                        if (settingsObj.has(setting.getName())) {
                            setting.fromJson(settingsObj.get(setting.getName()));
                        }
                    }
                }
                if (modObj.has("enabled") && modObj.get("enabled").isJsonPrimitive()) {
                    moduleManager.setEnabled(module, modObj.get("enabled").getAsBoolean());
                }
            }
        }
    }

    public static String sanitizeProfileName(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_PROFILE;
        }
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        return cleaned.isEmpty() ? DEFAULT_PROFILE : cleaned;
    }

    public synchronized boolean isFavorite(String moduleName) {
        return moduleName != null && favoriteModules.contains(moduleName.trim().toLowerCase(Locale.ROOT));
    }

    public synchronized boolean toggleFavorite(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) {
            return false;
        }
        String key = moduleName.trim().toLowerCase(Locale.ROOT);
        if (favoriteModules.contains(key)) {
            favoriteModules.remove(key);
            return false;
        }
        favoriteModules.add(key);
        return true;
    }

    public synchronized Set<String> getFavorites() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(favoriteModules));
    }

    /**
     * Seeds bundled starter profiles ({@code Legit}, {@code SMP}, {@code Mace-PvP},
     * {@code Anticheat-Lab}) if they do not already exist on disk.
     */
    public synchronized void seedStarterProfiles() {
        seedStarterIfMissing("Legit", List.of(
                "HUD", "Fullbright", "Zoom", "ShulkerPeek", "ArmorHUD",
                "PotionHUD", "ItemCounterHUD", "CombatStatsHUD", "ChatUtils", "CustomCrosshair"
        ));
        seedStarterIfMissing("SMP", List.of(
                "HUD", "Fullbright", "Zoom", "ShulkerPeek", "ArmorHUD", "PotionHUD",
                "ItemCounterHUD", "ChatUtils", "StorageESP", "WeatherNotifier",
                "CoordSnapper", "Trajectories", "KeyPearl", "KeyFirework", "KeyWindCharge"
        ));
        seedStarterIfMissing("Mace-PvP", List.of(
                "HUD", "TargetHUD", "ArmorHUD", "PotionHUD", "ItemCounterHUD",
                "CombatStatsHUD", "CustomCrosshair", "ViewModel", "MaceSwap",
                "AutoTotem", "KeyWindCharge", "KeyPearl"
        ));
        seedStarterIfMissing("Anticheat-Lab", List.of(
                "HUD", "TargetHUD", "CombatStatsHUD", "PacketLogger",
                "KillAura", "Velocity", "Speed", "NoFall"
        ));
    }

    private void seedStarterIfMissing(String profileName, List<String> enabledModules) {
        Path target = getProfilePath(profileName);
        if (Files.exists(target)) {
            return;
        }
        Set<String> enabledSet = new LinkedHashSet<>();
        for (String name : enabledModules) {
            enabledSet.add(name.toLowerCase(Locale.ROOT));
        }

        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SCHEMA_VERSION);
        root.add("friends", new JsonArray());
        root.add("macros", new JsonArray());
        root.add("favorites", new JsonArray());

        JsonObject modulesObj = new JsonObject();
        for (Module module : moduleManager.getAll()) {
            JsonObject modObj = new JsonObject();
            modObj.addProperty("enabled", enabledSet.contains(module.getName().toLowerCase(Locale.ROOT)));
            modObj.addProperty("drawn", module.isDrawn());
            modObj.add("keybind", module.getKeybindSetting().toJson());
            JsonObject settingsObj = new JsonObject();
            for (Setting<?> setting : module.getSettings()) {
                settingsObj.add(setting.getName(), setting.toJson());
            }
            modObj.add("settings", settingsObj);
            modulesObj.add(module.getName(), modObj);
        }
        root.add("modules", modulesObj);

        try {
            Files.createDirectories(profilesDir);
            Files.writeString(target, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("Failed to seed starter profile '{}'", profileName, e);
        }
    }

    public Path getConfigDir() {
        return configDir;
    }
}
