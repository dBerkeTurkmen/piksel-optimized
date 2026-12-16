package com.pikselblok.pikselagent.events;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/** Ring buffer of events with ever-increasing sequence numbers and a blocking wait for new matching events. */
public final class EventLog {
    private final int capacity;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition eventAdded = lock.newCondition();
    private final ArrayDeque<LoggedEvent> events = new ArrayDeque<>();
    private final Map<String, Long> countsByType = new TreeMap<>();
    private long lastSequence = 0;

    public EventLog(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.capacity = capacity;
    }

    public void add(String type, JsonObject payload) {
        lock.lock();
        try {
            if (events.size() == capacity) {
                events.removeFirst();
            }
            lastSequence++;
            events.addLast(new LoggedEvent(lastSequence, System.currentTimeMillis(), type, payload));
            countsByType.merge(type, 1L, Long::sum);
            eventAdded.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public long latestSequence() {
        lock.lock();
        try {
            return lastSequence;
        } finally {
            lock.unlock();
        }
    }

    /** Counts since startup or the last {@link #clear()}, per type. */
    public Map<String, Long> countsByType() {
        lock.lock();
        try {
            return new TreeMap<>(countsByType);
        } finally {
            lock.unlock();
        }
    }

    /** Drops stored events and counts; sequence numbers keep increasing so readers stay consistent. */
    public void clear() {
        lock.lock();
        try {
            events.clear();
            countsByType.clear();
        } finally {
            lock.unlock();
        }
    }

    /** Returns immediately. An empty type set matches every type. */
    public EventReadResult read(long afterSequence, Set<String> types, int limit) {
        lock.lock();
        try {
            return collect(afterSequence, types, limit);
        } finally {
            lock.unlock();
        }
    }

    /** Blocks up to waitMillis until at least one matching event exists after afterSequence. Not for the client thread. */
    public EventReadResult await(long afterSequence, Set<String> types, int limit, long waitMillis)
            throws InterruptedException {
        long remainingNanos = TimeUnit.MILLISECONDS.toNanos(waitMillis);
        lock.lockInterruptibly();
        try {
            EventReadResult result = collect(afterSequence, types, limit);
            while (result.events().isEmpty() && remainingNanos > 0) {
                remainingNanos = eventAdded.awaitNanos(remainingNanos);
                result = collect(afterSequence, types, limit);
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    private EventReadResult collect(long afterSequence, Set<String> types, int limit) {
        List<LoggedEvent> matches = new ArrayList<>();
        boolean cutOffByLimit = false;
        for (LoggedEvent event : events) {
            if (event.sequence() <= afterSequence || !(types.isEmpty() || types.contains(event.type()))) {
                continue;
            }
            if (matches.size() == limit) {
                cutOffByLimit = true;
                break;
            }
            matches.add(event);
        }
        long nextSequence = cutOffByLimit ? matches.getLast().sequence() : Math.max(afterSequence, lastSequence);
        long oldestSequence = events.isEmpty() ? 0 : events.getFirst().sequence();
        return new EventReadResult(matches, nextSequence, lastSequence, oldestSequence);
    }
}
