package com.pikselblok.pikselagent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/** Flattens a screen's widget tree (dialogs nest their body inside scroll containers); indexes match readWidgets. */
final class ScreenWidgets {
    private ScreenWidgets() {}

    static List<AbstractWidget> collect(Screen screen) {
        List<AbstractWidget> widgets = new ArrayList<>();
        collectInto(screen.children(), widgets);
        return widgets;
    }

    private static void collectInto(List<? extends GuiEventListener> listeners, List<AbstractWidget> widgets) {
        for (GuiEventListener listener : listeners) {
            if (listener instanceof AbstractWidget widget) {
                widgets.add(widget);
            }
            if (listener instanceof ContainerEventHandler container) {
                collectInto(container.children(), widgets);
            }
        }
    }

    static JsonArray readWidgets(Screen screen) {
        JsonArray widgetsJson = new JsonArray();
        List<AbstractWidget> widgets = collect(screen);
        for (int index = 0; index < widgets.size(); index++) {
            AbstractWidget widget = widgets.get(index);
            JsonObject widgetJson = new JsonObject();
            widgetJson.addProperty("index", index);
            widgetJson.addProperty("type", widget.getClass().getSimpleName());
            widgetJson.addProperty("text", widget.getMessage().getString());
            if (widget instanceof EditBox editBox) {
                widgetJson.addProperty("value", editBox.getValue());
            }
            widgetJson.addProperty("active", widget.isActive());
            widgetJson.addProperty("x", widget.getX());
            widgetJson.addProperty("y", widget.getY());
            widgetJson.addProperty("width", widget.getWidth());
            widgetJson.addProperty("height", widget.getHeight());
            if (widget instanceof AbstractScrollArea scrollArea) {
                // > 0 means the content does not fit and the player has to scroll (dialog bodies too tall for the GUI).
                widgetJson.addProperty("maxScroll", scrollArea.maxScrollAmount());
            }
            widgetsJson.add(widgetJson);
        }
        return widgetsJson;
    }
}
