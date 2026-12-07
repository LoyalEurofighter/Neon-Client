package com.neonclient.module;

import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.DisconnectEvent;
import com.neonclient.event.events.InGameTickEvent;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Manages module registration, lookup, lifecycle, and event subscription routing.
 */
public class ModuleManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("NeonClient/ModuleManager");

    private final EventBus eventBus;
    private final Map<Class<? extends Module>, Module> byClass = new LinkedHashMap<>();
    private final Map<String, Module> byName = new LinkedHashMap<>();
    private boolean wasDeadLastTick;

    public ModuleManager(EventBus eventBus) {
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus");
        this.eventBus.subscribe(this);
    }

    public <T extends Module> T register(T module) {
        Objects.requireNonNull(module, "module");
        String key = module.getName().toLowerCase(Locale.ROOT);
        if (byName.containsKey(key)) {
            throw new IllegalArgumentException("Duplicate module name: " + module.getName());
        }
        module.bindManager(this);
        byClass.put(module.getClass(), module);
        byName.put(key, module);
        return module;
    }

    @SuppressWarnings("unchecked")
    public <T extends Module> T get(Class<T> moduleClass) {
        return (T) byClass.get(moduleClass);
    }

    public Module getByName(String name) {
        if (name == null) {
            return null;
        }
        return byName.get(name.trim().toLowerCase(Locale.ROOT));
    }

    public Collection<Module> getAll() {
        return Collections.unmodifiableCollection(byClass.values());
    }

    public List<Module> getByCategory(Category category) {
        List<Module> result = new ArrayList<>();
        for (Module module : byClass.values()) {
            if (module.getCategory() == category) {
                result.add(module);
            }
        }
        return result;
    }

    public List<Module> getEnabledModules() {
        List<Module> result = new ArrayList<>();
        for (Module module : byClass.values()) {
            if (module.isEnabled()) {
                result.add(module);
            }
        }
        return result;
    }

    public void setEnabled(Module module, boolean enabled) {
        if (module == null || module.isEnabled() == enabled) {
            return;
        }
        module.setEnabledInternal(enabled);
        if (enabled) {
            try {
                module.onEnable();
            } catch (Throwable t) {
                LOGGER.error("Exception in {}.onEnable()", module.getName(), t);
            }
            if (module.isEnabled()) {
                eventBus.subscribe(module);
            }
        } else {
            eventBus.unsubscribe(module);
            try {
                module.onDisable();
            } catch (Throwable t) {
                LOGGER.error("Exception in {}.onDisable()", module.getName(), t);
            }
        }
    }

    /**
     * Disables all active modules cleanly (used by {@code .panic}).
     */
    public void disableAll() {
        for (Module module : byClass.values()) {
            if (module.isEnabled()) {
                setEnabled(module, false);
            }
        }
    }

    @EventHandler
    private void onDisconnect(DisconnectEvent event) {
        wasDeadLastTick = false;
        for (Module module : byClass.values()) {
            try {
                module.onDisconnect();
            } catch (Throwable t) {
                LOGGER.error("Exception in {}.onDisconnect()", module.getName(), t);
            }
            if (module.isEnabled() && module.isAutoDisableOnDisconnect()) {
                setEnabled(module, false);
            }
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) {
            wasDeadLastTick = false;
            return;
        }
        boolean dead = mc.player.isDead() || mc.player.getHealth() <= 0.0f;
        if (dead && !wasDeadLastTick) {
            for (Module module : byClass.values()) {
                if (module.isEnabled() && module.isAutoDisableOnDeath()) {
                    setEnabled(module, false);
                }
            }
        }
        wasDeadLastTick = dead;
    }
}
