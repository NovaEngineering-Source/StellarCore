package github.kasuminova.stellarcore.mixin.util;

import ic2.core.energy.grid.Grid;

import java.util.Collection;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** One transfer step. Only the calling thread may distribute power or consume world RNG. */
public final class IC2GridTransfer {
    // Small source scans and grid transfers cost less than scheduling the workers.
    private static final int MIN_PARALLEL_SIZE = 128;
    private static final int GRIDS_PER_WORKER = 16;

    private final IStellarEnergyCalculatorLeg calculator;
    private final Grid[] grids;
    private final IC2EnergySyncCalcTask[] results;
    private final FutureTask<?>[] tasks;
    private volatile boolean stopping;
    private boolean interrupted;

    private IC2GridTransfer(final Collection<Grid> grids, final IStellarEnergyCalculatorLeg calculator, final int workers) {
        this.calculator = calculator;
        this.grids = grids.toArray(new Grid[grids.size()]);
        results = new IC2EnergySyncCalcTask[this.grids.length];
        tasks = new FutureTask<?>[Math.min(workers, this.grids.length - 1)];
    }

    public static int availableWorkers(final int size) {
        if (size < MIN_PARALLEL_SIZE) return 0;
        final ForkJoinPool pool = ForkJoinPool.commonPool();
        if (pool.hasQueuedSubmissions()) return 0;
        return Math.max(0, pool.getParallelism() - pool.getActiveThreadCount());
    }

    public static void run(final Collection<Grid> grids, final IStellarEnergyCalculatorLeg calculator,
                           final int concurrency) {
        final int count = grids.size();
        final int workers = Math.min(availableWorkers(count), Math.min(concurrency - 1, count / GRIDS_PER_WORKER));
        run(grids, calculator, workers, ForkJoinPool.commonPool());
    }

    static void run(final Collection<Grid> grids, final IStellarEnergyCalculatorLeg calculator,
                    final int workers, final Executor executor) {
        if (workers <= 0 || grids.size() < 2) {
            for (final Grid grid : grids) calculator.doSyncCalc(calculator.doParallelCalc(grid));
            return;
        }
        new IC2GridTransfer(grids, calculator, workers).execute(executor);
    }

    private void execute(final Executor executor) {
        try {
            boolean submit = true;
            for (int i = 0; i < tasks.length; i++) {
                final int from = boundary(i + 1);
                final int to = boundary(i + 2);
                final FutureTask<?> task = new FutureTask<>(() -> {
                    for (int j = from; j < to && !stopping; j++) results[j] = calculator.doParallelCalc(grids[j]);
                }, null);
                tasks[i] = task;
                if (submit) {
                    try {
                        executor.execute(task);
                    } catch (RejectedExecutionException unavailable) {
                        submit = false; // The owner will claim the remaining tasks.
                    }
                }
            }

            // IC2 iterates getGrids() in order. Completion order must not decide
            // which grid consumes a random number or sees a shared sink first.
            int index = 0;
            final int firstEnd = boundary(1);
            while (index < firstEnd) calculator.doSyncCalc(calculator.doParallelCalc(grids[index++]));
            for (int i = 0; i < tasks.length; i++) {
                await(i);
                final int end = boundary(i + 2);
                while (index < end) calculator.doSyncCalc(results[index++]);
            }
        } finally {
            // Cancellation alone cannot stop a callback that already mutates GridData.
            // Close admission, then drain every in-flight range before clearing busy.
            stopping = true;
            for (int i = 0; i < tasks.length; i++) {
                if (tasks[i] != null && !tasks[i].isDone()) await(i);
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private int boundary(final int part) {
        return (int) ((long) grids.length * part / (tasks.length + 1));
    }

    private void await(final int index) {
        final FutureTask<?> task = tasks[index];
        // FutureTask.run claims only unstarted work. get waits for publication
        // and completion notification, without replaying a grid on timeout.
        task.run();
        int help = index + 1;
        while (true) {
            try {
                if (!stopping && help < tasks.length) {
                    task.get(1L, TimeUnit.MILLISECONDS);
                } else {
                    task.get(); // Nothing left to claim. Only the running callback can finish it.
                }
                return;
            } catch (TimeoutException timeout) {
                tasks[help++].run();
            } catch (InterruptedException ignored) {
                interrupted = true;
            } catch (ExecutionException failed) {
                if (stopping) return; // Preserve the original failure during cleanup.
                final Throwable cause = failed.getCause();
                if (cause instanceof Error) throw (Error) cause;
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                throw new RuntimeException(cause);
            }
        }
    }
}
