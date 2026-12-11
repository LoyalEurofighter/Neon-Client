package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.RenderTooltipEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;

/**
 * Render module: renders a 9x3 grid preview of Shulker Box contents ({@link DataComponentTypes#CONTAINER})
 * when hovering a Shulker Box in any inventory screen.
 */
public class ShulkerPeekModule extends Module {
    private static final int COLS = 9;
    private static final int ROWS = 3;
    private static final int SLOT_SIZE = 18;
    private static final int PADDING = 6;
    private static final int HEADER_H = 14;

    private final BooleanSetting showEmpty = addSetting(
            new BooleanSetting("ShowEmpty", "Show the preview grid even for empty Shulker Boxes", false)
    );
    private final BooleanSetting hideVanillaTooltip = addSetting(
            new BooleanSetting("HideVanilla", "Replace the vanilla text tooltip with the grid preview", true)
    );

    public ShulkerPeekModule() {
        super("ShulkerPeek", "Renders a 9x3 inventory preview when hovering over a Shulker Box", Category.RENDER);
    }

    @EventHandler
    private void onRenderTooltip(RenderTooltipEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null) {
            return;
        }
        ItemStack stack = event.getStack();
        if (!isShulkerBox(stack)) {
            return;
        }
        ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
        DefaultedList<ItemStack> items = DefaultedList.ofSize(COLS * ROWS, ItemStack.EMPTY);
        boolean hasAny = false;
        if (container != null) {
            container.copyTo(items);
            for (ItemStack s : items) {
                if (!s.isEmpty()) {
                    hasAny = true;
                    break;
                }
            }
        }
        if (!hasAny && !showEmpty.get()) {
            return;
        }

        DrawContext ctx = event.getContext();
        int panelW = COLS * SLOT_SIZE + PADDING * 2;
        int panelH = HEADER_H + ROWS * SLOT_SIZE + PADDING * 2;

        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        int x = event.getMouseX() + 12;
        int y = event.getMouseY() - 12;
        if (x + panelW > screenW - 4) {
            x = Math.max(4, event.getMouseX() - panelW - 12);
        }
        if (y + panelH > screenH - 4) {
            y = Math.max(4, screenH - panelH - 4);
        }
        if (y < 4) {
            y = 4;
        }

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, panelW, panelH, accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, stack.getName(), x + PADDING + 2, y + PADDING, 0xFFF5F8FC);

        int gridX = x + PADDING;
        int gridY = y + PADDING + HEADER_H;
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int sx = gridX + col * SLOT_SIZE;
                int sy = gridY + row * SLOT_SIZE;
                ctx.fill(sx, sy, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, 0x660B0F17);
                RenderUtils.drawBorder(ctx, sx, sy, SLOT_SIZE - 1, SLOT_SIZE - 1, 0x44FFFFFF);
                ItemStack slotStack = items.get(row * COLS + col);
                if (!slotStack.isEmpty()) {
                    ctx.drawItem(slotStack, sx + 1, sy + 1);
                    ctx.drawStackOverlay(mc.textRenderer, slotStack, sx + 1, sy + 1);
                }
            }
        }

        if (hideVanillaTooltip.get()) {
            event.cancel();
        }
    }

    private static boolean isShulkerBox(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            return block instanceof ShulkerBoxBlock;
        }
        return false;
    }
}
