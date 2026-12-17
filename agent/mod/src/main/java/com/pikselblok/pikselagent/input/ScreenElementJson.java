package com.pikselblok.pikselagent.input;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.input.mixin.BookEditScreenPagesAccessor;
import com.pikselblok.pikselagent.input.mixin.SignEditScreenTextAccessor;
import com.pikselblok.pikselagent.inventory.ItemStackJson;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/** JSON views of a screen for the input routes: the whole element tree, one point, or the focused element. */
final class ScreenElementJson {
    private ScreenElementJson() {}

    static JsonObject screenSummary(@Nullable Screen screen) {
        JsonObject json = new JsonObject();
        json.addProperty("open", screen != null);
        if (screen != null) {
            json.addProperty("class", ScreenElements.runtimeClassName(screen));
            json.addProperty("title", screen.getTitle().getString());
        }
        return json;
    }

    static JsonObject fullScreen(Minecraft minecraft, @Nullable Screen screen) {
        JsonObject json = screenSummary(screen);
        if (screen == null) {
            return json;
        }
        json.addProperty("guiWidth", minecraft.getWindow().getGuiScaledWidth());
        json.addProperty("guiHeight", minecraft.getWindow().getGuiScaledHeight());
        json.add("cursor", cursor(minecraft));
        JsonArray elementsJson = new JsonArray();
        for (ScreenElements.ScreenElement element : ScreenElements.flatten(screen)) {
            elementsJson.add(element(element));
        }
        json.add("elements", elementsJson);
        if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            json.add("slots", ContainerSlots.read(containerScreen));
            json.add("carried", ItemStackJson.of(containerScreen.getMenu().getCarried()));
        }
        if (screen instanceof BookEditScreen bookScreen) {
            BookEditScreenPagesAccessor book = (BookEditScreenPagesAccessor) bookScreen;
            JsonObject bookJson = new JsonObject();
            bookJson.addProperty("currentPage", book.pikselblok$currentPage());
            JsonArray pages = new JsonArray();
            book.pikselblok$pages().forEach(pages::add);
            bookJson.add("pages", pages);
            json.add("book", bookJson);
        }
        if (screen instanceof AbstractSignEditScreen signScreen) {
            JsonArray lines = new JsonArray();
            for (String line : ((SignEditScreenTextAccessor) signScreen).pikselblok$messages()) {
                lines.add(line);
            }
            JsonObject signJson = new JsonObject();
            signJson.add("lines", lines);
            json.add("sign", signJson);
        }
        return json;
    }

    /** What is under a GUI point: the innermost element, and for container screens the slot with its tooltip. */
    static JsonObject point(Minecraft minecraft, Screen screen, double x, double y) {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        List<ScreenElements.ScreenElement> elements = ScreenElements.flatten(screen);
        ScreenElements.ScreenElement innermost = ScreenElements.innermostAt(elements, x, y);
        if (innermost != null) {
            json.add("element", element(innermost));
        }
        if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            Slot slot = ContainerSlots.slotAt(containerScreen, x, y);
            if (slot != null) {
                json.add("slot", ContainerSlots.describe(minecraft, slot));
            }
        }
        return json;
    }

    /** The leaf of the screen's focus chain, e.g. the edit box that receives typed text. */
    static @Nullable JsonObject focused(Screen screen) {
        GuiEventListener focused = screen.getFocused();
        while (focused instanceof ContainerEventHandler container && container.getFocused() != null) {
            focused = container.getFocused();
        }
        if (focused == null) {
            return null;
        }
        for (ScreenElements.ScreenElement element : ScreenElements.flatten(screen)) {
            if (element.element() == focused) {
                return element(element);
            }
        }
        return null;
    }

    static JsonObject cursor(Minecraft minecraft) {
        JsonObject json = new JsonObject();
        json.addProperty("x", InputDispatch.cursorGuiX(minecraft));
        json.addProperty("y", InputDispatch.cursorGuiY(minecraft));
        return json;
    }

    private static JsonObject element(ScreenElements.ScreenElement screenElement) {
        Object element = screenElement.element();
        JsonObject json = new JsonObject();
        json.addProperty("index", screenElement.index());
        if (screenElement.parentIndex() >= 0) {
            json.addProperty("parent", screenElement.parentIndex());
        }
        json.addProperty("depth", screenElement.depth());
        json.addProperty("kind", ScreenElements.kindOf(element));
        json.addProperty("type", ScreenElements.runtimeClassName(element));
        if (screenElement.widgetIndex() >= 0) {
            json.addProperty("widgetIndex", screenElement.widgetIndex());
        }
        json.addProperty("interactive", screenElement.interactive());
        ScreenElements.Bounds bounds = screenElement.bounds();
        if (bounds != null) {
            json.addProperty("x", bounds.x());
            json.addProperty("y", bounds.y());
            json.addProperty("width", bounds.width());
            json.addProperty("height", bounds.height());
        }
        if (element instanceof AbstractWidget widget) {
            json.addProperty("text", widget.getMessage().getString());
            json.addProperty("active", widget.isActive());
            json.addProperty("hovered", widget.isHovered());
        } else if (element instanceof ObjectSelectionList.Entry<?> entry) {
            json.addProperty("text", entry.getNarration().getString());
        }
        if (element instanceof EditBox editBox) {
            json.addProperty("value", editBox.getValue());
        } else if (element instanceof MultiLineEditBox multiLineEditBox) {
            json.addProperty("value", multiLineEditBox.getValue());
        }
        if (element instanceof GuiEventListener listener) {
            json.addProperty("focused", listener.isFocused());
        }
        if (element instanceof AbstractScrollArea scrollArea) {
            json.addProperty("scrollAmount", scrollArea.scrollAmount());
            json.addProperty("maxScroll", scrollArea.maxScrollAmount());
        }
        return json;
    }
}
