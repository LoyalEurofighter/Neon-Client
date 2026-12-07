package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Tier 1 Render module: displays nearby players with friend highlighting,
 * health, and distance in a clean Sodium/Iris-safe HUD overlay.
 */
public class NametagsModule extends Module {
    private final NumberSetting maxDistance = addSetting(
            new NumberSetting("MaxDistance", "Maximum distance in blocks to list players", 64.0, 8.0, 256.0, 8.0)
    );
    private final BooleanSetting showHealth = addSetting(
            new BooleanSetting("Health", "Show player HP", true)
    );
    private final BooleanSetting showDistance = addSetting(
            new BooleanSetting("Distance", "Show distance in blocks", true)
    );

    public NametagsModule() {
        super("Nametags", "Shows nearby player tags with health, distance, and friend color", Category.RENDER);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        double maxDistSq = maxDistance.get() * maxDistance.get();

        List<PlayerEntity> nearby = new ArrayList<>();
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive()) {
                continue;
            }
            if (mc.player.squaredDistanceTo(player) <= maxDistSq) {
                nearby.add(player);
            }
        }
        if (nearby.isEmpty()) {
            return;
        }

        nearby.sort(Comparator.comparingDouble(p -> mc.player.squaredDistanceTo(p)));
        DrawContext ctx = event.getContext();
        int screenW = mc.getWindow().getScaledWidth();
        int x = screenW / 2 - 75;
        int y = 6;

        int maxShown = Math.min(6, nearby.size());
        for (int i = 0; i < maxShown; i++) {
            PlayerEntity p = nearby.get(i);
            String name = p.getGameProfile().name();
            boolean isFriend = friends != null && friends.isFriend(name);
            StringBuilder sb = new StringBuilder(name);
            if (showHealth.get()) {
                float hp = p.getHealth() + p.getAbsorptionAmount();
                sb.append(String.format(Locale.ROOT, " %.1fHP", hp));
            }
            if (showDistance.get()) {
                int dist = (int) Math.round(mc.player.distanceTo(p));
                sb.append(" [").append(dist).append("m]");
            }
            String text = sb.toString();
            int w = mc.textRenderer.getWidth(text) + 8;
            int drawX = screenW / 2 - w / 2;
            ctx.fill(drawX, y, drawX + w, y + 11, 0x9010141C);
            ctx.drawTextWithShadow(mc.textRenderer, text, drawX + 4, y + 2, isFriend ? 0xFF00FF88 : 0xFFF2F6FA);
            y += 12;
        }
    }
}
