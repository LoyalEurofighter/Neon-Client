package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Flashes the screen edges when your health is low. */
public class LowHealthWarningModule extends Module {
    private final NumberSetting threshold = addSetting(
            new NumberSetting("Threshold", "Warn at this many hearts or fewer", 5.0, 1.0, 10.0, 0.5)
    );
    private final ColorSetting color = addSetting(new ColorSetting("Color", "Edge color", 0xFFFF2020));
    private final NumberSetting size = addSetting(
            new NumberSetting("Size", "Edge thickness (% of the screen)", 18.0, 5.0, 40.0, 1.0)
    );
    private final NumberSetting intensity = addSetting(
            new NumberSetting("Intensity", "Maximum opacity (%)", 70.0, 10.0, 100.0, 5.0)
    );
    private final BooleanSetting pulse = addSetting(new BooleanSetting("Pulse", "Pulse in and out", true));
    private final BooleanSetting scaleWithHealth = addSetting(
            new BooleanSetting("ScaleWithHealth", "Get stronger the lower your health is", true)
    );

    public LowHealthWarningModule() {
        super("LowHealthWarning", "Flashes the screen edges when your health is low", Category.RENDER);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.player.isCreative() || mc.player.isSpectator()) {
            return;
        }
        float hearts = (mc.player.getHealth() + mc.player.getAbsorptionAmount()) / 2.0f;
        double limit = threshold.get();
        if (hearts > limit) {
            return;
        }
        double strength = intensity.get() / 100.0;
        if (scaleWithHealth.get()) {
            strength *= 0.4 + 0.6 * (1.0 - Math.max(0.0, hearts) / limit);
        }
        if (pulse.get()) {
            strength *= 0.65 + 0.35 * Math.sin(System.currentTimeMillis() / 180.0);
        }
        int alpha = (int) Math.round(Math.max(0.0, Math.min(1.0, strength)) * 255.0);
        if (alpha <= 0) {
            return;
        }
        DrawContext ctx = event.getContext();
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        int rgb = color.get() & 0xFFFFFF;
        int edge = (alpha << 24) | rgb;
        int clear = rgb;
        int t = Math.max(4, (int) (Math.min(w, h) * size.get() / 100.0));
        ctx.fillGradient(0, 0, w, t, edge, clear);
        ctx.fillGradient(0, h - t, w, h, clear, edge);
        // sides (between the top and bottom bands) as vertical strips with a horizontal fade
        for (int i = 0; i < t; i++) {
            int a = (int) (alpha * (1.0 - (double) i / t));
            int c = (a << 24) | rgb;
            ctx.fill(i, t, i + 1, h - t, c);
            ctx.fill(w - i - 1, t, w - i, h - t, c);
        }
    }
}
