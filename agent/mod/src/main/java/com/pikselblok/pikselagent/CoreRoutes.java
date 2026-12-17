package com.pikselblok.pikselagent;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.motion.SmoothLook;
import com.pikselblok.pikselagent.version.ContainerClickType;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Player state, chat and raw input: the routes the client had before the feature packages. */
final class CoreRoutes {
    private static final Gson GSON = new Gson();
    private static final long MAX_CHAT_WAIT_MILLIS = 25_000;

    private CoreRoutes() {}

    static void register(RouteTable table, ChatLog chatLog) {
        InputController inputController = new InputController();
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/state",
                "Snapshot of the client: server address, player position/rotation/health/food/dimension, inventory"
                        + " with item lore, and the open screen (title, widgets, container slots).",
                JsonSchema.empty(), true,
                request -> ClientThread.call(() -> GameStateReader.readState(minecraft)));
        table.register("/chat/log",
                "Received chat, system and action-bar messages after a sequence number (0 = all kept, last 1000)."
                        + " Returns an array of {sequence, epochMillis, kind, text}. With waitMs it long-polls: returns"
                        + " as soon as a newer message arrives; to react fast, call it in a loop with the last"
                        + " sequence and waitMs=25000 instead of sleeping between calls.",
                JsonSchema.object()
                        .integer("after", "Return entries with a higher sequence than this", false)
                        .integer("waitMs", "Long-poll: wait up to this many milliseconds (0-" + MAX_CHAT_WAIT_MILLIS + ", default 0) for a newer entry", false)
                        .build(),
                true,
                request -> {
                    long waitMillis = request.optionalLong("waitMs", 0);
                    if (waitMillis < 0 || waitMillis > MAX_CHAT_WAIT_MILLIS) {
                        throw new IllegalArgumentException("waitMs must be 0-" + MAX_CHAT_WAIT_MILLIS);
                    }
                    List<ChatLog.ChatEntry> found;
                    try {
                        found = chatLog.awaitEntriesAfter(request.optionalLong("after", 0), waitMillis);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("interrupted while waiting for chat", exception);
                    }
                    JsonArray entries = new JsonArray();
                    for (ChatLog.ChatEntry entry : found) {
                        entries.add(GSON.toJsonTree(entry));
                    }
                    return entries;
                });
        table.register("/command", "Run a slash command as the player (leading slash optional).",
                JsonSchema.object().string("command", "Command text, e.g. \"spawn\" or \"/tpa Steve\"", true).build(),
                false,
                request -> message(ClientThread.call(
                        () -> InputController.sendCommand(minecraft, request.requiredString("command")))));
        table.register("/chat/send", "Send a public chat message.",
                JsonSchema.object().string("message", "Chat text", true).build(), false,
                request -> message(ClientThread.call(
                        () -> InputController.sendChat(minecraft, request.requiredString("message")))));
        table.register("/click", "Click a slot of the open container screen.",
                JsonSchema.object()
                        .integer("slot", "Slot index as listed in /state screen.slots", true)
                        .integer("button", "0 left, 1 right (default 0); for SWAP the hotbar slot 0-8", false)
                        .stringEnum("input", "Click kind (default PICKUP)", false,
                                "PICKUP", "QUICK_MOVE", "SWAP", "CLONE", "THROW", "QUICK_CRAFT", "PICKUP_ALL")
                        .build(),
                false,
                request -> message(ClientThread.call(() -> InputController.clickSlot(
                        minecraft,
                        request.requiredInt("slot"),
                        request.optionalInt("button", 0),
                        ContainerClickType.valueOf(request.optionalString("input", "PICKUP"))))));
        table.register("/widget/click", "Click a widget (button) of the open screen by its index in /state.",
                JsonSchema.object().integer("index", "Widget index from /state screen.widgets", true).build(), false,
                request -> message(ClientThread.call(
                        () -> InputController.clickWidget(minecraft, request.requiredInt("index")))));
        table.register("/widget/type", "Replace the text of an edit box widget.",
                JsonSchema.object()
                        .integer("index", "Widget index from /state screen.widgets", true)
                        .string("text", "Text to put in the box", true)
                        .build(),
                false,
                request -> message(ClientThread.call(() -> InputController.typeIntoWidget(
                        minecraft, request.requiredInt("index"), request.requiredString("text")))));
        table.register("/close", "Close the open screen.", JsonSchema.empty(), false,
                request -> message(ClientThread.call(() -> InputController.closeScreen(minecraft))));
        table.register("/hotbar", "Select a hotbar slot.",
                JsonSchema.object().integer("slot", "Hotbar slot 0-8", true).build(), false,
                request -> message(ClientThread.call(
                        () -> InputController.selectHotbarSlot(minecraft, request.requiredInt("slot")))));
        table.register("/look",
                "Set the player's rotation. Without durationMs it snaps instantly (anticheats may flag large snaps);"
                        + " with durationMs it turns smoothly along an eased curve and returns a job to poll with"
                        + " /look/status (see also /look/at for points and entities).",
                SmoothLook.addTimingSchema(JsonSchema.object()
                        .number("yaw", "Degrees; 0 = south (+Z), 90 = west, 180 = north, -90 = east", true)
                        .number("pitch", "Degrees; -90 up, 0 level, 90 down", true))
                        .build(),
                false,
                request -> {
                    if (request.has("durationMs")) {
                        return SmoothLook.startRotation(
                                request, request.requiredDouble("yaw"), request.requiredDouble("pitch"));
                    }
                    SmoothLook.cancelRunningForInstantLook();
                    return message(ClientThread.call(() -> InputController.look(
                            minecraft, (float) request.requiredDouble("yaw"), (float) request.requiredDouble("pitch"))));
                });
        table.register("/key/click", "Press and release a key mapping once.",
                JsonSchema.object()
                        .string("key", "forward/back/left/right/jump/sneak/sprint/use/attack, or any mapping name such as key.inventory, key.drop, key.swapOffhand", true)
                        .build(),
                false,
                request -> message(ClientThread.call(
                        () -> InputController.clickKey(minecraft, request.requiredString("key")))));
        table.register("/key/hold", "Hold key mappings for a duration (returns immediately; keys release later).",
                JsonSchema.object()
                        .array("keys", "string", "Key names, e.g. [\"forward\", \"sprint\"] (same names as /key/click)", true)
                        .integer("ms", "How long to hold, milliseconds", true)
                        .build(),
                false,
                request -> message(ClientThread.call(() -> inputController.holdKeys(
                        minecraft,
                        GSON.fromJson(request.requiredJson("keys"), String[].class),
                        request.requiredInt("ms")))));
    }

    static JsonObject message(String text) {
        JsonObject json = new JsonObject();
        json.addProperty("ok", text);
        return json;
    }
}
