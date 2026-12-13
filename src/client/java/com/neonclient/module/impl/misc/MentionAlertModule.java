package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ChatReceiveEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Locale;
import java.util.regex.Pattern;

/** Feature #38: Highlights chat messages mentioning your username or aliases and plays a sound ping. */
public class MentionAlertModule extends Module {
    public final StringSetting aliases = addSetting(
            new StringSetting("Aliases", "Extra comma-separated nicknames to ping on", "", 120)
    );
    public final BooleanSetting playSound = addSetting(
            new BooleanSetting("PlaySound", "Play an audio chime when mentioned", true)
    );
    public final BooleanSetting highlightPrefix = addSetting(
            new BooleanSetting("HighlightPrefix", "Prepend [@] gold tag on mention messages", true)
    );
    public final BooleanSetting ignoreOwnMessages = addSetting(
            new BooleanSetting("IgnoreSelf", "Do not ping on lines starting with your own <username>", true)
    );

    public MentionAlertModule() {
        super("MentionAlert", "Highlights your username or aliases in chat with an audio ping", Category.MISC);
    }

    public static boolean isMentioned(String message, String username, String aliasesCsv, boolean ignoreSelf) {
        if (message == null || message.isBlank()) return false;
        String trimmed = message.trim();
        if (ignoreSelf && username != null && !username.isBlank()) {
            String lowMsg = trimmed.toLowerCase(Locale.ROOT);
            String lowUser = username.toLowerCase(Locale.ROOT);
            if (lowMsg.startsWith("<" + lowUser + ">") || lowMsg.startsWith(lowUser + ":")) {
                return false;
            }
        }
        if (matchesWholeWord(trimmed, username)) {
            return true;
        }
        if (aliasesCsv != null && !aliasesCsv.isBlank()) {
            for (String alias : aliasesCsv.split(",")) {
                if (matchesWholeWord(trimmed, alias.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesWholeWord(String text, String token) {
        if (token == null || token.length() < 2) return false;
        Pattern p = Pattern.compile("(?i)(?:^|[^a-z0-9_])" + Pattern.quote(token) + "(?:$|[^a-z0-9_])");
        return p.matcher(text).find();
    }

    @EventHandler
    private void onChatReceive(ChatReceiveEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) return;
        Text original = event.getMessage();
        if (original == null) return;

        String raw = original.getString();
        String user = mc.player.getGameProfile().name();
        if (!isMentioned(raw, user, aliases.get(), ignoreOwnMessages.get())) {
            return;
        }

        if (playSound.get()) {
            mc.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.35f);
        }
        if (highlightPrefix.get()) {
            MutableText out = Text.literal("[@] ").formatted(Formatting.GOLD, Formatting.BOLD).append(original.copy());
            event.setMessage(out);
        }
    }
}
