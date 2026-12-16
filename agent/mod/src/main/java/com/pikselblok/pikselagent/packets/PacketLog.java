package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.PacketDirection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;

/**
 * Ring buffer of the latest packets, bounded by entry count and by total characters of stored field JSON, plus
 * lifetime counts per type that survive eviction. Appended from Netty and sending threads, read from HTTP workers:
 * every method holds the lock briefly; queries copy a snapshot and filter outside it.
 */
final class PacketLog {
    static final int DEFAULT_MAX_ENTRIES = 10_000;
    static final long DEFAULT_MAX_FIELDS_CHARS = 8_000_000;

    record TypeCount(PacketDirection direction, String typeId, long count, long lastSeenEpochMillis) {}

    record Totals(
            long appendedSinceClear, int retainedEntries, long evictedSinceClear, long retainedFieldsChars,
            long oldestRetainedEpochMillis, long newestSequence) {}

    private static final class MutableTypeCount {
        long count;
        long lastSeenEpochMillis;
    }

    private final int maxEntries;
    private final long maxFieldsChars;
    private final ArrayDeque<PacketLogEntry> entries = new ArrayDeque<>();
    private final Map<String, MutableTypeCount> lifetimeCountsByDirectionAndType = new LinkedHashMap<>();
    private long nextSequence = 1;
    private long retainedFieldsChars;
    private long appendedSinceClear;
    private long evictedSinceClear;

    PacketLog(int maxEntries, long maxFieldsChars) {
        this.maxEntries = maxEntries;
        this.maxFieldsChars = maxFieldsChars;
    }

    synchronized PacketLogEntry append(
            long epochMillis, PacketDirection direction, String phase, String typeId, String className,
            String fieldsJson, @Nullable Packet<?> replayablePacket) {
        PacketLogEntry entry = new PacketLogEntry(
                nextSequence++, epochMillis, direction, phase, typeId, className, fieldsJson, replayablePacket);
        entries.addLast(entry);
        retainedFieldsChars += fieldsJson.length();
        appendedSinceClear++;
        while (entries.size() > maxEntries || (retainedFieldsChars > maxFieldsChars && entries.size() > 1)) {
            PacketLogEntry evicted = entries.removeFirst();
            retainedFieldsChars -= evicted.fieldsJson().length();
            evictedSinceClear++;
        }
        MutableTypeCount typeCount = lifetimeCountsByDirectionAndType.computeIfAbsent(
                direction.name() + " " + typeId, key -> new MutableTypeCount());
        typeCount.count++;
        typeCount.lastSeenEpochMillis = epochMillis;
        return entry;
    }

    synchronized List<PacketLogEntry> snapshot() {
        return new ArrayList<>(entries);
    }

    PacketQuery.Result query(PacketQuery query) {
        return query.select(snapshot());
    }

    synchronized @Nullable PacketLogEntry findBySequence(long sequence) {
        Iterator<PacketLogEntry> newestFirst = entries.descendingIterator();
        while (newestFirst.hasNext()) {
            PacketLogEntry entry = newestFirst.next();
            if (entry.sequence() == sequence) {
                return entry;
            }
            if (entry.sequence() < sequence) {
                return null;
            }
        }
        return null;
    }

    synchronized List<TypeCount> lifetimeTypeCounts() {
        List<TypeCount> counts = new ArrayList<>(lifetimeCountsByDirectionAndType.size());
        for (Map.Entry<String, MutableTypeCount> entry : lifetimeCountsByDirectionAndType.entrySet()) {
            int space = entry.getKey().indexOf(' ');
            counts.add(new TypeCount(
                    PacketDirection.valueOf(entry.getKey().substring(0, space)),
                    entry.getKey().substring(space + 1),
                    entry.getValue().count,
                    entry.getValue().lastSeenEpochMillis));
        }
        counts.sort(Comparator.comparingLong(TypeCount::count).reversed());
        return counts;
    }

    synchronized Totals totals() {
        PacketLogEntry oldest = entries.peekFirst();
        return new Totals(
                appendedSinceClear,
                entries.size(),
                evictedSinceClear,
                retainedFieldsChars,
                oldest == null ? 0 : oldest.epochMillis(),
                nextSequence - 1);
    }

    /** Sequence numbers keep increasing across clears so an agent's afterSequence cursor stays valid. */
    synchronized void clear() {
        entries.clear();
        lifetimeCountsByDirectionAndType.clear();
        retainedFieldsChars = 0;
        appendedSinceClear = 0;
        evictedSinceClear = 0;
    }
}
