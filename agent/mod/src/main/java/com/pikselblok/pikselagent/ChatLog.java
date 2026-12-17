package com.pikselblok.pikselagent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Ring buffer of received messages; readers poll with the last sequence number they saw. */
public final class ChatLog {
    record ChatEntry(long sequence, long epochMillis, String kind, String text) {}

    private final int capacity;
    private final ArrayDeque<ChatEntry> entries = new ArrayDeque<>();
    private long nextSequence = 1;

    ChatLog(int capacity) {
        this.capacity = capacity;
    }

    synchronized void add(String kind, String text) {
        if (entries.size() == capacity) {
            entries.removeFirst();
        }
        entries.addLast(new ChatEntry(nextSequence++, System.currentTimeMillis(), kind, text));
        notifyAll();
    }

    /** Blocks up to waitMillis until an entry after sequence exists; wait() releases the lock for add(). */
    synchronized List<ChatEntry> awaitEntriesAfter(long sequence, long waitMillis) throws InterruptedException {
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitMillis);
        List<ChatEntry> result = entriesAfter(sequence);
        while (result.isEmpty()) {
            long remainingMillis = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
            if (remainingMillis <= 0) {
                break;
            }
            wait(remainingMillis);
            result = entriesAfter(sequence);
        }
        return result;
    }

    synchronized List<ChatEntry> entriesAfter(long sequence) {
        List<ChatEntry> result = new ArrayList<>();
        for (ChatEntry entry : entries) {
            if (entry.sequence() > sequence) {
                result.add(entry);
            }
        }
        return result;
    }
}
