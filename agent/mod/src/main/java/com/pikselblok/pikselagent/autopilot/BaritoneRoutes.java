package com.pikselblok.pikselagent.autopilot;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.Locale;

/** Registered only when the Baritone mod is loaded; nothing else in the agent client touches Baritone classes. */
public final class BaritoneRoutes {
    private static final long START_GRACE_MILLIS = 3_000;
    private static final long POLL_INTERVAL_MILLIS = 250;
    private static final long DEFAULT_TIMEOUT_MILLIS = 120_000;
    private static final long MAX_TIMEOUT_MILLIS = 3_600_000;
    private static final String COMMAND_EXAMPLES = " Examples: \"mine 16 oak_log\" (stops when the inventory holds 16),"
            + " \"goto 100 64 -20\", \"goto iron_ore\", \"follow player Steve\", \"farm 32\", \"explore\","
            + " \"set allowBreak false\". No # prefix.";

    private BaritoneRoutes() {}

    public static void register(RouteTable table) {
        BaritoneDriver driver = new BaritoneDriver();
        driver.captureMessages();

        table.register("/baritone/run",
                "Run a Baritone command and wait until Baritone is idle again (or timeout). Pathing digs, places,"
                        + " swims and parkours, unlike /goto. Returns state (finished = it ran and stopped,"
                        + " never_started = rejected or nothing to do, timed_out = still running; it keeps running),"
                        + " accepted, elapsedMs, the messages Baritone printed meanwhile, and its final status."
                        + COMMAND_EXAMPLES,
                JsonSchema.object()
                        .string("command", "Baritone command without the # prefix", true)
                        .integer("timeoutMs", "Stop waiting after this many ms (default 120000, max 3600000)", false)
                        .build(),
                false,
                request -> run(driver, request.requiredString("command"), timeoutFrom(request)));
        table.register("/baritone/start",
                "Start a Baritone command and return at once; poll /baritone/status. Returns accepted and the"
                        + " messages it printed right away." + COMMAND_EXAMPLES,
                JsonSchema.object().string("command", "Baritone command without the # prefix", true).build(),
                false,
                request -> {
                    String command = request.requiredString("command");
                    return ClientThread.call(() -> {
                        long sequence = driver.nextMessageSequence();
                        JsonObject result = new JsonObject();
                        result.addProperty("accepted", driver.execute(command));
                        result.add("messages", driver.messagesSince(sequence));
                        return result;
                    });
                });
        table.register("/baritone/status",
                "What Baritone is doing: busy, pathing, process (display name of the process in control or null),"
                        + " goal (or null), and its last messages.",
                JsonSchema.object().integer("messages", "How many recent messages to include (default 10)", false)
                        .build(),
                true,
                request -> {
                    int messageCount = request.optionalInt("messages", 10);
                    return ClientThread.call(() -> {
                        JsonObject status = driver.status();
                        status.add("messages", driver.messagesSince(driver.nextMessageSequence() - messageCount));
                        return status;
                    });
                });
        table.register("/baritone/stop",
                "Cancel every Baritone process and path, releasing its keys. Returns stopped.",
                JsonSchema.empty(),
                false,
                request -> ClientThread.call(() -> {
                    JsonObject result = new JsonObject();
                    result.addProperty("stopped", driver.stop());
                    return result;
                }));
    }

    private static JsonObject run(BaritoneDriver driver, String command, long timeoutMillis) {
        long startedAtMillis = System.currentTimeMillis();
        long[] sequence = new long[1];
        boolean accepted = ClientThread.call(() -> {
            sequence[0] = driver.nextMessageSequence();
            return driver.execute(command);
        });
        BaritoneRunTracker tracker = new BaritoneRunTracker(startedAtMillis, START_GRACE_MILLIS, timeoutMillis);
        BaritoneRunTracker.State state = BaritoneRunTracker.State.WAITING_TO_START;
        while (!tracker.isDone()) {
            sleepPollInterval();
            boolean busy = ClientThread.call(driver::isBusy);
            state = tracker.observe(busy, System.currentTimeMillis());
        }
        JsonObject result = new JsonObject();
        result.addProperty("state", state.name().toLowerCase(Locale.ROOT));
        result.addProperty("accepted", accepted);
        result.addProperty("elapsedMs", System.currentTimeMillis() - startedAtMillis);
        result.add("messages", ClientThread.call(() -> driver.messagesSince(sequence[0])));
        result.add("status", ClientThread.call(driver::status));
        return result;
    }

    private static long timeoutFrom(ApiRequest request) {
        long timeoutMillis = request.optionalLong("timeoutMs", DEFAULT_TIMEOUT_MILLIS);
        if (timeoutMillis < 1_000 || timeoutMillis > MAX_TIMEOUT_MILLIS) {
            throw new IllegalArgumentException("timeoutMs must be 1000-" + MAX_TIMEOUT_MILLIS);
        }
        return timeoutMillis;
    }

    private static void sleepPollInterval() {
        try {
            Thread.sleep(POLL_INTERVAL_MILLIS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for Baritone", exception);
        }
    }
}
