package com.neonclient.module.impl.misc;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.ScoreHolder;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardCriterion;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.BlankNumberFormat;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client-side only sidebar stat editor. Clones the server's real sidebar objective
 * into a local client-side display objective and replaces configured stat values
 * (Money, Shards, Kills, Deaths, Playtime, Team, Name) without sending anything to the server.
 */
public class FakeStatsModule extends Module {
    private static final String FAKE_OBJ_NAME = "neon_fake_stats";
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d[\\d.,]*[kKmMbBtT]?");

    private final StringSetting name = addSetting(new StringSetting("Name", "Replacement player name on sidebar", "", 24));
    private final StringSetting money = addSetting(new StringSetting("Money", "Custom Money value (empty = scramble)", "", 24));
    private final StringSetting shards = addSetting(new StringSetting("Shards", "Custom Shards value (empty = scramble)", "", 24));
    private final StringSetting kills = addSetting(new StringSetting("Kills", "Custom Kills value (empty = scramble)", "", 24));
    private final StringSetting deaths = addSetting(new StringSetting("Deaths", "Custom Deaths value (empty = scramble)", "", 24));
    private final StringSetting playtime = addSetting(new StringSetting("Playtime", "Custom Playtime value (empty = scramble)", "", 24));
    private final StringSetting team = addSetting(new StringSetting("Team", "Custom Team value", "", 24));
    private final BooleanSetting scrambleNumbers = addSetting(
            new BooleanSetting("ScrambleOther", "Scramble unrecognized numbers on the sidebar", true)
    );

    private static boolean updatingInternal = false;
    private ScoreboardObjective realSidebarObjective = null;
    private int refreshTicks = 0;

    public FakeStatsModule() {
        super("FakeStats", "Client-side sidebar stat editor (Money, Shards, Kills, Deaths, Playtime, Team)", Category.WIND);
    }

    /**
     * Called from {@code ScoreboardFakeStatsMixin} whenever the server updates a display slot.
     *
     * @return {@code true} if the sidebar slot update was intercepted and redirected to our local objective.
     */
    public static boolean redirect(Scoreboard scoreboard, ScoreboardDisplaySlot slot, ScoreboardObjective objective) {
        if (updatingInternal || slot != ScoreboardDisplaySlot.SIDEBAR) {
            return false;
        }
        NeonClient neon = NeonClient.getInstance();
        FakeStatsModule module = neon == null ? null : neon.getModuleManager().get(FakeStatsModule.class);
        if (module == null || !module.isEnabled()) {
            return false;
        }
        if (objective != null && FAKE_OBJ_NAME.equals(objective.getName())) {
            return false;
        }
        module.realSidebarObjective = objective;
        module.rebuildSidebar(scoreboard);
        return true;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (++refreshTicks < 10) {
            return;
        }
        refreshTicks = 0;
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) {
            return;
        }
        Scoreboard sb = mc.world.getScoreboard();
        ScoreboardObjective current = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (current != null && !FAKE_OBJ_NAME.equals(current.getName())) {
            realSidebarObjective = current;
        }
        if (realSidebarObjective != null) {
            rebuildSidebar(sb);
        }
    }

    private void rebuildSidebar(Scoreboard sb) {
        if (sb == null || realSidebarObjective == null) {
            return;
        }
        updatingInternal = true;
        try {
            ScoreboardObjective existing = sb.getNullableObjective(FAKE_OBJ_NAME);
            if (existing != null) {
                sb.removeObjective(existing);
            }

            ScoreboardObjective fake = sb.addObjective(
                    FAKE_OBJ_NAME,
                    ScoreboardCriterion.DUMMY,
                    realSidebarObjective.getDisplayName(),
                    ScoreboardCriterion.RenderType.INTEGER,
                    false,
                    BlankNumberFormat.INSTANCE
            );

            Collection<ScoreboardEntry> entries = sb.getScoreboardEntries(realSidebarObjective);
            List<ScoreboardEntry> sorted = new ArrayList<>(entries);
            sorted.sort(Comparator.comparingInt(ScoreboardEntry::value).reversed());

            String ownName = getOwnName();
            int idx = 0;
            for (ScoreboardEntry entry : sorted) {
                if (entry.hidden()) {
                    continue;
                }
                String fullLine = resolveFullLine(sb, entry);
                String rewritten = rewriteLine(fullLine, ownName);
                String holderName = "neon_line_" + (idx++);
                var access = sb.getOrCreateScore(ScoreHolder.fromName(holderName), fake);
                access.setScore(entry.value());
                access.setDisplayText(Text.literal(rewritten));
                access.setNumberFormat(BlankNumberFormat.INSTANCE);
            }

            sb.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, fake);
        } catch (Throwable ignored) {
        } finally {
            updatingInternal = false;
        }
    }

    private String resolveFullLine(Scoreboard sb, ScoreboardEntry entry) {
        if (entry.display() != null) {
            return entry.display().getString();
        }
        String owner = entry.owner();
        Team scoreTeam = sb.getScoreHolderTeam(owner);
        if (scoreTeam != null) {
            return scoreTeam.getPrefix().getString() + owner + scoreTeam.getSuffix().getString();
        }
        return owner;
    }

    private String rewriteLine(String line, String ownName) {
        if (line == null || line.isEmpty()) {
            return "";
        }
        String result = line;

        String customName = name.get().trim();
        if (!customName.isEmpty() && ownName != null && !ownName.isEmpty()) {
            result = result.replace(ownName, customName);
        }

        String lower = result.toLowerCase(Locale.ROOT);
        if (lower.contains("money") || lower.contains("balance") || lower.contains("coins")) {
            return applyValueOrScramble(result, money.get().trim());
        }
        if (lower.contains("shard")) {
            return applyValueOrScramble(result, shards.get().trim());
        }
        if (lower.contains("kill")) {
            return applyValueOrScramble(result, kills.get().trim());
        }
        if (lower.contains("death")) {
            return applyValueOrScramble(result, deaths.get().trim());
        }
        if (lower.contains("playtime") || lower.contains("time")) {
            return applyValueOrScramble(result, playtime.get().trim());
        }
        if (lower.contains("team") || lower.contains("clan") || lower.contains("guild")) {
            String t = team.get().trim();
            if (!t.isEmpty()) {
                int colon = result.indexOf(':');
                if (colon >= 0) {
                    return result.substring(0, colon + 1) + " " + t;
                }
            }
            return result;
        }

        return scrambleNumbers.get() ? scramble(result) : result;
    }

    private String applyValueOrScramble(String line, String customVal) {
        if (!customVal.isEmpty()) {
            int colon = line.indexOf(':');
            if (colon >= 0) {
                return line.substring(0, colon + 1) + " " + customVal;
            }
            Matcher m = NUMBER_PATTERN.matcher(line);
            if (m.find()) {
                return m.replaceFirst(Matcher.quoteReplacement(customVal));
            }
            return line + " " + customVal;
        }
        return scrambleNumbers.get() ? scramble(line) : line;
    }

    private static String scramble(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        int hash = input.hashCode();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '0' && c <= '9') {
                int digit = Math.abs((hash + i * 31) % 10);
                sb.append((char) ('0' + digit));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private String getOwnName() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null) {
            return mc.player.getGameProfile().name();
        }
        return null;
    }

    @Override
    protected void onEnable() {
        refreshTicks = 10;
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc == null || mc.world == null) {
            realSidebarObjective = null;
            return;
        }
        Scoreboard sb = mc.world.getScoreboard();
        updatingInternal = true;
        try {
            if (realSidebarObjective != null) {
                sb.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, realSidebarObjective);
            }
            ScoreboardObjective fake = sb.getNullableObjective(FAKE_OBJ_NAME);
            if (fake != null) {
                sb.removeObjective(fake);
            }
        } catch (Throwable ignored) {
        } finally {
            updatingInternal = false;
            realSidebarObjective = null;
        }
    }
}
