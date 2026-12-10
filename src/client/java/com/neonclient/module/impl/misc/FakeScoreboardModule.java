package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Client-side editable sidebar scoreboard. Type a title and up to 10 lines (use &amp;a, &amp;c, &amp;l ...
 * for colors; placeholders %player% %x% %y% %z% %fps% %time%). Optionally hides the server's real
 * sidebar on your screen. Only you see it; nothing is sent to the server.
 */
public class FakeScoreboardModule extends Module {
    private static final int LINES = 10;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final StringSetting title = addSetting(
            new StringSetting("Title", "Scoreboard title (&a, &l ... color codes work)", "&b&lWINDSMP", 32)
    );
    private final StringSetting[] lines = new StringSetting[LINES];
    private final BooleanSetting hideReal = addSetting(
            new BooleanSetting("HideReal", "Hide the server's real sidebar scoreboard on your screen", true)
    );
    private final BooleanSetting background = addSetting(
            new BooleanSetting("Background", "Dark background behind the scoreboard", true)
    );
    private final NumberSetting offsetY = addSetting(
            new NumberSetting("OffsetY", "Move the scoreboard up/down (pixels)", 0.0, -200.0, 200.0, 1.0)
    );
    private final NumberSetting scale = addSetting(
            new NumberSetting("Scale", "Scoreboard size", 1.0, 0.5, 2.0, 0.05)
    );

    private ScoreboardObjective savedObjective;
    private boolean savedValid;

    public FakeScoreboardModule() {
        super("FakeScoreboard", "Edit your own sidebar scoreboard (title + 10 lines, client-side only)", Category.MISC);
        String[] defaults = {"&7Money &a$6.81B", "&7Points &e1.29K", "", "&7Kills &f0", "&7Deaths &f0", "", "&bwindsmp.net", "", "", ""};
        for (int i = 0; i < LINES; i++) {
            lines[i] = addSetting(new StringSetting("Line" + (i + 1), "Line " + (i + 1) + " (empty = blank line)", defaults[i], 40));
        }
    }

    @Override
    protected void onEnable() {
        savedValid = false;
    }

    @Override
    protected void onDisable() {
        restoreReal();
    }

    @Override
    protected void onDisconnect() {
        savedValid = false;
        savedObjective = null;
    }

    private void restoreReal() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.world != null && savedValid) {
            mc.world.getScoreboard().setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, savedObjective);
        }
        savedValid = false;
        savedObjective = null;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) {
            return;
        }
        Scoreboard board = mc.world.getScoreboard();
        if (hideReal.get()) {
            ScoreboardObjective current = board.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (current != null) {
                savedObjective = current;
                savedValid = true;
                board.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, null);
            }
        } else if (savedValid) {
            restoreReal();
        }
    }

    private String fill(String s, MinecraftClient mc) {
        if (s.indexOf('%') < 0) {
            return s;
        }
        String name = mc.player != null ? mc.player.getGameProfile().name() : "";
        return s.replace("%player%", name)
                .replace("%x%", mc.player != null ? String.valueOf((int) Math.floor(mc.player.getX())) : "0")
                .replace("%y%", mc.player != null ? String.valueOf((int) Math.floor(mc.player.getY())) : "0")
                .replace("%z%", mc.player != null ? String.valueOf((int) Math.floor(mc.player.getZ())) : "0")
                .replace("%fps%", String.valueOf(mc.getCurrentFps()))
                .replace("%time%", LocalTime.now().format(TIME));
    }

    /** '&' color/format codes to styled text. */
    private static Text parse(String raw) {
        MutableText out = Text.empty();
        Style style = Style.EMPTY;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '&' && i + 1 < raw.length()) {
                Formatting f = Formatting.byCode(Character.toLowerCase(raw.charAt(i + 1)));
                if (f != null) {
                    if (cur.length() > 0) {
                        out.append(Text.literal(cur.toString()).setStyle(style));
                        cur.setLength(0);
                    }
                    style = f == Formatting.RESET ? Style.EMPTY : style.withFormatting(f);
                    i++;
                    continue;
                }
            }
            cur.append(c);
        }
        if (cur.length() > 0) {
            out.append(Text.literal(cur.toString()).setStyle(style));
        }
        return out;
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        DrawContext ctx = event.getContext();
        var tr = mc.textRenderer;

        List<Text> rows = new ArrayList<>();
        int last = -1;
        for (int i = 0; i < LINES; i++) {
            if (!lines[i].get().isEmpty()) {
                last = i;
            }
        }
        for (int i = 0; i <= last; i++) {
            rows.add(parse(fill(lines[i].get(), mc)));
        }
        Text head = parse(fill(title.get(), mc));

        int w = tr.getWidth(head);
        for (Text t : rows) {
            w = Math.max(w, tr.getWidth(t));
        }
        w += 6;
        int lineH = 9;
        int h = lineH + rows.size() * lineH + 2;
        float s = scale.get().floatValue();
        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        float px = screenW - w * s - 2;
        float py = screenH / 2f - (h * s) / 2f + offsetY.get().floatValue();

        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(px, py);
        matrices.scale(s, s);
        if (background.get()) {
            ctx.fill(0, 0, w, lineH + 1, 0x66000000);
            ctx.fill(0, lineH + 1, w, h, 0x50000000);
        }
        ctx.drawTextWithShadow(tr, head, (w - tr.getWidth(head)) / 2, 1, 0xFFFFFFFF);
        int y = lineH + 2;
        for (Text t : rows) {
            ctx.drawTextWithShadow(tr, t, 3, y, 0xFFFFFFFF);
            y += lineH;
        }
        matrices.popMatrix();
    }
}
