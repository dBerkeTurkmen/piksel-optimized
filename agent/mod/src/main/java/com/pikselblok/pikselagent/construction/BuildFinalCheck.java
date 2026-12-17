package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * After the last block: compares every finished cell, door tops and bed heads included, with the full target state.
 * Differences here are usually neighbour-driven properties (stair shape, fence connections, waterlogged) or states set
 * by using the block afterwards (repeater delay, note, open), which the builder does not click.
 */
final class BuildFinalCheck {
    private static final int LISTED_DIFFERENCES = 20;

    private BuildFinalCheck() {}

    static JsonObject run(ClientLevel level, BuildJob job) {
        List<BuildTarget> checked = new ArrayList<>();
        for (BuildTarget target : job.order) {
            if (target.status == BuildTarget.Status.DONE && !target.text.isAir()) {
                checked.add(target);
            }
        }
        checked.addAll(job.plan.companionCells());
        int exact = 0;
        int differing = 0;
        JsonArray differences = new JsonArray();
        for (BuildTarget target : checked) {
            BlockStateText actual = BuildStates.text(level.getBlockState(target.position));
            if (actual.equals(target.text)) {
                exact++;
                continue;
            }
            differing++;
            if (differences.size() < LISTED_DIFFERENCES) {
                JsonObject difference = target.toJson();
                difference.remove("item");
                difference.addProperty("actual", actual.format());
                differences.add(difference);
            }
        }
        JsonObject result = new JsonObject();
        result.addProperty("checked", checked.size());
        result.addProperty("exactMatches", exact);
        result.addProperty("differing", differing);
        result.add("differences", differences);
        return result;
    }
}
