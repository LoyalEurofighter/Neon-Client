package com.neonclient;

import com.neonclient.command.CommandManager;
import com.neonclient.config.ConfigManager;
import com.neonclient.config.WorldDataStore;
import com.neonclient.event.EventBus;
import com.neonclient.friend.FriendManager;
import com.neonclient.input.KeybindManager;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.combat.AimAssistModule;
import com.neonclient.module.impl.combat.AutoArmorModule;
import com.neonclient.module.impl.combat.AutoClickerModule;
import com.neonclient.module.impl.combat.AutoDoubleHandModule;
import com.neonclient.module.impl.combat.AutoJumpResetModule;
import com.neonclient.module.impl.combat.AutoTotemModule;
import com.neonclient.module.impl.combat.CriticalsModule;
import com.neonclient.module.impl.combat.ElytraSwapModule;
import com.neonclient.module.impl.combat.KillAuraModule;
import com.neonclient.module.impl.combat.MaceSwapModule;
import com.neonclient.module.impl.combat.NoHitDelayModule;
import com.neonclient.module.impl.combat.ReachModule;
import com.neonclient.module.impl.combat.ShieldBreakerModule;
import com.neonclient.module.impl.combat.TriggerBotModule;
import com.neonclient.module.impl.misc.AutoLogModule;
import com.neonclient.module.impl.misc.AutoProfileModule;
import com.neonclient.module.impl.client.ClientSettingsModule;
import com.neonclient.module.impl.misc.ChatUtilsModule;
import com.neonclient.module.impl.misc.ClickGuiModule;
import com.neonclient.module.impl.misc.FakePlayerModule;
import com.neonclient.module.impl.misc.KeyFireworkModule;
import com.neonclient.module.impl.misc.KeyPearlModule;
import com.neonclient.module.impl.misc.KeyWindChargeModule;
import com.neonclient.module.impl.misc.PacketLoggerModule;
import com.neonclient.module.impl.misc.WeatherNotifierModule;
import com.neonclient.module.impl.movement.AutoWalkModule;
import com.neonclient.module.impl.movement.ElytraCruiseModule;
import com.neonclient.module.impl.movement.FlightModule;
import com.neonclient.module.impl.movement.SpeedModule;
import com.neonclient.module.impl.movement.StepModule;
import com.neonclient.module.impl.movement.TimerModule;
import com.neonclient.module.impl.movement.VelocityModule;
import com.neonclient.module.impl.player.AutoEatModule;
import com.neonclient.module.impl.player.AutoFishModule;
import com.neonclient.module.impl.player.AutoSprintModule;
import com.neonclient.module.impl.player.AutoToolModule;
import com.neonclient.module.impl.player.FastPlaceModule;
import com.neonclient.module.impl.player.NoFallModule;
import com.neonclient.module.impl.player.SafeWalkModule;
import com.neonclient.module.impl.render.EspModule;
import com.neonclient.module.impl.render.FreecamModule;
import com.neonclient.module.impl.render.FullbrightModule;
import com.neonclient.module.impl.render.HoleEspModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.module.impl.render.NametagsModule;
import com.neonclient.module.impl.render.NoRenderModule;
import com.neonclient.module.impl.render.StorageEspModule;
import com.neonclient.module.impl.misc.FakeStatsModule;
import com.neonclient.module.impl.misc.MediaHudModule;
import com.neonclient.module.impl.misc.WorldMapModule;
import com.neonclient.module.impl.render.LowHealthWarningModule;
import com.neonclient.module.impl.render.TracersModule;
import com.neonclient.module.impl.render.ItemEspModule;
import com.neonclient.module.impl.render.BlockEspModule;
import com.neonclient.module.impl.render.TrajectoriesModule;
import com.neonclient.module.impl.render.PearlTrajectoryModule;
import com.neonclient.module.impl.render.SpawnerNametagsModule;
import com.neonclient.module.impl.misc.SlowSwingModule;
import com.neonclient.module.impl.misc.CoordSnapperModule;
import com.neonclient.module.impl.misc.AutoGGModule;
import com.neonclient.module.impl.misc.AutoReconnectModule;
import com.neonclient.module.impl.misc.AutoSellModule;
import com.neonclient.module.impl.misc.AutoSellAxeModule;
import com.neonclient.module.impl.misc.HomeMacroModule;
import com.neonclient.module.impl.misc.ChatMacroModule;
import com.neonclient.module.impl.misc.AutoTpahereModule;
import com.neonclient.module.impl.misc.ChatCopyButtonModule;
import com.neonclient.module.impl.misc.ChatSearchModule;
import com.neonclient.module.impl.misc.DeathCoordsChatModule;
import com.neonclient.module.impl.misc.LegitAutoToolModule;
import com.neonclient.module.impl.misc.MentionAlertModule;
import com.neonclient.module.impl.misc.PlayerDetectorModule;
import com.neonclient.module.impl.misc.ToastControlModule;
import com.neonclient.module.impl.render.NameProtectModule;
import com.neonclient.module.impl.render.WindSpawnerBypassModule;
import com.neonclient.module.impl.render.ArmorHudModule;
import com.neonclient.module.impl.render.AspectRatioModule;
import com.neonclient.module.impl.render.BeehiveInfoModule;
import com.neonclient.module.impl.render.BetterHurtCamModule;
import com.neonclient.module.impl.render.BiomeClockHudModule;
import com.neonclient.module.impl.render.BreadcrumbsModule;
import com.neonclient.module.impl.render.ClearDespawnModule;
import com.neonclient.module.impl.render.CombatStatsHudModule;
import com.neonclient.module.impl.render.CustomCrosshairModule;
import com.neonclient.module.impl.render.DirectionHudModule;
import com.neonclient.module.impl.render.DurabilityAlertModule;
import com.neonclient.module.impl.render.FreeLookModule;
import com.neonclient.module.impl.render.HitboxColorModule;
import com.neonclient.module.impl.render.HorseStatsHudModule;
import com.neonclient.module.impl.render.ItemCounterHudModule;
import com.neonclient.module.impl.render.KeystrokesHudModule;
import com.neonclient.module.impl.render.MaceHudModule;
import com.neonclient.module.impl.render.MapTooltipModule;
import com.neonclient.module.impl.render.NoBobbingModule;
import com.neonclient.module.impl.render.NoFogModule;
import com.neonclient.module.impl.render.PaperDollModule;
import com.neonclient.module.impl.render.PotionHudModule;
import com.neonclient.module.impl.render.RadarHudModule;
import com.neonclient.module.impl.render.SaturationHudModule;
import com.neonclient.module.impl.render.ShulkerPeekModule;
import com.neonclient.module.impl.render.SmoothZoomScrollModule;
import com.neonclient.module.impl.render.SpeedometerHudModule;
import com.neonclient.module.impl.render.TargetHudModule;
import com.neonclient.module.impl.render.TimeWeatherModule;
import com.neonclient.module.impl.render.ViewModelModule;
import com.neonclient.module.impl.render.WaypointsModule;
import com.neonclient.module.impl.render.ZoomModule;
import com.neonclient.waypoint.StashLogManager;
import com.neonclient.waypoint.WaypointManager;
import com.neonclient.module.impl.combat.MaceWindChargeComboModule;
import com.neonclient.module.impl.misc.AntiAfkModule;
import com.neonclient.module.impl.player.HotbarRefillModule;
import com.neonclient.module.impl.player.QuickSortModule;
import com.neonclient.module.impl.render.ChunkBorderToggleModule;
import com.neonclient.module.impl.render.ElytraDurabilityAlertModule;
import com.neonclient.module.impl.render.EntityCullingModule;
import com.neonclient.module.impl.render.FastChestModule;
import com.neonclient.module.impl.render.LightLevelOverlayModule;
import com.neonclient.module.impl.render.ParticleLimiterModule;
import com.neonclient.module.impl.render.SpawnerRadiusPreviewModule;
import com.neonclient.module.impl.render.VillagerTradePeekModule;
import com.neonclient.module.impl.render.WeatherParticlesOffModule;
import com.neonclient.module.impl.world.AntiGhostBlockModule;
import com.neonclient.module.impl.world.AutoDebrisMinerModule;
import com.neonclient.module.impl.world.AutoFarmModule;
import com.neonclient.module.impl.world.AutoMineModule;
import com.neonclient.module.impl.world.ChunkFinderModule;
import com.neonclient.module.impl.world.WindChunkFinderV2Module;
import com.neonclient.module.impl.ported.SuspiciousEspModule;
import com.neonclient.module.impl.ported.SpawnerNotifierModule;
import com.neonclient.module.impl.ported.MotionScannerModule;
import com.neonclient.module.impl.world.HiddenLightFinderModule;
import com.neonclient.module.impl.world.NukerModule;
import com.neonclient.module.impl.world.ScaffoldModule;
import com.neonclient.module.impl.world.SeedMinerModule;
import com.neonclient.module.impl.world.SeedStructureFinderModule;
import com.neonclient.module.impl.world.XrayModule;
import com.neonclient.ui.hud.HudRenderer;
import com.neonclient.util.TpsTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * Main Fabric client entrypoint for Neon-Client.
 */
public class NeonClient implements ClientModInitializer {
    public static final String MOD_ID = "neon-client";
    public static final String NAME = "Neon-Client";
    public static final Logger LOGGER = LoggerFactory.getLogger(NAME);

    private static NeonClient instance;
    private static KeyBinding openGuiKey;

    private EventBus eventBus;
    private FriendManager friendManager;
    private MacroManager macroManager;
    private ModuleManager moduleManager;
    private ConfigManager configManager;
    private WorldDataStore worldDataStore;
    private WaypointManager waypointManager;
    private StashLogManager stashLogManager;
    private KeybindManager keybindManager;
    private CommandManager commandManager;
    private TpsTracker tpsTracker;
    private HudRenderer hudRenderer;

    public static NeonClient getInstance() {
        return instance;
    }

    /**
     * True if {@code code} of the given input type is the key the player bound to "Open ClickGUI"
     * in Minecraft's Options > Controls > Key Binds > Neon Client (default: Right Shift).
     */
    public static boolean isOpenGuiKey(InputUtil.Type type, int code) {
        if (openGuiKey == null) {
            return type == InputUtil.Type.KEYSYM && code == GLFW.GLFW_KEY_RIGHT_SHIFT;
        }
        InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(openGuiKey);
        return bound != null && bound.getCategory() == type && bound.getCode() == code;
    }

    /** Localized name of the current "Open ClickGUI" key, for on-screen hints. */
    public static String getOpenGuiKeyName() {
        return openGuiKey == null ? "RIGHT SHIFT" : openGuiKey.getBoundKeyLocalizedText().getString();
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        LOGGER.info("Initializing {}...", NAME);

        // Shows up in Minecraft's own Options > Controls > Key Binds menu under "Neon Client"
        KeyBinding.Category keyCategory = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key." + MOD_ID + ".open_gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, keyCategory));

        this.eventBus = new EventBus();
        this.friendManager = new FriendManager();
        this.macroManager = new MacroManager();
        this.moduleManager = new ModuleManager(eventBus);
        this.tpsTracker = new TpsTracker(eventBus);
        this.hudRenderer = new HudRenderer(eventBus);

        registerModules();

        Path configDir = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
        this.configManager = new ConfigManager(configDir, moduleManager, friendManager, macroManager);
        this.worldDataStore = new WorldDataStore(configDir.resolve("worlds"));
        this.waypointManager = new WaypointManager(this.worldDataStore);
        this.stashLogManager = new StashLogManager(this.worldDataStore);
        this.configManager.seedStarterProfiles();
        if (this.configManager.consumeLauncherProfileOverride() == null) {
            this.configManager.load();
        }
        this.configManager.registerShutdownHook();

        this.keybindManager = new KeybindManager(eventBus, moduleManager);
        this.commandManager = new CommandManager(moduleManager, configManager, friendManager, macroManager);
        this.eventBus.subscribe(this.commandManager);

        LOGGER.info("{} initialized with {} modules.", NAME, moduleManager.getAll().size());
    }

    private void registerModules() {
        // Client
        moduleManager.register(new ClientSettingsModule());

        // Misc
        moduleManager.register(new ClickGuiModule());
        moduleManager.register(new FakePlayerModule());
        moduleManager.register(new PacketLoggerModule());
        moduleManager.register(new AutoLogModule());
        moduleManager.register(new KeyPearlModule());
        moduleManager.register(new KeyWindChargeModule());
        moduleManager.register(new KeyFireworkModule());
        moduleManager.register(new WeatherNotifierModule());
        moduleManager.register(new ChatUtilsModule());
        moduleManager.register(new AutoProfileModule());
        moduleManager.register(new ToastControlModule());
        moduleManager.register(new DeathCoordsChatModule());
        moduleManager.register(new ChatSearchModule());
        moduleManager.register(new ChatCopyButtonModule());
        moduleManager.register(new MentionAlertModule());
        moduleManager.register(new AutoGGModule());
        moduleManager.register(new AntiAfkModule());

        // Render
        HudModule hud = moduleManager.register(new HudModule());
        // HUDs are off by default; a saved profile can still turn them on
        moduleManager.register(new FullbrightModule());
        moduleManager.register(new ZoomModule());
        moduleManager.register(new FreecamModule());
        moduleManager.register(new EspModule());
        moduleManager.register(new NametagsModule());
        moduleManager.register(new StorageEspModule());
        moduleManager.register(new WindSpawnerBypassModule());
        moduleManager.register(new NameProtectModule());
        moduleManager.register(new PlayerDetectorModule());
        moduleManager.register(new FakeStatsModule());
        moduleManager.register(new MediaHudModule());
        moduleManager.register(new WorldMapModule());
        moduleManager.register(new LowHealthWarningModule());
        moduleManager.register(new TracersModule());
        moduleManager.register(new ItemEspModule());
        moduleManager.register(new BlockEspModule());
        moduleManager.register(new TrajectoriesModule());
        moduleManager.register(new PearlTrajectoryModule());
        moduleManager.register(new SpawnerNametagsModule());
        moduleManager.register(new SlowSwingModule());
        moduleManager.register(new CoordSnapperModule());
        moduleManager.register(new AutoReconnectModule());
        moduleManager.register(new AutoSellModule());
        moduleManager.register(new AutoSellAxeModule());
        moduleManager.register(new HomeMacroModule());
        moduleManager.register(new ChatMacroModule());
        moduleManager.register(new AutoTpahereModule());
        moduleManager.register(new LegitAutoToolModule());
        moduleManager.register(new NoRenderModule());
        moduleManager.register(new TargetHudModule());
        moduleManager.register(new HoleEspModule());
        moduleManager.register(new ShulkerPeekModule());
        moduleManager.register(new TimeWeatherModule());
        moduleManager.register(new ViewModelModule());
        moduleManager.register(new CustomCrosshairModule());
        moduleManager.register(new ArmorHudModule());
        moduleManager.register(new PotionHudModule());
        moduleManager.register(new ItemCounterHudModule());
        moduleManager.register(new CombatStatsHudModule());
        moduleManager.register(new WaypointsModule());
        moduleManager.register(new MaceHudModule());
        moduleManager.register(new RadarHudModule());
        moduleManager.register(new BreadcrumbsModule());
        moduleManager.register(new HitboxColorModule());
        moduleManager.register(new DurabilityAlertModule());
        moduleManager.register(new PaperDollModule());
        moduleManager.register(new ClearDespawnModule());
        moduleManager.register(new BiomeClockHudModule());
        moduleManager.register(new KeystrokesHudModule());
        moduleManager.register(new DirectionHudModule());
        moduleManager.register(new SpeedometerHudModule());
        moduleManager.register(new SaturationHudModule());
        moduleManager.register(new HorseStatsHudModule());
        moduleManager.register(new BeehiveInfoModule());
        moduleManager.register(new MapTooltipModule());
        moduleManager.register(new NoFogModule());
        moduleManager.register(new BetterHurtCamModule());
        moduleManager.register(new NoBobbingModule());
        moduleManager.register(new AspectRatioModule());
        moduleManager.register(new FreeLookModule());
        moduleManager.register(new SmoothZoomScrollModule());
        moduleManager.register(new ParticleLimiterModule());
        moduleManager.register(new EntityCullingModule());
        moduleManager.register(new FastChestModule());
        moduleManager.register(new WeatherParticlesOffModule());
        moduleManager.register(new ElytraDurabilityAlertModule());
        moduleManager.register(new VillagerTradePeekModule());
        moduleManager.register(new SpawnerRadiusPreviewModule());
        moduleManager.register(new ChunkBorderToggleModule());
        moduleManager.register(new LightLevelOverlayModule());

        // Player
        moduleManager.register(new AutoSprintModule());
        moduleManager.register(new SafeWalkModule());
        moduleManager.register(new FastPlaceModule());
        moduleManager.register(new AutoToolModule());
        moduleManager.register(new AutoEatModule());
        moduleManager.register(new AutoFishModule());
        moduleManager.register(new NoFallModule());
        moduleManager.register(new HotbarRefillModule());
        moduleManager.register(new QuickSortModule());

        // Movement
        moduleManager.register(new StepModule());
        moduleManager.register(new FlightModule());
        moduleManager.register(new ElytraCruiseModule());
        moduleManager.register(new TimerModule());
        moduleManager.register(new SpeedModule());
        moduleManager.register(new VelocityModule());
        moduleManager.register(new AutoWalkModule());

        // Combat
        moduleManager.register(new AutoTotemModule());
        moduleManager.register(new AutoDoubleHandModule());
        moduleManager.register(new AutoArmorModule());
        moduleManager.register(new ElytraSwapModule());
        moduleManager.register(new ReachModule());
        moduleManager.register(new KillAuraModule());
        moduleManager.register(new TriggerBotModule());
        moduleManager.register(new AimAssistModule());
        moduleManager.register(new CriticalsModule());
        moduleManager.register(new AutoClickerModule());
        moduleManager.register(new AutoJumpResetModule());
        moduleManager.register(new NoHitDelayModule());
        moduleManager.register(new ShieldBreakerModule());
        moduleManager.register(new MaceSwapModule());
        moduleManager.register(new MaceWindChargeComboModule());

        // World
        moduleManager.register(new XrayModule());
        moduleManager.register(new NukerModule());
        moduleManager.register(new ScaffoldModule());
        moduleManager.register(new AutoMineModule());
        moduleManager.register(new ChunkFinderModule());
        moduleManager.register(new WindChunkFinderV2Module());
        moduleManager.register(new SuspiciousEspModule());
        moduleManager.register(new SpawnerNotifierModule());
        moduleManager.register(new MotionScannerModule());
        moduleManager.register(new HiddenLightFinderModule());
        moduleManager.register(new SeedMinerModule());
        moduleManager.register(new AutoDebrisMinerModule());
        moduleManager.register(new AutoFarmModule());
        moduleManager.register(new AntiGhostBlockModule());
        moduleManager.register(new SeedStructureFinderModule());
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    public FriendManager getFriendManager() {
        return friendManager;
    }

    public MacroManager getMacroManager() {
        return macroManager;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public WorldDataStore getWorldDataStore() {
        return worldDataStore;
    }

    public WaypointManager getWaypointManager() {
        return waypointManager;
    }

    public StashLogManager getStashLogManager() {
        return stashLogManager;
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
