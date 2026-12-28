package github.kasuminova.stellarcore.common.world;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RandomTickSelectionPolicyTest {
    private final RandomTickSelectionPolicy policy = new RandomTickSelectionPolicy();
    private final ForkJoinPool pool = new ForkJoinPool(4);

    @AfterEach
    void shutdown() {
        pool.shutdownNow();
    }

    @Test
    void choosesBySizeCostAndAvailableSections() {
        assertEquals(1, policy.workers(8192, 8, pool));
        policy.record(8192, 1, 100_000);
        assertEquals(3, policy.workers(8192, 8, pool));
        assertEquals(2, policy.workers(8192, 2, pool));
        assertEquals(1, policy.workers(8192, 1, pool));
        assertEquals(1, policy.workers(4096, 8, pool));
        policy.record(4096, 1, 12_000);
        assertEquals(1, policy.workers(4096, 8, pool));
        policy.record(1536, 1, 1_000_000);
        assertEquals(1, policy.workers(1535, 8, pool));
        assertEquals(2, policy.workers(1536, 8, pool));
    }

    @Test
    void backsOffAfterExpensiveJoinsAndProbesBothWays() {
        policy.record(8192, 1, 320_000);
        policy.record(8192, 5, 900_000);
        int parallel = 0;
        for (int i = 0; i < 32; i++) {
            if (policy.workers(8192, 8, pool) > 1) parallel++;
        }
        assertEquals(1, parallel);
        for (int i = 0; i < 256; i++) {
            final int workers = policy.workers(8192, 8, pool);
            policy.record(8192, workers, workers == 1 ? 320_000 : 80_000);
        }
        parallel = 0;
        for (int i = 0; i < 128; i++) {
            if (policy.workers(8192, 8, pool) > 1) parallel++;
        }
        assertEquals(127, parallel);
    }

    @Test
    void busyPoolLimitsHelpersAndSuppressesProbes() throws InterruptedException {
        policy.record(8192, 1, 320_000);
        assertEquals(5, policy.workers(8192, 8, pool));
        final CountDownLatch release = new CountDownLatch(1);
        try {
            for (int i = 1; i <= 4; i++) {
                final CountDownLatch started = new CountDownLatch(1);
                pool.execute(() -> {
                    started.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                });
                assertTrue(started.await(5, TimeUnit.SECONDS));
                assertEquals(5 - i, policy.workers(8192, 8, pool));
            }
            pool.execute(() -> {});
            for (int i = 0; i < 64; i++) assertEquals(1, policy.workers(8192, 8, pool));
        } finally {
            release.countDown();
        }
        assertTrue(pool.awaitQuiescence(5, TimeUnit.SECONDS));
        assertEquals(5, policy.workers(8192, 8, pool));
    }
}
