package com.pikselblok.pikselagent.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class FrameDropQueueTest {
    @Test
    void refusesAndCountsFramesWhenFull() throws InterruptedException {
        FrameDropQueue<String> queue = new FrameDropQueue<>(2);
        assertTrue(queue.offer("a"));
        assertTrue(queue.offer("b"));
        assertFalse(queue.offer("c"));
        assertFalse(queue.offer("d"));
        assertEquals(2, queue.droppedCount());
        assertEquals("a", queue.poll(0));
        assertTrue(queue.offer("e"));
        assertEquals("b", queue.poll(0));
        assertEquals("e", queue.poll(0));
    }

    @Test
    void pollTimesOutWhenEmpty() throws InterruptedException {
        FrameDropQueue<String> queue = new FrameDropQueue<>(1);
        long startNanos = System.nanoTime();
        assertNull(queue.poll(60));
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) >= 50);
    }

    @Test
    void closeDrainsRemainingThenReturnsNullAtOnceAndRefusesWithoutCounting() throws InterruptedException {
        FrameDropQueue<String> queue = new FrameDropQueue<>(2);
        queue.offer("a");
        queue.close();
        assertFalse(queue.offer("late"));
        assertEquals(0, queue.droppedCount());
        assertFalse(queue.isClosedAndEmpty());
        assertEquals("a", queue.poll(5000));
        assertTrue(queue.isClosedAndEmpty());
        long startNanos = System.nanoTime();
        assertNull(queue.poll(5000));
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) < 1000);
    }

    @Test
    void waitingPollWakesOnOfferAndOnClose() throws Exception {
        FrameDropQueue<String> queue = new FrameDropQueue<>(1);
        CompletableFuture<String> waiting = CompletableFuture.supplyAsync(() -> pollUnchecked(queue));
        Thread.sleep(50);
        queue.offer("frame");
        assertEquals("frame", waiting.get(2, TimeUnit.SECONDS));

        CompletableFuture<String> waitingForClose = CompletableFuture.supplyAsync(() -> pollUnchecked(queue));
        Thread.sleep(50);
        queue.close();
        assertNull(waitingForClose.get(2, TimeUnit.SECONDS));
    }

    private static String pollUnchecked(FrameDropQueue<String> queue) {
        try {
            return queue.poll(5000);
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
