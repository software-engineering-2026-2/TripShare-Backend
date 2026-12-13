package ufcg.software.engineering.trip.share.service.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class SearchCacheTest {
    private static final Duration SIX_HOURS = Duration.ofHours(6);

    private final AtomicInteger loads = new AtomicInteger();
    private final MutableClock clock = new MutableClock();
    private final SearchCache<String, String> cache = new SearchCache<>(1_000, SIX_HOURS, clock);

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-12T12:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private Supplier<List<String>> loading(String... results) {
        return () -> {
            loads.incrementAndGet();
            return List.of(results);
        };
    }

    @Test
    void get_repeatedKey_shouldLoadAgainOnlySixHoursAfterTheWrite() {
        cache.get("gramado", loading("RS"));
        clock.now = clock.now.plus(SIX_HOURS).minusMillis(1);
        assertThat(cache.get("gramado", loading("SC"))).containsExactly("RS");
        clock.now = clock.now.plusMillis(1); // The previous read must not have renewed the entry.
        assertThat(cache.get("gramado", loading("SC"))).containsExactly("SC");
        assertThat(loads).hasValue(2);
    }

    @Test
    void get_emptyListOrFailure_shouldNotBeKept() {
        assertThat(cache.get("gramado", loading())).isEmpty();
        assertThatThrownBy(() -> cache.get("gramado", () -> {
            throw new IllegalStateException("down");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(cache.get("gramado", loading("RS"))).containsExactly("RS");
        assertThat(loads).hasValue(2);
    }

    @Test
    void get_moreThanTheLimit_shouldDiscardEntries() {
        for (int index = 0; index <= 1_000; index++) {
            cache.get("search " + index, loading("result"));
        }
        assertThat(cache.size()).isEqualTo(1_000);
    }

    @Test
    void get_equalConcurrentKeys_shouldShareOneLoad() throws Exception {
        assertThat(runTogether(loading("RS"))).extracting(Future::get).containsOnly(List.of("RS"));
        assertThat(loads).hasValue(1);
    }

    @Test
    void get_equalConcurrentKeysWithFailure_shouldShareTheFailure() throws Exception {
        for (var result : runTogether(() -> {
            loads.incrementAndGet();
            throw new IllegalStateException("down");
        })) {
            assertThatThrownBy(result::get).isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(IllegalStateException.class);
        }
        assertThat(loads).hasValue(1);
    }

    /** Holds the first load until the other nine callers are waiting for it. */
    private List<Future<List<String>>> runTogether(Supplier<List<String>> loader) throws Exception {
        var loadStarted = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var threads = new ArrayList<Thread>();
        var executor = Executors.newFixedThreadPool(10, task -> {
            var thread = new Thread(task);
            threads.add(thread);
            return thread;
        });
        try {
            Supplier<List<String>> held = () -> {
                loadStarted.countDown();
                awaitUninterrupted(release);
                return loader.get();
            };
            var results = new ArrayList<Future<List<String>>>();
            results.add(executor.submit(() -> cache.get("gramado", held)));
            assertThat(loadStarted.await(5, TimeUnit.SECONDS)).isTrue();
            for (int index = 1; index < 10; index++) {
                results.add(executor.submit(() -> cache.get("gramado", held)));
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (threads.stream().filter(thread -> thread.getState() == Thread.State.WAITING).count() < 9) {
                assertThat(System.nanoTime()).as("callers waiting").isLessThan(deadline);
                Thread.sleep(5);
            }
            release.countDown();
            for (var result : results) {
                try {
                    result.get(5, TimeUnit.SECONDS);
                } catch (ExecutionException expected) {
                    // The caller asserts the outcome.
                }
            }
            return results;
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private static void awaitUninterrupted(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
