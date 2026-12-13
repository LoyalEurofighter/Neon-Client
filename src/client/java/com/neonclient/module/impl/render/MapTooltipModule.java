package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.RenderTooltipEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.MapIdComponent;
import net.minecraft.item.FilledMapItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.map.MapState;

/** Feature #29: Renders a miniature 64x64 / 128x128 pixel preview when hovering a filled map in inventory. */
public class MapTooltipModule extends Module {
    public final NumberSetting previewSize = addSetting(
            new NumberSetting("PreviewSize", "Miniature map size in pixels (64 or 128)", 64.0, 64.0, 128.0, 64.0)
    );
    public final BooleanSetting hideVanilla = addSetting(
            new BooleanSetting("HideVanilla", "Replace vanilla text tooltip with map preview", true)
    );

    public MapTooltipModule() {
        super("MapTooltip", "Renders a miniature preview when hovering filled maps in your inventory", Category.RENDER);
    }

    /** Converts a 128x128 map color byte into an opaque ARGB color (0 = transparent/unexplored). */
    public static int mapColorByteToArgb(byte colorByte) {
        int unsigned = colorByte & 0xFF;
        if (unsigned < 4) {
            return 0;
        }
        return MapColor.getRenderColor(unsigned);
    }

    @EventHandler
    private void onRenderTooltip(RenderTooltipEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) return;
        ItemStack stack = event.getStack();
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof FilledMapItem)) {
            return;
        }
        MapIdComponent mapId = stack.get(DataComponentTypes.MAP_ID);
        if (mapId == null) return;
        MapState state = mc.world.getMapState(mapId);
        if (state == null || state.colors == null || state.colors.length < 128 * 128) {
            return;
        }

        int size = previewSize.getInt() >= 128 ? 128 : 64;
        int step = size == 128 ? 1 : 2;
        int pad = 5;
        int header = 12;
        int panelW = size + pad * 2;
        int panelH = size + header + pad * 2;

        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        int x = event.getMouseX() + 12;
        int y = event.getMouseY() - 12;
        if (x + panelW > screenW - 4) x = Math.max(4, event.getMouseX() - panelW - 12);
        if (y + panelH > screenH - 4) y = Math.max(4, screenH - panelH - 4);
        if (y < 4) y = 4;

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        DrawContext ctx = event.getContext();
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, panelW, panelH, accent, false);
        String label = "Map #" + mapId.id() + (state.locked ? " [Locked]" : "");
        ctx.drawTextWithShadow(mc.textRenderer, label, x + pad, y + 4, 0xFFF5F8FC);

        int mapX = x + pad;
        int mapY = y + pad + header;
        ctx.fill(mapX, mapY, mapX + size, mapY + size, 0xFF1E1B16);
        for (int my = 0; my < 128; my += step) {
            int py = mapY + (my / step);
            for (int mx = 0; mx < 128; mx += step) {
                int argb = mapColorByteToArgb(state.colors[my * 128 + mx]);
                if (argb != 0) {
                    int px = mapX + (mx / step);
                    ctx.fill(px, py, px + 1, py + 1, argb);
                }
            }
        }

        if (hideVanilla.get()) {
            event.cancel();
        }
    }
}
