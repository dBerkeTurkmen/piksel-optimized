package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.PacketDirection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Counts and rates per packet type over a time window, computed from a log snapshot. */
final class PacketStatistics {
    record TypeRate(PacketDirection direction, String typeId, int count, double perSecond) {}

    /**
     * @param coveredSeconds the part of the window the log really covers; shorter than the window when eviction
     *     dropped older packets, and rates are divided by it
     */
    record WindowStatistics(
            long windowStartEpochMillis, double coveredSeconds, boolean windowFullyCovered, int totalCount,
            double totalPerSecond, int inboundCount, int outboundCount, List<TypeRate> types) {}

    private PacketStatistics() {}

    static WindowStatistics compute(
            List<PacketLogEntry> orderedEntries, boolean logHasEvicted, long nowEpochMillis, long windowMillis) {
        long windowStart = nowEpochMillis - windowMillis;
        long coveredStart = windowStart;
        if (logHasEvicted && !orderedEntries.isEmpty()) {
            coveredStart = Math.max(windowStart, orderedEntries.getFirst().epochMillis());
        }
        double coveredSeconds = Math.max(0.001, (nowEpochMillis - coveredStart) / 1000.0);
        Map<String, int[]> countsByKey = new HashMap<>();
        Map<String, PacketLogEntry> sampleByKey = new HashMap<>();
        int inboundCount = 0;
        int outboundCount = 0;
        for (PacketLogEntry entry : orderedEntries) {
            if (entry.epochMillis() < windowStart || entry.epochMillis() > nowEpochMillis) {
                continue;
            }
            String key = entry.direction().name() + " " + entry.typeId();
            countsByKey.computeIfAbsent(key, ignored -> new int[1])[0]++;
            sampleByKey.putIfAbsent(key, entry);
            if (entry.direction() == PacketDirection.INBOUND) {
                inboundCount++;
            } else {
                outboundCount++;
            }
        }
        List<TypeRate> types = new ArrayList<>(countsByKey.size());
        for (Map.Entry<String, int[]> counted : countsByKey.entrySet()) {
            PacketLogEntry sample = sampleByKey.get(counted.getKey());
            int count = counted.getValue()[0];
            types.add(new TypeRate(sample.direction(), sample.typeId(), count, round(count / coveredSeconds)));
        }
        types.sort(Comparator.comparingInt(TypeRate::count).reversed().thenComparing(TypeRate::typeId));
        int totalCount = inboundCount + outboundCount;
        return new WindowStatistics(
                windowStart, round(coveredSeconds), coveredStart == windowStart, totalCount,
                round(totalCount / coveredSeconds), inboundCount, outboundCount, types);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
