package github.kasuminova.stellarcore.common.world;

import java.util.concurrent.ForkJoinPool;

/** Server-thread only. Compare selection wall time per candidate in power-of-two size ranges. */
final class RandomTickSelectionPolicy {
    // Both the caller and each helper need enough work to amortize a pool handoff.
    private static final int MIN_CANDIDATES_PER_SLICE = 768;
    private static final int MIN_NANOS_PER_SLICE = 32_000;
    static final int MIN_BATCH = 2 * MIN_CANDIDATES_PER_SLICE;

    private final double[] serial = new double[Integer.SIZE];
    private final double[] parallel = new double[Integer.SIZE];
    private final int[] decisions = new int[Integer.SIZE];

    int workers(final int candidates, final int limit, final ForkJoinPool pool) {
        final int bucket = Integer.numberOfLeadingZeros(candidates);
        final int byWork = (int) (serial[bucket] * candidates / MIN_NANOS_PER_SLICE);
        final int desired = Math.min(limit, Math.min(candidates / MIN_CANDIDATES_PER_SLICE, byWork));
        if (desired < 2 || pool.getParallelism() < 2) {
            return 1;
        }

        final int available = pool.getParallelism() - pool.getActiveThreadCount();
        if (available < 1 || pool.hasQueuedSubmissions() || pool.getQueuedTaskCount() != 0) {
            return 1;
        }

        // Require a margin over serial. Occasionally measure the other path so a
        // transient stall or a change in palette cost cannot lock in a decision.
        // Full serial probes are expensive when parallel selection is already much faster.
        final int probeInterval = parallel[bucket] < serial[bucket] * 0.6 ? 128 : 32;
        final boolean probe = ++decisions[bucket] % probeInterval == 0;
        final boolean faster = parallel[bucket] < serial[bucket] * 0.9;
        return faster != probe ? Math.min(desired, available + 1) : 1;
    }

    void record(final int candidates, final int workers, final long elapsedNanos) {
        final int bucket = Integer.numberOfLeadingZeros(candidates);
        final double[] costs = workers == 1 ? serial : parallel;
        final double previous = costs[bucket];
        double sample = (double) elapsedNanos / candidates;
        // Limit the influence of a pause, especially on infrequent parallel probes.
        if (workers > 1) {
            sample = Math.min(sample, 2 * serial[bucket]);
        }
        costs[bucket] = previous == 0 ? sample : previous + 0.25 * (Math.min(sample, 4 * previous) - previous);
    }
}
