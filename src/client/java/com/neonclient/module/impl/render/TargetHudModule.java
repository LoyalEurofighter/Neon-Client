package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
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
 * Render module: displays a draggable Liquid Glass Target HUD card for
 * the nearest enemy player/living target showing name, HP bar, and distance.
 * Rendered through the unified {@link com.neonclient.ui.hud.HudRegistry}.
 */
public class TargetHudModule extends Module {
    public static final int CARD_WIDTH = 148;
    public static final int CARD_HEIGHT = 38;

    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Maximum target tracking distance", 12.0, 4.0, 32.0, 1.0)
    );
    public final NumberSetting hudX = addSetting(
            new NumberSetting("HudX", "TargetHUD X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0)
    );
    public final NumberSetting hudY = addSetting(
            new NumberSetting("HudY", "TargetHUD Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0)
    );

    public TargetHudModule() {
        super("TargetHUD", "Displays a Liquid Glass HP/distance card for the nearest combat target", Category.RENDER);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        if (saved >= 0) {
            return saved;
        }
        return mc.getWindow().getScaledWidth() / 2 + 16;
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        if (saved >= 0) {
            return saved;
        }
        return mc.getWindow().getScaledHeight() / 2 + 16;
    }

    public boolean hasActiveTarget(MinecraftClient mc) {
        return mc != null && mc.player != null && mc.world != null && findTarget(mc) != null;
    }

    public void renderCard(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) {
            return;
        }
        LivingEntity target = (mc.player != null && mc.world != null) ? findTarget(mc) : null;
        if (target == null && !preview) {
            return;
        }

        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        int x = resolveX(mc);
        int y = resolveY(mc);

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, CARD_WIDTH, CARD_HEIGHT, accent, false);

        String name;
        String distText;
        float hp;
        float maxHp;
        if (target != null) {
            name = target.getName().getString();
            double dist = mc.player.distanceTo(target);
            distText = String.format(Locale.ROOT, "%.1fm", dist);
            hp = target.getHealth() + target.getAbsorptionAmount();
            maxHp = Math.max(1.0f, target.getMaxHealth());
        } else {
            name = "Target Preview";
            distText = "4.2m";
            hp = 14.5f;
            maxHp = 20.0f;
        }

        ctx.drawTextWithShadow(mc.textRenderer, name, x + 8, y + 6, 0xFFF5F8FC);
        int dw = mc.textRenderer.getWidth(distText);
        ctx.drawTextWithShadow(mc.textRenderer, distText, x + CARD_WIDTH - dw - 6, y + 6, 0xFF94A3B8);

        float pct = Math.max(0.0f, Math.min(1.0f, hp / maxHp));
        int barX = x + 8;
        int barY = y + 20;
        int barW = CARD_WIDTH - 16;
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
