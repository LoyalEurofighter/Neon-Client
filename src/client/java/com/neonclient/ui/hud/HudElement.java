package com.neonclient.ui.hud;

import com.neonclient.NeonClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Contract for any draggable, snap-aligned in-game HUD widget managed by {@link HudRegistry},
 * rendered by {@link HudRenderer}, and positioned via {@link HudEditorScreen}.
 */
public interface HudElement {
    /** Stable unique identifier (e.g. {@code "watermark"}, {@code "target_hud"}). */
    String getId();

    /** Human-readable name displayed in the HUD Editor. */
    String getDisplayName();

    /** Current X position in scaled screen pixels. */
    int getX(MinecraftClient mc);

    /** Current Y position in scaled screen pixels. */
    int getY(MinecraftClient mc);

    /** Persists a new position in scaled screen pixels (typically into module settings). */
    void setPosition(int x, int y);

    /** Current rendered width in scaled screen pixels. */
    int getWidth(MinecraftClient mc, NeonClient client);

    /** Current rendered height in scaled screen pixels. */
    int getHeight(MinecraftClient mc, NeonClient client);

    /**
     * Whether this element should render during live gameplay.
     * Implementations must gate on their backing module being enabled so Panic hides them automatically.
     */
    boolean isVisible(MinecraftClient mc, NeonClient client);

    /**
     * Whether this element should appear as a draggable preview box inside {@link HudEditorScreen}.
     * Defaults to {@link #isVisible(MinecraftClient, NeonClient)}, but conditional widgets (such as
     * TargetHUD) can override this to stay editable even when no live target is present.
     */
    default boolean isEditable(MinecraftClient mc, NeonClient client) {
        return isVisible(mc, client);
    }

    /**
     * Renders the widget at its current position.
     *
     * @param preview {@code true} when rendered inside {@link HudEditorScreen}, allowing widgets
     *                to display placeholder/sample content when live data is unavailable.
     */
    void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview);
}
