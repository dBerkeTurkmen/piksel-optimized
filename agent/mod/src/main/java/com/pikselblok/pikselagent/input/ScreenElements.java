package com.pikselblok.pikselagent.input;

import com.pikselblok.pikselagent.input.mixin.ScreenRenderablesAccessor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageWidget;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** Flattens everything a screen holds into one indexed list with bounds. Client thread only. */
final class ScreenElements {
    private ScreenElements() {}

    record Bounds(int x, int y, int width, int height) {
        boolean contains(double pointX, double pointY) {
            return pointX >= x && pointX < x + width && pointY >= y && pointY < y + height;
        }
    }

    /**
     * @param parentIndex index of the enclosing element, -1 at the top
     * @param widgetIndex index for /widget/click (AbstractWidgets only), -1 otherwise
     * @param interactive true for children (take input), false for drawn-only renderables
     */
    record ScreenElement(
            Object element,
            int index,
            int parentIndex,
            int depth,
            int widgetIndex,
            boolean interactive,
            @Nullable Bounds bounds) {}

    /**
     * Children depth-first, then drawn-only renderables. The widget numbering must stay the same walk as
     * ScreenWidgets.collect (AbstractWidgets of children(), parent before its children) so widgetIndex matches /state.
     */
    static List<ScreenElement> flatten(Screen screen) {
        List<ScreenElement> elements = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        int[] widgetCounter = {0};
        walkChildren(screen.children(), -1, 0, elements, seen, widgetCounter);
        for (Renderable renderable : ((ScreenRenderablesAccessor) screen).pikselblok$renderables()) {
            if (seen.add(renderable) && renderable instanceof LayoutElement) {
                elements.add(new ScreenElement(renderable, elements.size(), -1, 0, -1, false, boundsOf(renderable)));
            }
        }
        return elements;
    }

    private static void walkChildren(
            List<? extends GuiEventListener> listeners,
            int parentIndex,
            int depth,
            List<ScreenElement> elements,
            Set<Object> seen,
            int[] widgetCounter) {
        for (GuiEventListener listener : listeners) {
            seen.add(listener);
            int widgetIndex = listener instanceof AbstractWidget ? widgetCounter[0]++ : -1;
            int index = elements.size();
            elements.add(new ScreenElement(listener, index, parentIndex, depth, widgetIndex, true, boundsOf(listener)));
            if (listener instanceof ContainerEventHandler container) {
                walkChildren(container.children(), index, depth + 1, elements, seen, widgetCounter);
            }
        }
    }

    static @Nullable Bounds boundsOf(Object element) {
        if (element instanceof LayoutElement layoutElement) {
            return new Bounds(
                    layoutElement.getX(), layoutElement.getY(), layoutElement.getWidth(), layoutElement.getHeight());
        }
        if (element instanceof GuiEventListener listener) {
            ScreenRectangle rectangle = listener.getRectangle();
            if (rectangle.width() > 0 || rectangle.height() > 0) {
                return new Bounds(rectangle.left(), rectangle.top(), rectangle.width(), rectangle.height());
            }
        }
        return null;
    }

    /** The innermost element whose bounds hold the point; among equals the later one, which is drawn on top. */
    static @Nullable ScreenElement innermostAt(List<ScreenElement> elements, double x, double y) {
        ScreenElement best = null;
        for (ScreenElement element : elements) {
            Bounds bounds = element.bounds();
            if (bounds != null && bounds.contains(x, y) && (best == null || element.depth() >= best.depth())) {
                best = element;
            }
        }
        return best;
    }

    // 1.21.11 runs with intermediary class names (class_4185), so the kind is what tells an agent what it is.
    static String kindOf(Object element) {
        if (element instanceof EditBox) {
            return "edit_box";
        } else if (element instanceof MultiLineEditBox) {
            return "multi_line_edit_box";
        } else if (element instanceof AbstractSliderButton) {
            return "slider";
        } else if (element instanceof Checkbox) {
            return "checkbox";
        } else if (element instanceof CycleButton<?>) {
            return "cycle_button";
        } else if (element instanceof TabButton) {
            return "tab";
        } else if (element instanceof Button) {
            return "button";
        } else if (element instanceof StringWidget) {
            return "text";
        } else if (element instanceof ImageWidget) {
            return "image";
        } else if (element instanceof AbstractSelectionList<?>) {
            return "list";
        } else if (element instanceof ObjectSelectionList.Entry<?>) {
            return "list_entry";
        } else if (element instanceof AbstractScrollArea) {
            return "scroll_area";
        } else if (element instanceof AbstractContainerWidget) {
            return "container";
        } else if (element instanceof AbstractWidget) {
            return "widget";
        } else if (element instanceof ContainerEventHandler) {
            return "group";
        }
        return "element";
    }

    static String runtimeClassName(Object element) {
        String name = element.getClass().getName();
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
