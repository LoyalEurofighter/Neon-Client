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
import net.minecraft.client.render.RenderPipelines;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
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

    private final BooleanSetting albumArt = addSetting(new BooleanSetting("AlbumArt", "Show the cover image", true));
    private final BooleanSetting remaining = addSetting(new BooleanSetting("TimeLeft", "Show how much of the song is left", true));

    private static final Identifier ART_ID = Identifier.of("neon-client", "media_art");

    private final MediaPoller poller = new MediaPoller();
    private String artLoaded = "";
    private boolean artOk;
    private NativeImageBackedTexture artTexture;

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
        dropArt();
    }

    private void dropArt() {
        MinecraftClient mc = getMc();
        if (mc != null && artTexture != null) {
            mc.getTextureManager().destroyTexture(ART_ID);
        }
        artTexture = null;
        artLoaded = "";
        artOk = false;
    }

    /** Loads the cover (scaled down to 64x64) into a texture when the track changes. */
    private boolean updateArt(MinecraftClient mc, String path) {
        if (path == null || path.isBlank()) {
            if (!artLoaded.isEmpty()) {
                dropArt();
            }
            return false;
        }
        if (path.equals(artLoaded)) {
            return artOk;
        }
        dropArt();
        artLoaded = path;
        try {
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new java.io.File(path));
            if (src == null) {
                return false;
            }
            int side = Math.min(src.getWidth(), src.getHeight());
            java.awt.image.BufferedImage square = src.getSubimage((src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
            java.awt.image.BufferedImage small = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = small.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(square, 0, 0, 64, 64, null);
            g.dispose();
            java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(small, "png", png);
            NativeImage image = NativeImage.read(new java.io.ByteArrayInputStream(png.toByteArray()));
            artTexture = new NativeImageBackedTexture(() -> "neon_media_art", image);
            mc.getTextureManager().registerTexture(ART_ID, artTexture);
            artOk = true;
        } catch (Exception | LinkageError e) {
            artOk = false;
        }
        return artOk;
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
        String artPath = "";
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
            artPath = s.artPath();
            playing = s.playing();
            dur = s.durationSec();
            pos = s.positionSec() + (playing ? (System.currentTimeMillis() - poller.sampledAt()) / 1000.0 : 0.0);
            if (dur > 0) {
                pos = Math.min(pos, dur);
            }
        }

        DrawContext ctx = event.getContext();
        float sc = scale.getFloat();
        boolean hasArt = albumArt.get() && updateArt(mc, artPath);
        if (!albumArt.get() && !artLoaded.isEmpty()) {
            dropArt();
        }
        int w = hasArt ? 200 : 170;
        int h = progress.get() ? 46 : 36;
        int tx = hasArt ? 46 : 8;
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
        if (hasArt) {
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ART_ID, 6, 6, 0.0f, 0.0f, 34, 34, 64, 64);
        }
        String head = (playing ? "\u25B6 " : "\u23F8 ") + source;
        ctx.drawTextWithShadow(mc.textRenderer, head, tx, 4, accent);
        ctx.drawTextWithShadow(mc.textRenderer, fit(mc, title, w - tx - 6), tx, 15, 0xFFFFFFFF);
        if (!artist.isBlank()) {
            ctx.drawTextWithShadow(mc.textRenderer, fit(mc, artist, w - tx - 6), tx, 25, 0xFFB8C0CC);
        }
        if (progress.get() && dur > 0) {
            int bx = 8;
            int by = h - 9;
            int bw = w - 16;
            ctx.fill(bx, by, bx + bw, by + 2, 0x55FFFFFF);
            ctx.fill(bx, by, bx + (int) (bw * (pos / dur)), by + 2, accent);
            String left = time(pos) + " / " + time(dur);
            ctx.drawTextWithShadow(mc.textRenderer, left, w - 8 - mc.textRenderer.getWidth(left), 4, 0xFFFFFFFF);
            if (remaining.get()) {
                String end = "-" + time(dur - pos);
                ctx.drawTextWithShadow(mc.textRenderer, end, w - 8 - mc.textRenderer.getWidth(end), 25, accent);
            }
        }
        m.popMatrix();
    }
}
