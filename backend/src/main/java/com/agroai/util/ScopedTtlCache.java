package com.agroai.util;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * Lightweight, zero-dependency, bounded TTL cache with hit/miss/eviction metrics
 * and explicit key/prefix invalidation. Thread-safe and safe for Java 21 virtual threads.
 */
public class ScopedTtlCache<K, V> {

    public record CacheStats(long hits, long misses, long evictions, int size) {}

    private record Entry<V>(V value, long expiresAtMs, long lastAccessMs) {}

    private final String name;
    private final int maxSize;
    private final long ttlMs;
    private final boolean enabled;
    private final ConcurrentHashMap<K, Entry<V>> store = new ConcurrentHashMap<>();
    private final LongAdder hits = new LongAdder();
    private final LongAdder misses = new LongAdder();
    private final LongAdder evictions = new LongAdder();

    public ScopedTtlCache(String name, int maxSize, long ttlMs, boolean enabled) {
        this.name = name;
        this.maxSize = Math.max(1, maxSize);
        this.ttlMs = Math.max(0L, ttlMs);
        this.enabled = enabled && ttlMs > 0L;
    }

    public String getName() {
        return name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Optional<V> get(K key) {
        if (!enabled || key == null) {
            return Optional.empty();
        }
        Entry<V> entry = store.get(key);
        long now = System.currentTimeMillis();
        if (entry == null) {
            misses.increment();
            return Optional.empty();
        }
        if (now >= entry.expiresAtMs()) {
            store.remove(key, entry);
            evictions.increment();
            misses.increment();
            return Optional.empty();
        }
        hits.increment();
        return Optional.of(entry.value());
    }

    public void put(K key, V value) {
        if (!enabled || key == null || value == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (store.size() >= maxSize && !store.containsKey(key)) {
            evictExpiredOrOldest(now);
        }
        store.put(key, new Entry<>(value, now + ttlMs, now));
    }

    public Optional<V> getOrLoad(K key, Supplier<Optional<V>> loader) {
        if (!enabled || key == null) {
            return loader.get();
        }
        Optional<V> cached = get(key);
        if (cached.isPresent()) {
            return cached;
        }
        Optional<V> loaded = loader.get();
        loaded.ifPresent(v -> put(key, v));
        return loaded;
    }

    public void invalidate(K key) {
        if (key != null) {
            store.remove(key);
        }
    }

    public void invalidateIfPrefix(String prefix) {
        if (prefix == null) {
            return;
        }
        store.keySet().removeIf(k -> k instanceof String s && s.startsWith(prefix));
    }

    public void invalidateAll() {
        store.clear();
    }

    public CacheStats stats() {
        return new CacheStats(hits.sum(), misses.sum(), evictions.sum(), store.size());
    }

    private void evictExpiredOrOldest(long now) {
        long removed = 0;
        for (Map.Entry<K, Entry<V>> e : store.entrySet()) {
            if (now >= e.getValue().expiresAtMs() && store.remove(e.getKey(), e.getValue())) {
                removed++;
            }
        }
        if (removed > 0) {
            evictions.add(removed);
            return;
        }
        // Evict oldest expiring entries (~10% of maxSize, at least 1) to stay bounded under burst
        int toEvict = Math.max(1, maxSize / 10);
        store.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().expiresAtMs()))
                .limit(toEvict)
                .toList()
                .forEach(e -> {
                    if (store.remove(e.getKey(), e.getValue())) {
                        evictions.increment();
                    }
                });
    }
}
