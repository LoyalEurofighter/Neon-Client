package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.RenderTooltipEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.NonNbtCache;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;

import java.util.ArrayList;
import java.util.List;

/**
 * Render module: renders a 9x3 grid preview of Shulker Box contents ({@link DataComponentTypes#CONTAINER})
 * when hovering a Shulker Box in any inventory screen, with non-NBT fallbacks (session opened-container
 * cache + server LORE parser) for servers that strip CONTAINER components.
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
    private final BooleanSetting nonNbtFallback = addSetting(
            new BooleanSetting("NonNbtFallback", "Use opened-shulker cache and LORE fallback when server strips NBT", true)
    );

    public ShulkerPeekModule() {
        super("ShulkerPeek", "Renders a 9x3 inventory preview when hovering over a Shulker Box", Category.RENDER);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (!nonNbtFallback.get()) return;
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen == null) return;
        if (!(mc.player.currentScreenHandler instanceof ShulkerBoxScreenHandler handler)) return;

        DefaultedList<ItemStack> snapshot = DefaultedList.ofSize(COLS * ROWS, ItemStack.EMPTY);
        boolean any = false;
        int limit = Math.min(COLS * ROWS, handler.slots.size());
        for (int i = 0; i < limit; i++) {
            ItemStack s = handler.slots.get(i).getStack();
            if (!s.isEmpty()) {
                snapshot.set(i, s.copy());
                any = true;
            }
        }
        if (any) {
            String title = mc.currentScreen.getTitle() != null ? mc.currentScreen.getTitle().getString() : "";
            // Cache under generic shulker key by title so hovering the matching box works without CONTAINER NBT
            NonNbtCache.putShulkerSnapshot(NonNbtCache.buildShulkerKey("shulker_box", title), snapshot);
        }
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
        boolean fromCache = false;
        if (container != null) {
            container.copyTo(items);
            for (ItemStack s : items) {
                if (!s.isEmpty()) {
                    hasAny = true;
                    break;
                }
            }
        }

        if (!hasAny && nonNbtFallback.get()) {
            String title = stack.getName().getString();
            String blockId = stack.getItem() instanceof BlockItem bi
                    ? Registries.BLOCK.getId(bi.getBlock()).toString() : "shulker_box";
            DefaultedList<ItemStack> cached = NonNbtCache.getShulkerSnapshot(NonNbtCache.buildShulkerKey(blockId, title));
            if (cached == null) {
                cached = NonNbtCache.getShulkerSnapshot(NonNbtCache.buildShulkerKey("shulker_box", title));
            }
            if (cached != null) {
                for (int i = 0; i < Math.min(items.size(), cached.size()); i++) {
                    items.set(i, cached.get(i));
                    if (!cached.get(i).isEmpty()) hasAny = true;
                }
                fromCache = hasAny;
            }
        }

        // Lore fallback when server strips CONTAINER NBT and renders contents in Lore
        if (!hasAny && nonNbtFallback.get()) {
            LoreComponent lore = stack.get(DataComponentTypes.LORE);
            if (lore != null && !lore.lines().isEmpty()) {
                List<String> raw = new ArrayList<>();
                for (Text t : lore.lines()) raw.add(t.getString());
                List<String> parsed = NonNbtCache.parseShulkerLoreLines(raw);
                if (!parsed.isEmpty()) {
                    renderLorePreview(mc, event, stack.getName().getString() + " [Lore]", parsed);
                    if (hideVanillaTooltip.get()) event.cancel();
                    return;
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
        int y = event.getMouseY() - panelH - 8;
        if (x + panelW > screenW - 4) {
            x = Math.max(4, event.getMouseX() - panelW - 12);
        }
        if (y < 4) {
            y = Math.min(screenH - panelH - 4, event.getMouseY() + 18);
        }

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, panelW, panelH, accent, false);
        String header = stack.getName().getString() + (fromCache ? " [Cached]" : "");
        ctx.drawTextWithShadow(mc.textRenderer, header, x + PADDING + 2, y + PADDING, 0xFFF5F8FC);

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

    private void renderLorePreview(MinecraftClient mc, RenderTooltipEvent event, String title, List<String> lines) {
        int maxW = mc.textRenderer.getWidth(title);
        for (String line : lines) {
            maxW = Math.max(maxW, mc.textRenderer.getWidth(line));
        }
        int panelW = maxW + PADDING * 2 + 4;
        int panelH = HEADER_H + lines.size() * 11 + PADDING * 2;
        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        int x = event.getMouseX() + 12;
        int y = event.getMouseY() - panelH - 8;
        if (x + panelW > screenW - 4) x = Math.max(4, event.getMouseX() - panelW - 12);
        if (y < 4) y = Math.min(screenH - panelH - 4, event.getMouseY() + 18);

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        DrawContext ctx = event.getContext();
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, panelW, panelH, accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, title, x + PADDING + 2, y + PADDING, 0xFFF5F8FC);
        int ly = y + PADDING + HEADER_H;
        for (String line : lines) {
            ctx.drawTextWithShadow(mc.textRenderer, line, x + PADDING + 2, ly, 0xFFCBD5E1);
            ly += 11;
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
