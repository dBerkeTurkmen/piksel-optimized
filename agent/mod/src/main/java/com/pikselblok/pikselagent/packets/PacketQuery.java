package com.pikselblok.pikselagent.packets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Selection over a snapshot of the log (ordered by sequence). With {@code afterSequence > 0} it pages forward and
 * returns the oldest matches after it; otherwise it returns the newest {@code limit} matches, still oldest first.
 */
record PacketQuery(PacketFilter filter, long afterSequence, long sinceEpochMillis, int limit) {
    record Result(List<PacketLogEntry> entries, int matchedTotal) {}

    Result select(List<PacketLogEntry> orderedEntries) {
        List<PacketLogEntry> selected = new ArrayList<>();
        int matchedTotal = 0;
        if (afterSequence > 0) {
            for (PacketLogEntry entry : orderedEntries) {
                if (matches(entry)) {
                    matchedTotal++;
                    if (selected.size() < limit) {
                        selected.add(entry);
                    }
                }
            }
            return new Result(selected, matchedTotal);
        }
        for (int index = orderedEntries.size() - 1; index >= 0; index--) {
            PacketLogEntry entry = orderedEntries.get(index);
            if (matches(entry)) {
                matchedTotal++;
                if (selected.size() < limit) {
                    selected.add(entry);
                }
            }
        }
        Collections.reverse(selected);
        return new Result(selected, matchedTotal);
    }

    private boolean matches(PacketLogEntry entry) {
        return entry.sequence() > afterSequence && entry.epochMillis() >= sinceEpochMillis && filter.matches(entry);
    }
}
