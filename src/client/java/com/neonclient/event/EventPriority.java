package com.neonclient.event;

/**
 * Execution priority for {@link EventHandler} listeners.
 * Listeners with higher priority run before listeners with lower priority.
 */
public enum EventPriority {
    HIGHEST(200),
    HIGH(100),
    NORMAL(0),
    LOW(-100),
    LOWEST(-200);

    private final int weight;

    EventPriority(int weight) {
        this.weight = weight;
    }

    public int getWeight() {
        return weight;
    }
}
