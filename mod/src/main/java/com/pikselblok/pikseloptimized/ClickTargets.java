package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * Clickable areas of the custom-drawn parts (tabs, chips, menu items, links), registered while drawing each frame, so
 * hit testing always matches what is on screen. Later areas lie on top of earlier ones.
 */
final class ClickTargets {
    private record Target(int left, int top, int right, int bottom, Runnable action, @Nullable String tooltip) {
        boolean contains(double x, double y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    private final List<Target> targets = new ArrayList<>();

    void clear() {
        targets.clear();
    }

    void add(int left, int top, int right, int bottom, Runnable action) {
        targets.add(new Target(left, top, right, bottom, action, null));
    }

    void add(int left, int top, int right, int bottom, Runnable action, String tooltip) {
        targets.add(new Target(left, top, right, bottom, action, tooltip));
    }

    boolean isHovered(int left, int top, int right, int bottom, BrowserCanvas canvas) {
        return canvas.mouseX() >= left && canvas.mouseX() < right && canvas.mouseY() >= top && canvas.mouseY() < bottom;
    }

    /** Runs the topmost area under the point; false when there is none. */
    boolean click(double x, double y) {
        for (int index = targets.size() - 1; index >= 0; index--) {
            Target target = targets.get(index);
            if (target.contains(x, y)) {
                target.action().run();
                return true;
            }
        }
        return false;
    }

    void drawTooltip(BrowserCanvas canvas) {
        for (int index = targets.size() - 1; index >= 0; index--) {
            Target target = targets.get(index);
            if (target.contains(canvas.mouseX(), canvas.mouseY())) {
                if (target.tooltip() != null) {
                    List<FormattedCharSequence> lines =
                            Minecraft.getInstance().font.split(Component.literal(target.tooltip()), 220);
                    canvas.tooltip(lines, canvas.mouseX(), canvas.mouseY());
                }
                return;
            }
        }
    }
}
