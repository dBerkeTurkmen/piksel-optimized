package com.pikselblok.pikselagent.recording;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/**
 * Bounded hand-off from the render thread to the frame writer that never blocks the producer: a frame offered while
 * the queue is full is refused and counted, so the game keeps its frame rate when encoding falls behind. After
 * {@link #close()} offers are refused without counting and polls drain what is left, then return null at once.
 */
final class FrameDropQueue<T> {
    private final int capacity;
    private final ArrayDeque<T> items = new ArrayDeque<>();
    private long droppedCount = 0;
    private boolean closed = false;

    FrameDropQueue(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.capacity = capacity;
    }

    /** False when refused; the caller still owns the item and must release it. */
    synchronized boolean offer(T item) {
        if (closed) {
            return false;
        }
        if (items.size() == capacity) {
            droppedCount++;
            return false;
        }
        items.addLast(item);
        notifyAll();
        return true;
    }

    /** Next item, or null after the timeout or once the queue is closed and empty. */
    synchronized @Nullable T poll(long timeoutMillis) throws InterruptedException {
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (items.isEmpty() && !closed) {
            long remainingMillis = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
            if (remainingMillis <= 0) {
                return null;
            }
            wait(remainingMillis);
        }
        return items.pollFirst();
    }

    synchronized void close() {
        closed = true;
        notifyAll();
    }

    synchronized boolean isClosedAndEmpty() {
        return closed && items.isEmpty();
    }

    synchronized long droppedCount() {
        return droppedCount;
    }

    synchronized int size() {
        return items.size();
    }
}
