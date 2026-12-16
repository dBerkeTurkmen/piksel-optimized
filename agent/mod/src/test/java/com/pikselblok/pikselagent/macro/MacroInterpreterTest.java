package com.pikselblok.pikselagent.macro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class MacroInterpreterTest {
    private static MacroJob runSynchronously(FakeRoutes routes, boolean stopOnError, String stepsJson) {
        List<MacroStep> steps = MacroParser.parse(TestJson.parse(stepsJson), routes::exists);
        MacroJob job = new MacroJob("macro-test", "test", stopOnError);
        new MacroInterpreter(routes, job).run(steps);
        return job;
    }

    private static JsonArray results(MacroJob job) {
        return job.toStatusJson(MacroJob.MAX_KEPT_RESULTS).getAsJsonArray("results");
    }

    private static void awaitFinished(MacroJob job) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (job.isRunning()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("macro did not finish in 5 s");
            }
            Thread.sleep(10);
        }
    }

    @Test
    void runsRouteStepsInOrderAndRecordsOutputs() {
        FakeRoutes routes = new FakeRoutes().answering("/a", "{\"ok\":1}").answering("/b", "{\"ok\":2}");

        MacroJob job = runSynchronously(routes, true,
                "[{\"route\":\"/a\"},{\"route\":\"/b\",\"body\":{\"yaw\":90}}]");

        assertEquals(MacroJob.State.COMPLETED, job.state());
        assertEquals(List.of("/a {}", "/b {\"yaw\":90}"), routes.calls());
        JsonArray results = results(job);
        assertEquals(2, results.size());
        assertEquals("1", results.get(1).getAsJsonObject().get("step").getAsString());
        assertEquals("{\"ok\":2}", results.get(1).getAsJsonObject().get("output").getAsString());
    }

    @Test
    void waitUntilPollsUntilDottedFieldMatches() {
        AtomicInteger polls = new AtomicInteger();
        FakeRoutes routes = new FakeRoutes().route("/status", body -> {
            JsonObject answer = new JsonObject();
            JsonObject inner = new JsonObject();
            inner.addProperty("state", polls.incrementAndGet() < 4 ? "running" : "arrived");
            answer.add("job", inner);
            return answer;
        });

        MacroJob job = runSynchronously(routes, true, "[{\"waitUntil\":{\"route\":\"/status\",\"field\":\"job.state\","
                + "\"equals\":\"arrived\",\"intervalMs\":50,\"timeoutMs\":5000}}]");

        assertEquals(MacroJob.State.COMPLETED, job.state());
        assertEquals(4, polls.get());
    }

    @Test
    void waitUntilTimeoutFailsTheStep() {
        FakeRoutes routes = new FakeRoutes().answering("/status", "{\"state\":\"running\"}");

        MacroJob job = runSynchronously(routes, true, "[{\"waitUntil\":{\"route\":\"/status\",\"field\":\"state\","
                + "\"notEquals\":\"running\",\"intervalMs\":50,\"timeoutMs\":150}}]");

        assertEquals(MacroJob.State.FAILED, job.state());
        String error = job.toSummaryJson().get("error").getAsString();
        assertTrue(error.contains("timed out after 150 ms"), error);
        assertTrue(error.contains("state = \"running\""), error);
    }

    @Test
    void repeatRunsNestedStepsEachIteration() {
        FakeRoutes routes = new FakeRoutes().answering("/a", "{}").answering("/b", "{}");

        MacroJob job = runSynchronously(routes, true,
                "[{\"repeat\":3,\"steps\":[{\"route\":\"/a\"},{\"route\":\"/b\"}]}]");

        assertEquals(MacroJob.State.COMPLETED, job.state());
        assertEquals(List.of("/a {}", "/b {}", "/a {}", "/b {}", "/a {}", "/b {}"), routes.calls());
        assertEquals("0@3.1", results(job).get(5).getAsJsonObject().get("step").getAsString());
    }

    @Test
    void stopOnErrorStopsAtTheFirstFailure() {
        FakeRoutes routes = new FakeRoutes().answering("/a", "{}").answering("/b", "{}").route("/fail", body -> {
            throw new IllegalStateException("boom");
        });

        MacroJob job = runSynchronously(routes, true, "[{\"route\":\"/a\"},{\"route\":\"/fail\"},{\"route\":\"/b\"}]");

        assertEquals(MacroJob.State.FAILED, job.state());
        assertEquals("step 1 failed: boom", job.toSummaryJson().get("error").getAsString());
        assertEquals(List.of("/a {}", "/fail {}"), routes.calls());
    }

    @Test
    void withoutStopOnErrorTheRestStillRuns() {
        FakeRoutes routes = new FakeRoutes().answering("/a", "{}").answering("/b", "{}").route("/fail", body -> {
            throw new IllegalStateException("boom");
        });

        MacroJob job = runSynchronously(routes, false, "[{\"route\":\"/a\"},{\"route\":\"/fail\"},{\"route\":\"/b\"}]");

        assertEquals(MacroJob.State.COMPLETED, job.state());
        assertEquals(1, job.toSummaryJson().get("failedSteps").getAsInt());
        assertEquals(3, routes.calls().size());
    }

    @Test
    void stopsAtTheExecutedStepLimit() {
        FakeRoutes routes = new FakeRoutes().answering("/a", "{}");

        MacroJob job = runSynchronously(routes, true, "[{\"repeat\":1000,\"steps\":[{\"route\":\"/a\"}]}]");

        assertEquals(MacroJob.State.FAILED, job.state());
        assertEquals(MacroInterpreter.MAX_EXECUTED_STEPS, routes.calls().size());
    }

    @Test
    void cancelWakesTheWaitAndCancelsTheGotoItStarted() throws InterruptedException {
        FakeRoutes routes = new FakeRoutes()
                .answering("/goto", "{\"id\":\"goto-7\",\"state\":\"running\"}")
                .answering("/goto/cancel", "{\"state\":\"cancelled\"}");
        MacroManager manager = new MacroManager(routes);
        MacroJob job = manager.start("walk", true,
                MacroParser.parse(TestJson.parse(
                        "[{\"route\":\"/goto\",\"body\":{\"x\":1,\"z\":2}},{\"wait\":60000}]"), routes::exists));
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (results(job).isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }

        manager.findForCancel(null).requestCancel();
        awaitFinished(job);

        assertEquals(MacroJob.State.CANCELLED, job.state());
        assertEquals("/goto/cancel {\"id\":\"goto-7\"}", routes.calls().getLast());
    }

    @Test
    void capsConcurrentMacros() throws InterruptedException {
        FakeRoutes routes = new FakeRoutes();
        MacroManager manager = new MacroManager(routes);
        List<MacroStep> longWait = MacroParser.parse(TestJson.parse("[{\"wait\":60000}]"), routes::exists);
        for (int index = 0; index < MacroManager.MAX_CONCURRENT_MACROS; index++) {
            manager.start("wait " + index, true, longWait);
        }

        assertThrows(IllegalStateException.class, () -> manager.start("one too many", true, longWait));

        for (MacroJob job : manager.newestFirst()) {
            job.requestCancel();
            awaitFinished(job);
        }
        assertFalse(manager.start("after cancel", true, longWait).toSummaryJson().get("id").getAsString().isEmpty());
        manager.findForCancel(null).requestCancel();
    }

    @Test
    void parserRejectsBadStepsBeforeAnythingRuns() {
        FakeRoutes routes = new FakeRoutes().answering("/a", "{}");
        List<String> badSteps = List.of(
                "[]",
                "[{\"route\":\"/missing\"}]",
                "[{\"route\":\"/macro/run\"}]",
                "[{\"route\":\"/a\",\"wait\":5}]",
                "[{\"wait\":-1}]",
                "[{\"wait\":1.5}]",
                "[{\"repeat\":2}]",
                "[{\"waitUntil\":{\"route\":\"/a\",\"field\":\"x\"}}]",
                "[{\"waitUntil\":{\"route\":\"/a\",\"field\":\"x\",\"equals\":1,\"contains\":\"y\"}}]",
                "[{\"waitUntil\":{\"route\":\"/a\",\"field\":\"x\",\"lessThan\":\"three\"}}]");
        for (String steps : badSteps) {
            JsonElement json = TestJson.parse(steps);
            assertThrows(IllegalArgumentException.class, () -> MacroParser.parse(json, routes::exists), steps);
        }
        String deep = "[{\"route\":\"/a\"}]";
        for (int depth = 0; depth < MacroParser.MAX_NESTING_DEPTH; depth++) {
            deep = "[{\"repeat\":1,\"steps\":" + deep + "}]";
        }
        JsonElement tooDeep = TestJson.parse(deep);
        assertThrows(IllegalArgumentException.class, () -> MacroParser.parse(tooDeep, routes::exists));
    }
}
