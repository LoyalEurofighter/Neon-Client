package com.neonclient;

import com.neonclient.event.EventBus;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.misc.AutoGGModule;
import com.neonclient.module.impl.misc.ChatCopyButtonModule;
import com.neonclient.module.impl.misc.ChatSearchModule;
import com.neonclient.module.impl.misc.DeathCoordsChatModule;
import com.neonclient.module.impl.misc.MentionAlertModule;
import com.neonclient.module.impl.misc.ToastControlModule;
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
import com.neonclient.module.impl.render.HudModule;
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
import com.neonclient.module.impl.render.ChunkBorderToggleModule;
import com.neonclient.module.impl.render.ElytraDurabilityAlertModule;
import com.neonclient.module.impl.render.EntityCullingModule;
import com.neonclient.module.impl.render.FastChestModule;
import com.neonclient.module.impl.render.LightLevelOverlayModule;
import com.neonclient.module.impl.render.ParticleLimiterModule;
import com.neonclient.module.impl.render.SpawnerRadiusPreviewModule;
import com.neonclient.module.impl.render.TargetHudModule;
import com.neonclient.module.impl.render.TimeWeatherModule;
import com.neonclient.module.impl.render.ViewModelModule;
import com.neonclient.module.impl.render.VillagerTradePeekModule;
import com.neonclient.module.impl.render.WaypointsModule;
import com.neonclient.module.impl.render.WeatherParticlesOffModule;
import com.neonclient.module.impl.world.SeedStructureFinderModule;
import com.neonclient.util.RenderEnvironmentState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Quality gate: verifies that Panic ({@link ModuleManager#disableAll()}) cleanly disables all
 * newly added visual/HUD modules and resets render-scoped environment overrides.
 */
class PanicQualityGateTest {
    @Test
    void panicDisablesAllVisualAndHudModulesAndResetsRenderOverrides() {
        EventBus bus = new EventBus();
        ModuleManager mm = new ModuleManager(bus);

        mm.register(new HudModule());
        mm.register(new TargetHudModule());
        mm.register(new ArmorHudModule());
        mm.register(new PotionHudModule());
        mm.register(new ItemCounterHudModule());
        mm.register(new CombatStatsHudModule());
        mm.register(new MaceHudModule());
        mm.register(new RadarHudModule());
        mm.register(new ShulkerPeekModule());
        mm.register(new TimeWeatherModule());
        mm.register(new ViewModelModule());
        mm.register(new CustomCrosshairModule());
        mm.register(new WaypointsModule());
        mm.register(new BreadcrumbsModule());
        mm.register(new HitboxColorModule());
        mm.register(new ToastControlModule());
        mm.register(new DurabilityAlertModule());
        mm.register(new PaperDollModule());
        mm.register(new ClearDespawnModule());
        mm.register(new DeathCoordsChatModule());
        mm.register(new BiomeClockHudModule());
        mm.register(new KeystrokesHudModule());
        mm.register(new DirectionHudModule());
        mm.register(new SpeedometerHudModule());
        mm.register(new SaturationHudModule());
        mm.register(new HorseStatsHudModule());
        mm.register(new BeehiveInfoModule());
        mm.register(new MapTooltipModule());
        mm.register(new NoFogModule());
        mm.register(new BetterHurtCamModule());
        mm.register(new NoBobbingModule());
        mm.register(new AspectRatioModule());
        mm.register(new SmoothZoomScrollModule());
        mm.register(new ChatSearchModule());
        mm.register(new ChatCopyButtonModule());
        mm.register(new MentionAlertModule());
        mm.register(new AutoGGModule());
        mm.register(new ParticleLimiterModule());
        mm.register(new EntityCullingModule());
        mm.register(new FastChestModule());
        mm.register(new WeatherParticlesOffModule());
        mm.register(new ElytraDurabilityAlertModule());
        mm.register(new VillagerTradePeekModule());
        mm.register(new SpawnerRadiusPreviewModule());
        mm.register(new ChunkBorderToggleModule());
        mm.register(new LightLevelOverlayModule());
        mm.register(new SeedStructureFinderModule());

        for (Module m : mm.getAll()) {
            mm.setEnabled(m, true);
            assertTrue(m.isEnabled(), m.getName() + " should be enabled");
        }

        // Trigger Panic
        mm.disableAll();

        assertTrue(mm.getEnabledModules().isEmpty(), "All modules must be disabled after Panic");
        RenderEnvironmentState.enterRenderScope();
        try {
            assertFalse(RenderEnvironmentState.isTimeOverrideActive());
            assertFalse(RenderEnvironmentState.isWeatherOverrideActive());
            assertFalse(RenderEnvironmentState.shouldSuppressPrecipitation());
        } finally {
            RenderEnvironmentState.exitRenderScope();
        }
    }
}
