package com.agroai.util;

import org.slf4j.MDC;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Bounded parallel I/O helper powered by Java 21 Virtual Threads.
 * Enforces:
 * - Upper concurrency limit via Semaphore (prevents unbounded Firestore/AI fan-out)
 * - Explicit timeout with cancellation of incomplete futures
 * - SLF4J MDC context propagation (e.g., requestId) across virtual threads
 * - Clean shutdown via AutoCloseable
 */
public class ConcurrentIo implements AutoCloseable {

    private final ExecutorService executor;
    private final Semaphore permits;
    private final Duration defaultTimeout;
    private final int maxConcurrency;

    public ConcurrentIo() {
        this(16, Duration.ofSeconds(10));
    }

    public ConcurrentIo(int maxConcurrency, Duration defaultTimeout) {
        this.maxConcurrency = Math.max(1, maxConcurrency);
        this.defaultTimeout = defaultTimeout != null && !defaultTimeout.isNegative() && !defaultTimeout.isZero()
                ? defaultTimeout
                : Duration.ofSeconds(10);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.permits = new Semaphore(this.maxConcurrency);
    }

    public int getMaxConcurrency() {
        return maxConcurrency;
    }

    public Duration getDefaultTimeout() {
        return defaultTimeout;
    }

    public ExecutorService executor() {
        return executor;
    }

    /**
     * Submits a single bounded async task with MDC propagation.
     */
    public <T> CompletableFuture<T> supplyAsync(Supplier<T> task) {
        Map<String, String> mdcSnapshot = MDC.getCopyOfContextMap();
        return CompletableFuture.supplyAsync(() -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            if (mdcSnapshot != null) {
                MDC.setContextMap(mdcSnapshot);
            } else {
                MDC.clear();
            }
            boolean acquired = false;
            try {
                acquired = permits.tryAcquire(defaultTimeout.toMillis(), TimeUnit.MILLISECONDS);
                if (!acquired) {
                    throw new IllegalStateException("Bounded IO concurrency limit exceeded");
                }
                return task.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CompletionException(e);
            } finally {
                if (acquired) {
                    permits.release();
                }
                if (previous != null) {
                    MDC.setContextMap(previous);
                } else {
                    MDC.clear();
                }
            }
        }, executor);
    }

    /**
     * Executes independent tasks concurrently (bounded by maxConcurrency) and returns results in order.
     * Enforces timeout and cancels unfinished tasks if timeout or failure occurs.
     */
    public <T> List<T> runAll(List<Supplier<T>> tasks) {
        return runAll(tasks, defaultTimeout);
    }

    public <T> List<T> runAll(List<Supplier<T>> tasks, Duration timeout) {
        if (tasks == null || tasks.isEmpty()) {
            return List.of();
        }
        if (tasks.size() == 1) {
            return List.of(tasks.get(0).get());
        }
        Duration effectiveTimeout = (timeout != null && !timeout.isNegative() && !timeout.isZero())
                ? timeout : defaultTimeout;

        List<CompletableFuture<T>> futures = new ArrayList<>(tasks.size());
        for (Supplier<T> task : tasks) {
            futures.add(supplyAsync(task));
        }

        CompletableFuture<Void> all = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
        try {
            all.get(effectiveTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            futures.forEach(f -> f.cancel(true));
            throw new IllegalStateException("Parallel IO operation timed out after " + effectiveTimeout.toMillis() + "ms", e);
        } catch (InterruptedException e) {
            futures.forEach(f -> f.cancel(true));
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Parallel IO operation interrupted", e);
        } catch (ExecutionException e) {
            futures.forEach(f -> f.cancel(true));
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("Parallel IO operation failed: " + cause.getMessage(), cause);
        }

        List<T> results = new ArrayList<>(futures.size());
        for (CompletableFuture<T> future : futures) {
            results.add(future.join());
        }
        return results;
    }

    public <I, O> List<O> mapBounded(List<I> items, Function<I, O> mapper) {
        return mapBounded(items, mapper, defaultTimeout);
    }

    public <I, O> List<O> mapBounded(List<I> items, Function<I, O> mapper, Duration timeout) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<Supplier<O>> tasks = new ArrayList<>(items.size());
        for (I item : items) {
            tasks.add(() -> mapper.apply(item));
        }
        return runAll(tasks, timeout);
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
