package com.neonclient.module;

import com.neonclient.module.impl.misc.AutoGGModule;
import com.neonclient.module.impl.misc.ChatCopyButtonModule;
import com.neonclient.module.impl.misc.ChatSearchModule;
import com.neonclient.module.impl.misc.DeathCoordsChatModule;
import com.neonclient.module.impl.misc.MentionAlertModule;
import com.neonclient.module.impl.render.AspectRatioModule;
import com.neonclient.module.impl.render.BeehiveInfoModule;
import com.neonclient.module.impl.render.BetterHurtCamModule;
import com.neonclient.module.impl.render.BiomeClockHudModule;
import com.neonclient.module.impl.render.DirectionHudModule;
import com.neonclient.module.impl.render.FreeLookModule;
import com.neonclient.module.impl.render.HorseStatsHudModule;
import com.neonclient.module.impl.render.SaturationHudModule;
import com.neonclient.module.impl.render.SmoothZoomScrollModule;
import com.neonclient.module.impl.render.SpeedometerHudModule;
import com.neonclient.ui.clickgui.ClickGuiScreen;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Batch2ModulesTest {
    @Test
    void deathCoordsAndBiomeClockFormatting() {
        String msg = DeathCoordsChatModule.formatDeathMessage(80, 64, -160, "Overworld", true, true);
        assertTrue(msg.contains("80, Y: 64, Z: -160"));
        assertTrue(msg.contains("[Overworld]"));
        assertTrue(msg.contains("Nether: 10, -20"));

        assertEquals("Day 0 · 12:00", BiomeClockHudModule.formatWorldClock(6000L));
        assertEquals("Full Moon", BiomeClockHudModule.formatMoonPhase(0L));
        assertEquals("Cherry Grove", BiomeClockHudModule.prettifyBiomeId("minecraft:cherry_grove"));
    }

    @Test
    void directionSpeedSaturationAndHorseStatsMath() {
        assertEquals("S", DirectionHudModule.getCardinal(0.0f));
        assertEquals("N", DirectionHudModule.getCardinal(180.0f));
        assertEquals("E", DirectionHudModule.getCardinal(-90.0f));

        double bps = SpeedometerHudModule.computeBlocksPerSecond(0.25, 0.0, 0.0, false);
        assertEquals(5.0, bps, 1e-6);
        assertEquals(18.0, SpeedometerHudModule.toKmh(bps), 1e-6);

        assertEquals(0.5f, SaturationHudModule.computeSaturationRatio(10.0f), 1e-6);
        assertTrue(HorseStatsHudModule.attributeToBlocksPerSec(0.3) > 12.0);
        assertTrue(HorseStatsHudModule.jumpStrengthToBlocks(0.9) > 4.0);
    }

    @Test
    void beehiveCameraAndZoomScrollMath() {
        assertEquals(5, BeehiveInfoModule.parseHoneyLevel("5"));
        assertEquals(0, BeehiveInfoModule.parseHoneyLevel("invalid"));
        assertEquals("Bees: 2/3  |  Honey: 4/5", BeehiveInfoModule.formatBeeSummary(2, 4));

        assertEquals(10.0f, BetterHurtCamModule.scaleHurtDegrees(40.0f, 25.0), 1e-5f);
        assertEquals(1.33f, AspectRatioModule.clampRatio(1.33), 1e-5f);
        assertEquals(90.0f, FreeLookModule.clampPitch(120.0f), 1e-5f);
        assertEquals(15.0f, SmoothZoomScrollModule.computeAdjustedFov(25.0f, -10.0, 5.0, 60.0), 1e-5f);
    }

    @Test
    void chatSearchCopyMentionAutoGGAndKeybindSearch() {
        List<String> lines = List.of("Hello world", "Stash at 100 200", "Another line");
        assertEquals(1, ChatSearchModule.filterMessages(lines, "stash", false, 5).size());
        assertEquals(0, ChatSearchModule.filterMessages(lines, "stash", true, 5).size());

        assertEquals("hello", ChatCopyButtonModule.sanitizeCopyText("hello [Copy]", "[Copy]"));

        assertTrue(MentionAlertModule.isMentioned("<Alex> hey LoyalEurofighter come here", "LoyalEurofighter", "loyal", true));
        assertFalse(MentionAlertModule.isMentioned("<LoyalEurofighter> talking to myself", "LoyalEurofighter", "loyal", true));
        assertTrue(MentionAlertModule.isMentioned("<Alex> yo loyal!", "LoyalEurofighter", "loyal", true));

        assertTrue(AutoGGModule.matchesEndTrigger("1st Killer - Alex (5 kills)", ""));
        assertFalse(AutoGGModule.matchesEndTrigger("<Alex> game over bro", ""));
        assertTrue(AutoGGModule.matchesEndTrigger("Match finished!", "match finished"));

        assertTrue(ClickGuiScreen.matchesKeybindQuery("bind:r", "R"));
        assertFalse(ClickGuiScreen.matchesKeybindQuery("bind:r", "NONE"));
        assertTrue(ClickGuiScreen.matchesKeybindQuery("bind:none", "NONE"));
        assertTrue(ClickGuiScreen.matchesKeybindQuery("bind:", "ALT"));
    }
}
