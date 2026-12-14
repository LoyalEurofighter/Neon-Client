package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.MouseButtonEvent;
import com.neonclient.event.events.PacketEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.CpsComboTracker;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import org.lwjgl.glfw.GLFW;

/**
 * Draggable HUD widget showing live LMB/RMB CPS, combo count, and sprint-reset timing.
 */
public class CombatStatsHudModule extends Module {
    public final BooleanSetting showCps = addSetting(new BooleanSetting("CPS", "Show LMB / RMB clicks per second", true));
    public final BooleanSetting showCombo = addSetting(new BooleanSetting("Combo", "Show active hit combo count", true));
    public final BooleanSetting showSprintReset = addSetting(new BooleanSetting("SprintReset", "Show sprint-reset indicator", true));

    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "CombatStats X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "CombatStats Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0));

    private final CpsComboTracker tracker = new CpsComboTracker();
    private boolean wasSprinting;
    private int lastHurtTime;

    public CombatStatsHudModule() {
        super("CombatStatsHUD", "Draggable HUD widget for CPS, combo counter, and sprint-reset timing", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    @Override
    protected void onDisable() {
        tracker.reset();
        wasSprinting = false;
        lastHurtTime = 0;
    }

    @Override
    protected void onDisconnect() {
        tracker.reset();
        wasSprinting = false;
        lastHurtTime = 0;
    }

    @EventHandler
    private void onMouseButton(MouseButtonEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.currentScreen != null || event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        long now = System.currentTimeMillis();
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            tracker.recordLeftClick(now);
        } else if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            tracker.recordRightClick(now);
        }
    }

    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (event.getPacket() instanceof PlayerInteractEntityC2SPacket) {
            MinecraftClient mc = getMc();
            int targetId = (mc != null && mc.targetedEntity != null) ? mc.targetedEntity.getId() : 0;
            tracker.recordHit(targetId, System.currentTimeMillis());
        }
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        int hurtTime = mc.player.hurtTime;
        if (hurtTime > lastHurtTime && hurtTime >= 8) {
            tracker.recordSelfDamaged();
        }
        lastHurtTime = hurtTime;

        boolean sprinting = mc.player.isSprinting();
        if (!wasSprinting && sprinting) {
            tracker.recordSprintReset(System.currentTimeMillis());
        }
        wasSprinting = sprinting;
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : 6;
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : 132;
    }

    public String buildText(boolean preview) {
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        if (showCps.get()) {
            int l = preview ? 11 : tracker.getLeftCps(now);
            int r = preview ? 7 : tracker.getRightCps(now);
            sb.append("CPS: ").append(l).append(" | ").append(r);
        }
        if (showCombo.get()) {
            if (!sb.isEmpty()) sb.append("  ");
            int combo = preview ? 4 : tracker.getCombo(now);
            sb.append("Combo: ").append(combo);
        }
        if (showSprintReset.get()) {
            if (!sb.isEmpty()) sb.append("  ");
            boolean sr = preview || tracker.isSprintResetActive(now);
            sb.append(sr ? "[SR]" : "[--]");
        }
        return sb.toString();
    }

    public int getWidgetWidth(MinecraftClient mc, boolean preview) {
        String txt = buildText(preview);
        int tw = mc != null ? mc.textRenderer.getWidth(txt) : 120;
        return Math.max(60, tw + 12);
    }

    public int getWidgetHeight() {
        return 16;
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) {
            return;
        }
        String text = buildText(preview);
        if (text.isEmpty()) {
            return;
        }
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth(mc, preview);

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, getWidgetHeight(), accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, text, x + 6, y + 4, 0xFFF5F8FC);
    }
}
