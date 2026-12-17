package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;

/** One /build/start request and its progress. Every field is read and written on the client thread only. */
final class BuildJob {
    enum State {
        RUNNING,
        PAUSED,
        MISSING_MATERIALS,
        FINISHED,
        FAILED,
        CANCELLED;

        String jsonName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    enum Phase {
        SELECT,
        WALK,
        AIM,
        CLICK,
        VERIFY,
        BREAK
    }

    private static final int KEPT_ERRORS = 50;
    private static final int REPORTED_ERRORS = 20;

    final String id;
    final LoadedPlan plan;
    final List<BuildTarget> order;
    final ClientLevel level;
    /** Cells of non-air targets and door tops/bed heads: the builder never stands in one. */
    final Set<Long> targetCells = new HashSet<>();
    final long startedAtNanos = System.nanoTime();

    State state = State.RUNNING;
    @Nullable String reason;
    long finishedAtNanos;
    boolean screenOpen;
    Phase phase = Phase.SELECT;
    int phaseTicks;
    int firstPendingIndex;

    @Nullable BuildTarget current;
    PlacementSimulator.@Nullable Click click;
    boolean stackClick;
    /** Tried first by the next selection: the cell just walked to, or one that needs a repeat click. */
    @Nullable BuildTarget focus;

    @Nullable BuildTarget walkTarget;
    List<StandSpotRanking.Spot> standSpots = List.of();
    int standSpotIndex;
    @Nullable String gotoId;
    @Nullable String lastWalkProblem;

    int placed;
    int alreadyCorrect;
    int failed;
    int skipped;
    int errorCount;
    private final Deque<JsonObject> errors = new ArrayDeque<>();
    List<MaterialTally.Line> missingMaterials = List.of();
    @Nullable JsonObject finalCheck;

    BuildJob(String id, LoadedPlan plan, List<BuildTarget> order, ClientLevel level) {
        this.id = id;
        this.plan = plan;
        this.order = List.copyOf(order);
        this.level = level;
        for (BuildTarget target : order) {
            if (!target.text.isAir()) {
                targetCells.add(target.position.asLong());
            }
        }
        for (BuildTarget companion : plan.companionCells()) {
            targetCells.add(companion.position.asLong());
        }
    }

    boolean isActive() {
        return state == State.RUNNING || state == State.PAUSED || state == State.MISSING_MATERIALS;
    }

    void finish(State finalState, String finalReason) {
        if (!isActive()) {
            return;
        }
        state = finalState;
        reason = finalReason;
        finishedAtNanos = System.nanoTime();
    }

    void enterPhase(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    void markDone(BuildTarget target, boolean placedNow) {
        if (!target.isPending()) {
            return;
        }
        target.status = BuildTarget.Status.DONE;
        if (placedNow) {
            placed++;
        } else {
            alreadyCorrect++;
        }
    }

    void markFailed(BuildTarget target, BuildTarget.Status status, String why) {
        if (!target.isPending()) {
            return;
        }
        target.fail(status, why);
        if (status == BuildTarget.Status.SKIPPED) {
            skipped++;
        } else {
            failed++;
        }
        errorCount++;
        JsonObject error = target.toJson();
        error.addProperty("status", status.jsonName());
        error.addProperty("reason", why);
        errors.addLast(error);
        while (errors.size() > KEPT_ERRORS) {
            errors.removeFirst();
        }
    }

    int pendingCount() {
        return order.size() - placed - alreadyCorrect - failed - skipped;
    }

    long elapsedMillis() {
        long end = isActive() ? System.nanoTime() : finishedAtNanos;
        return (end - startedAtNanos) / 1_000_000L;
    }

    JsonObject toStatusJson() {
        JsonObject status = new JsonObject();
        status.addProperty("id", id);
        status.addProperty("state", state.jsonName());
        if (reason != null) {
            status.addProperty("reason", reason);
        }
        status.addProperty("source", plan.source());
        status.addProperty("total", order.size());
        status.addProperty("placed", placed);
        status.addProperty("alreadyCorrect", alreadyCorrect);
        status.addProperty("remaining", pendingCount());
        status.addProperty("failed", failed);
        status.addProperty("skipped", skipped);
        status.addProperty("screenOpen", screenOpen);
        status.addProperty("elapsedMs", elapsedMillis());
        if (placed > 0 && isActive()) {
            status.addProperty("etaSeconds", Math.round(elapsedMillis() / 1000.0 / placed * pendingCount()));
        }
        if (isActive()) {
            JsonObject step = new JsonObject();
            step.addProperty("phase", phase.name().toLowerCase(Locale.ROOT));
            BuildTarget target = phase == Phase.WALK ? walkTarget : current;
            if (target != null && phase != Phase.SELECT) {
                step.add("target", target.toJson());
            }
            if (phase == Phase.WALK && standSpotIndex < standSpots.size()) {
                StandSpotRanking.Spot spot = standSpots.get(standSpotIndex);
                step.addProperty("walkingTo", spot.x() + " " + spot.y() + " " + spot.z());
            }
            status.add("currentStep", step);
        }
        if (lastWalkProblem != null) {
            status.addProperty("lastWalkProblem", lastWalkProblem);
        }
        if (!missingMaterials.isEmpty()) {
            status.add("missingMaterials", BuildJson.materials(missingMaterials));
        }
        status.addProperty("errorCount", errorCount);
        JsonArray recentErrors = new JsonArray();
        errors.stream().skip(Math.max(0, errors.size() - REPORTED_ERRORS)).forEach(recentErrors::add);
        status.add("errors", recentErrors);
        if (!plan.problems().isEmpty()) {
            JsonObject problems = new JsonObject();
            for (Map.Entry<String, Integer> problem : plan.problems().entrySet()) {
                problems.addProperty(problem.getKey(), problem.getValue());
            }
            status.add("planProblems", problems);
        }
        if (finalCheck != null) {
            status.add("finalCheck", finalCheck);
        }
        return status;
    }
}
