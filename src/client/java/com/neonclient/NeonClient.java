package com.neonclient;

import com.neonclient.command.CommandManager;
import com.neonclient.config.ConfigManager;
import com.neonclient.event.EventBus;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.input.KeybindManager;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.module.impl.misc.FakePlayerModule;
import com.neonclient.module.impl.misc.PacketLoggerModule;
import com.neonclient.module.impl.player.AutoSprintModule;
import com.neonclient.module.impl.player.SafeWalkModule;
import com.neonclient.module.impl.render.EspModule;
import com.neonclient.module.impl.render.FullbrightModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.module.impl.render.ZoomModule;
import com.neonclient.ui.hud.HudRenderer;
import com.neonclient.util.TpsTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * Main Fabric client entrypoint for Neon Client.
 */
public class NeonClient implements ClientModInitializer {
    public static final String MOD_ID = "neon-client";
    public static final String NAME = "Neon Client";
    public static final Logger LOGGER = LoggerFactory.getLogger(NAME);

    private static NeonClient instance;

    private EventBus eventBus;
    private FriendManager friendManager;
    private ModuleManager moduleManager;
    private ConfigManager configManager;
    private KeybindManager keybindManager;
    private CommandManager commandManager;
    private TpsTracker tpsTracker;
    private HudRenderer hudRenderer;

    public static NeonClient getInstance() {
        return instance;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        LOGGER.info("Initializing {}...", NAME);

        this.eventBus = new EventBus();
        this.friendManager = new FriendManager();
        this.moduleManager = new ModuleManager(eventBus);
        this.tpsTracker = new TpsTracker(eventBus);
        this.hudRenderer = new HudRenderer(eventBus);

        registerModules();

        Path configDir = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
        this.configManager = new ConfigManager(configDir, moduleManager, friendManager);
        this.configManager.load();
        this.configManager.registerShutdownHook();

        this.keybindManager = new KeybindManager(eventBus, moduleManager);
        this.commandManager = new CommandManager(moduleManager, configManager, friendManager);

        // Respect F1 (hudHidden) and F3 (debug HUD) when dispatching 2D HUD render events
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) {
                return;
            }
            eventBus.post(new Render2DEvent(drawContext, tickCounter));
        });

        LOGGER.info("{} initialized with {} modules.", NAME, moduleManager.getAll().size());
    }

    private void registerModules() {
        // Tier 0: Solo dev & testing utilities + UI entrypoints
        moduleManager.register(new ClickGuiModule());
        moduleManager.register(new FakePlayerModule());
        moduleManager.register(new PacketLoggerModule());

        // Tier 1: Render
        HudModule hud = moduleManager.register(new HudModule());
        hud.setEnabled(true); // Enabled by default unless overridden by saved profile
        moduleManager.register(new FullbrightModule());
        moduleManager.register(new ZoomModule());
        moduleManager.register(new EspModule());

        // Tier 2: Player
        moduleManager.register(new AutoSprintModule());
        moduleManager.register(new SafeWalkModule());
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    public FriendManager getFriendManager() {
        return friendManager;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public KeybindManager getKeybindManager() {
        return keybindManager;
    }

    public CommandManager getCommandManager() {
        return commandManager;
    }

    public TpsTracker getTpsTracker() {
        return tpsTracker;
    }

    public HudRenderer getHudRenderer() {
        return hudRenderer;
    }
}
