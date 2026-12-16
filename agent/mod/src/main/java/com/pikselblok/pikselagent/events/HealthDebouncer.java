package com.pikselblok.pikselagent.events;

import java.util.Optional;

/** Merges per-tick health changes into one change after health has been stable for a few ticks. */
final class HealthDebouncer {
    record HealthChange(float from, float to) {}

    private final int quietTicksBeforeReport;
    private float lastSeenHealth = Float.NaN;
    private float reportedHealth = Float.NaN;
    private int quietTicks = 0;

    HealthDebouncer(int quietTicksBeforeReport) {
        this.quietTicksBeforeReport = quietTicksBeforeReport;
    }

    void reset() {
        lastSeenHealth = Float.NaN;
        reportedHealth = Float.NaN;
        quietTicks = 0;
    }

    Optional<HealthChange> observe(float health) {
        if (Float.isNaN(lastSeenHealth)) {
            lastSeenHealth = health;
            reportedHealth = health;
            return Optional.empty();
        }
        if (health != lastSeenHealth) {
            lastSeenHealth = health;
            quietTicks = 0;
            return Optional.empty();
        }
        if (reportedHealth == health) {
            return Optional.empty();
        }
        quietTicks++;
        if (quietTicks < quietTicksBeforeReport) {
            return Optional.empty();
        }
        HealthChange change = new HealthChange(reportedHealth, health);
        reportedHealth = health;
        quietTicks = 0;
        return Optional.of(change);
    }
}
