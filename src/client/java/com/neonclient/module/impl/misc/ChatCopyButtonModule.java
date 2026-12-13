package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ChatReceiveEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.StringSetting;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Feature #37: Appends a dedicated clickable {@code [Copy]} button to incoming chat messages. */
public class ChatCopyButtonModule extends Module {
    public final StringSetting buttonLabel = addSetting(
            new StringSetting("Label", "Suffix label appended to chat lines", "[Copy]", 16)
    );

    public ChatCopyButtonModule() {
        super("ChatCopyButton", "Appends a dedicated clickable [Copy] button to every chat line", Category.MISC);
    }

    public static String sanitizeCopyText(String raw, String suffix) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (suffix != null && !suffix.isBlank() && trimmed.endsWith(suffix)) {
            return trimmed.substring(0, trimmed.length() - suffix.length()).trim();
        }
        return trimmed;
    }

    @EventHandler
    private void onChatReceive(ChatReceiveEvent event) {
        Text original = event.getMessage();
        if (original == null) return;
        String raw = original.getString();
        if (raw == null || raw.isBlank()) return;

        String label = buttonLabel.get().isBlank() ? "[Copy]" : buttonLabel.get().trim();
        if (raw.endsWith(label)) return;

        String copyPayload = sanitizeCopyText(raw, label);
        MutableText copyBtn = Text.literal(" " + label).styled(style -> style
                .withColor(Formatting.DARK_AQUA)
                .withClickEvent(new ClickEvent.CopyToClipboard(copyPayload))
                .withHoverEvent(new HoverEvent.ShowText(Text.literal("Copy message to clipboard").formatted(Formatting.GRAY)))
        );
        MutableText out = original.copy().append(copyBtn);
        event.setMessage(out);
    }
}
