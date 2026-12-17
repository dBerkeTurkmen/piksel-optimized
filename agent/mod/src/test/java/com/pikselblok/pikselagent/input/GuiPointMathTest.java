package com.pikselblok.pikselagent.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class GuiPointMathTest {
    @Test
    void guiToWindowInvertsTheGameScaling() {
        // MouseHandler.getScaledXPos: window * guiSize / windowSize. 1920 px window at GUI scale 3 = 640 GUI px.
        double window = GuiPointMath.guiToWindow(100.5, 1920, 640);
        assertEquals(301.5, window, 1e-9);
        assertEquals(100.5, window * 640 / 1920, 1e-9);
    }

    @Test
    void dragPointsAreEvenAndEndExactlyOnTheTarget() {
        List<GuiPointMath.GuiPoint> points = GuiPointMath.dragPoints(0, 10, 100, 30, 4);
        assertEquals(List.of(
                new GuiPointMath.GuiPoint(25, 15),
                new GuiPointMath.GuiPoint(50, 20),
                new GuiPointMath.GuiPoint(75, 25),
                new GuiPointMath.GuiPoint(100, 30)), points);
        List<GuiPointMath.GuiPoint> awkward = GuiPointMath.dragPoints(0.1, 0.1, 0.3, 0.7, 3);
        assertEquals(new GuiPointMath.GuiPoint(0.3, 0.7), awkward.get(2));
    }

    @Test
    void dragStepsAreBounded() {
        assertEquals(1, GuiPointMath.dragPoints(0, 0, 5, 5, 1).size());
        assertThrows(IllegalArgumentException.class, () -> GuiPointMath.dragPoints(0, 0, 5, 5, 0));
        assertThrows(IllegalArgumentException.class,
                () -> GuiPointMath.dragPoints(0, 0, 5, 5, GuiPointMath.MAX_DRAG_STEPS + 1));
    }

    @Test
    void pointMustBeInsideTheGui() {
        GuiPointMath.requireInsideGui(0, 0, 640, 360);
        GuiPointMath.requireInsideGui(639.5, 359.5, 640, 360);
        assertThrows(IllegalArgumentException.class, () -> GuiPointMath.requireInsideGui(640, 10, 640, 360));
        assertThrows(IllegalArgumentException.class, () -> GuiPointMath.requireInsideGui(-1, 10, 640, 360));
        assertThrows(IllegalArgumentException.class, () -> GuiPointMath.requireInsideGui(Double.NaN, 10, 640, 360));
    }
}
