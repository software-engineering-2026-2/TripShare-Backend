package ufcg.software.engineering.trip.share.service.utils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * Bounded in-memory cache of search results. Equal concurrent searches share one load and its outcome.
 * Empty lists and failures are not kept, so the next search tries again.
 */
public class SearchCache<K, V> {
    private record Cached<V>(List<V> results, Instant expiresAt) {
    }

    private final Duration timeToLive;
    private final Clock clock;
    private final Map<K, Cached<V>> entries;
    private final Map<K, CompletableFuture<List<V>>> loading = new HashMap<>();

    public SearchCache(int maxEntries, Duration timeToLive, Clock clock) {
        this.timeToLive = timeToLive;
        this.clock = clock;
        this.entries = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, Cached<V>> eldest) {
                return size() > maxEntries;
            }
        };
    }

    public List<V> get(K key, Supplier<List<V>> loader) {
        CompletableFuture<List<V>> pending;
        synchronized (this) {
            Cached<V> entry = entries.get(key);
            if (entry != null && clock.instant().isBefore(entry.expiresAt())) {
                return entry.results();
            }
            entries.remove(key);
            pending = loading.get(key);
            if (pending == null) {
                loading.put(key, new CompletableFuture<>());
            }
        }
        return pending == null ? load(key, loader) : await(pending);
    }

    private List<V> load(K key, Supplier<List<V>> loader) {
        try {
            List<V> results = List.copyOf(loader.get());
            finish(key, results).complete(results);
            return results;
        } catch (RuntimeException | Error failure) {
            finish(key, List.of()).completeExceptionally(failure);
            throw failure;
        }
    }

    private synchronized CompletableFuture<List<V>> finish(K key, List<V> results) {
        if (!results.isEmpty()) {
            entries.put(key, new Cached<>(results, clock.instant().plus(timeToLive)));
        }
        return loading.remove(key);
    }

    private static <V> List<V> await(CompletableFuture<List<V>> pending) {
        try {
            return pending.join();
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof RuntimeException failure) {
                throw failure;
            }
            throw exception;
        }
    }

    synchronized int size() {
        return entries.size();
    }
}
