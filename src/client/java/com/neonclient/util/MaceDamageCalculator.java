package com.neonclient.util;

/**
 * Pure-Java MC 1.21+ Mace smash damage calculator implementing piecewise fall-distance scaling:
 * <ul>
 *   <li>Base damage: 6.0 HP (3 hearts)</li>
 *   <li>First 3 blocks of fall: +4.0 HP/block</li>
 *   <li>Next 5 blocks (3..8): +2.0 HP/block</li>
 *   <li>Beyond 8 blocks: +1.0 HP/block</li>
 *   <li>Density enchantment: +0.5 * densityLevel * fallDistance</li>
 *   <li>Smash attack requires fallDistance &gt; 1.5 blocks</li>
 * </ul>
 */
public final class MaceDamageCalculator {
    public static final double BASE_DAMAGE = 6.0;
    public static final double MIN_SMASH_FALL = 1.5;

    private MaceDamageCalculator() {
    }

    public static boolean isSmashReady(double fallDistance) {
        return fallDistance > MIN_SMASH_FALL;
    }

    public static double computeSmashDamage(double fallDistance, int densityLevel) {
        if (fallDistance <= MIN_SMASH_FALL) {
            return BASE_DAMAGE;
        }
        double bonus;
        if (fallDistance <= 3.0) {
            bonus = 4.0 * fallDistance;
        } else if (fallDistance <= 8.0) {
            bonus = 12.0 + 2.0 * (fallDistance - 3.0);
        } else {
            bonus = 22.0 + (fallDistance - 8.0);
        }
        if (densityLevel > 0) {
            bonus += 0.5 * densityLevel * fallDistance;
        }
        return BASE_DAMAGE + bonus;
    }

    /** Breach reduces target armor effectiveness by 15% per level (up to 60% at Breach IV). */
    public static int breachArmorReductionPercent(int breachLevel) {
        return Math.max(0, Math.min(60, breachLevel * 15));
    }
}
