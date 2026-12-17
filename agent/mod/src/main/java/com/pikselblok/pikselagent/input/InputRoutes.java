package com.pikselblok.pikselagent.input;

import com.google.gson.Gson;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** Raw mouse and keyboard, for screens that are not plain widgets: custom server GUIs, books, signs, sliders, lists. */
public final class InputRoutes {
    private static final Gson GSON = new Gson();
    private static final String COORDINATES =
            "GUI coordinates: the space screens are laid out in, 0..guiWidth x 0..guiHeight from /display; element and"
                    + " slot bounds from /screen/elements are in the same space.";
    private static final String UNDER_CURSOR =
            " underCursor/element is the innermost element at the point {index, kind, type, text, widgetIndex, bounds},"
                    + " slot is the container slot there with its item and item tooltip lines. Hover highlights and"
                    + " tooltips render at the cursor from the next frame (/screenshot shows them); widget tooltips are"
                    + " drawn, not readable as text.";

    private InputRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        AgentKeyboard keyboard = new AgentKeyboard();
        table.register("/mouse/move",
                "Move the game's mouse cursor to a point on the open screen, as a real mouse move: hover states and"
                        + " tooltips follow it, and it stays there until the next mouse route, a screen change, or a"
                        + " person moving the real mouse over the window. " + COORDINATES + " Returns {x, y, element,"
                        + " slot, screen}." + UNDER_CURSOR + " Fails with no screen open (the camera owns the cursor"
                        + " then; use /look).",
                JsonSchema.object()
                        .number("x", "GUI x", true)
                        .number("y", "GUI y", true)
                        .build(),
                false,
                request -> ClientThread.call(() -> AgentMouse.move(
                        minecraft, request.requiredDouble("x"), request.requiredDouble("y"))));
        table.register("/mouse/click",
                "Click at a point like a real mouse: moves the cursor there, then press and release through the game's"
                        + " mouse handler (Screen.mouseClicked/mouseReleased with the click position, double-click"
                        + " timing, modifiers). Works on anything the screen hit-tests, including custom-drawn server"
                        + " GUIs, container slots (shift = quick move), list rows, tabs. With no screen open x/y are"
                        + " ignored and the button acts on the key mappings (left attack, right use, middle pick"
                        + " block) like clicking in game; those act on the next client tick (~50 ms). " + COORDINATES
                        + " Returns {ok, screenChanged, screen {open, class, title}, underCursor}." + UNDER_CURSOR,
                JsonSchema.object()
                        .number("x", "GUI x (required while a screen is open)", false)
                        .number("y", "GUI y (required while a screen is open)", false)
                        .integer("button", "0 left (default), 1 right, 2 middle", false)
                        .bool("double", "Send a double click (two clicks inside the 250 ms window)", false)
                        .bool("shift", "Hold Shift in the event's modifiers (quick move in containers)", false)
                        .bool("ctrl", "Hold Ctrl in the event's modifiers", false)
                        .bool("alt", "Hold Alt in the event's modifiers", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> AgentMouse.click(
                        minecraft,
                        optionalCoordinate(request, "x"),
                        optionalCoordinate(request, "y"),
                        request.optionalInt("button", 0),
                        request.optionalBoolean("double", false),
                        clickModifiers(request))));
        table.register("/mouse/drag",
                "Press at one point, move in even steps to another (Screen.mouseMoved + mouseDragged per step), then"
                        + " release there: sliders, scroll bars, map panning, and dragging an item stack across slots"
                        + " to split it (left spreads evenly, right puts one per slot; start on a slot while carrying"
                        + " the stack). Runs in one call. Needs an open screen. " + COORDINATES + " Returns {ok,"
                        + " steps, screenChanged, screen, underCursor}; steps stops early if the screen changes.",
                JsonSchema.object()
                        .number("fromX", "GUI x of the press", true)
                        .number("fromY", "GUI y of the press", true)
                        .number("toX", "GUI x of the release", true)
                        .number("toY", "GUI y of the release", true)
                        .integer("button", "0 left (default), 1 right, 2 middle", false)
                        .integer("steps", "Intermediate moves, 1-" + GuiPointMath.MAX_DRAG_STEPS + " (default 8)", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> AgentMouse.drag(
                        minecraft,
                        request.requiredDouble("fromX"),
                        request.requiredDouble("fromY"),
                        request.requiredDouble("toX"),
                        request.requiredDouble("toY"),
                        request.optionalInt("button", 0),
                        request.optionalInt("steps", 8),
                        Set.of())));
        table.register("/mouse/scroll",
                "Turn the mouse wheel at a point, through the game's mouse handler (scroll sensitivity and discrete"
                        + " scrolling options apply). With a screen open it scrolls what is under the point: lists,"
                        + " creative tabs, chat, scroll areas (read scrollAmount/maxScroll in /screen/elements). With no"
                        + " screen it moves the hotbar selection like the wheel in game. " + COORDINATES + " Returns"
                        + " {ok, screenChanged, screen, underCursor} or selectedHotbarSlot with no screen.",
                JsonSchema.object()
                        .number("x", "GUI x (required while a screen is open)", false)
                        .number("y", "GUI y (required while a screen is open)", false)
                        .number("amount", "Wheel notches: positive scrolls up (hotbar to the left), negative down", true)
                        .bool("horizontal", "Send the amount on the horizontal wheel axis instead", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> AgentMouse.scroll(
                        minecraft,
                        optionalCoordinate(request, "x"),
                        optionalCoordinate(request, "y"),
                        request.requiredDouble("amount"),
                        request.optionalBoolean("horizontal", false))));
        table.register("/key/press",
                "Press a raw keyboard key like a real key event (not a key mapping; for those use /key/click). With a"
                        + " screen open it goes to the screen (Escape closes, Enter confirms, arrows/Tab move focus,"
                        + " Backspace edits, E closes inventories) and, if the screen does not take it, to global keys;"
                        + " with no screen it goes through the game's keyboard handler, so every mapping bound to the"
                        + " key fires (t opens chat, e inventory, f1 hides the HUD, f2 screenshot, f3 debug screen)."
                        + " Key mappings act on the next client tick (~50 ms), so a screen they open is not yet in this"
                        + " response: read /screen/elements after. For F3+G style debug combos use /key/combo. modifiers set the event's modifier bits only"
                        + " (Ctrl+A in a text box); to hold a modifier key itself use /key/combo [\"left_shift\", ...]."
                        + " Cannot fake: code that polls the physical keyboard (Minecraft.hasShiftDown in chat and some"
                        + " settings screens, F3+C crash, key states re-read after the window regains focus). Returns"
                        + " {ok, keys [{name, code}], codeSystem, released, screenChanged, screen}.",
                JsonSchema.object()
                        .string("key", "Key name: escape, enter, tab, backspace, space, f1-f12, a-z, 0-9, up/down/left/right,"
                                + " page_up, page_down, home, end, delete, left_shift, left_control, left_alt, or a"
                                + " vanilla name like key.keyboard.grave.accent; a number of 2+ digits is a GLFW key"
                                + " code (256 escape, 292 f3) on every Minecraft release", true)
                        .array("modifiers", "string", "Modifier bits for the event: shift, ctrl, alt, super", false)
                        .integer("holdMs", "Keep the key down this long before releasing (0-" + AgentKeyboard.MAX_HOLD_MILLIS
                                + ", default 0 = release at once); with a hold the call returns at once", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> keyboard.combo(
                        minecraft,
                        List.of(request.requiredString("key")),
                        keyModifiers(request),
                        request.optionalInt("holdMs", 0))));
        table.register("/key/combo",
                "Press several raw keys in order and release them in reverse, like a person pressing a chord: F3+G"
                        + " chunk borders, F3+H advanced tooltips, F3+B hitboxes, F3+T reload packs (keep F3 first),"
                        + " Ctrl+A / Ctrl+C / Ctrl+V in text boxes (left_control first). Modifier keys in the chord set"
                        + " the modifier bits of the keys after them. Same delivery, key names and limits as"
                        + " /key/press. Returns {ok, keys, codeSystem, released, screenChanged, screen}.",
                JsonSchema.object()
                        .array("keys", "string", "Keys in press order, e.g. [\"f3\", \"g\"] (names as in /key/press)", true)
                        .array("modifiers", "string", "Extra modifier bits for every event: shift, ctrl, alt, super", false)
                        .integer("holdMs", "Keep all keys down this long before releasing (0-" + AgentKeyboard.MAX_HOLD_MILLIS
                                + ", default 0)", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> keyboard.combo(
                        minecraft,
                        List.of(GSON.fromJson(request.requiredJson("keys"), String[].class)),
                        keyModifiers(request),
                        request.optionalInt("holdMs", 0))));
        table.register("/type",
                "Type text into whatever has focus on the open screen, one character event per code point (any"
                        + " Unicode, e.g. Turkish ğüşıöç): chat, command blocks, anvil name, search boxes, sign lines,"
                        + " book pages. A newline in the text is sent as the Enter key (new line in books, but it"
                        + " sends chat). Click the field first if it is not focused (/screen/elements shows focused)."
                        + " Screens filter characters as for a person (chat drops control characters, signs stop at"
                        + " the line width). Returns {ok, characters, enterPresses, focused (the element after typing,"
                        + " with its value), screenChanged, screen}. Fails with no screen open.",
                JsonSchema.object()
                        .string("text", "Text to type", true)
                        .bool("enter", "Press Enter after the text (sends chat, confirms the anvil name)", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> AgentKeyboard.type(
                        minecraft, request.requiredString("text"), request.optionalBoolean("enter", false))));
        table.register("/screen/elements",
                "Structured read of the open screen beyond /state's widget list, to find click targets on custom"
                        + " screens without a screenshot. Returns {open, class, title, guiWidth, guiHeight, cursor {x,y},"
                        + " elements: every child depth-first plus drawn-only renderables with bounds, each {index,"
                        + " parent, depth, kind (button, edit_box, multi_line_edit_box, slider, checkbox, cycle_button,"
                        + " tab, text, image, list, list_entry, scroll_area, container, widget, group, element), type"
                        + " (runtime class; obfuscated-looking on 1.21.11), widgetIndex (for /widget/click), interactive,"
                        + " x, y, width, height, text, value (text boxes), active, hovered, focused, scrollAmount,"
                        + " maxScroll}; container screens add slots [{slot, x, y, width, height, active, item}] and"
                        + " carried; the book editor adds book {currentPage, pages}; sign editors add sign {lines}}."
                        + " Click an element at its centre: x + width/2, y + height/2. " + COORDINATES,
                JsonSchema.empty(), true,
                request -> ClientThread.call(
                        () -> ScreenElementJson.fullScreen(minecraft, GameVersionBridge.currentScreen(minecraft))));
    }

    private static @Nullable Double optionalCoordinate(ApiRequest request, String name) {
        return request.has(name) ? request.requiredDouble(name) : null;
    }

    private static Set<ModifierKey> clickModifiers(ApiRequest request) {
        return InputDispatch.modifiers(
                null,
                request.optionalBoolean("shift", false),
                request.optionalBoolean("ctrl", false),
                request.optionalBoolean("alt", false));
    }

    private static Set<ModifierKey> keyModifiers(ApiRequest request) {
        List<String> names = request.has("modifiers")
                ? List.of(GSON.fromJson(request.requiredJson("modifiers"), String[].class))
                : null;
        return InputDispatch.modifiers(names, false, false, false);
    }
}
