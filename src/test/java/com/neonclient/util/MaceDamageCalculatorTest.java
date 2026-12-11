package com.neonclient.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MaceDamageCalculatorTest {
    @Test
    void computesPiecewise421ScalingAndDensity() {
        // Below 1.5 blocks -> base damage only
        assertFalse(MaceDamageCalculator.isSmashReady(1.5));
        assertEquals(6.0, MaceDamageCalculator.computeSmashDamage(1.5, 5), 1e-6);

        // 3 blocks -> 6 + 3*4 = 18
        assertTrue(MaceDamageCalculator.isSmashReady(3.0));
        assertEquals(18.0, MaceDamageCalculator.computeSmashDamage(3.0, 0), 1e-6);

        // 8 blocks -> 6 + 12 + 5*2 = 28
        assertEquals(28.0, MaceDamageCalculator.computeSmashDamage(8.0, 0), 1e-6);

        // 12 blocks with Density V -> 6 + 22 + 4 + (0.5 * 5 * 12) = 62
        assertEquals(62.0, MaceDamageCalculator.computeSmashDamage(12.0, 5), 1e-6);

        assertEquals(60, MaceDamageCalculator.breachArmorReductionPercent(4));
    }
}
