package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.KeyEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.misc.media.MediaPoller;
import com.neonclient.module.impl.misc.media.MediaSession;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.Locale;

/**
 * "Now playing" card for Spotify, YouTube Music, SoundCloud and anything else that shows up in the system media
 * controls, with play/pause, next and previous on your own keys. Needs no login or token.
 */
public class MediaHudModule extends Module {
    public enum Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    private final EnumSetting<Corner> corner = addSetting(
            new EnumSetting<>("Corner", "Where the card sits on the screen", Corner.TOP_RIGHT)
    );
    private final NumberSetting offsetX = addSetting(new NumberSetting("OffsetX", "Distance from the screen edge", 8.0, 0.0, 200.0, 1.0));
    private final NumberSetting offsetY = addSetting(new NumberSetting("OffsetY", "Distance from the screen edge", 8.0, 0.0, 200.0, 1.0));
    private final NumberSetting scale = addSetting(new NumberSetting("Scale", "Card size", 1.0, 0.6, 2.0, 0.05));
    private final StringSetting prefer = addSetting(new StringSetting(
            "Prefer", "Preferred players, comma separated (spotify, music.youtube, soundcloud, chrome ...). Empty = whatever is playing",
            "spotify,youtube,soundcloud", 60));
    private final BooleanSetting hidePaused = addSetting(
            new BooleanSetting("HideWhenPaused", "Hide the card when nothing is playing", false)
    );
    private final BooleanSetting progress = addSetting(new BooleanSetting("Progress", "Show the progress bar and time", true));
    private final KeybindSetting playPauseKey = addSetting(new KeybindSetting("PlayPauseKey", "Key for play / pause"));
    private final KeybindSetting nextKey = addSetting(new KeybindSetting("NextKey", "Key for the next track"));
    private final KeybindSetting previousKey = addSetting(new KeybindSetting("PreviousKey", "Key for the previous track"));

    private final MediaPoller poller = new MediaPoller();

    public MediaHudModule() {
        super("MediaHUD", "Now-playing card for Spotify, YouTube Music, SoundCloud and other players, with media keys", Category.MISC);
    }

    @Override
    protected void onEnable() {
        poller.start();
    }

    @Override
    protected void onDisable() {
        poller.stop();
    }

    @Override
    protected void onDisconnect() {
        // keep running: music does not care about the server
    }

    private MediaSession current() {
        List<MediaSession> list = poller.sessions();
        MediaSession fallback = null;
        String[] wanted = prefer.get().toLowerCase(Locale.ROOT).split("[,;\\s]+");
        for (String w : wanted) {
            if (w.isEmpty()) {
                continue;
            }
            for (MediaSession s : list) {
                if (s.app().toLowerCase(Locale.ROOT).contains(w) || s.title().toLowerCase(Locale.ROOT).contains(w)) {
                    if (s.playing()) {
                        return s;
                    }
                    if (fallback == null) {
                        fallback = s;
                    }
                }
            }
        }
        for (MediaSession s : list) {
            if (s.playing()) {
                return s;
            }
        }
        if (fallback != null) {
            return fallback;
        }
        return list.isEmpty() ? null : list.get(0);
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.currentScreen != null || event.getAction() != 1) {
            return;
        }
        MediaSession s = current();
        if (s == null) {
            return;
        }
        int key = event.getKey();
        if (matches(playPauseKey, key)) {
            MediaPoller.control(s.app(), "toggle");
        } else if (matches(nextKey, key)) {
            MediaPoller.control(s.app(), "next");
        } else if (matches(previousKey, key)) {
            MediaPoller.control(s.app(), "previous");
        }
    }

    private static boolean matches(KeybindSetting setting, int key) {
        KeybindSetting.Keybind b = setting.get();
        return b.isBound() && b.inputType() == KeybindSetting.InputType.KEYBOARD && b.code() == key;
    }

    private static String fit(MinecraftClient mc, String text, int maxWidth) {
        if (mc.textRenderer.getWidth(text) <= maxWidth) {
            return text;
        }
        String t = text;
        while (t.length() > 1 && mc.textRenderer.getWidth(t + "...") > maxWidth) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    private static String time(double seconds) {
        int s = (int) Math.max(0, Math.round(seconds));
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        MediaSession s = current();
        String title;
        String artist;
        int accent;
        double pos = 0;
        double dur = 0;
        String source;
        boolean playing = false;
        if (!MediaPoller.supported()) {
            title = "Not supported on this system";
            artist = "Windows and Linux (playerctl) only";
            accent = 0xFF6AA6FF;
            source = "Media";
        } else if (s == null || s.title().isBlank()) {
            if (hidePaused.get()) {
                return;
            }
            title = "Nothing playing";
            artist = MediaPoller.LINUX ? "Needs playerctl installed" : "Start Spotify, YouTube Music or SoundCloud";
            accent = 0xFF6AA6FF;
            source = "Media";
        } else {
            if (!s.playing() && hidePaused.get()) {
                return;
            }
            title = s.title();
            artist = s.artist();
            accent = s.accent();
            source = s.source();
            playing = s.playing();
            dur = s.durationSec();
            pos = s.positionSec() + (playing ? (System.currentTimeMillis() - poller.sampledAt()) / 1000.0 : 0.0);
            if (dur > 0) {
                pos = Math.min(pos, dur);
            }
        }

        DrawContext ctx = event.getContext();
        float sc = scale.getFloat();
        int w = 170;
        int h = progress.get() ? 44 : 32;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        float ox = offsetX.getFloat();
        float oy = offsetY.getFloat();
        float x = switch (corner.get()) {
            case TOP_LEFT, BOTTOM_LEFT -> ox;
            default -> sw - w * sc - ox;
        };
        float y = switch (corner.get()) {
            case TOP_LEFT, TOP_RIGHT -> oy;
            default -> sh - h * sc - oy;
        };
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(sc, sc);
        RenderUtils.drawLiquidGlassAccent(ctx, 0, 0, w, h, accent, false);
        String head = (playing ? "▶ " : "⏸ ") + source;
        ctx.drawTextWithShadow(mc.textRenderer, head, 8, 4, accent);
        ctx.drawTextWithShadow(mc.textRenderer, fit(mc, title, w - 14), 8, 15, 0xFFFFFFFF);
        if (!artist.isBlank()) {
            ctx.drawTextWithShadow(mc.textRenderer, fit(mc, artist, w - 14), 8, 25, 0xFFB8C0CC);
        }
        if (progress.get() && dur > 0) {
            int bx = 8;
            int by = h - 7;
            int bw = w - 16;
            ctx.fill(bx, by, bx + bw, by + 2, 0x55FFFFFF);
            ctx.fill(bx, by, bx + (int) (bw * (pos / dur)), by + 2, accent);
        }
        m.popMatrix();
    }
}
