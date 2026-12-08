package com.neonclient;

import com.neonclient.command.CommandManager;
import com.neonclient.config.ConfigManager;
import com.neonclient.event.EventBus;
import com.neonclient.friend.FriendManager;
import com.neonclient.input.KeybindManager;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.combat.AimAssistModule;
import com.neonclient.module.impl.combat.AutoArmorModule;
import com.neonclient.module.impl.combat.AutoTotemModule;
import com.neonclient.module.impl.combat.CriticalsModule;
import com.neonclient.module.impl.combat.KillAuraModule;
import com.neonclient.module.impl.combat.ReachModule;
import com.neonclient.module.impl.combat.TriggerBotModule;
import com.neonclient.module.impl.misc.AutoLogModule;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.module.impl.misc.FakePlayerModule;
import com.neonclient.module.impl.misc.PacketLoggerModule;
import com.neonclient.module.impl.movement.FlightModule;
import com.neonclient.module.impl.movement.SpeedModule;
import com.neonclient.module.impl.movement.StepModule;
import com.neonclient.module.impl.movement.TimerModule;
import com.neonclient.module.impl.movement.VelocityModule;
import com.neonclient.module.impl.player.AutoEatModule;
import com.neonclient.module.impl.player.AutoSprintModule;
import com.neonclient.module.impl.player.AutoToolModule;
import com.neonclient.module.impl.player.FastPlaceModule;
import com.neonclient.module.impl.player.NoFallModule;
import com.neonclient.module.impl.player.SafeWalkModule;
import com.neonclient.module.impl.render.EspModule;
import com.neonclient.module.impl.render.FreecamModule;
import com.neonclient.module.impl.render.FullbrightModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.module.impl.render.NametagsModule;
import com.neonclient.module.impl.render.NoRenderModule;
import com.neonclient.module.impl.render.StorageEspModule;
import com.neonclient.module.impl.render.ZoomModule;
import com.neonclient.module.impl.world.NukerModule;
import com.neonclient.module.impl.world.ScaffoldModule;
import com.neonclient.module.impl.world.XrayModule;
import com.neonclient.ui.hud.HudRenderer;
import com.neonclient.util.TpsTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * Main Fabric client entrypoint for Neon Client.
 */
public class NeonClient implements ClientModInitializer {
    public static final String MOD_ID = "neon-client";
    public static final String NAME = "Neon-Client";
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

        LOGGER.info("{} initialized with {} modules.", NAME, moduleManager.getAll().size());
    }

    private void registerModules() {
        // Tier 0: Solo dev & testing utilities + UI entrypoints
        moduleManager.register(new ClickGuiModule());
        moduleManager.register(new FakePlayerModule());
        moduleManager.register(new PacketLoggerModule());
        moduleManager.register(new AutoLogModule());

        // Tier 1: Render
        HudModule hud = moduleManager.register(new HudModule());
        hud.setEnabled(true); // Enabled by default unless overridden by saved profile
        moduleManager.register(new FullbrightModule());
        moduleManager.register(new ZoomModule());
        moduleManager.register(new FreecamModule());
        moduleManager.register(new EspModule());
        moduleManager.register(new NametagsModule());
        moduleManager.register(new StorageEspModule());
        moduleManager.register(new NoRenderModule());

        // Tier 2: Player
        moduleManager.register(new AutoSprintModule());
        moduleManager.register(new SafeWalkModule());
        moduleManager.register(new FastPlaceModule());
        moduleManager.register(new AutoToolModule());
        moduleManager.register(new AutoEatModule());
        moduleManager.register(new NoFallModule());

        // Tier 3: Movement
        moduleManager.register(new StepModule());
        moduleManager.register(new FlightModule());
        moduleManager.register(new TimerModule());
        moduleManager.register(new SpeedModule());
        moduleManager.register(new VelocityModule());

        // Tier 4: Combat
        moduleManager.register(new AutoTotemModule());
        moduleManager.register(new AutoArmorModule());
        moduleManager.register(new ReachModule());
        moduleManager.register(new KillAuraModule());
        moduleManager.register(new TriggerBotModule());
        moduleManager.register(new AimAssistModule());
        moduleManager.register(new CriticalsModule());

        // Tier 5: World
        moduleManager.register(new XrayModule());
        moduleManager.register(new NukerModule());
        moduleManager.register(new ScaffoldModule());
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
