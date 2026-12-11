package com.neonclient.util;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Pure-Java rolling-window CPS, combo counter, and sprint-reset timing tracker for
 * {@link com.neonclient.module.impl.render.CombatStatsHudModule}.
 */
public class CpsComboTracker {
    public static final long CPS_WINDOW_MS = 1000L;
    public static final long COMBO_TIMEOUT_MS = 4000L;
    public static final long SPRINT_RESET_WINDOW_MS = 350L;

    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();

    private int combo;
    private int lastTargetId = -1;
    private long lastHitMs;
    private long lastSprintResetMs;

    public void recordLeftClick(long nowMs) {
        leftClicks.addLast(nowMs);
        prune(leftClicks, nowMs);
    }

    public void recordRightClick(long nowMs) {
        rightClicks.addLast(nowMs);
        prune(rightClicks, nowMs);
    }

    public int getLeftCps(long nowMs) {
        prune(leftClicks, nowMs);
        return leftClicks.size();
    }

    public int getRightCps(long nowMs) {
        prune(rightClicks, nowMs);
        return rightClicks.size();
    }

    public void recordHit(int targetEntityId, long nowMs) {
        if (targetEntityId != lastTargetId || nowMs - lastHitMs > COMBO_TIMEOUT_MS) {
            combo = 1;
        } else {
            combo++;
        }
        lastTargetId = targetEntityId;
        lastHitMs = nowMs;
    }

    public void recordSelfDamaged() {
        combo = 0;
        lastTargetId = -1;
    }

    public int getCombo(long nowMs) {
        if (combo > 0 && nowMs - lastHitMs > COMBO_TIMEOUT_MS) {
            combo = 0;
            lastTargetId = -1;
        }
        return combo;
    }

    public void recordSprintReset(long nowMs) {
        lastSprintResetMs = nowMs;
    }

    public boolean isSprintResetActive(long nowMs) {
        return lastSprintResetMs > 0L && nowMs - lastSprintResetMs <= SPRINT_RESET_WINDOW_MS;
    }

    public void reset() {
        leftClicks.clear();
        rightClicks.clear();
        combo = 0;
        lastTargetId = -1;
        lastHitMs = 0L;
        lastSprintResetMs = 0L;
    }

    private static void prune(Deque<Long> timestamps, long nowMs) {
        while (!timestamps.isEmpty() && nowMs - timestamps.peekFirst() > CPS_WINDOW_MS) {
            timestamps.pollFirst();
        }
    }
}
