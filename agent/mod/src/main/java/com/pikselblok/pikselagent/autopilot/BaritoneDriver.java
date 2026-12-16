package com.pikselblok.pikselagent.autopilot;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import baritone.api.pathing.goals.Goal;
import baritone.api.process.IBaritoneProcess;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/**
 * Every Baritone API call of the agent client; must run on the client thread. The message buffer is locked because
 * Baritone also logs from its path calculation threads.
 */
final class BaritoneDriver {
    private static final int KEPT_MESSAGES = 200;

    private final ArrayDeque<String> messages = new ArrayDeque<>();
    private long messageSequence;

    void captureMessages() {
        Settings.Setting<Consumer<Component>> logger = BaritoneAPI.getSettings().logger;
        Consumer<Component> original = logger.value;
        logger.value = component -> {
            remember(component.getString());
            original.accept(component);
        };
    }

    /** Sequence number of the next message, so a caller can collect only what one command printed. */
    synchronized long nextMessageSequence() {
        return messageSequence;
    }

    synchronized JsonArray messagesSince(long sequence) {
        JsonArray result = new JsonArray();
        long firstKept = messageSequence - messages.size();
        long index = firstKept;
        for (String message : messages) {
            if (index >= sequence) {
                result.add(message);
            }
            index++;
        }
        return result;
    }

    boolean execute(String command) {
        return baritone().getCommandManager().execute(command);
    }

    boolean isBusy() {
        IBaritone baritone = baritone();
        return baritone.getPathingBehavior().isPathing()
                || baritone.getPathingControlManager().mostRecentInControl().isPresent();
    }

    boolean stop() {
        return baritone().getPathingBehavior().cancelEverything();
    }

    JsonObject status() {
        IBaritone baritone = baritone();
        JsonObject status = new JsonObject();
        status.addProperty("busy", isBusy());
        status.addProperty("pathing", baritone.getPathingBehavior().isPathing());
        Optional<IBaritoneProcess> process = baritone.getPathingControlManager().mostRecentInControl();
        status.addProperty("process", process.map(IBaritoneProcess::displayName).orElse(null));
        Goal goal = baritone.getPathingBehavior().getGoal();
        status.addProperty("goal", goal == null ? null : goal.toString());
        return status;
    }

    private synchronized void remember(String message) {
        messages.addLast(message);
        messageSequence++;
        if (messages.size() > KEPT_MESSAGES) {
            messages.removeFirst();
        }
    }

    private static IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }
}
