package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.ColorSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Notifies you when the weather changes: a toast popup at the top of the screen
 * (icon, title, subtitle, timer bar) and/or a chat message.
 */
public class WeatherNotifierModule extends Module {
    private static final int CLEAR = 0;
    private static final int RAIN = 1;
    private static final int THUNDER = 2;

    private final BooleanSetting popup = addSetting(
            new BooleanSetting("Popup", "Show a popup toast at the top of the screen", true)
    );
    private final NumberSetting popupSeconds = addSetting(
            new NumberSetting("PopupSeconds", "How long the popup stays on screen", 4.0, 1.0, 15.0, 0.5)
    );
    private final BooleanSetting chat = addSetting(
            new BooleanSetting("Chat", "Also send a chat message", false)
    );
    private final ColorSetting clearColor = addSetting(
            new ColorSetting("ClearColor", "Accent color for clear skies", 0xFFFBBF24)
    );
    private final ColorSetting rainColor = addSetting(
            new ColorSetting("RainColor", "Accent color for rain", 0xFF60A5FA)
    );
    private final ColorSetting thunderColor = addSetting(
            new ColorSetting("ThunderColor", "Accent color for thunderstorms", 0xFFA78BFA)
    );

    private int lastState = -1;

    // active toast
    private int toastState = CLEAR;
    private String toastTitle = "";
    private String toastSub = "";
    private long toastStart = 0L;
    private long toastDurationMs = 0L;

    public WeatherNotifierModule() {
        super("WeatherNotifier", "Popup (and optional chat) alert when rain/thunder starts or clears", Category.MISC);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) {
            return;
        }
        int state = mc.world.isThundering() ? THUNDER : mc.world.isRaining() ? RAIN : CLEAR;
        if (lastState >= 0 && state != lastState) {
            String title;
            String sub;
            if (state == CLEAR) {
                title = "CLEAR SKIES";
                sub = "RAIN STOPPED";
            } else if (state == THUNDER) {
                title = "THUNDERSTORM";
                sub = "THUNDER STARTED";
            } else if (lastState == THUNDER) {
                title = "RAINING";
                sub = "THUNDER STOPPED";
            } else {
                title = "RAINING";
                sub = "RAIN STARTED";
            }
            if (popup.get()) {
                toastState = state;
                toastTitle = title;
                toastSub = sub;
                toastStart = System.currentTimeMillis();
                toastDurationMs = Math.round(popupSeconds.get() * 1000.0);
            }
            if (chat.get()) {
                String msg = "Weather: " + title.toLowerCase() + " (" + sub.toLowerCase() + ")";
                if (state == THUNDER) {
                    ChatUtils.warn(msg);
                } else if (state == RAIN) {
                    ChatUtils.info(msg);
                } else {
                    ChatUtils.success(msg);
                }
            }
        }
        lastState = state;
    }

    private int accent(int state) {
        ColorSetting c = state == THUNDER ? thunderColor : state == RAIN ? rainColor : clearColor;
        return 0xFF000000 | (c.get() & 0xFFFFFF);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || toastDurationMs <= 0) {
            return;
        }
        long elapsed = System.currentTimeMillis() - toastStart;
        if (elapsed >= toastDurationMs) {
            toastDurationMs = 0L;
            return;
        }
        DrawContext ctx = event.getContext();
        Text title = Text.literal(toastTitle).formatted(Formatting.BOLD);
        int textW = Math.max(mc.textRenderer.getWidth(title), mc.textRenderer.getWidth(toastSub));
        int w = 42 + textW + 14;
        int h = 34;
        int x = (mc.getWindow().getScaledWidth() - w) / 2;

        // slide in from above, slide out at the end
        long slide = 220L;
        float in = Math.min(1f, elapsed / (float) slide);
        float out = Math.min(1f, (toastDurationMs - elapsed) / (float) slide);
        float ease = Math.min(in, out);
        ease = 1f - (1f - ease) * (1f - ease);
        int y = Math.round(-h + (h + 8) * ease);

        int accent = accent(toastState);
        RenderUtils.fillRoundedRect(ctx, x, y, w, h, 10, 0xF2111318);
        RenderUtils.drawRoundedRim(ctx, x, y, w, h, 10, 0xFF23262E, 0xFF23262E, 0xFF23262E);

        // icon square
        int ix = x + 5;
        int iy = y + 5;
        RenderUtils.fillRoundedRect(ctx, ix, iy, 24, 24, 8, 0xFF1C1F27);
        drawIcon(ctx, toastState, ix, iy, accent);

        ctx.drawTextWithShadow(mc.textRenderer, title, x + 36, y + 7, 0xFFF3F4F6);
        ctx.drawTextWithShadow(mc.textRenderer, toastSub, x + 36, y + 19, 0xFF8B93A1);

        // timer bar
        float remaining = 1f - elapsed / (float) toastDurationMs;
        int barW = Math.round((w - 12) * Math.max(0f, remaining));
        if (barW > 0) {
            ctx.fill(x + 6, y + h - 4, x + 6 + barW, y + h - 2, accent);
        }
    }

    private static void drawIcon(DrawContext ctx, int state, int x, int y, int accent) {
        int cx = x + 12;
        int cy = y + 12;
        if (state == CLEAR) {
            RenderUtils.fillRoundedRect(ctx, cx - 5, cy - 5, 10, 10, 5, accent);
            int ray = (accent & 0x00FFFFFF) | 0x99000000;
            ctx.fill(cx - 1, cy - 10, cx + 1, cy - 7, ray);
            ctx.fill(cx - 1, cy + 7, cx + 1, cy + 10, ray);
            ctx.fill(cx - 10, cy - 1, cx - 7, cy + 1, ray);
            ctx.fill(cx + 7, cy - 1, cx + 10, cy + 1, ray);
            return;
        }
        // cloud
        int cloud = 0xFFB6BDC9;
        RenderUtils.fillRoundedRect(ctx, cx - 8, cy - 5, 16, 7, 3, cloud);
        RenderUtils.fillRoundedRect(ctx, cx - 4, cy - 9, 9, 8, 4, cloud);
        if (state == RAIN) {
            ctx.fill(cx - 5, cy + 4, cx - 4, cy + 8, accent);
            ctx.fill(cx - 1, cy + 5, cx, cy + 9, accent);
            ctx.fill(cx + 3, cy + 4, cx + 4, cy + 8, accent);
        } else {
            // lightning bolt
            ctx.fill(cx, cy + 2, cx + 3, cy + 4, accent);
            ctx.fill(cx - 2, cy + 4, cx + 1, cy + 6, accent);
            ctx.fill(cx - 1, cy + 6, cx + 2, cy + 8, accent);
            ctx.fill(cx - 3, cy + 8, cx, cy + 10, accent);
        }
    }

    @Override
    protected void onDisconnect() {
        lastState = -1;
        toastDurationMs = 0L;
    }
}
