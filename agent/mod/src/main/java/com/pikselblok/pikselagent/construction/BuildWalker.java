package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.RouteTable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;

/**
 * Walks through the existing /goto job (pathfinding package) by calling its routes in-process, so the builder walks
 * exactly like /goto does and shares its single job slot. Called on the client thread, where the routes' own
 * ClientThread.call runs inline.
 */
final class BuildWalker {
    record WalkStatus(String state, String reason) {}

    private static final int GOTO_TIMEOUT_MILLIS = 60_000;
    private static final int RANKED_SPOTS = 400;
    private static final int KEPT_SPOTS = 4;

    private final RouteTable table;

    BuildWalker(RouteTable table) {
        this.table = table;
    }

    /** Up to four standable spots within reach of the target, best first. */
    static List<StandSpotRanking.Spot> standSpots(ClientLevel level, LocalPlayer player, BuildJob job,
            BuildTarget target) {
        double reach = player.blockInteractionRange() - 0.5;
        List<StandSpotRanking.Spot> standable = new ArrayList<>();
        for (StandSpotRanking.Spot spot : StandSpotRanking.rank(target.position.getX(), target.position.getY(),
                target.position.getZ(), player.getX(), player.getY(), player.getZ(), reach, job.plan.footprint(),
                RANKED_SPOTS)) {
            if (BuildWorldChecks.isStandable(level, spot, job.targetCells)) {
                standable.add(spot);
                if (standable.size() == KEPT_SPOTS) {
                    break;
                }
            }
        }
        return standable;
    }

    /** Starts a goto to the spot (exact block) and returns its job id. */
    String start(StandSpotRanking.Spot spot) {
        JsonObject body = new JsonObject();
        body.addProperty("x", spot.x());
        body.addProperty("y", spot.y());
        body.addProperty("z", spot.z());
        body.addProperty("tolerance", 0);
        body.addProperty("timeoutMs", GOTO_TIMEOUT_MILLIS);
        return table.invoke("/goto", body).getAsJsonObject().get("id").getAsString();
    }

    WalkStatus status(String gotoId) {
        JsonObject body = new JsonObject();
        body.addProperty("id", gotoId);
        JsonObject status = table.invoke("/goto/status", body).getAsJsonObject();
        String reason = status.has("reason") ? status.get("reason").getAsString() : "";
        return new WalkStatus(status.get("state").getAsString(), reason);
    }

    void cancel(String gotoId) {
        JsonObject body = new JsonObject();
        body.addProperty("id", gotoId);
        table.invoke("/goto/cancel", body);
    }
}
