package github.kasuminova.stellarcore.common.world;

import github.kasuminova.stellarcore.common.util.StellarEnvironment;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class ParallelRandomBlockTickerTest {
    private static final int WORKERS = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));

    @Test
    void replayInIsolatedMinecraftRuntime(@TempDir final Path directory) throws Exception {
        // Forge's vanilla registry snapshot and StellarEnvironment are process-global.
        final Set<String> entries = new LinkedHashSet<>();
        for (ClassLoader loader = getClass().getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader) {
                for (final URL url : ((URLClassLoader) loader).getURLs()) {
                    if ("file".equals(url.getProtocol())) entries.add(Paths.get(url.toURI()).toString());
                }
            }
        }
        for (final String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            entries.add(Paths.get(entry).toAbsolutePath().toString());
        }
        final Path log = directory.resolve("replay.log");
        final Process process = new ProcessBuilder(Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx512m", "-ea", "-cp", String.join(File.pathSeparator, entries), getClass().getName())
                .directory(directory.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(90, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("Random tick replay timed out");
        }
        assertEquals(0, process.exitValue(), new String(Files.readAllBytes(log), StandardCharsets.UTF_8));
    }

    public static void main(final String[] args) throws Exception {
        Bootstrap.register();
        StellarEnvironment.init();
        serialAndParallelMatchVanillaCoordinatesAndRandomDraws();
        callbacksSeeLiveStateOnlyForInitiallySelectedCandidates();
        joinsAndReinitializesEverySliceEvenWhenTheCallerAndWorkersFail();
        workerFailureAbortsTheBatchBeforeAnyCallback();
        callbackFailureClosesProfilerAndReleasesSections();
    }

    private static void serialAndParallelMatchVanillaCoordinatesAndRandomDraws() throws Exception {
        final ParallelRandomBlockTicker ticker = new ParallelRandomBlockTicker();
        for (final int workers : new int[]{0, 1, 2, WORKERS}) {
            for (final int seed : new int[]{0, -1, Integer.MIN_VALUE, 0x5ca1ab1e}) {
                verifyBatch(ticker, workers, seed);
            }
        }
    }

    private static void verifyBatch(final ParallelRandomBlockTicker ticker, final int workers, final int seed) throws Exception {
        final Thread owner = Thread.currentThread();
        final Profiler profiler = new Profiler();
        profiler.profilingEnabled = true;
        final Random expectedRandom = new Random(seed);
        final Random actualRandom = new Random(seed);
        final ArrayDeque<BlockPos> expected = new ArrayDeque<>();
        final IBlockState active = ticking((pos, random) -> {
            assertSame(owner, Thread.currentThread());
            assertSame(actualRandom, random);
            assertEquals("randomTick", profiler.getNameOfLastSection());
            assertEquals(expected.removeFirst(), pos);
            assertEquals(expectedRandom.nextInt(), random.nextInt());
        });
        int lcg = seed;
        assertEquals(seed, ticker.enqueueSection(null, 0, 0, -1, seed));
        assertEquals(seed, ticker.enqueueSection(null, 0, 0, 0, seed));
        // Grow both backing arrays, mix normal and uneven workloads, and cross Y=0.
        for (int s = 0; s < 517; s++) {
            final int cx = 257 - s;
            final int cz = s * 3 - 800;
            final int base = (s % 30 - 6) * 16;
            final int speed = s % 113 == 0 ? 2039 : 1 + s % 5;
            final ExtendedBlockStorage section = new ExtendedBlockStorage(base, false);
            final int start = lcg;
            for (int n = 0; n < speed; n++) {
                lcg = 3 * lcg + 1013904223;
                final int x = lcg >>> 2 & 15;
                final int z = lcg >>> 10 & 15;
                final int y = lcg >>> 18 & 15;
                if ((x + 3 * y + z) % 4 != 0) {
                    section.set(x, y, z, active);
                    expected.add(new BlockPos(cx * 16 + x, base + y, cz * 16 + z));
                }
            }
            assertEquals(lcg, ticker.enqueueSection(section, cx, cz, speed, start));
        }
        if (workers == 0) {
            ticker.execute(null, actualRandom, profiler);
        } else {
            ticker.execute(null, actualRandom, profiler, workers);
        }
        assertTrue(expected.isEmpty());
        assertEquals(expectedRandom.nextLong(), actualRandom.nextLong());
        assertEquals("[UNKNOWN]", profiler.getNameOfLastSection());
        assertCleared(ticker);
    }

    private static void callbacksSeeLiveStateOnlyForInitiallySelectedCandidates() {
        for (final int workers : new int[]{1, 2}) {
            final ParallelRandomBlockTicker ticker = new ParallelRandomBlockTicker();
            final List<String> ticks = new ArrayList<>();
            final IBlockState initial = ticking((pos, random) -> ticks.add("initial@" + (pos.getX() >> 4)));
            final IBlockState replacement = ticking((pos, random) -> ticks.add("replacement@" + (pos.getX() >> 4)));
            final IBlockState idle = Blocks.STONE.getDefaultState();
            // The first tick disables the second, enables the third and replaces the fourth.
            ticker.enqueueSection(section(() -> initial), 0, 0, 1, 0);
            ticker.enqueueSection(section(() -> ticks.isEmpty() ? initial : idle), 1, 0, 1, 0);
            ticker.enqueueSection(section(() -> ticks.isEmpty() ? idle : replacement), 2, 0, 1, 0);
            ticker.enqueueSection(section(() -> ticks.isEmpty() ? initial : replacement), 3, 0, 1, 0);
            ticker.execute(null, new Random(0), new Profiler(), workers);
            assertEquals(Arrays.asList("initial@0", "replacement@3"), ticks);
        }
    }

    private static void joinsAndReinitializesEverySliceEvenWhenTheCallerAndWorkersFail() throws Exception {
        final ParallelRandomBlockTicker ticker = new ParallelRandomBlockTicker();
        final IllegalStateException callerFailure = new IllegalStateException("caller");
        final CountDownLatch workerStarted = new CountDownLatch(1);
        ticker.enqueueSection(section(() -> {
            try {
                assertTrue(workerStarted.await(10, TimeUnit.SECONDS));
            } catch (final InterruptedException e) {
                throw new AssertionError(e);
            }
            throw callerFailure;
        }), 0, 0, 1024, 0);
        for (int i = 1; i < WORKERS; i++) {
            ticker.enqueueSection(section(() -> {
                workerStarted.countDown();
                throw new IllegalArgumentException("worker");
            }), i, 0, 1024, 0);
        }
        assertSame(callerFailure, assertThrows(IllegalStateException.class,
                () -> ticker.execute(null, new Random(0), new Profiler(), WORKERS)));
        assertEquals(WORKERS - 1, callerFailure.getSuppressed().length);
        for (final Throwable failure : callerFailure.getSuppressed()) {
            assertInstanceOf(IllegalArgumentException.class, failure);
        }
        assertCleared(ticker);
        verifyBatch(ticker, WORKERS, 42);
    }

    private static void workerFailureAbortsTheBatchBeforeAnyCallback() throws Exception {
        final ParallelRandomBlockTicker ticker = new ParallelRandomBlockTicker();
        final IBlockState active = ticking((p, r) -> fail("partially selected batch executed"));
        ticker.enqueueSection(section(() -> active), 0, 0, 1024, 0);
        ticker.enqueueSection(section(() -> { throw new IllegalStateException("worker"); }), 1, 0, 1024, 0);
        assertThrows(IllegalStateException.class, () -> ticker.execute(null, new Random(0), new Profiler(), 2));
        assertCleared(ticker);
        verifyBatch(ticker, 2, 42);
    }

    private static void callbackFailureClosesProfilerAndReleasesSections() throws Exception {
        final ParallelRandomBlockTicker ticker = new ParallelRandomBlockTicker();
        final Profiler profiler = new Profiler();
        profiler.profilingEnabled = true;
        final Error failure = new AssertionError("tick");
        final IBlockState failing = ticking((p, r) -> { throw failure; });
        ticker.enqueueSection(section(() -> failing), 0, 0, 1, 0);
        assertSame(failure, assertThrows(Error.class, () -> ticker.execute(null, new Random(0), profiler)));
        assertEquals("[UNKNOWN]", profiler.getNameOfLastSection());
        assertCleared(ticker);
        verifyBatch(ticker, 1, 42);
    }

    private static void assertCleared(final ParallelRandomBlockTicker ticker) throws Exception {
        ticker.execute(null, null, null); // An empty batch cannot reach the profiler or callbacks.
        final Field field = ParallelRandomBlockTicker.class.getDeclaredField("sections");
        field.setAccessible(true);
        for (final ExtendedBlockStorage section : (ExtendedBlockStorage[]) field.get(ticker)) {
            assertNull(section);
        }
        final Field candidates = ParallelRandomBlockTicker.class.getDeclaredField("candidateCount");
        candidates.setAccessible(true);
        assertEquals(0, candidates.getInt(ticker));
    }

    private static IBlockState ticking(final BiConsumer<BlockPos, Random> callback) {
        return new Block(Material.ROCK) {
            @Override
            public void randomTick(final World world, final BlockPos pos, final IBlockState state, final Random random) {
                assertSame(getDefaultState(), state);
                callback.accept(pos, random);
            }
        }.setTickRandomly(true).getDefaultState();
    }

    private static ExtendedBlockStorage section(final Supplier<IBlockState> read) {
        return new ExtendedBlockStorage(0, false) {
            @Override
            public IBlockState get(final int x, final int y, final int z) {
                return read.get();
            }
        };
    }
}
