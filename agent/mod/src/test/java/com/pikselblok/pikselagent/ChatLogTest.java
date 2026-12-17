package com.pikselblok.pikselagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ChatLogTest {
    @Test
    void awaitReturnsAtOnceWhenNewerEntriesExist() throws InterruptedException {
        ChatLog log = new ChatLog(10);
        log.add("chat", "hello");
        long startNanos = System.nanoTime();
        assertEquals(1, log.awaitEntriesAfter(0, 5000).size());
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) < 1000);
    }

    @Test
    void awaitTimesOutEmpty() throws InterruptedException {
        ChatLog log = new ChatLog(10);
        log.add("chat", "old");
        long startNanos = System.nanoTime();
        assertTrue(log.awaitEntriesAfter(1, 80).isEmpty());
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) >= 70);
    }

    @Test
    void awaitWakesWhenAMessageArrives() throws Exception {
        ChatLog log = new ChatLog(10);
        CompletableFuture<List<ChatLog.ChatEntry>> waiting = CompletableFuture.supplyAsync(() -> {
            try {
                return log.awaitEntriesAfter(0, 5000);
            } catch (InterruptedException exception) {
                throw new IllegalStateException(exception);
            }
        });
        Thread.sleep(50);
        log.add("game", "Welcome");
        List<ChatLog.ChatEntry> entries = waiting.get(2, TimeUnit.SECONDS);
        assertEquals("Welcome", entries.getFirst().text());
    }
}
