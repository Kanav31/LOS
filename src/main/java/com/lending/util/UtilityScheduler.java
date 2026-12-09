package com.lending.util;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Runs the two background utilities with a ScheduledExecutorService.
 *
 *   - Overdue review: once a day at utility.review.time (real clock), every 24 hours.
 *   - CoreDataPush:   immediately at startup, then every utility.core.push.interval.seconds.
 *
 * The tasks are given as Runnables, so this class only knows WHEN to run, not WHAT they do.
 */
public class UtilityScheduler {

    private static final long MILLIS_PER_DAY = 24L * 60 * 60 * 1000;
    private static final long SHUTDOWN_WAIT_SECONDS = 10;

    private final ScheduledExecutorService executor;
    private final Runnable overdueReviewTask;
    private final Runnable coreDataPushTask;

    public UtilityScheduler(Runnable overdueReviewTask, Runnable coreDataPushTask) {
        this.overdueReviewTask = overdueReviewTask;
        this.coreDataPushTask = coreDataPushTask;
        // Two threads so a long CSV export never delays the core banking push.
        // Daemon threads never keep the JVM alive on their own.
        this.executor = Executors.newScheduledThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "utility-scheduler");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void start() {
        LocalTime reviewTime = AppConfig.getTime("utility.review.time");
        long initialDelay = millisUntilNext(reviewTime, LocalDateTime.now());
        executor.scheduleAtFixedRate(safely("Overdue review", overdueReviewTask),
                initialDelay, MILLIS_PER_DAY, TimeUnit.MILLISECONDS);

        long interval = AppConfig.getInt("utility.core.push.interval.seconds");
        // Fixed DELAY (not rate): the next run starts N seconds after the previous one ENDS,
        // so runs can never pile up if one is slow.
        executor.scheduleWithFixedDelay(safely("CoreDataPush", coreDataPushTask), 0, interval, TimeUnit.SECONDS);
    }

    /** Stops the scheduler: lets a running task finish (up to 10 s), then forces it to stop. */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Milliseconds from "now" until the next occurrence of the given time of day.
     * If today's time has already passed, the next run is tomorrow.
     * (Milliseconds, not seconds: whole seconds would drop the fraction and start up to 1 s early.)
     */
    public static long millisUntilNext(LocalTime runTime, LocalDateTime now) {
        LocalDateTime nextRun = now.toLocalDate().atTime(runTime);
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1);
        }
        return Duration.between(now, nextRun).toMillis();
    }

    /**
     * IMPORTANT: if a scheduled task throws an exception, ScheduledExecutorService silently
     * cancels all its future runs. Catching here keeps the schedule alive; the error is printed.
     */
    private static Runnable safely(String name, Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                System.err.println("[" + name + "] run failed: " + e.getMessage());
            }
        };
    }
}
