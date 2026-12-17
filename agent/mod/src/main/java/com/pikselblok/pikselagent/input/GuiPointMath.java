package com.pikselblok.pikselagent.input;

import java.util.ArrayList;
import java.util.List;

/** Coordinate math of the virtual cursor. Pure, no game types. */
final class GuiPointMath {
    static final int MAX_DRAG_STEPS = 200;

    private GuiPointMath() {}

    record GuiPoint(double x, double y) {}

    /**
     * GUI coordinate to the mouse handler's window coordinate: the exact inverse of MouseHandler.getScaledXPos
     * ({@code window * guiSize / windowSize}), so the game reads back the GUI point the agent asked for.
     */
    static double guiToWindow(double guiCoordinate, int windowSize, int guiSize) {
        return guiCoordinate * windowSize / guiSize;
    }

    static void requireInsideGui(double x, double y, int guiWidth, int guiHeight) {
        if (!(x >= 0 && x < guiWidth && y >= 0 && y < guiHeight)) {
            throw new IllegalArgumentException(
                    "point (" + x + ", " + y + ") is outside the GUI 0-" + guiWidth + " x 0-" + guiHeight
                            + " (GUI coordinates, see /display guiWidth/guiHeight)");
        }
    }

    /** The cursor positions after the press point: {@code steps} evenly spaced points ending exactly at the target. */
    static List<GuiPoint> dragPoints(double fromX, double fromY, double toX, double toY, int steps) {
        if (steps < 1 || steps > MAX_DRAG_STEPS) {
            throw new IllegalArgumentException("steps must be 1-" + MAX_DRAG_STEPS);
        }
        List<GuiPoint> points = new ArrayList<>(steps);
        for (int step = 1; step < steps; step++) {
            double fraction = (double) step / steps;
            points.add(new GuiPoint(fromX + (toX - fromX) * fraction, fromY + (toY - fromY) * fraction));
        }
        // Not interpolated: from + (to - from) * 1.0 can miss the target by a rounding error.
        points.add(new GuiPoint(toX, toY));
        return points;
    }
}
