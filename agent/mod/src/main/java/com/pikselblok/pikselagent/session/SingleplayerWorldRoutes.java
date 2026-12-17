package com.pikselblok.pikselagent.session;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelSummary;

public final class SingleplayerWorldRoutes {
    private SingleplayerWorldRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/world/list",
                "List the singleplayer saves, newest played first: {worlds:[{folder, name, lastPlayedEpochMillis,"
                        + " gameMode, hardcore, cheats, version, openable, locked}]}. folder is what /world/open takes.",
                JsonSchema.empty(), true,
                request -> {
                    JsonObject json = new JsonObject();
                    json.add("worlds", SingleplayerWorlds.describe(SingleplayerWorlds.listSummaries(minecraft)));
                    return json;
                });
        table.register("/world/open",
                "Open a singleplayer save from the title screen (fails while connected: /disconnect first). name is"
                        + " the folder from /world/list, or a unique display name. Returns at once; vanilla"
                        + " confirmation screens (experimental settings, backup) may show up, handle them with /state"
                        + " and /widget/click. Poll /state until connected is true.",
                JsonSchema.object().string("name", "Save folder name from /world/list", true).build(), false,
                request -> {
                    List<LevelSummary> summaries = SingleplayerWorlds.listSummaries(minecraft);
                    LevelSummary summary = SingleplayerWorlds.find(summaries, request.requiredString("name"));
                    return SessionRoutes.answer(ClientThread.call(() -> SingleplayerWorlds.scheduleOpen(minecraft, summary)));
                });
        table.register("/world/create",
                "Create and open a new singleplayer world with default settings (normal world type, structures on,"
                        + " normal difficulty, cheats on). The folder name is made from name and made unique. Fails"
                        + " while connected. Returns at once; poll /state until connected is true.",
                JsonSchema.object()
                        .string("name", "World display name", true)
                        .stringEnum("gameMode", "Default survival", false, "survival", "creative", "adventure", "spectator")
                        .string("seed", "Seed text or number; random when omitted", false)
                        .build(),
                false,
                request -> {
                    GameType gameType = GameType.byName(request.optionalString("gameMode", "survival"), null);
                    if (gameType == null) {
                        throw new IllegalArgumentException("gameMode must be survival, creative, adventure or spectator");
                    }
                    String name = request.requiredString("name");
                    String seed = request.has("seed") ? request.requiredString("seed") : null;
                    return SessionRoutes.answer(ClientThread.call(
                            () -> SingleplayerWorlds.scheduleCreate(minecraft, name, gameType, seed)));
                });
    }
}
