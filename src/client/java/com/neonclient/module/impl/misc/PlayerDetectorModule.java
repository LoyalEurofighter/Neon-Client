package com.neonclient.module.impl.misc;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.friend.FriendManager;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells you when another player comes into (or leaves) range. Never reports yourself.
 * Only uses players your client already has loaded.
 */
public class PlayerDetectorModule extends Module {
    private final NumberSetting range = addSetting(
            new NumberSetting("Range", "Max distance to report a player (0 = every loaded player)", 0.0, 0.0, 512.0, 8.0)
    );
    private final BooleanSetting ignoreFriends = addSetting(
            new BooleanSetting("IgnoreFriends", "Do not report players on your friends list", true)
    );
    private final StringSetting whitelist = addSetting(
            new StringSetting("Whitelist", "Players that are never reported (names separated by commas)", "herobrine", 100)
    );
    private final BooleanSetting chatAlert = addSetting(
            new BooleanSetting("ChatAlert", "Send a chat message when a player enters / leaves", true)
    );
    private final BooleanSetting overlay = addSetting(
            new BooleanSetting("Overlay", "Show a small list of nearby players on screen", false)
    );

    private final Map<UUID, String> present = new HashMap<>();
    private final List<String> overlayLines = new ArrayList<>();

    public PlayerDetectorModule() {
        super("PlayerDetector", "Reports other players that enter or leave your range (ignores yourself)", Category.WIND);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null || mc.player == null) {
            return;
        }
        NeonClient neon = NeonClient.getInstance();
        FriendManager friends = neon != null ? neon.getFriendManager() : null;
        double maxDist = range.get();

        Map<UUID, String> now = new HashMap<>();
        overlayLines.clear();
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || p.getUuid().equals(mc.player.getUuid())) {
                continue; // never detect yourself
            }
            String name = p.getGameProfile().name();
            if (ignoreFriends.get() && friends != null && friends.isFriend(name)) {
                continue;
            }
            if (isWhitelisted(name)) {
                continue;
            }
            double dist = Math.sqrt(mc.player.squaredDistanceTo(p));
            if (maxDist > 0.0 && dist > maxDist) {
                continue;
            }
            now.put(p.getUuid(), name);
            overlayLines.add(name + "  " + Math.round(dist) + "m");
            if (!present.containsKey(p.getUuid()) && chatAlert.get()) {
                ChatUtils.warn(name + " entered range (" + Math.round(dist) + "m)");
            }
        }
        if (chatAlert.get()) {
            for (Map.Entry<UUID, String> e : present.entrySet()) {
                if (!now.containsKey(e.getKey())) {
                    ChatUtils.info(e.getValue() + " left range");
                }
            }
        }
        present.clear();
        present.putAll(now);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || !overlay.get() || overlayLines.isEmpty()) {
            return;
        }
        DrawContext ctx = event.getContext();
        int w = mc.textRenderer.getWidth("PLAYERS NEARBY");
        for (String line : overlayLines) {
            w = Math.max(w, mc.textRenderer.getWidth(line));
        }
        w += 12;
        int lines = Math.min(overlayLines.size(), 10);
        int h = 14 + lines * 10;
        int x = 6;
        int y = 70;
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, 0xFFFF5566, false);
        ctx.drawTextWithShadow(mc.textRenderer, "PLAYERS NEARBY", x + 6, y + 3, 0xFFF5F8FC);
        for (int i = 0; i < lines; i++) {
            ctx.drawTextWithShadow(mc.textRenderer, overlayLines.get(i), x + 6, y + 14 + i * 10, 0xFFFFB3BD);
        }
    }

    @Override
    protected void onDisconnect() {
        present.clear();
        overlayLines.clear();
    }

    private boolean isWhitelisted(String name) {
        for (String entry : whitelist.get().split("[,;\\s]+")) {
            if (!entry.isEmpty() && entry.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }
}
