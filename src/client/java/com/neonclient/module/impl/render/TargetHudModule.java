package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Locale;

/**
 * Krypton-inspired Render module: displays a Liquid Glass Target HUD card for
 * the nearest enemy player/living target showing name, HP bar, and distance.
 */
public class TargetHudModule extends Module {
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum target tracking distance", 12.0, 4.0, 32.0, 1.0)
    );

    public TargetHudModule() {
        super("TargetHUD", "Displays a Liquid Glass HP/distance card for the nearest combat target", Category.RENDER);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        LivingEntity target = findTarget(mc);
        if (target == null) {
            return;
        }

        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        DrawContext ctx = event.getContext();
        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        int cardW = 148;
        int cardH = 38;
        int x = screenW / 2 + 16;
        int y = screenH / 2 + 16;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, cardW, cardH, accent, false);

        String name = target.getName().getString();
        double dist = mc.player.distanceTo(target);
        String distText = String.format(Locale.ROOT, "%.1fm", dist);
        ctx.drawTextWithShadow(mc.textRenderer, name, x + 8, y + 6, 0xFFF5F8FC);
        int dw = mc.textRenderer.getWidth(distText);
        ctx.drawTextWithShadow(mc.textRenderer, distText, x + cardW - dw - 6, y + 6, 0xFF94A3B8);

        float hp = target.getHealth() + target.getAbsorptionAmount();
        float maxHp = Math.max(1.0f, target.getMaxHealth());
        float pct = Math.max(0.0f, Math.min(1.0f, hp / maxHp));

        int barX = x + 8;
        int barY = y + 20;
        int barW = cardW - 16;
        int barH = 6;
        ctx.fill(barX, barY, barX + barW, barY + barH, 0x88080B10);
        int fillW = Math.round(barW * pct);
        int barColor = pct > 0.5f ? 0xFF22C55E : (pct > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
        ctx.fill(barX, barY, barX + fillW, barY + barH, barColor);

        String hpText = String.format(Locale.ROOT, "%.1f / %.0f HP", hp, maxHp);
        ctx.drawTextWithShadow(mc.textRenderer, hpText, x + 8, y + 28, 0xFFCBD5E1);
    }

    private LivingEntity findTarget(MinecraftClient mc) {
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        double maxDistSq = range.get() * range.get();

        LivingEntity best = null;
        double bestDistSq = maxDistSq;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive() || living.isSpectator()) {
                continue;
            }
            if (entity instanceof PlayerEntity p && friends != null && friends.isFriend(p.getGameProfile().name())) {
                continue;
            }
            double d = mc.player.squaredDistanceTo(living);
            if (d < bestDistSq) {
                bestDistSq = d;
                best = living;
            }
        }
        return best;
    }
}
