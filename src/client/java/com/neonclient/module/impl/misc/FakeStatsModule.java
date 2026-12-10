/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), FakeStats module,
 * Copyright (c) 4ldenz, licensed under GPL-3.0-only.
 * Ported to Neon Client (Yarn mappings, Neon settings) and modified. See THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.ScoreAccess;
import net.minecraft.scoreboard.ScoreHolder;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardCriterion;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.BlankNumberFormat;
import net.minecraft.scoreboard.number.FixedNumberFormat;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.text.TextVisitFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Client-side only. Redraws the server's real sidebar scoreboard: the lines it recognises (Money, Shards,
 * Kills, Deaths, Playtime, Team) show the text you typed, your own name can be replaced, and every other
 * number on the sidebar is scrambled so screenshots don't leak real values. Empty stat field = scramble that
 * line's number. Nothing is sent to the server.
 */
public class FakeStatsModule extends Module {
    private static final String OBJECTIVE = "neon_fs";
    private static final int LINES = 15;
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static volatile FakeStatsModule active;

    private record Stat(StringSetting value, String[] markers) { }

    private record Hit(Stat stat, boolean inNumber, int start, int end) { }

    private final StringSetting playerName = addSetting(
            new StringSetting("Name", "Text shown instead of your name on the sidebar (empty = keep)", "", 24)
    );
    private final List<Stat> stats = new ArrayList<>();

    private long seed;
    private boolean applying;
    private Scoreboard board;
    private ScoreboardObjective fake;
    private ScoreboardObjective serverSidebar;

    public FakeStatsModule() {
        super("FakeStats", "Rewrites the real sidebar on your screen: shows the stats you type, scrambles the other numbers (client-side only)", Category.WIND);
        stat("Money", "money", "balance", "$");
        stat("Shards", "shards", "★");
        stat("Kills", "kills", "⚔");
        stat("Deaths", "deaths", "☠");
        stat("Playtime", "playtime", "⌚");
        stat("Team", "team");
    }

    private void stat(String name, String... markers) {
        stats.add(new Stat(addSetting(new StringSetting(name, name + " text shown on the sidebar (empty = scramble the real number)", "", 24)), markers));
    }

    @Override
    protected void onEnable() {
        seed = ThreadLocalRandom.current().nextLong();
        active = this;
    }

    @Override
    protected void onDisable() {
        active = null;
        restore();
    }

    @Override
    protected void onDisconnect() {
        board = null;
        fake = null;
        serverSidebar = null;
    }

    /** Called by the Scoreboard mixin; returns true if the slot change was handled and must be cancelled. */
    public static boolean redirect(Scoreboard board, ScoreboardDisplaySlot slot, ScoreboardObjective objective) {
        FakeStatsModule module = active;
        if (module == null || module.applying || slot != ScoreboardDisplaySlot.SIDEBAR) {
            return false;
        }
        if (objective != null && OBJECTIVE.equals(objective.getName())) {
            return false;
        }
        module.serverSidebar = objective;
        if (objective == null) {
            return false;
        }
        ScoreboardObjective shown = module.install(board);
        if (shown == null) {
            return false;
        }
        module.applying = true;
        try {
            board.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, shown);
        } finally {
            module.applying = false;
        }
        return true;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) {
            board = null;
            fake = null;
            serverSidebar = null;
            return;
        }
        Scoreboard current = mc.world.getScoreboard();
        if (current != board) {
            board = current;
            fake = null;
            serverSidebar = null;
        }
        ScoreboardObjective shown = current.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (serverSidebar == null || serverSidebar.getScoreboard() != current) {
            serverSidebar = shown != null && !OBJECTIVE.equals(shown.getName()) ? shown : null;
        }
        if (serverSidebar == null) {
            if (fake != null && shown == fake) {
                applying = true;
                try {
                    current.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, null);
                } finally {
                    applying = false;
                }
            }
            return;
        }
        ScoreboardObjective installed = install(current);
        if (installed != null && current.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR) != installed) {
            applying = true;
            try {
                current.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, installed);
            } finally {
                applying = false;
            }
        }
    }

    private ScoreboardObjective install(Scoreboard current) {
        ScoreboardObjective server = serverSidebar;
        if (server == null || server.getScoreboard() != current) {
            return fake;
        }
        ScoreboardObjective objective = current.getNullableObjective(OBJECTIVE);
        if (objective == null) {
            objective = current.addObjective(OBJECTIVE, ScoreboardCriterion.DUMMY, Text.empty(),
                    ScoreboardCriterion.RenderType.INTEGER, false, server.getNumberFormat());
        }
        fake = objective;
        board = current;
        objective.setNumberFormat(server.getNumberFormat());
        writeRows(current, objective, server);
        return objective;
    }

    private void writeRows(Scoreboard current, ScoreboardObjective objective, ScoreboardObjective server) {
        List<ScoreboardEntry> rows = new ArrayList<>();
        for (ScoreboardEntry entry : current.getScoreboardEntries(server)) {
            if (!entry.hidden()) {
                rows.add(entry);
            }
        }
        rows.sort(Comparator.comparingInt(ScoreboardEntry::value).reversed()
                .thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER));
        if (rows.size() > LINES) {
            rows.subList(LINES, rows.size()).clear();
        }
        Text title = visible(server.getDisplayName());
        Text renamedTitle = renamed(title);
        objective.setDisplayName(renamedTitle != null ? renamedTitle : mask(title, 0));
        NumberFormat format = server.getNumberFormatOr(BlankNumberFormat.INSTANCE);
        for (int i = 0; i < rows.size(); i++) {
            ScoreboardEntry row = rows.get(i);
            Text name = visible(Team.decorateName(current.getScoreHolderTeam(row.owner()), row.name()));
            Text number = visible(row.formatted(format));
            Text renamed = renamed(name);
            Hit hit = renamed == null ? find(name.getString(), number.getString()) : null;
            String custom = hit != null ? hit.stat().value().get().strip() : "";
            if (renamed != null) {
                name = renamed;
            } else if (custom.isEmpty()) {
                name = mask(name, i + 1);
                number = mask(number, i + 1);
            } else {
                Text target = hit.inNumber() ? number : name;
                String shown = fit(target.getString().substring(hit.start(), hit.end()), custom);
                Text swapped = replace(target, List.of(new int[]{hit.start(), hit.end()}), shown);
                if (hit.inNumber()) {
                    name = mask(name, i + 1);
                    number = swapped;
                } else {
                    name = swapped;
                    number = mask(number, i + 1);
                }
            }
            ScoreHolder holder = ScoreHolder.fromName(holderName(i));
            ScoreAccess access = current.getOrCreateScore(holder, objective);
            access.setScore(row.value());
            access.setDisplayText(name);
            access.setNumberFormat(new FixedNumberFormat(number));
        }
        for (int i = rows.size(); i < LINES; i++) {
            ScoreHolder holder = ScoreHolder.fromName(holderName(i));
            if (current.getScore(holder, objective) != null) {
                current.removeScore(holder, objective);
            }
        }
    }

    private void restore() {
        Scoreboard current = board;
        ScoreboardObjective server = serverSidebar;
        ScoreboardObjective shown = fake;
        board = null;
        fake = null;
        serverSidebar = null;
        if (current == null) {
            return;
        }
        if (current.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR) == shown) {
            ScoreboardObjective back = server != null && server.getScoreboard() == current ? server : null;
            current.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, back);
        }
        ScoreboardObjective leftover = current.getNullableObjective(OBJECTIVE);
        if (leftover != null) {
            current.removeObjective(leftover);
        }
    }

    // ---- recognising stat lines -------------------------------------------------------------

    private Hit find(String name, String number) {
        for (Stat stat : stats) {
            int[] value = valueAfter(name, stat);
            if (value != null && value[0] < value[1]) {
                return new Hit(stat, false, value[0], value[1]);
            }
            if (value != null) {
                return new Hit(stat, true, 0, number.length());
            }
            value = valueAfter(number, stat);
            if (value != null) {
                return new Hit(stat, true, value[0], value[1]);
            }
        }
        return null;
    }

    private static int[] valueAfter(String line, Stat stat) {
        for (String marker : stat.markers()) {
            int at = markerAt(line, marker);
            if (at < 0) {
                continue;
            }
            int end = line.length();
            int start = at + marker.length();
            while (start < end && (Character.isWhitespace(line.charAt(start)) || line.charAt(start) == ':')) {
                start++;
            }
            while (end > start && Character.isWhitespace(line.charAt(end - 1))) {
                end--;
            }
            return new int[]{start, end};
        }
        return null;
    }

    private static int markerAt(String line, String marker) {
        String text = folded(line);
        boolean wordStart = wordChar(marker.charAt(0));
        boolean wordEnd = wordChar(marker.charAt(marker.length() - 1));
        for (int at = 0; at + marker.length() <= text.length(); at++) {
            int end = at + marker.length();
            if (text.regionMatches(true, at, marker, 0, marker.length())
                    && !(wordStart && at > 0 && wordChar(text.charAt(at - 1)))
                    && !(wordEnd && end < text.length() && wordChar(text.charAt(end)))) {
                return at;
            }
        }
        return -1;
    }

    private static String folded(String line) {
        char[] out = line.toCharArray();
        for (int i = 0; i < out.length; i++) {
            int letter = SMALL_CAPS.indexOf(out[i]);
            if (letter >= 0) {
                out[i] = (char) ('a' + letter);
            }
        }
        return new String(out);
    }

    private static boolean wordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static String selfName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc != null && mc.player != null ? mc.player.getGameProfile().name() : null;
    }

    private Text renamed(Text line) {
        String self = selfName();
        int at = self != null ? markerAt(line.getString(), self) : -1;
        if (at < 0) {
            return null;
        }
        String custom = playerName.get().strip();
        return custom.isEmpty() ? line : replace(line, List.of(new int[]{at, at + self.length()}), custom);
    }

    private static String fit(String real, String custom) {
        String bare = custom.startsWith("$") ? custom.substring(1).strip() : custom;
        return real.startsWith("$") ? "$" + bare : bare;
    }

    // ---- text helpers -----------------------------------------------------------------------

    /** Flattens legacy section-sign formatting into real styles so that character offsets match the text. */
    private static Text visible(Text line) {
        if (line.getString().indexOf('§') < 0) {
            return line;
        }
        MutableText out = Text.empty();
        StringBuilder run = new StringBuilder();
        Style[] runStyle = new Style[]{null};
        TextVisitFactory.visitFormatted((StringVisitable) line, Style.EMPTY, (index, style, codePoint) -> {
            if (runStyle[0] != null && !style.equals(runStyle[0])) {
                out.append(Text.literal(run.toString()).setStyle(runStyle[0]));
                run.setLength(0);
            }
            runStyle[0] = style;
            run.appendCodePoint(codePoint);
            return true;
        });
        if (run.length() > 0) {
            out.append(Text.literal(run.toString()).setStyle(runStyle[0]));
        }
        return out;
    }

    private static MutableText replace(Text line, List<int[]> ranges, String text) {
        if (line.getString().isEmpty()) {
            return Text.literal(text);
        }
        MutableText out = Text.empty();
        int[] pos = {0};
        int[] next = {0};
        line.visit((style, piece) -> {
            int start = pos[0];
            int end = start + piece.length();
            int cursor = start;
            while (cursor < end) {
                int[] range = next[0] < ranges.size() ? ranges.get(next[0]) : null;
                if (range == null || range[0] >= end) {
                    out.append(Text.literal(piece.substring(cursor - start)).setStyle(style));
                    cursor = end;
                    continue;
                }
                if (cursor < range[0]) {
                    out.append(Text.literal(piece.substring(cursor - start, range[0] - start)).setStyle(style));
                    cursor = range[0];
                    continue;
                }
                if (cursor == range[0]) {
                    out.append(Text.literal(text).setStyle(style));
                }
                cursor = Math.min(end, range[1]);
                if (cursor == range[1]) {
                    next[0]++;
                }
            }
            pos[0] = end;
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static String holderName(int row) {
        return new String(new char[]{'', (char) (0xE010 + row)});
    }

    // ---- scrambling numbers -----------------------------------------------------------------

    private Text mask(Text line, int row) {
        if (line == null) {
            return Text.empty();
        }
        MutableText out = Text.empty();
        boolean[] changed = {false};
        int[] number = {0};
        line.visit((style, text) -> {
            String shown = maskText(text, row, number);
            if (!shown.equals(text)) {
                changed[0] = true;
            }
            out.append(Text.literal(shown).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return changed[0] ? out : line;
    }

    private String maskText(String text, int row, int[] number) {
        StringBuilder out = null;
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            if (!Character.isDigit(cp)) {
                if (out != null) {
                    out.appendCodePoint(cp);
                }
                i += Character.charCount(cp);
                continue;
            }
            int start = i;
            int end = i;
            while (end < text.length()) {
                int c = text.codePointAt(end);
                int width = Character.charCount(c);
                if (Character.isDigit(c)) {
                    end += width;
                    continue;
                }
                if ((c != ',' && c != '.') || end + width >= text.length() || !Character.isDigit(text.codePointAt(end + width))) {
                    break;
                }
                end += width;
            }
            String raw = text.substring(start, end);
            String fake = fakeNumber(row, number[0]++, raw);
            if (out == null) {
                if (!fake.equals(raw)) {
                    out = new StringBuilder(text.length()).append(text, 0, start).append(fake);
                }
            } else {
                out.append(fake);
            }
            i = end;
        }
        return out == null ? text : out.toString();
    }

    private String fakeNumber(int row, int index, String raw) {
        int digits = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                digits++;
            }
        }
        if (digits == 0) {
            return raw;
        }
        if (digits > 15) {
            return shiftWide(row, index, raw);
        }
        long value = 0L;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                value = value * 10L + (c - '0');
            }
        }
        long span = pow10(digits);
        long offset = Long.remainderUnsigned(mix(seed ^ (long) row * 1315423911L ^ (long) index * 2654435761L ^ digits), span);
        if (offset == 0L) {
            offset = 1L;
        }
        boolean leadingZero = raw.charAt(0) == '0' && digits > 1;
        long fake = shifted(value, offset, span, digits, leadingZero);
        if (fake == value) {
            fake = shifted(value, offset == span - 1L ? 1L : offset + 1L, span, digits, leadingZero);
        }
        String rendered = Long.toString(fake);
        if (rendered.length() < digits) {
            rendered = "0".repeat(digits - rendered.length()) + rendered;
        }
        StringBuilder result = new StringBuilder(raw.length());
        int cursor = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            result.append(c >= '0' && c <= '9' ? rendered.charAt(cursor++) : c);
        }
        return result.toString();
    }

    private static long shifted(long value, long offset, long span, int digits, boolean leadingZero) {
        long fake = Math.floorMod(value + offset, span);
        if (!leadingZero && digits > 1 && fake < span / 10L) {
            fake += span / 10L;
        }
        return fake;
    }

    private String shiftWide(int row, int index, String raw) {
        long salt = mix(seed ^ (long) row * 1315423911L ^ (long) index);
        StringBuilder result = new StringBuilder(raw.length());
        int pos = 0;
        boolean first = true;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                int shift = (int) Long.remainderUnsigned(mix(salt + pos), 9L) + 1;
                int shown = (c - '0' + shift) % 10;
                if (first && shown == 0) {
                    shown = shift;
                }
                first = false;
                result.append((char) ('0' + shown));
                pos++;
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    private static long pow10(int digits) {
        long value = 1L;
        for (int i = 0; i < digits; i++) {
            value *= 10L;
        }
        return value;
    }

    private static long mix(long z) {
        z = (z ^ z >>> 30) * -4658895280553007687L;
        z = (z ^ z >>> 27) * -7723592293110705685L;
        return z ^ z >>> 31;
    }
}
