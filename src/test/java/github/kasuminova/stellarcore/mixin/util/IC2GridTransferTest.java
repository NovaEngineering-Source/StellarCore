package github.kasuminova.stellarcore.mixin.util;

import ic2.core.energy.grid.EnergyNetLocal;
import ic2.core.energy.grid.Grid;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
class IC2GridTransferTest {
    @Test
    void serialAndWorkersPrepareExactlyOnceAndDistributeInGridOrder() throws Exception {
        final ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (final int count : new int[]{0, 1, 2, 15, 16, 17, 63, 64, 65, 127, 128, 129, 512}) {
                final List<Grid> grids = grids(count);
                for (final int workers : new int[]{0, 1, 4, 7}) {
                    for (int repeat = 0; repeat < 20; repeat++) {
                        final Probe probe = new Probe(count);
                        IC2GridTransfer.run(grids, probe, workers, pool);
                        probe.verify();
                    }
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectionAndDelayedSubmissionsDoNotLoseOrReplayGrids() throws Exception {
        final Probe probe = new Probe(13);
        final List<Runnable> delayed = new ArrayList<>();
        IC2GridTransfer.run(grids(13), probe, 4, task -> {
            if (!delayed.isEmpty()) throw new RejectedExecutionException();
            delayed.add(task);
        });
        assertEquals(1, delayed.size());
        delayed.get(0).run();
        probe.verify();
    }

    @Test
    void interruptionAndTimeoutHelpQueuedWorkWithoutReplayingRunningRange() throws Exception {
        final ExecutorService pool = Executors.newSingleThreadExecutor();
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch helped = new CountDownLatch(1);
        final List<Runnable> delayed = new ArrayList<>();
        final Probe probe = new Probe(6) {
            @Override
            public IC2EnergySyncCalcTask doParallelCalc(final Grid grid) {
                final int id = grid.getData();
                if (id == 2) {
                    assertNotSame(owner, Thread.currentThread());
                    started.countDown();
                    await(helped);
                } else if (id == 4) {
                    assertSame(owner, Thread.currentThread());
                    helped.countDown();
                }
                return super.doParallelCalc(grid);
            }
        };
        try {
            IC2GridTransfer.run(grids(6), probe, 2, task -> {
                if (started.getCount() != 0) {
                    pool.execute(task);
                    await(started);
                } else {
                    delayed.add(task);
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(Thread.interrupted());
            delayed.get(0).run();
            probe.verify();
        } finally {
            Thread.interrupted();
            helped.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void workerFailureIsPropagatedAndLaterRangesCannotLeakIntoNextTick() throws Exception {
        final List<Grid> grids = grids(6);
        final RuntimeException failure = new RuntimeException("prepare");
        final List<Runnable> delayed = new ArrayList<>();
        final Probe probe = new Probe(6) {
            @Override
            public IC2EnergySyncCalcTask doParallelCalc(final Grid grid) {
                if (grid == grids.get(2)) throw failure;
                return super.doParallelCalc(grid);
            }
        };
        assertSame(failure, assertThrows(RuntimeException.class,
                () -> IC2GridTransfer.run(grids, probe, 2, delayed::add)));
        delayed.forEach(Runnable::run);
        assertEquals(2, probe.distributed);
        assertEquals(0, probe.prepared.get(4));
        final Probe next = new Probe(6);
        IC2GridTransfer.run(grids, next, 2, Runnable::run);
        next.verify();
    }

    @Test
    void syncFailureDrainsAnInFlightCallbackAndPreservesOriginalError() throws Exception {
        final List<Grid> grids = grids(4);
        final ExecutorService pool = Executors.newSingleThreadExecutor();
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(1);
        final Error failure = new AssertionError("distribute");
        final Probe probe = new Probe(4) {
            @Override
            public IC2EnergySyncCalcTask doParallelCalc(final Grid grid) {
                if (grid == grids.get(2)) {
                    started.countDown();
                    await(release);
                    done.countDown();
                    throw new IllegalStateException("secondary failure");
                }
                return super.doParallelCalc(grid);
            }

            @Override
            public void doSyncCalc(final IC2EnergySyncCalcTask task) {
                await(started);
                release.countDown();
                throw failure;
            }
        };
        try {
            assertSame(failure, assertThrows(Error.class, () -> IC2GridTransfer.run(grids, probe, 1, pool)));
            assertEquals(0, done.getCount());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    private static void await(final CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException ex) {
            throw new AssertionError(ex);
        }
    }

    private static List<Grid> grids(final int count) throws Exception {
        final EnergyNetLocal enet = EnergyNetLocal.create(null);
        final Constructor<Grid> constructor = Grid.class.getDeclaredConstructor(EnergyNetLocal.class);
        constructor.setAccessible(true);
        final List<Grid> grids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final Grid grid = constructor.newInstance(enet);
            grid.setData(i);
            grids.add(grid);
        }
        return grids;
    }

    private static class Probe implements IStellarEnergyCalculatorLeg {
        final Thread owner = Thread.currentThread();
        final AtomicIntegerArray prepared;
        int distributed;

        Probe(final int count) {
            prepared = new AtomicIntegerArray(count);
        }

        @Override
        public IC2EnergySyncCalcTask doParallelCalc(final Grid grid) {
            final int id = grid.getData();
            prepared.incrementAndGet(id);
            return new IC2EnergySyncCalcTask(null, id, grid, null, null, null);
        }

        @Override
        public void doSyncCalc(final IC2EnergySyncCalcTask task) {
            assertSame(owner, Thread.currentThread());
            assertEquals(distributed++, task.calcID());
        }

        void verify() {
            assertEquals(prepared.length(), distributed);
            for (int i = 0; i < prepared.length(); i++) assertEquals(1, prepared.get(i));
        }
    }
}
