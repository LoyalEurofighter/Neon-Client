package com.neonclient.util;

import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.DisconnectEvent;
import com.neonclient.event.events.PacketEvent;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;

import java.util.Arrays;

/**
 * Estimates server TPS from incoming {@link WorldTimeUpdateS2CPacket} intervals.
 * Thread-safe for Netty I/O packet callbacks.
 */
public class TpsTracker {
    private static final int SAMPLE_SIZE = 20;

    private final float[] samples = new float[SAMPLE_SIZE];
    private int nextIndex = 0;
    private int count = 0;
    private long lastTimeUpdateNanos = -1L;
    private volatile float currentTps = 20.0f;

    public TpsTracker(EventBus eventBus) {
        reset();
        if (eventBus != null) {
            eventBus.subscribe(this);
        }
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof WorldTimeUpdateS2CPacket) {
            recordTickUpdate(System.nanoTime());
        }
    }

    @EventHandler
    private void onDisconnect(DisconnectEvent event) {
        reset();
    }

    /**
     * Records a 20-tick server time update timestamp (package-visible for unit testing).
     */
    public synchronized void recordTickUpdate(long nowNanos) {
        if (lastTimeUpdateNanos > 0L) {
            double elapsedSeconds = (nowNanos - lastTimeUpdateNanos) / 1_000_000_000.0;
            if (elapsedSeconds > 0.05) {
                float sample = (float) Math.max(0.0, Math.min(20.0, 20.0 / elapsedSeconds));
                samples[nextIndex] = sample;
                nextIndex = (nextIndex + 1) % SAMPLE_SIZE;
                if (count < SAMPLE_SIZE) {
                    count++;
                }
                float sum = 0.0f;
                for (int i = 0; i < count; i++) {
                    sum += samples[i];
                }
                currentTps = sum / count;
            }
        }
        lastTimeUpdateNanos = nowNanos;
    }

    public synchronized void reset() {
        Arrays.fill(samples, 20.0f);
        nextIndex = 0;
        count = 0;
        lastTimeUpdateNanos = -1L;
        currentTps = 20.0f;
    }

    public float getTps() {
        return currentTps;
    }
}
