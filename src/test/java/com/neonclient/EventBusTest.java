package com.neonclient;

import com.neonclient.event.CancellableEvent;
import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.EventPriority;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EventBusTest {
    static final class SampleEvent extends CancellableEvent {
    }

    @Test
    void respectsPriorityOrderAndCancellation() {
        EventBus bus = new EventBus();
        List<String> order = new ArrayList<>();

        Object listener = new Object() {
            @EventHandler(priority = EventPriority.LOWEST)
            void onLowest(SampleEvent e) {
                order.add("LOWEST");
            }

            @EventHandler(priority = EventPriority.HIGHEST)
            void onHighest(SampleEvent e) {
                order.add("HIGHEST");
            }

            @EventHandler(priority = EventPriority.NORMAL)
            void onNormal(SampleEvent e) {
                order.add("NORMAL");
                e.cancel();
            }

            @EventHandler(priority = EventPriority.LOW, receiveCancelled = true)
            void onLowReceiveCancelled(SampleEvent e) {
                order.add("LOW_CANCELLED");
            }
        };

        bus.subscribe(listener);
        SampleEvent event = bus.post(new SampleEvent());

        assertTrue(event.isCancelled());
        assertEquals(List.of("HIGHEST", "NORMAL", "LOW_CANCELLED"), order);

        order.clear();
        bus.unsubscribe(listener);
        bus.post(new SampleEvent());
        assertTrue(order.isEmpty());
    }

    @Test
    void isolatesListenerExceptions() {
        EventBus bus = new EventBus();
        List<String> called = new ArrayList<>();

        Object faulty = new Object() {
            @EventHandler(priority = EventPriority.HIGH)
            void boom(SampleEvent e) {
                throw new RuntimeException("boom");
            }

            @EventHandler(priority = EventPriority.LOW)
            void stillRuns(SampleEvent e) {
                called.add("ok");
            }
        };

        bus.subscribe(faulty);
        assertDoesNotThrow(() -> bus.post(new SampleEvent()));
        assertEquals(List.of("ok"), called);
    }
}
