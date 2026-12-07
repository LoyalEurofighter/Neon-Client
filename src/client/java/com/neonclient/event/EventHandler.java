package com.neonclient.event;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a single-parameter method as an {@link EventBus} listener.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface EventHandler {
    EventPriority priority() default EventPriority.NORMAL;

    /**
     * When true, the listener is still invoked even if a higher-priority
     * listener cancelled a {@link CancellableEvent}.
     */
    boolean receiveCancelled() default false;
}
