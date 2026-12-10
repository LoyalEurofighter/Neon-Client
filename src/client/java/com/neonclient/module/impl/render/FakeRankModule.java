package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/**
 * Cosmetic, client-side only: shows YOUR OWN entry in the tab list with a rank label and a
 * colored name (e.g. "PLUS Aimzzy7"). Nobody else sees it and the server is not told anything.
 * "Golden Ticket" turns the name gold.
 */
public class FakeRankModule extends Module {
    public enum Rank {
        OWNER("OWNER", 0xFF3B3B),
        ADMIN("ADMIN", 0xFF5555),
        DEV("DEV", 0x55FFFF),
        MOD("MOD", 0xFF8A00),
        HELPER("HELPER", 0x55FF55),
        MEDIA("MEDIA", 0xFF55FF),
        PLUS("PLUS", 0x00AAFF),
        VIP("VIP", 0x55FF99),
        NONE("", 0xFFFFFF);

        final String label;
        final int rgb;

        Rank(String label, int rgb) {
            this.label = label;
            this.rgb = rgb;
        }
    }

    private static final int GOLD = 0xFFC933;

    private final EnumSetting<Rank> rank = addSetting(
            new EnumSetting<>("Rank", "Rank label shown in front of your name (only you see it)", Rank.PLUS)
    );
    private final BooleanSetting colorName = addSetting(
            new BooleanSetting("NameColor", "Color your name in the rank color", true)
    );
    private final BooleanSetting goldenTicket = addSetting(
            new BooleanSetting("GoldenTicket", "Golden Ticket: your name turns gold", false)
    );

    public FakeRankModule() {
        super("FakeRank", "Cosmetic: show a rank label and colored/golden name for yourself in the tab list (client-side only)", Category.WIND);
    }

    /** Text to show for the local player's tab list entry. */
    public Text buildName(String realName) {
        Rank r = rank.get();
        int nameRgb = goldenTicket.get() ? GOLD : (colorName.get() ? r.rgb : 0xFFFFFF);
        MutableText out = Text.empty();
        if (r != Rank.NONE) {
            out.append(Text.literal(r.label + " ").setStyle(Style.EMPTY.withColor(r.rgb).withBold(true)));
        }
        out.append(Text.literal(realName).setStyle(Style.EMPTY.withColor(nameRgb).withBold(goldenTicket.get())));
        return out;
    }
}
