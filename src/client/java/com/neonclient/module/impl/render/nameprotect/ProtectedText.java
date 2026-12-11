package com.neonclient.module.impl.render.nameprotect;

import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Rewrites Minecraft {@link Text} components using a {@link NameMatcher} while preserving
 * per-segment {@link Style} (colors, bold/italic, hover/click events).
 */
public final class ProtectedText {
    private ProtectedText() {
    }

    public static Text rewrite(NameMatcher matcher, Text input) {
        if (input == null || matcher == null || matcher.isEmpty()) {
            return input;
        }

        List<StyledSpan> spans = new ArrayList<>();
        input.visit((style, str) -> {
            if (!str.isEmpty()) {
                spans.add(new StyledSpan(style, str));
            }
            return Optional.empty();
        }, Style.EMPTY);

        if (spans.isEmpty()) {
            return input;
        }

        boolean changed = false;
        MutableText result = Text.empty();
        for (StyledSpan span : spans) {
            String replaced = matcher.replaceAll(span.text);
            if (!replaced.equals(span.text)) {
                changed = true;
            }
            result.append(Text.literal(replaced).setStyle(span.style));
        }
        return changed ? result : input;
    }

    private record StyledSpan(Style style, String text) {
    }
}
