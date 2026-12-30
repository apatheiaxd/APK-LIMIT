package com.apklimit.island;

/**
 * Where the island sits, in screen pixels. It follows a camera cutout near the middle and
 * otherwise stays centred; it never leaves the screen.
 * Adapted from CutoutAnchor in Android-Island (MIT, see THIRD_PARTY_NOTICES).
 */
public final class IslandPlacement {
    private IslandPlacement() { }

    /** cutoutCenterX is -1 when there is no cutout. */
    public static int left(int screenWidth, int width, int cutoutCenterX, int offsetX, int margin) {
        int center = screenWidth / 2;
        if (cutoutCenterX > screenWidth / 3 && cutoutCenterX < screenWidth * 2 / 3) {
            center = cutoutCenterX;
        }
        return clamp(center + offsetX - width / 2, margin, screenWidth - width - margin);
    }

    /** The default sits just below the status bar, which would otherwise take the touches. */
    public static int top(int safeTop, int gap, int offsetY, int maxTop) {
        return clamp(safeTop + gap + offsetY, 0, maxTop);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }
}
