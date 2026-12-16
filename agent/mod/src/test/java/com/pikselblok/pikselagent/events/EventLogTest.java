package com.pikselblok.pikselagent.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class EventLogTest {
    private static final Set<String> ANY_TYPE = Set.of();

    private static List<Long> sequences(EventReadResult result) {
        return result.events().stream().map(LoggedEvent::sequence).toList();
    }

    @Test
    void sequencesIncreaseInOrder() {
        EventLog log = new EventLog(10);
        log.add("a", new JsonObject());
        log.add("b", new JsonObject());
        EventReadResult result = log.read(0, ANY_TYPE, 10);
        assertEquals(List.of(1L, 2L), sequences(result));
        assertEquals("b", result.events().get(1).type());
        assertEquals(2, result.nextSequence());
        assertEquals(2, result.latestSequence());
    }

    @Test
    void capacityDropsOldestEvents() {
        EventLog log = new EventLog(3);
        for (int index = 0; index < 5; index++) {
            log.add("a", new JsonObject());
        }
        EventReadResult result = log.read(0, ANY_TYPE, 10);
        assertEquals(List.of(3L, 4L, 5L), sequences(result));
        assertEquals(3, result.oldestSequence());
    }

    @Test
    void limitCutsOffAndContinues() {
        EventLog log = new EventLog(10);
        for (int index = 0; index < 5; index++) {
            log.add("a", new JsonObject());
        }
        EventReadResult first = log.read(0, ANY_TYPE, 2);
        assertEquals(List.of(1L, 2L), sequences(first));
        assertEquals(2, first.nextSequence());
        EventReadResult second = log.read(first.nextSequence(), ANY_TYPE, 10);
        assertEquals(List.of(3L, 4L, 5L), sequences(second));
        assertEquals(5, second.nextSequence());
    }

    @Test
    void typeFilterSkipsOthersAndAdvancesNextSequence() {
        EventLog log = new EventLog(10);
        log.add("chat", new JsonObject());
        log.add("death", new JsonObject());
        log.add("chat", new JsonObject());
        EventReadResult deaths = log.read(0, Set.of("death"), 10);
        assertEquals(List.of(2L), sequences(deaths));
        assertEquals(3, deaths.nextSequence());
        EventReadResult none = log.read(3, Set.of("death"), 10);
        assertTrue(none.events().isEmpty());
        assertEquals(3, none.nextSequence());
    }

    @Test
    void clearKeepsSequenceCounting() {
        EventLog log = new EventLog(10);
        log.add("a", new JsonObject());
        log.clear();
        assertTrue(log.read(0, ANY_TYPE, 10).events().isEmpty());
        assertTrue(log.countsByType().isEmpty());
        log.add("a", new JsonObject());
        assertEquals(List.of(2L), sequences(log.read(0, ANY_TYPE, 10)));
    }

    @Test
    void awaitTimesOutWithoutMatchingEvent() throws InterruptedException {
        EventLog log = new EventLog(10);
        log.add("chat", new JsonObject());
        long startNanos = System.nanoTime();
        EventReadResult result = log.await(1, Set.of("death"), 10, 150);
        assertTrue(result.events().isEmpty());
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) >= 140);
    }

    @Test
    void awaitIgnoresNonMatchingEventsButWakesForMatchingOne() throws Exception {
        EventLog log = new EventLog(10);
        CompletableFuture<EventReadResult> waiting = CompletableFuture.supplyAsync(() -> {
            try {
                return log.await(0, Set.of("death"), 10, 5000);
            } catch (InterruptedException exception) {
                throw new IllegalStateException(exception);
            }
        });
        Thread.sleep(50);
        log.add("chat", new JsonObject());
        Thread.sleep(50);
        log.add("death", new JsonObject());
        EventReadResult result = waiting.get(2, TimeUnit.SECONDS);
        assertEquals(List.of(2L), sequences(result));
    }

    @Test
    void awaitReturnsImmediatelyWhenEventsAlreadyExist() throws InterruptedException {
        EventLog log = new EventLog(10);
        log.add("a", new JsonObject());
        long startNanos = System.nanoTime();
        assertEquals(1, log.await(0, ANY_TYPE, 10, 5000).events().size());
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) < 1000);
    }

    @Test
    void zeroCapacityRejected() {
        assertThrows(IllegalArgumentException.class, () -> new EventLog(0));
    }
}
