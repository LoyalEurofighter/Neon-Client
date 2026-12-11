package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.MaceDamageCalculator;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.Locale;

/**
 * Draggable HUD widget showing live Mace fall height, predicted MC 1.21+ smash damage
 * (with Density/Breach), and fall-reset readiness.
 */
public class MaceHudModule extends Module {
    public final BooleanSetting onlyWhenHolding = addSetting(
            new BooleanSetting("OnlyWithMace", "Only show the HUD when holding a Mace", false)
    );
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "MaceHUD X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "MaceHUD Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0));

    public MaceHudModule() {
        super("MaceHUD", "Draggable HUD showing Mace fall height, predicted smash damage, and Density/Breach", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledWidth() / 2 - 70);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledHeight() / 2 + 24);
    }

    public boolean shouldRenderLive(MinecraftClient mc) {
        if (mc == null || mc.player == null) return false;
        if (!onlyWhenHolding.get()) return true;
        return mc.player.getMainHandStack().isOf(Items.MACE) || mc.player.getOffHandStack().isOf(Items.MACE);
    }

    public String buildLine(MinecraftClient mc, boolean preview) {
        if (preview || mc == null || mc.player == null) {
            return "Mace: 6.5m | 25.0 HP [SMASH]";
        }
        double fall = mc.player.fallDistance;
        ItemStack stack = mc.player.getMainHandStack().isOf(Items.MACE)
                ? mc.player.getMainHandStack()
                : mc.player.getOffHandStack();
        int density = getEnchantLevel(mc, stack, Enchantments.DENSITY);
        int breach = getEnchantLevel(mc, stack, Enchantments.BREACH);
        double dmg = MaceDamageCalculator.computeSmashDamage(fall, density);
        boolean ready = MaceDamageCalculator.isSmashReady(fall);
        String breachTag = breach > 0 ? " B" + breach : "";
        return String.format(Locale.ROOT, "Mace: %.1fm | %.1f HP%s %s",
                fall, dmg, breachTag, ready ? "[SMASH]" : "[--]");
    }

    private static int getEnchantLevel(MinecraftClient mc, ItemStack stack, net.minecraft.registry.RegistryKey<Enchantment> key) {
        if (stack == null || stack.isEmpty() || mc.world == null) return 0;
        var opt = mc.world.getRegistryManager().getOptional(RegistryKeys.ENCHANTMENT);
        if (opt.isEmpty()) return 0;
        RegistryEntry<Enchantment> entry = opt.get().getOptional(key).orElse(null);
        if (entry == null) return 0;
        return stack.getEnchantments().getLevel(entry);
    }

    public int getWidgetWidth(MinecraftClient mc, boolean preview) {
        String txt = buildLine(mc, preview);
        int tw = mc != null ? mc.textRenderer.getWidth(txt) : 130;
        return Math.max(80, tw + 12);
    }

    public int getWidgetHeight() {
        return 16;
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null || (!preview && !shouldRenderLive(mc))) {
            return;
        }
        String text = buildLine(mc, preview);
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth(mc, preview);
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, getWidgetHeight(), accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, text, x + 6, y + 4, 0xFFF5F8FC);
    }
}
