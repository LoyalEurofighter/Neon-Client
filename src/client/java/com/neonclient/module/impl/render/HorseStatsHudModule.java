package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.util.hit.EntityHitResult;

import java.util.Locale;

/** Feature #27: Draggable HUD displaying mount speed (m/s), jump height (blocks), and max HP when riding or looking at a horse/donkey/camel. */
public class HorseStatsHudModule extends Module {
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", -1.0, -1.0, 1080.0, 1.0));

    public HorseStatsHudModule() {
        super("HorseStatsHUD", "Displays horse/donkey/camel speed, jump height, and max HP while mounted or looking at one", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    /** Approximate horizontal speed in blocks/sec from Minecraft's GENERIC_MOVEMENT_SPEED attribute. */
    public static double attributeToBlocksPerSec(double movementSpeedAttr) {
        return Math.max(0.0, movementSpeedAttr * 42.157787584);
    }

    /** Polynomial approximation of Minecraft horse jump height in blocks from jump strength attribute (0.4 - 1.0). */
    public static double jumpStrengthToBlocks(double jumpStrength) {
        double x = Math.max(0.0, jumpStrength);
        return -0.1817584952 * x * x * x + 3.689713992 * x * x + 2.128599134 * x - 0.343930367;
    }

    public static String formatStatsLine(double speedBps, double jumpBlocks, double maxHp) {
        return String.format(Locale.ROOT, "Spd %.1fm/s · Jmp %.2fb · HP %.0f", speedBps, Math.max(0.0, jumpBlocks), maxHp);
    }

    private AbstractHorseEntity findTargetHorse(MinecraftClient mc) {
        if (mc == null || mc.player == null) return null;
        if (mc.player.getVehicle() instanceof AbstractHorseEntity mount) {
            return mount;
        }
        if (mc.crosshairTarget instanceof EntityHitResult ehr) {
            Entity e = ehr.getEntity();
            if (e instanceof AbstractHorseEntity looked) {
                return looked;
            }
        }
        return null;
    }

    public boolean shouldRenderLive(MinecraftClient mc) {
        return findTargetHorse(mc) != null;
    }

    public int getWidgetWidth() { return 164; }
    public int getWidgetHeight() { return 26; }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, (mc.getWindow().getScaledWidth() - getWidgetWidth()) / 2);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledHeight() - 104);
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) return;
        AbstractHorseEntity horse = findTargetHorse(mc);
        if (horse == null && !preview) return;

        String title = horse != null ? horse.getDisplayName().getString() : "Horse (Preview)";
        double spd = horse != null ? attributeToBlocksPerSec(horse.getAttributeValue(EntityAttributes.MOVEMENT_SPEED)) : 12.6;
        double jmp = horse != null ? jumpStrengthToBlocks(horse.getAttributeValue(EntityAttributes.JUMP_STRENGTH)) : 4.25;
        double hp = horse != null ? horse.getMaxHealth() : 26.0;

        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth();
        int h = getWidgetHeight();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, title, x + 6, y + 3, 0xFFF5F8FC);
        ctx.drawTextWithShadow(mc.textRenderer, formatStatsLine(spd, jmp, hp), x + 6, y + 14, 0xFFCBD5E1);
    }
}
