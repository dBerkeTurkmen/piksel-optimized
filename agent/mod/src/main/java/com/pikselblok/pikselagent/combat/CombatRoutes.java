package com.pikselblok.pikselagent.combat;

import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.motion.AgentEntitySelector;
import com.pikselblok.pikselagent.motion.MotionJobRunner;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** /combat/fight, /combat/status, /combat/cancel. */
public final class CombatRoutes {
    private CombatRoutes() {}

    public static void register(RouteTable table) {
        MotionJobRunner<CombatJob> runner = new MotionJobRunner<>("combat", new CombatPilot());
        ClientTickEvents.END_CLIENT_TICK.register(runner::onEndClientTick);
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/combat/fight",
                "Fight the nearest matching entity (entityId, types, name; within 32 blocks, then locked on) with real"
                        + " inputs. Melee: tracks it with smooth aim every tick, clicks the attack key only when the"
                        + " crosshair is on it, it is in reach and the attack cooldown is ~full (full damage), W-taps"
                        + " (lets go of sprint) after sprint hits for knockback, picks the hotbar weapon with the most"
                        + " damage per second, holds keepDistance (default 70% of reach), strafes in alternating"
                        + " directions with strafe:true, raises an offhand shield during the cooldown with"
                        + " useShield:true, backs off while health <= retreatHealth. Bow (mode:\"bow\"): needs a bow in"
                        + " the hotbar and arrows; draws fully, leads the target by its measured velocity with arrow"
                        + " gravity and drag, and releases only when aimed (keeps ~15 blocks). Straight-line footwork"
                        + " only: no pathfinding to the target. Returns at once; poll /combat/status. Ends with state"
                        + " done (target died, or duration elapsed with until:\"timeout\") or failed (target lost, got"
                        + " away, player died, duration ended with until:\"dead\"). Starting it stops any other movement"
                        + " job; pauses while a screen is open.",
                AgentEntitySelector.addSchema(JsonSchema.object())
                        .stringEnum("mode", "melee (default) or bow", false, "melee", "bow")
                        .integer("durationMs", "Fight at most this long (default 60000, max 600000)", false)
                        .stringEnum("until", "dead (default): success only when the target dies; timeout: fight for"
                                + " the whole duration", false, "dead", "timeout")
                        .bool("strafe", "Circle the target by strafing left/right (default false)", false)
                        .number("keepDistance", "Distance to hold in blocks (default melee 70% of reach, bow 15;"
                                + " 0-40)", false)
                        .bool("useShield", "Block with a shield in the offhand between hits (default false)", false)
                        .number("retreatHealth", "Back off while own health is at or below this (default 6 = 3"
                                + " hearts; 0 never)", false)
                        .bool("switchWeapon", "Melee: select the best hotbar weapon first (default true)", false)
                        .build(),
                false,
                request -> {
                    CombatJob.Settings settings = settingsFrom(request);
                    return ClientThread.call(
                            () -> runner.start(minecraft, new CombatJob(runner.nextJobId(), settings)));
                });
        table.register("/combat/status",
                "Progress of a fight (default: the running one, else the latest): id, state"
                        + " (running/done/failed/cancelled, or none), reason (the end reason), mode, until, target,"
                        + " targetId, targetHealth/targetMaxHealth (as the client sees them), damageObserved (drops in"
                        + " the target's health while fighting, from any source), attacks (attack clicks), shots"
                        + " (arrows released), activity (closing in/attacking/blocking/retreating/drawing/aiming),"
                        + " distance, aimErrorDegrees, weaponSlot, paused, elapsedMs.",
                JsonSchema.object().string("id", "Job id, e.g. \"combat-1\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = optionalJobId(request);
                    return ClientThread.call(() -> runner.status(jobId));
                });
        table.register("/combat/cancel",
                "Stop a fight and release all keys (a drawn bow fires as the use key goes up). Without id it stops"
                        + " the running fight. Returns the job status.",
                JsonSchema.object().string("id", "Job id to cancel (optional)", false).build(),
                false,
                request -> {
                    String jobId = optionalJobId(request);
                    return ClientThread.call(() -> runner.cancel(jobId));
                });
    }

    private static CombatJob.Settings settingsFrom(ApiRequest request) {
        AgentEntitySelector selector = AgentEntitySelector.fromRequest(request);
        CombatJob.Mode mode = CombatJob.Mode.valueOf(request.optionalString("mode", "melee").toUpperCase(Locale.ROOT));
        long durationMillis = request.optionalLong("durationMs", 60_000);
        if (durationMillis < 1_000 || durationMillis > 600_000) {
            throw new IllegalArgumentException("durationMs must be 1000-600000");
        }
        String until = request.optionalString("until", "dead");
        if (!until.equals("dead") && !until.equals("timeout")) {
            throw new IllegalArgumentException("until must be dead or timeout");
        }
        double keepDistance = request.optionalDouble("keepDistance", 0);
        if (keepDistance < 0 || keepDistance > 40) {
            throw new IllegalArgumentException("keepDistance must be 0-40");
        }
        double retreatHealth = request.optionalDouble("retreatHealth", 6);
        if (retreatHealth < 0 || retreatHealth > 40) {
            throw new IllegalArgumentException("retreatHealth must be 0-40");
        }
        return new CombatJob.Settings(selector, mode, durationMillis, until.equals("dead"),
                request.optionalBoolean("strafe", false), keepDistance, request.optionalBoolean("useShield", false),
                retreatHealth, request.optionalBoolean("switchWeapon", true));
    }

    private static @Nullable String optionalJobId(ApiRequest request) {
        return request.has("id") ? request.requiredString("id") : null;
    }
}
