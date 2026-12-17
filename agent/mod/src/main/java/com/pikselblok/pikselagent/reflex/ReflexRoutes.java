package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class ReflexRoutes {
    private ReflexRoutes() {}

    public static void register(RouteTable table) {
        ReflexLog log = new ReflexLog();
        AutoEatReflex autoEat = new AutoEatReflex(log);
        AutoDefendReflex autoDefend = new AutoDefendReflex(log);
        AutoRespawnReflex autoRespawn = new AutoRespawnReflex(log);
        AutoTotemReflex autoTotem = new AutoTotemReflex(log);
        AutoArmorReflex autoArmor = new AutoArmorReflex(log);
        HazardStopReflex hazardStop = new HazardStopReflex(log);
        ClientTickEvents.START_CLIENT_TICK.register(hazardStop::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            autoRespawn.onEndTick(minecraft);
            autoDefend.onEndTick(minecraft);
            autoEat.onEndTick(minecraft);
            autoTotem.onEndTick(minecraft);
            autoArmor.onEndTick(minecraft);
        });
        table.register("/reflexes",
                "Read or change the client-side reflexes, which act every tick without waiting for the caller. All"
                        + " are off by default. autoEat: at or below foodThreshold (default 14), or at low health, eat"
                        + " the most nourishing safe food and restore the held slot. autoDefend: hit hostile mobs in"
                        + " reach with the best hotbar sword or axe; named NPCs and neutral mobs only after the player"
                        + " was hurt. autoRespawn: press respawn on the death screen and log the death position."
                        + " autoTotem: keep a Totem of Undying in the offhand when one is in the inventory."
                        + " autoArmor: with no screen open, wear the best armor in the inventory (empty slots take any"
                        + " piece, worn pieces are replaced by better ones; elytra is never swapped out)."
                        + " hazardStop: while forward is held (by the caller, /goto or a key press), release it when"
                        + " the next step would enter lava, fire or a damaging block, drop more than hazardMaxFall"
                        + " blocks (default 3; not checked while jumping, sneaking or airborne) or fall into the void;"
                        + " logged. A /goto that keeps pushing into the hazard stalls and fails by itself."
                        + " Reflexes pause Baritone while they act. Omitted fields stay unchanged. Returns the settings"
                        + " and the reflex log entries after afterSequence.",
                JsonSchema.object()
                        .bool("autoEat", "Turn auto-eat on or off", false)
                        .integer("foodThreshold", "Eat at or below this food level, 1-19", false)
                        .bool("autoDefend", "Turn auto-defend on or off", false)
                        .bool("autoRespawn", "Turn auto-respawn on or off", false)
                        .bool("autoTotem", "Turn auto-totem on or off", false)
                        .bool("autoArmor", "Turn auto-armor on or off", false)
                        .bool("hazardStop", "Turn hazard-stop on or off", false)
                        .integer("hazardMaxFall", "Largest drop in blocks that hazardStop still walks off, 1-100, default 3", false)
                        .integer("afterSequence", "Return log entries with a higher sequence (default 0 = all kept)", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> {
                    autoEat.configure(
                            request.has("autoEat") ? request.optionalBoolean("autoEat", false) : null,
                            request.has("foodThreshold") ? request.optionalInt("foodThreshold", 0) : null);
                    if (request.has("autoDefend")) {
                        autoDefend.configure(request.optionalBoolean("autoDefend", false));
                    }
                    if (request.has("autoRespawn")) {
                        autoRespawn.configure(request.optionalBoolean("autoRespawn", false));
                    }
                    if (request.has("autoTotem")) {
                        autoTotem.configure(request.optionalBoolean("autoTotem", false));
                    }
                    if (request.has("autoArmor")) {
                        autoArmor.configure(request.optionalBoolean("autoArmor", false));
                    }
                    hazardStop.configure(
                            request.has("hazardStop") ? request.optionalBoolean("hazardStop", false) : null,
                            request.has("hazardMaxFall") ? request.optionalInt("hazardMaxFall", 0) : null);
                    JsonObject json = new JsonObject();
                    json.add("autoEat", autoEat.settings());
                    json.add("autoDefend", autoDefend.settings());
                    json.add("autoRespawn", autoRespawn.settings());
                    json.add("autoTotem", autoTotem.settings());
                    json.add("autoArmor", autoArmor.settings());
                    json.add("hazardStop", hazardStop.settings());
                    json.add("log", log.after(request.optionalInt("afterSequence", 0)));
                    return json;
                }));
    }
}
