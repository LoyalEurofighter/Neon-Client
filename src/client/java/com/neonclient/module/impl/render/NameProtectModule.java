package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client-side only name changer. Replaces YOUR name with the text you type: in the tab list,
 * above your head (third person / freecam) and in chat. Optional rank label and "Golden Ticket"
 * (gold name). Only you see it; nothing is sent to the server.
 */
public class NameProtectModule extends Module {
    public enum Rank {
        NONE("", 0xFFFFFF),
        OWNER("OWNER", 0xFF3B3B),
        ADMIN("ADMIN", 0xFF5555),
        DEV("DEV", 0x55FFFF),
        MOD("MOD", 0xFF8A00),
        HELPER("HELPER", 0x55FF55),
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

    private static final int GOLD = 0xFFC933;

    private final StringSetting name = addSetting(
            new StringSetting("Name", "The name shown instead of yours (click the row and type, Enter to confirm). Empty = keep your name", "", 16)
    );
    private final EnumSetting<Rank> rank = addSetting(
            new EnumSetting<>("Rank", "Rank label in front of your name in the tab list and above your head", Rank.NONE)
    );
    private final BooleanSetting bossBars = addSetting(
            new BooleanSetting("BossBars", "Also replace your name in boss bar titles", true)
    );
    private final BooleanSetting actionBar = addSetting(
            new BooleanSetting("ActionBar", "Also replace your name in action bar messages", true)
    );
    private final BooleanSetting colorName = addSetting(
            new BooleanSetting("NameColor", "Color your name in the rank color", true)
    );
    private final BooleanSetting goldenTicket = addSetting(
            new BooleanSetting("GoldenTicket", "Golden Ticket: your name turns gold", false)
    );

    public NameProtectModule() {
        super("NameProtect", "Change how your name looks to you: tab list, above your head and chat (client-side only)", Category.WIND);
        colorName.visibleWhen(() -> rank.get() != Rank.NONE);
    }

    private static String realName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) {
            return null;
        }
        return mc.player.getGameProfile().name();
    }

    private String lastRefused = "";
    private Pattern cachedPattern;
    private String cachedFor = "";

    /**
     * The alias that is actually used: the typed name if it is a valid username-like text and does not
     * impersonate another player who is online right now. Otherwise empty (= keep the real name).
     */
    private String alias() {
        String typed = name.get() == null ? "" : name.get().trim();
        if (typed.isEmpty()) {
            return "";
        }
        String problem = null;
        if (!typed.matches("[A-Za-z0-9_]{1,16}")) {
            problem = "only letters, digits and _ (max 16)";
        } else {
            MinecraftClient mc = MinecraftClient.getInstance();
            String real = realName();
            if (mc != null && mc.getNetworkHandler() != null) {
                for (var entry : mc.getNetworkHandler().getPlayerList()) {
                    String other = entry.getProfile().name();
                    if (other != null && other.equalsIgnoreCase(typed) && !other.equalsIgnoreCase(real)) {
                        problem = "that is another player's name";
                        break;
                    }
                }
            }
        }
        if (problem != null) {
            if (!typed.equals(lastRefused)) {
                lastRefused = typed;
                com.neonclient.util.ChatUtils.warn("NameProtect: '" + typed + "' not used: " + problem);
            }
            return "";
        }
        lastRefused = "";
        return typed;
    }

    /** The shown name (typed alias, or your real one when the field is empty / refused). */
    private String shownName(String real) {
        String a = alias();
        return a.isEmpty() ? real : a;
    }

    private Pattern patternFor(String real) {
        if (cachedPattern == null || !real.equals(cachedFor)) {
            cachedPattern = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(real) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE);
            cachedFor = real;
        }
        return cachedPattern;
    }

    public boolean replacesBossBars() {
        return bossBars.get();
    }

    public boolean replacesActionBar() {
        return actionBar.get();
    }

    /** Styled name (+ rank label) for the tab list and the name above your head. */
    public Text buildName() {
        String real = realName();
        if (real == null) {
            return null;
        }
        Rank r = rank.get();
        int nameRgb = goldenTicket.get() ? GOLD : (colorName.get() && r != Rank.NONE ? r.rgb : 0xFFFFFF);
        boolean styled = goldenTicket.get() || r != Rank.NONE;
        MutableText out = Text.empty();
        if (r != Rank.NONE) {
            out.append(Text.literal(r.label + " ").setStyle(Style.EMPTY.withColor(r.rgb).withBold(true)));
        }
        MutableText n = Text.literal(shownName(real));
        if (styled) {
            n.setStyle(Style.EMPTY.withColor(nameRgb).withBold(goldenTicket.get()));
        }
        out.append(n);
        return out;
    }

    /** Replaces your real name (whole word, any case) with the alias inside a text, keeping all styles. */
    public Text protectChat(Text message) {
        String real = realName();
        String typed = alias();
        if (real == null || typed.isEmpty() || message == null) {
            return message;
        }
        Pattern pattern = patternFor(real);
        if (!pattern.matcher(message.getString()).find()) {
            return message;
        }
        String replacement = Matcher.quoteReplacement(typed);
        MutableText out = Text.empty();
        message.visit((style, str) -> {
            out.append(Text.literal(pattern.matcher(str).replaceAll(replacement)).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
