package com.neonclient.module;

import com.neonclient.config.ConfigManager;
import com.neonclient.event.EventBus;
import com.neonclient.friend.FriendManager;
import com.neonclient.macro.MacroManager;
import com.neonclient.module.impl.misc.ToastControlModule;
import com.neonclient.module.impl.render.ClearDespawnModule;
import com.neonclient.module.impl.render.DurabilityAlertModule;
import com.neonclient.module.impl.render.HitboxColorModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.module.impl.render.PaperDollModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class Batch1ModulesTest {
    @Test
    void hitboxColorDistanceAndColorSelection() {
        double dInside = HitboxColorModule.computeEyeDistanceToBox(0.0, 1.5, 0.0, -0.3, 0.0, -0.3, 0.3, 1.8, 0.3);
        assertEquals(0.0, dInside, 1e-6);

        double dRange = HitboxColorModule.computeEyeDistanceToBox(0.0, 1.5, 3.0, -0.3, 0.0, -0.3, 0.3, 1.8, 0.3);
        assertEquals(2.7, dRange, 1e-6);

        assertEquals(0xFF0000FF, HitboxColorModule.selectHitboxColor(true, 10.0, 3.0, 0xFF0000FF, 0xFF00FF00, 0xFFFF0000));
        assertEquals(0xFF00FF00, HitboxColorModule.selectHitboxColor(false, 2.7, 3.0, 0xFF0000FF, 0xFF00FF00, 0xFFFF0000));
        assertEquals(0xFFFF0000, HitboxColorModule.selectHitboxColor(false, 3.2, 3.0, 0xFF0000FF, 0xFF00FF00, 0xFFFF0000));
    }

    @Test
    void toastControlCategoryFiltering() {
        assertTrue(ToastControlModule.shouldBlockCategory("recipe", false, true, false, false, false));
        assertFalse(ToastControlModule.shouldBlockCategory("advancement", false, true, true, false, false));
        assertTrue(ToastControlModule.shouldBlockCategory("system", true, false, false, false, false));
    }

    @Test
    void durabilityAlertMathAndCooldown() {
        assertEquals(10.0, DurabilityAlertModule.computeDurabilityPercent(90, 100), 1e-6);
        assertTrue(DurabilityAlertModule.isLowDurability(86, 100, 15.0));
        assertFalse(DurabilityAlertModule.isLowDurability(50, 100, 15.0));
        assertTrue(DurabilityAlertModule.shouldTriggerAudio(5000L, 0L, 15.0));
        assertFalse(DurabilityAlertModule.shouldTriggerAudio(10000L, 5000L, 15.0));
        assertTrue(DurabilityAlertModule.shouldTriggerAudio(21000L, 5000L, 15.0));
    }

    @Test
    void paperDollSizingAndActivityGate() {
        assertTrue(PaperDollModule.computeBoxWidth(26.0) >= 48);
        assertTrue(PaperDollModule.computeBoxHeight(26.0) >= 70);
        assertTrue(PaperDollModule.shouldShowForActivity(false, false, false, false, false, 0.0));
        assertFalse(PaperDollModule.shouldShowForActivity(true, false, false, false, false, 0.0));
        assertTrue(PaperDollModule.shouldShowForActivity(true, true, false, false, false, 0.0));
        assertTrue(PaperDollModule.shouldShowForActivity(true, false, false, false, false, 0.01));
    }

    @Test
    void clearDespawnCountdownAndBlinkCadence() {
        assertEquals(300.0, ClearDespawnModule.computeRemainingSeconds(0f), 1e-6);
        assertEquals(10.0, ClearDespawnModule.computeRemainingSeconds(5800f), 1e-6);
        assertFalse(ClearDespawnModule.shouldHideForFlash(100f, 20.0, 5.0));
        assertFalse(ClearDespawnModule.shouldHideForFlash(-32768f, 20.0, 5.0));
        assertTrue(ClearDespawnModule.shouldHideForFlash(5800f, 20.0, 5.0));
        assertEquals("4.5s", ClearDespawnModule.formatCountdown(4.5));
        assertEquals("18s", ClearDespawnModule.formatCountdown(18.0));
        assertEquals(0xFFFF4444, ClearDespawnModule.selectTimerColor(3.0, 5.0));
        assertEquals(0xFFF59E0B, ClearDespawnModule.selectTimerColor(12.0, 5.0));
    }

    @Test
    void configManagerConsumesLauncherProfileOverrideCaseInsensitively(@TempDir Path tempDir) throws Exception {
        EventBus bus = new EventBus();
        ModuleManager mm = new ModuleManager(bus);
        mm.register(new HudModule());
        ConfigManager cm = new ConfigManager(tempDir, mm, new FriendManager(), new MacroManager());
        cm.seedStarterProfiles();

        Path overrideFile = tempDir.resolve("launcher-profile.json");
        Files.writeString(overrideFile, "{\"activeProfile\":\"smp\"}", StandardCharsets.UTF_8);

        String consumed = cm.consumeLauncherProfileOverride();
        assertEquals("SMP", consumed);
        assertEquals("SMP", cm.getActiveProfile());
        assertFalse(Files.exists(overrideFile), "launcher-profile.json must be deleted after consumption");
        assertTrue(mm.get(HudModule.class).isEnabled(), "SMP starter profile enables HUD");
    }
}
