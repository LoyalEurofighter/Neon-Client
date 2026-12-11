package com.neonclient.ui.hud;

import com.neonclient.NeonClient;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Unified drag-and-drop HUD Editor screen backed by {@link HudRegistry} with live snap-alignment
 * guides and widget labels.
 */
public class HudEditorScreen extends Screen {
    private static final int BORDER_IDLE = 0xAA00E5FF;
    private static final int BORDER_ACTIVE = 0xFFFFFFFF;
    private static final int GUIDE_COLOR = 0xAA00E5FF;

    private final Screen parent;
    private HudElement dragging;
    private double dragOffsetX;
    private double dragOffsetY;
    private List<HudLayout.SnapGuide> activeGuides = List.of();

    public HudEditorScreen(Screen parent) {
        super(Text.literal("Neon HUD Editor"));
        this.parent = parent;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0x55000000);

        NeonClient client = NeonClient.getInstance();
        MinecraftClient mc = this.client;
        if (client == null || mc == null) {
            return;
        }

        HudRenderer renderer = client.getHudRenderer();
        renderer.renderEditorPreview(ctx, mc, client);

        // Draw active snap-alignment guide lines while dragging
        if (dragging != null) {
            for (HudLayout.SnapGuide guide : activeGuides) {
                if (guide.vertical()) {
                    ctx.fill(guide.position(), 0, guide.position() + 1, this.height, GUIDE_COLOR);
                } else {
                    ctx.fill(0, guide.position(), this.width, guide.position() + 1, GUIDE_COLOR);
                }
            }
        }

        // Draw interactive outlines and hover/drag labels for all editable elements
        for (HudElement element : renderer.getRegistry().getElements()) {
            if (!element.isEditable(mc, client)) {
                continue;
            }
            int x = element.getX(mc);
            int y = element.getY(mc);
            int w = element.getWidth(mc, client);
            int h = element.getHeight(mc, client);
            boolean active = element == dragging || RenderUtils.isHovered(mouseX, mouseY, x, y, w, h);
            RenderUtils.drawBorder(ctx, x - 1, y - 1, w + 2, h + 2, active ? BORDER_ACTIVE : BORDER_IDLE);

            if (active) {
                String label = element.getDisplayName();
                int lw = this.textRenderer.getWidth(label);
                int ly = y > 14 ? y - 12 : y + h + 3;
                ctx.fill(x - 1, ly - 1, x + lw + 5, ly + 10, 0xCC10141C);
                ctx.drawTextWithShadow(this.textRenderer, label, x + 2, ly + 1, 0xFF00E5FF);
            }
        }

        String hint = "HUD Editor: Drag elements to reposition (auto-snap enabled) | ESC to save & return";
        int hintW = this.textRenderer.getWidth(hint);
        ctx.fill((this.width - hintW) / 2 - 6, this.height - 24, (this.width + hintW) / 2 + 6, this.height - 8, 0xCC10141C);
        ctx.drawTextWithShadow(this.textRenderer, hint, (this.width - hintW) / 2, this.height - 20, 0xFFE8F1F8);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0 || this.client == null) {
            return super.mouseClicked(click, doubled);
        }
        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return false;
        }

        double mx = click.x();
        double my = click.y();
        List<HudElement> elements = neon.getHudRenderer().getRegistry().getElements();
        // Iterate in reverse render order so topmost element wins clicks
        for (int i = elements.size() - 1; i >= 0; i--) {
            HudElement element = elements.get(i);
            if (!element.isEditable(this.client, neon)) {
                continue;
            }
            int x = element.getX(this.client);
            int y = element.getY(this.client);
            int w = element.getWidth(this.client, neon);
            int h = element.getHeight(this.client, neon);
            if (RenderUtils.isHovered(mx, my, x, y, w, h)) {
                dragging = element;
                dragOffsetX = mx - x;
                dragOffsetY = my - y;
                activeGuides = List.of();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (dragging == null || this.client == null) {
            return super.mouseDragged(click, deltaX, deltaY);
        }
        NeonClient neon = NeonClient.getInstance();
        if (neon == null) {
            return false;
        }

        int w = dragging.getWidth(this.client, neon);
        int h = dragging.getHeight(this.client, neon);
        int rawX = (int) Math.round(click.x() - dragOffsetX);
        int rawY = (int) Math.round(click.y() - dragOffsetY);

        List<HudLayout.Rect> siblings = new ArrayList<>();
        for (HudElement other : neon.getHudRenderer().getRegistry().getElements()) {
            if (other == dragging || !other.isEditable(this.client, neon)) {
                continue;
            }
            siblings.add(new HudLayout.Rect(
                    other.getX(this.client),
                    other.getY(this.client),
                    other.getWidth(this.client, neon),
                    other.getHeight(this.client, neon)
            ));
        }

        HudLayout.SnapResult snapped = HudLayout.snap(
                rawX, rawY, w, h, this.width, this.height, siblings, HudLayout.DEFAULT_SNAP_THRESHOLD
        );
        dragging.setPosition(snapped.x(), snapped.y());
        activeGuides = snapped.guides();
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging != null) {
            dragging = null;
            activeGuides = List.of();
            NeonClient neon = NeonClient.getInstance();
            if (neon != null) {
                neon.getConfigManager().scheduleSave();
            }
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public void close() {
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            neon.getConfigManager().save();
        }
        if (this.client != null) {
            this.client.setScreen(parent);
        }
    }
}
