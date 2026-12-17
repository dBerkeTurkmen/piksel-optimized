package com.pikselblok.pikselagent.motion;

import org.jspecify.annotations.Nullable;

/**
 * Which long-running job drives the movement keys and rotation (goto, fly, elytra, ride, combat, smooth look). Only one
 * at a time: claiming stops the previous owner through its callback, so two jobs never fight over the keys. Client
 * thread only.
 */
public final class MovementOwner {
    @FunctionalInterface
    public interface Preemption {
        void stopBecauseReplacedBy(String newOwnerJobId);
    }

    private static @Nullable String ownerJobId;
    private static @Nullable Preemption ownerPreemption;

    private MovementOwner() {}

    public static void claim(String jobId, Preemption onReplaced) {
        String previousJobId = ownerJobId;
        Preemption previousPreemption = ownerPreemption;
        ownerJobId = jobId;
        ownerPreemption = onReplaced;
        if (previousPreemption != null && previousJobId != null && !previousJobId.equals(jobId)) {
            previousPreemption.stopBecauseReplacedBy(jobId);
        }
    }

    /** Gives up ownership if {@code jobId} still holds it; a job that was already replaced changes nothing. */
    public static void release(String jobId) {
        if (jobId.equals(ownerJobId)) {
            ownerJobId = null;
            ownerPreemption = null;
        }
    }

    public static @Nullable String currentOwnerJobId() {
        return ownerJobId;
    }
}
