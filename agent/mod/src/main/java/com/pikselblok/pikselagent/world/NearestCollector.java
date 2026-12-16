package com.pikselblok.pikselagent.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Keeps the {@code limit} entries with the smallest squared distance from an unordered stream of candidates. */
final class NearestCollector<T> {
    private record Entry<T>(double distanceSquared, T value) {}

    private final int limit;
    private final PriorityQueue<Entry<T>> farthestFirst =
            new PriorityQueue<>(Comparator.comparingDouble((Entry<T> entry) -> entry.distanceSquared()).reversed());
    private boolean droppedAny;

    NearestCollector(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        this.limit = limit;
    }

    void offer(double distanceSquared, T value) {
        if (farthestFirst.size() < limit) {
            farthestFirst.add(new Entry<>(distanceSquared, value));
        } else if (distanceSquared < farthestFirst.peek().distanceSquared()) {
            farthestFirst.poll();
            farthestFirst.add(new Entry<>(distanceSquared, value));
            droppedAny = true;
        } else {
            droppedAny = true;
        }
    }

    /** Anything farther than this cannot enter the result any more; infinity while there is still room. */
    double acceptanceLimitSquared() {
        return farthestFirst.size() < limit ? Double.POSITIVE_INFINITY : farthestFirst.peek().distanceSquared();
    }

    boolean droppedAny() {
        return droppedAny;
    }

    List<T> nearestFirst() {
        List<Entry<T>> entries = new ArrayList<>(farthestFirst);
        entries.sort(Comparator.comparingDouble(Entry::distanceSquared));
        return entries.stream().map(Entry::value).toList();
    }
}
