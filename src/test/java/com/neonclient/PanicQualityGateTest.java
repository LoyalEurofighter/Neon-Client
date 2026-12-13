package com.neonclient;

import com.neonclient.event.EventBus;
import com.neonclient.module.Module;
import com.neonclient.module.ModuleManager;
import com.neonclient.module.impl.misc.ToastControlModule;
import com.neonclient.module.impl.render.ArmorHudModule;
import com.neonclient.module.impl.render.BreadcrumbsModule;
import com.neonclient.module.impl.render.ClearDespawnModule;
import com.neonclient.module.impl.render.CombatStatsHudModule;
import com.neonclient.module.impl.render.CustomCrosshairModule;
import com.neonclient.module.impl.render.DurabilityAlertModule;
import com.neonclient.module.impl.render.HitboxColorModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.module.impl.render.ItemCounterHudModule;
import com.neonclient.module.impl.render.MaceHudModule;
import com.neonclient.module.impl.render.PaperDollModule;
import com.neonclient.module.impl.render.PotionHudModule;
import com.neonclient.module.impl.render.RadarHudModule;
import com.neonclient.module.impl.render.ShulkerPeekModule;
import com.neonclient.module.impl.render.TargetHudModule;
import com.neonclient.module.impl.render.TimeWeatherModule;
import com.neonclient.module.impl.render.ViewModelModule;
import com.neonclient.module.impl.render.WaypointsModule;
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
