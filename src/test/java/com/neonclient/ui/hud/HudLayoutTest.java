package com.neonclient.ui.hud;

import com.neonclient.NeonClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HudLayoutTest {
    @Test
    void clampsToScreenBounds() {
        assertEquals(2, HudLayout.clampX(-50, 100, 640));
        assertEquals(538, HudLayout.clampX(900, 100, 640));
        assertEquals(2, HudLayout.clampY(-20, 40, 360));
        assertEquals(318, HudLayout.clampY(500, 40, 360));
    }

    @Test
    void snapsToScreenMarginAndCenterline() {
        // Near left margin (6px)
        HudLayout.SnapResult leftSnap = HudLayout.snap(9, 100, 80, 20, 640, 360, List.of(), 5);
        assertEquals(6, leftSnap.x());
        assertTrue(leftSnap.guides().stream().anyMatch(g -> g.vertical() && g.position() == 6));

        // Near horizontal center (320px -> center of 80px widget is x=280)
        HudLayout.SnapResult centerSnap = HudLayout.snap(283, 168, 80, 20, 640, 360, List.of(), 5);
        assertEquals(280, centerSnap.x());
        assertEquals(170, centerSnap.y());
        assertEquals(2, centerSnap.guides().size());
    }

    @Test
    void snapsToSiblingEdges() {
        HudLayout.Rect sibling = new HudLayout.Rect(50, 40, 100, 20);
        // Align left edge to sibling's left edge (50) and top edge to sibling's bottom edge (60)
        HudLayout.SnapResult res = HudLayout.snap(53, 63, 80, 20, 640, 360, List.of(sibling), 5);
        assertEquals(50, res.x());
        assertEquals(60, res.y());
    }

    @Test
    void registryPreservesOrderAndRejectsDuplicates() {
        HudRegistry registry = new HudRegistry();
        HudElement first = dummy("first");
        HudElement second = dummy("second");
        registry.register(first);
        registry.register(second);

        assertEquals(2, registry.size());
        assertSame(first, registry.get("first"));
        assertEquals(List.of(first, second), registry.getElements());
        assertThrows(IllegalArgumentException.class, () -> registry.register(dummy("first")));
        assertThrows(IllegalArgumentException.class, () -> registry.register(dummy("   ")));
    }

    private static HudElement dummy(String id) {
        return new HudElement() {
            @Override public String getId() { return id; }
            @Override public String getDisplayName() { return id; }
            @Override public int getX(MinecraftClient mc) { return 0; }
            @Override public int getY(MinecraftClient mc) { return 0; }
            @Override public void setPosition(int x, int y) {}
            @Override public int getWidth(MinecraftClient mc, NeonClient client) { return 10; }
            @Override public int getHeight(MinecraftClient mc, NeonClient client) { return 10; }
            @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { return true; }
            @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) {}
        };
    }
}
