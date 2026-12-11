package com.neonclient.ui.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java layout & snap-alignment math for {@link HudEditorScreen}.
 * Snaps dragged widgets to screen edges (with margin), screen centerlines, and other HUD elements'
 * edges/centers, returning both the snapped coordinates and guide lines to draw.
 */
public final class HudLayout {
    public static final int DEFAULT_MARGIN = 6;
    public static final int DEFAULT_SNAP_THRESHOLD = 5;

    public record Rect(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public int centerX() {
            return x + width / 2;
        }

        public int centerY() {
            return y + height / 2;
        }
    }

    public record SnapGuide(boolean vertical, int position) {
    }

    public record SnapResult(int x, int y, List<SnapGuide> guides) {
        public SnapResult {
            guides = Collections.unmodifiableList(new ArrayList<>(guides));
        }
    }

    private HudLayout() {
    }

    /**
     * Clamps a widget box within the scaled screen bounds (keeping at least a 2px margin).
     */
    public static int clampX(int x, int width, int screenWidth) {
        int maxX = Math.max(2, screenWidth - Math.max(1, width) - 2);
        return Math.max(2, Math.min(maxX, x));
    }

    public static int clampY(int y, int height, int screenHeight) {
        int maxY = Math.max(2, screenHeight - Math.max(1, height) - 2);
        return Math.max(2, Math.min(maxY, y));
    }

    /**
     * Computes snapped X/Y coordinates for a dragged element against screen margins, screen
     * centerlines, and sibling element bounding boxes.
     */
    public static SnapResult snap(
            int rawX,
            int rawY,
            int width,
            int height,
            int screenWidth,
            int screenHeight,
            List<Rect> siblings,
            int threshold
    ) {
        int x = clampX(rawX, width, screenWidth);
        int y = clampY(rawY, height, screenHeight);

        if (threshold <= 0) {
            return new SnapResult(x, y, List.of());
        }

        // Collect candidate vertical (X) and horizontal (Y) alignment lines
        List<Integer> verticalLines = new ArrayList<>();
        verticalLines.add(DEFAULT_MARGIN);
        verticalLines.add(screenWidth - DEFAULT_MARGIN);
        verticalLines.add(screenWidth / 2);

        List<Integer> horizontalLines = new ArrayList<>();
        horizontalLines.add(DEFAULT_MARGIN);
        horizontalLines.add(screenHeight - DEFAULT_MARGIN);
        horizontalLines.add(screenHeight / 2);

        if (siblings != null) {
            for (Rect other : siblings) {
                verticalLines.add(other.x());
                verticalLines.add(other.right());
                verticalLines.add(other.centerX());
                horizontalLines.add(other.y());
                horizontalLines.add(other.bottom());
                horizontalLines.add(other.centerY());
            }
        }

        int bestX = x;
        int bestDx = threshold + 1;
        Integer snappedVGuide = null;

        int[] xAnchors = {0, width / 2, width};
        for (int line : verticalLines) {
            for (int offset : xAnchors) {
                int candidateX = line - offset;
                int dist = Math.abs(candidateX - x);
                if (dist < bestDx) {
                    int clamped = clampX(candidateX, width, screenWidth);
                    if (clamped == candidateX) {
                        bestDx = dist;
                        bestX = candidateX;
                        snappedVGuide = line;
                    }
                }
            }
        }

        int bestY = y;
        int bestDy = threshold + 1;
        Integer snappedHGuide = null;

        int[] yAnchors = {0, height / 2, height};
        for (int line : horizontalLines) {
            for (int offset : yAnchors) {
                int candidateY = line - offset;
                int dist = Math.abs(candidateY - y);
                if (dist < bestDy) {
                    int clamped = clampY(candidateY, height, screenHeight);
                    if (clamped == candidateY) {
                        bestDy = dist;
                        bestY = candidateY;
                        snappedHGuide = line;
                    }
                }
            }
        }

        List<SnapGuide> guides = new ArrayList<>(2);
        if (snappedVGuide != null) {
            guides.add(new SnapGuide(true, snappedVGuide));
        }
        if (snappedHGuide != null) {
            guides.add(new SnapGuide(false, snappedHGuide));
        }
        return new SnapResult(bestX, bestY, guides);
    }
}
