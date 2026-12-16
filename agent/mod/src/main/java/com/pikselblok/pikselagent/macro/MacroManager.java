package com.pikselblok.pikselagent.macro;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Starts macro threads, enforces the concurrency cap and keeps recent jobs for /macro/status and /macro/list. */
final class MacroManager {
    static final int MAX_CONCURRENT_MACROS = 4;
    static final int MAX_KEPT_JOBS = 32;

    private final MacroRouteInvoker invoker;
    private final Deque<MacroJob> jobsNewestFirst = new ArrayDeque<>();
    private int nextJobNumber = 1;

    MacroManager(MacroRouteInvoker invoker) {
        this.invoker = invoker;
    }

    synchronized MacroJob start(String name, boolean stopOnError, List<MacroStep> steps) {
        long running = jobsNewestFirst.stream().filter(MacroJob::isRunning).count();
        if (running >= MAX_CONCURRENT_MACROS) {
            throw new IllegalStateException("already " + MAX_CONCURRENT_MACROS
                    + " macros running; wait or /macro/cancel one");
        }
        MacroJob job = new MacroJob("macro-" + nextJobNumber++, name, stopOnError);
        jobsNewestFirst.addFirst(job);
        dropOldFinishedJobs();
        Thread thread = new Thread(() -> new MacroInterpreter(invoker, job).run(steps), "piksel-agent-macro-" + job.id);
        // Daemon: a macro mid-wait must not keep the game process alive on quit.
        thread.setDaemon(true);
        thread.start();
        return job;
    }

    /** Null id means the newest job. */
    synchronized @Nullable MacroJob find(@Nullable String jobId) {
        if (jobId == null) {
            return jobsNewestFirst.peekFirst();
        }
        for (MacroJob job : jobsNewestFirst) {
            if (job.id.equals(jobId)) {
                return job;
            }
        }
        return null;
    }

    /** Null id means the newest running job. */
    synchronized @Nullable MacroJob findForCancel(@Nullable String jobId) {
        if (jobId != null) {
            return find(jobId);
        }
        return jobsNewestFirst.stream().filter(MacroJob::isRunning).findFirst().orElse(null);
    }

    synchronized List<MacroJob> newestFirst() {
        return List.copyOf(jobsNewestFirst);
    }

    private void dropOldFinishedJobs() {
        Iterator<MacroJob> oldestFirst = jobsNewestFirst.descendingIterator();
        while (jobsNewestFirst.size() > MAX_KEPT_JOBS && oldestFirst.hasNext()) {
            if (!oldestFirst.next().isRunning()) {
                oldestFirst.remove();
            }
        }
    }
}
