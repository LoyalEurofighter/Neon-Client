package com.neonclient.module;

import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.Setting;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Abstract base class for all client modules.
 *
 * <p>Subclasses must guard {@link #onEnable()} and {@link #onDisable()} with
 * {@link #isInGame()} because configs can be loaded on the title screen before
 * {@code mc.player} and {@code mc.world} exist.
 */
public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();

    private final KeybindSetting keybind = new KeybindSetting("Keybind", "Key or mouse button that toggles this module");
    private boolean enabled;
    private boolean drawn = true;
    private boolean autoDisableOnDisconnect;
    private boolean autoDisableOnDeath;

    private ModuleManager manager;

    protected Module(String name, String description, Category category) {
        this.name = Objects.requireNonNull(name, "name");
        this.description = description == null ? "" : description;
        this.category = Objects.requireNonNull(category, "category");
    }

    void bindManager(ModuleManager manager) {
        this.manager = manager;
    }

    protected <T extends Setting<?>> T addSetting(T setting) {
        settings.add(Objects.requireNonNull(setting, "setting"));
        return setting;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public KeybindSetting getKeybindSetting() {
        return keybind;
    }

    public KeybindSetting.Keybind getKeybind() {
        return keybind.get();
    }

    public void setKeybind(KeybindSetting.Keybind bind) {
        keybind.set(bind);
    }

    public List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public Setting<?> getSetting(String settingName) {
        if (settingName == null) {
            return null;
        }
        for (Setting<?> setting : settings) {
            if (setting.getName().equalsIgnoreCase(settingName)) {
                return setting;
            }
        }
        return null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    void setEnabledInternal(boolean enabled) {
        this.enabled = enabled;
    }

    public void setEnabled(boolean enabled) {
        if (manager != null) {
            manager.setEnabled(this, enabled);
        } else {
            if (this.enabled == enabled) {
                return;
            }
            this.enabled = enabled;
            if (enabled) {
                onEnable();
            } else {
                onDisable();
            }
        }
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    public boolean isDrawn() {
        return drawn;
    }

    public void setDrawn(boolean drawn) {
        this.drawn = drawn;
    }

    public boolean isAutoDisableOnDisconnect() {
        return autoDisableOnDisconnect;
    }

    protected void setAutoDisableOnDisconnect(boolean autoDisableOnDisconnect) {
        this.autoDisableOnDisconnect = autoDisableOnDisconnect;
    }

    public boolean isAutoDisableOnDeath() {
        return autoDisableOnDeath;
    }

    protected void setAutoDisableOnDeath(boolean autoDisableOnDeath) {
        this.autoDisableOnDeath = autoDisableOnDeath;
    }

    /**
     * Null-safe check that both {@code mc.player} and {@code mc.world} are loaded.
     */
    protected boolean isInGame() {
        MinecraftClient mc = getMc();
        return mc != null && mc.player != null && mc.world != null;
    }

    protected MinecraftClient getMc() {
        try {
            return MinecraftClient.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Optional HUD suffix displayed next to the module name in the ArrayList (e.g. active mode).
     */
    public String getHudSuffix() {
        return null;
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    protected void onDisconnect() {
    }
}
