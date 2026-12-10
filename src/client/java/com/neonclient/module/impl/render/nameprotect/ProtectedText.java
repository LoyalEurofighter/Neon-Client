/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz,
 * licensed under the GNU General Public License v3.0 (GPL-3.0-only).
 * Ported to Neon Client (Yarn mappings, own settings/glue code) and modified.
 * This file remains under GPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.render.nameprotect;

import net.minecraft.text.MutableText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Rewrites names inside a styled {@link Text}, keeping the style (color, bold, click...) of every piece. */
public final class ProtectedText {
    private ProtectedText() {
    }

    public static Text rewrite(NameMatcher matcher, Text text) {
        if (text == null || matcher.isEmpty()) {
            return text;
        }
        Pieces pieces = new Pieces();
        text.visit(pieces, Style.EMPTY);
        if (pieces.count == 0) {
            return text;
        }
        pieces.seal();
        String joined = pieces.text.toString();
        List<NameMatcher.Match> matches = matcher.scan(joined, pieces.starts, pieces.count);
        if (matches.isEmpty()) {
            return text;
        }
        Runs runs = new Runs(pieces);
        int position = 0;
        for (NameMatcher.Match m : matches) {
            runs.copy(joined, position, m.start());
            runs.spread(m.alias(), m.start(), m.end());
            position = m.end();
        }
        runs.copy(joined, position, joined.length());
        return runs.build();
    }

    /** Collects the visible string pieces of a text together with their styles. */
    private static final class Pieces implements StringVisitable.StyledVisitor<Object> {
        final StringBuilder text = new StringBuilder();
        Style[] styles = new Style[8];
        int[] starts = new int[9];
        int count;

        @Override
        public Optional<Object> accept(Style style, String part) {
            if (part.isEmpty()) {
                return Optional.empty();
            }
            if (count == styles.length) {
                styles = Arrays.copyOf(styles, count * 2);
                starts = Arrays.copyOf(starts, count * 2 + 1);
            }
            styles[count] = style;
            starts[count] = text.length();
            count++;
            text.append(part);
            return Optional.empty();
        }

        void seal() {
            starts[count] = text.length();
        }

        int pieceAt(int offset) {
            int found = Arrays.binarySearch(starts, 0, count, offset);
            return found >= 0 ? found : -found - 2;
        }
    }

    /** Output runs: consecutive characters that share the style of one source piece. */
    private static final class Runs {
        private final Pieces pieces;
        private final List<Integer> runPieces = new ArrayList<>();
        private final List<StringBuilder> runTexts = new ArrayList<>();

        Runs(Pieces pieces) {
            this.pieces = pieces;
        }

        void copy(String joined, int from, int to) {
            int piece = from < to ? pieces.pieceAt(from) : 0;
            while (from < to) {
                int pieceEnd = Math.min(pieces.starts[piece + 1], to);
                run(piece).append(joined, from, pieceEnd);
                from = pieceEnd;
                piece++;
            }
        }

        /** Writes the alias, spreading its characters over the styles of the replaced name. */
        void spread(String alias, int start, int end) {
            int span = end - start;
            int total = alias.codePointCount(0, alias.length());
            int index = 0;
            int offset = 0;
            while (offset < alias.length()) {
                int cp = alias.codePointAt(offset);
                int source = start + (int) ((long) index * span / total);
                run(pieces.pieceAt(source)).appendCodePoint(cp);
                offset += Character.charCount(cp);
                index++;
            }
        }

        private StringBuilder run(int piece) {
            int last = runPieces.size() - 1;
            if (last >= 0 && runPieces.get(last) == piece) {
                return runTexts.get(last);
            }
            StringBuilder sb = new StringBuilder();
            runPieces.add(piece);
            runTexts.add(sb);
            return sb;
        }

        Text build() {
            MutableText root = Text.empty();
            for (int i = 0; i < runTexts.size(); i++) {
                root.append(Text.literal(runTexts.get(i).toString()).setStyle(pieces.styles[runPieces.get(i)]));
            }
            return root;
        }
    }
}
