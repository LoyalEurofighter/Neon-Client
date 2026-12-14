package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ChatReceiveEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.StringSetting;
import com.neonclient.util.ChatDeduplicator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Client-only chat utilities: timestamps, click-to-copy messages, consecutive spam deduplication
 * ({@code [x3]}), and keyword highlight pings.
 */
public class ChatUtilsModule extends Module {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final BooleanSetting timestamps = addSetting(
            new BooleanSetting("Timestamps", "Prepend [HH:mm:ss] timestamps to incoming chat messages", true)
    );
    private final BooleanSetting clickToCopy = addSetting(
            new BooleanSetting("ClickToCopy", "Click any chat message to copy its text to clipboard", true)
    );
    private final BooleanSetting spamDedup = addSetting(
            new BooleanSetting("SpamDedup", "Collapse consecutive identical messages into [xN]", true)
    );
    private final BooleanSetting keywordPing = addSetting(
            new BooleanSetting("KeywordPing", "Highlight and ping on matching chat keywords", false)
    );
    private final StringSetting keywords = addSetting(
            new StringSetting("Keywords", "Comma-separated keywords to highlight (e.g. raid,coords,stash)", "", 120)
    );
    private final BooleanSetting pingSound = addSetting(
            new BooleanSetting("PingSound", "Play a notification sound when a keyword matches", true)
    );

    private final ChatDeduplicator deduplicator = new ChatDeduplicator();

    public ChatUtilsModule() {
        super("ChatUtils", "Chat timestamps, click-to-copy, [xN] spam deduplication, and keyword pings", Category.MISC);
        keywords.visibleWhen(keywordPing::get);
        pingSound.visibleWhen(keywordPing::get);
    }

    @Override
    protected void onDisable() {
        deduplicator.reset();
    }

    @Override
    protected void onDisconnect() {
        deduplicator.reset();
    }

    @EventHandler
    private void onChatReceive(ChatReceiveEvent event) {
        Text original = event.getMessage();
        if (original == null) {
            return;
        }
        String raw = original.getString();
        if (raw.isEmpty()) {
            return;
        }

        int repeatCount = 1;
        if (spamDedup.get()) {
            repeatCount = deduplicator.record(raw);
            if (repeatCount > 1) {
                List<ChatHudLine> history = event.getHistory();
                if (history != null && !history.isEmpty()) {
                    history.remove(0);
                    event.markHistoryModified();
                }
            }
        }

        boolean matchedKeyword = keywordPing.get() && ChatDeduplicator.matchesAnyKeyword(raw, keywords.get());
        if (matchedKeyword && pingSound.get()) {
            MinecraftClient mc = getMc();
            if (mc != null && mc.player != null) {
                mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.45f, 1.4f);
            }
        }

        boolean needsWrap = timestamps.get() || clickToCopy.get() || repeatCount > 1 || matchedKeyword;
        if (!needsWrap) {
            return;
        }

        MutableText out = Text.empty();
        if (timestamps.get()) {
            out.append(Text.literal("[" + LocalTime.now().format(TIME_FMT) + "] ").formatted(Formatting.DARK_GRAY));
        }
        if (matchedKeyword) {
            out.append(Text.literal("[!] ").formatted(Formatting.GOLD, Formatting.BOLD));
        }
        out.append(original.copy());
        if (repeatCount > 1) {
            out.append(Text.literal(" [x" + repeatCount + "]").formatted(Formatting.GRAY));
        }
        if (clickToCopy.get()) {
            out.styled(style -> style
                    .withClickEvent(new ClickEvent.CopyToClipboard(raw))
                    .withHoverEvent(new HoverEvent.ShowText(Text.literal("Click to copy").formatted(Formatting.GRAY)))
            );
        }
        event.setMessage(out);
    }
}
