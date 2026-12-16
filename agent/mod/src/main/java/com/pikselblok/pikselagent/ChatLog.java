package com.pikselblok.pikselagent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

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
