package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.module.impl.render.nameprotect.AliasPolicy;
import com.neonclient.module.impl.render.nameprotect.NameMatcher;
import com.neonclient.module.impl.render.nameprotect.ProtectedText;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Client-side only name changer. Shows an alias instead of your name (and optionally of other players)
 * in the tab list, above heads, in chat, boss bars and the action bar. Optional rank label and
 * "Golden Ticket" (gold name). Only you see it; nothing is sent to the server.
 *
 * The matching / alias-policy / styled-text rewriting live in the nameprotect package and are derived
 * from Anubis (GPL-3.0), see THIRD_PARTY_NOTICES.md.
 */
public class NameProtectModule extends Module {
    /** Cosmetic rank labels. Staff titles (owner, admin, mod ...) are intentionally not offered. */
    public enum Rank {
        NONE("", 0xFFFFFF),
        MEDIA("MEDIA", 0xFF55FF),
        PLUS("PLUS", 0x00AAFF),
        VIP("VIP", 0x55FF99);

        final String label;
        final int rgb;

        Rank(String label, int rgb) {
            this.label = label;
            this.rgb = rgb;
        }
    }

    public enum Others { KEEP, SAME_LABEL, NUMBERED }

    public enum OthersLabel { PLAYER, ANONYMOUS, UNKNOWN }

    private static final int GOLD = 0xFFC933;

    private final StringSetting name = addSetting(
            new StringSetting("Name", "The name shown instead of yours (click the row, type, Enter). Empty = keep your name", "You", AliasPolicy.MAX_LENGTH)
    );
    private final StringSetting extraNames = addSetting(
            new StringSetting("ExtraNames", "Other names of yours to hide too (separate with commas)", "", 64)
    );
    private final EnumSetting<Others> others = addSetting(
            new EnumSetting<>("Others", "KEEP = leave other players alone | SAME_LABEL / NUMBERED = hide their names too", Others.KEEP)
    );
    private final EnumSetting<OthersLabel> othersLabel = addSetting(
            new EnumSetting<>("OthersLabel", "Text used instead of other players' names", OthersLabel.PLAYER)
    );
    private final EnumSetting<Rank> rank = addSetting(
            new EnumSetting<>("Rank", "Rank label in front of your name in the tab list and above your head", Rank.NONE)
    );
    private final BooleanSetting colorName = addSetting(
            new BooleanSetting("NameColor", "Color your name in the rank color", true)
    );
    private final BooleanSetting goldenTicket = addSetting(
            new BooleanSetting("GoldenTicket", "Golden Ticket: your name turns gold", false)
    );
    private final BooleanSetting bossBars = addSetting(
            new BooleanSetting("BossBars", "Also replace names in boss bar titles", true)
    );
    private final BooleanSetting actionBar = addSetting(
            new BooleanSetting("ActionBar", "Also replace names in action bar messages", true)
    );

    private volatile NameMatcher matcher = NameMatcher.EMPTY;
    private volatile String ownAlias = "";
    private volatile String ownRealName = "";
    private final Map<String, String> otherAliases = new HashMap<>();
    private final Map<String, Integer> numbers = new HashMap<>();
    private int nextNumber = 1;
    private boolean dirty = true;
    private int builtListSize = -1;
    private String builtProfile = "";
    private String lastRefusedAlias = "";

    public NameProtectModule() {
        super("NameProtect", "Change how names look to you: tab list, above heads, chat, boss bars (client-side only)", Category.WIND);
        colorName.visibleWhen(() -> rank.get() != Rank.NONE);
        othersLabel.visibleWhen(() -> others.get() != Others.KEEP);
        Runnable mark = () -> dirty = true;
        name.onChanged(v -> mark.run());
        extraNames.onChanged(v -> mark.run());
        others.onChanged(v -> mark.run());
        othersLabel.onChanged(v -> mark.run());
    }

    @Override
    protected void onEnable() {
        dirty = true;
    }

    @Override
    protected void onDisable() {
        matcher = NameMatcher.EMPTY;
        ownAlias = "";
        otherAliases.clear();
        numbers.clear();
        nextNumber = 1;
        lastRefusedAlias = "";
    }

    @Override
    protected void onDisconnect() {
        matcher = NameMatcher.EMPTY;
        otherAliases.clear();
        numbers.clear();
        nextNumber = 1;
        builtListSize = -1;
        dirty = true;
    }

    // ---- state ------------------------------------------------------------------------------

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.getNetworkHandler() == null) {
            return;
        }
        int size = mc.getNetworkHandler().getPlayerList().size();
        String profile = mc.player.getGameProfile().name();
        if (size != builtListSize || !profile.equals(builtProfile)) {
            dirty = true;
        }
        if (dirty) {
            rebuild(mc, size, profile);
        }
    }

    private void rebuild(MinecraftClient mc, int listSize, String profile) {
        dirty = false;
        builtListSize = listSize;
        builtProfile = profile;
        ownRealName = profile;

        List<String> own = new ArrayList<>();
        String core = NameMatcher.nameCore(profile);
        if (core != null) {
            own.add(core);
        }
        for (String raw : extraNames.get().split("[,;\\s]+")) {
            String extra = NameMatcher.nameCore(raw);
            if (extra != null) {
                own.add(extra);
            }
        }

        // skeletons of other players on this server (used to refuse look-alike aliases)
        Set<String> seen = new HashSet<>();
        Map<String, String> others = new LinkedHashMap<>();
        for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
            var gp = entry.getProfile();
            String n = NameMatcher.nameCore(gp.name());
            if (n == null || isOwn(n, own)) {
                continue;
            }
            seen.add(AliasPolicy.skeleton(n));
            if (gp.id() != null && gp.id().version() == 2) {
                continue; // NPC / fake entry, not a real player
            }
            others.put(n.toLowerCase(Locale.ROOT), n);
        }

        // own alias
        String alias = AliasPolicy.sanitize(name.get());
        Set<String> extraSkeletons = new HashSet<>();
        for (String e : own) {
            extraSkeletons.add(AliasPolicy.skeleton(e));
        }
        if (!alias.isEmpty()) {
            AliasPolicy.Refusal refusal = AliasPolicy.check(alias, s -> seen.contains(s));
            if (refusal != null) {
                if (!alias.equals(lastRefusedAlias)) {
                    lastRefusedAlias = alias;
                    ChatUtils.warn("NameProtect: '" + alias + "' not used: " + refusal.reason());
                }
                alias = "";
            } else {
                lastRefusedAlias = "";
            }
        } else {
            lastRefusedAlias = "";
        }
        ownAlias = alias;

        Map<String, String> table = new LinkedHashMap<>();
        if (!alias.isEmpty()) {
            for (String o : own) {
                if (!alias.equalsIgnoreCase(o)) {
                    table.putIfAbsent(o, alias);
                }
            }
        }

        otherAliases.clear();
        if (this.others.get() != Others.KEEP) {
            String label = switch (othersLabel.get()) {
                case ANONYMOUS -> "Anonymous";
                case UNKNOWN -> "Unknown";
                default -> "Player";
            };
            boolean numbered = this.others.get() == Others.NUMBERED;
            for (Map.Entry<String, String> e : others.entrySet()) {
                int number = numbers.computeIfAbsent(e.getKey(), k -> nextNumber++);
                String shown = numbered ? label + " " + number : label;
                table.putIfAbsent(e.getValue(), shown);
                otherAliases.put(e.getKey(), shown);
            }
        }
        matcher = new NameMatcher(table);
    }

    private static boolean isOwn(String n, List<String> own) {
        for (String o : own) {
            if (o.equalsIgnoreCase(n)) {
                return true;
            }
        }
        return false;
    }

    // ---- used by the mixins -----------------------------------------------------------------

    public boolean replacesBossBars() {
        return bossBars.get();
    }

    public boolean replacesActionBar() {
        return actionBar.get();
    }

    /** True if {@code profileName} is the local player. */
    public boolean isSelf(String profileName) {
        return profileName != null && profileName.equalsIgnoreCase(ownRealName);
    }

    /** Alias for another player's name (tab list), or null to leave it alone. */
    public String aliasForOther(String profileName) {
        if (profileName == null) {
            return null;
        }
        return otherAliases.get(profileName.toLowerCase(Locale.ROOT));
    }

    /** Styled name (+ rank label) of yourself for the tab list and the label above your head. */
    public Text buildName() {
        if (ownRealName.isEmpty()) {
            return null;
        }
        Rank r = rank.get();
        int nameRgb = goldenTicket.get() ? GOLD : (colorName.get() && r != Rank.NONE ? r.rgb : 0xFFFFFF);
        boolean styled = goldenTicket.get() || r != Rank.NONE;
        MutableText out = Text.empty();
        if (r != Rank.NONE) {
            out.append(Text.literal(r.label + " ").setStyle(Style.EMPTY.withColor(r.rgb).withBold(true)));
        }
        MutableText n = Text.literal(ownAlias.isEmpty() ? ownRealName : ownAlias);
        if (styled) {
            n.setStyle(Style.EMPTY.withColor(nameRgb).withBold(goldenTicket.get()));
        }
        out.append(n);
        return out;
    }

    /** True when the tab list / head label of yourself should be rebuilt by {@link #buildName()}. */
    public boolean customizesSelf() {
        return !ownAlias.isEmpty() || rank.get() != Rank.NONE || goldenTicket.get();
    }

    /** Replaces every protected name inside a text, keeping all styles. */
    public Text protectChat(Text message) {
        NameMatcher current = matcher;
        if (message == null || current.isEmpty()) {
            return message;
        }
        try {
            return ProtectedText.rewrite(current, message);
        } catch (RuntimeException failure) {
            return message;
        }
    }
}
