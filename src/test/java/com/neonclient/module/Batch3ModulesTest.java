package com.neonclient.module;

import com.neonclient.command.CommandManager;
import com.neonclient.module.impl.combat.AutoTotemModule;
import com.neonclient.module.impl.combat.MaceWindChargeComboModule;
import com.neonclient.module.impl.misc.AntiAfkModule;
import com.neonclient.module.impl.misc.LegitAutoToolModule;
import com.neonclient.module.impl.movement.VelocityModule;
import com.neonclient.module.impl.player.AutoEatModule;
import com.neonclient.module.impl.render.ElytraDurabilityAlertModule;
import com.neonclient.module.impl.render.EntityCullingModule;
import com.neonclient.module.impl.render.LightLevelOverlayModule;
import com.neonclient.module.impl.render.ParticleLimiterModule;
import com.neonclient.module.impl.render.SpawnerRadiusPreviewModule;
import com.neonclient.module.impl.world.ScaffoldModule;
import com.neonclient.module.impl.world.SeedStructureFinderModule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-Java unit tests for Batch 3 (#41-#65) command helpers, performance guards,
 * SMP utilities, and anticheat-lab / experimental modules.
 */
class Batch3ModulesTest {
    @Test
    void calcExpressionEvaluatorHandlesArithmeticAndParentheses() {
        assertEquals(14.0, CommandManager.evaluateCalcExpression("2 + 3 * 4"), 1e-6);
        assertEquals(20.0, CommandManager.evaluateCalcExpression("(2 + 3) * 4"), 1e-6);
        assertEquals(12.5, CommandManager.evaluateCalcExpression("100 / 8"), 1e-6);
        assertEquals(-5.0, CommandManager.evaluateCalcExpression("-2 - 3"), 1e-6);
    }

    @Test
    void particleLimiterCapsPerSecond() {
        assertFalse(ParticleLimiterModule.shouldDrop(10, 50));
        assertTrue(ParticleLimiterModule.shouldDrop(50, 50));
        assertTrue(ParticleLimiterModule.shouldDrop(75, 50));
    }

    @Test
    void entityCullingRespectsDistanceThreshold() {
        assertFalse(EntityCullingModule.shouldCullByDistance(100.0, 24.0, false));
        assertTrue(EntityCullingModule.shouldCullByDistance(900.0, 24.0, false));
        assertFalse(EntityCullingModule.shouldCullByDistance(900.0, 24.0, true));
    }

    @Test
    void legitAutoToolDurabilityGuardProtectsLowDurabilityTools() {
        assertTrue(LegitAutoToolModule.isBelowDurabilityGuard(96, 100, 5));
        assertFalse(LegitAutoToolModule.isBelowDurabilityGuard(50, 100, 5));
        assertFalse(LegitAutoToolModule.isBelowDurabilityGuard(0, 0, 5));
    }

    @Test
    void scaffoldSmoothAngleInterpolatesAndWraps() {
        assertEquals(45.0f, ScaffoldModule.smoothAngle(0.0f, 90.0f, 0.5), 1e-4f);
        assertEquals(180.0f, ScaffoldModule.smoothAngle(175.0f, -175.0f, 0.5), 1e-4f);
    }

    @Test
    void elytraDurabilityAlertDetectsWarningAndCriticalThresholds() {
        assertTrue(ElytraDurabilityAlertModule.isElytraCritical(420, 432, 15));
        assertFalse(ElytraDurabilityAlertModule.isElytraCritical(100, 432, 15));
    }

    @Test
    void spawnerRadiusPreviewChecksActivationRange() {
        assertTrue(SpawnerRadiusPreviewModule.isWithinActivationRange(10, 0, 0));
        assertFalse(SpawnerRadiusPreviewModule.isWithinActivationRange(20, 0, 0));
    }

    @Test
    void lightLevelOverlayClassifiesSpawnableTiles() {
        assertEquals(2, LightLevelOverlayModule.classifySpawnRisk(0, 0));
        assertEquals(1, LightLevelOverlayModule.classifySpawnRisk(0, 12));
        assertEquals(0, LightLevelOverlayModule.classifySpawnRisk(8, 12));
    }

    @Test
    void autoTotemAndAutoEatAndVelocityHelpersWork() {
        assertTrue(AutoTotemModule.shouldEquipTotem(true, 20f, 10f));
        assertTrue(AutoTotemModule.shouldEquipTotem(false, 10f, 12f));
        assertFalse(AutoTotemModule.shouldEquipTotem(false, 16f, 12f));

        assertTrue(AutoEatModule.shouldEat(12, 14, 20f, 10f, false));
        assertTrue(AutoEatModule.shouldEat(20, 14, 8f, 10f, true));
        assertFalse(AutoEatModule.shouldEat(20, 14, 8f, 10f, false));

        assertEquals(0.5, VelocityModule.scaleComponent(1.0, 50.0), 1e-6);
        assertEquals(0.0, VelocityModule.scaleComponent(1.0, 0.0), 1e-6);
    }

    @Test
    void maceComboAndAntiAfkHelpersWork() {
        assertEquals(MaceWindChargeComboModule.Stage.HOLDING_MACE,
                MaceWindChargeComboModule.nextStageAfterDelay(MaceWindChargeComboModule.Stage.WAITING_FOR_MACE_SWAP, 0, true));
        assertEquals(MaceWindChargeComboModule.Stage.IDLE,
                MaceWindChargeComboModule.nextStageAfterDelay(MaceWindChargeComboModule.Stage.WAITING_FOR_MACE_SWAP, 0, false));

        assertEquals(30_000L, AntiAfkModule.computeNextDelayMs(30, 60, 0.0));
        assertEquals(45_000L, AntiAfkModule.computeNextDelayMs(30, 60, 0.5));
        assertEquals(60_000L, AntiAfkModule.computeNextDelayMs(30, 60, 1.0));
    }

    @Test
    void seedStructureFinderIsDeterministic() {
        List<SeedStructureFinderModule.PredictedStructure> run1 =
                SeedStructureFinderModule.locateGridStructures(123456789L, 0, 0, 64, SeedStructureFinderModule.StructureType.TRIAL_CHAMBER);
        List<SeedStructureFinderModule.PredictedStructure> run2 =
                SeedStructureFinderModule.locateGridStructures(123456789L, 0, 0, 64, SeedStructureFinderModule.StructureType.TRIAL_CHAMBER);
        assertEquals(run1, run2);
        assertFalse(run1.isEmpty(), "Should find Trial Chambers within 64 chunks");

        List<SeedStructureFinderModule.PredictedStructure> strongholds =
                SeedStructureFinderModule.locateStrongholds(123456789L, 0, 0, 4096);
        assertFalse(strongholds.isEmpty(), "Should locate inner-ring strongholds within 4096 blocks");
    }
}
