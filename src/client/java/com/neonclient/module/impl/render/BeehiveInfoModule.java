package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.RenderTooltipEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.block.BeehiveBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BeesComponent;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;

/** Feature #28: Renders bee count and honey level badge when hovering over a beehive or bee nest in inventory. */
public class BeehiveInfoModule extends Module {
    public final BooleanSetting hideVanilla = addSetting(
            new BooleanSetting("HideVanilla", "Replace vanilla tooltip instead of rendering beside it", false)
    );

    public BeehiveInfoModule() {
        super("BeehiveInfo", "Shows bee count and honey level when hovering beehives or bee nests", Category.RENDER);
    }

    public static int parseHoneyLevel(String rawHoney) {
        if (rawHoney == null || rawHoney.isBlank()) {
            return 0;
        }
        try {
            return Math.max(0, Math.min(5, Integer.parseInt(rawHoney.trim())));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public static String formatBeeSummary(int bees, int honeyLevel) {
        return "Bees: " + Math.max(0, bees) + "/3  |  Honey: " + Math.max(0, Math.min(5, honeyLevel)) + "/5";
    }

    @EventHandler
    private void onRenderTooltip(RenderTooltipEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null) return;
        ItemStack stack = event.getStack();
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof BeehiveBlock)) {
            return;
        }

        BeesComponent beesComp = stack.get(DataComponentTypes.BEES);
        int bees = beesComp != null ? beesComp.bees().size() : 0;
        BlockStateComponent stateComp = stack.get(DataComponentTypes.BLOCK_STATE);
        int honey = stateComp != null ? parseHoneyLevel(stateComp.properties().get("honey_level")) : 0;

        String title = stack.getName().getString();
        String summary = formatBeeSummary(bees, honey);

        int w = Math.max(mc.textRenderer.getWidth(title), mc.textRenderer.getWidth(summary)) + 14;
        int h = 30;
        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        int x = event.getMouseX() + 12;
        int y = event.getMouseY() - h - 8;
        if (x + w > screenW - 4) x = Math.max(4, event.getMouseX() - w - 12);
        if (y < 4) y = Math.min(screenH - h - 4, event.getMouseY() + 18);

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = honey >= 5 ? 0xFFF59E0B : (hud != null ? hud.accentColor.get() : 0xFFFF3344);

        DrawContext ctx = event.getContext();
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, title, x + 7, y + 5, 0xFFF5F8FC);
        ctx.drawTextWithShadow(mc.textRenderer, summary, x + 7, y + 17, honey >= 5 ? 0xFFFDE68A : 0xFFCBD5E1);

        if (hideVanilla.get()) {
            event.cancel();
        }
    }
}
