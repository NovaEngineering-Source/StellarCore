package github.kasuminova.stellarcore.common.world;

import com.google.common.base.Predicate;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.chunk.Chunk;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ChunkTickSnapshotPoolTest {
    private static final Predicate<EntityPlayerMP> NOT_SPECTATOR = player -> player != null && !player.isSpectator();
    private final ChunkTickSnapshotPool pool = new ChunkTickSnapshotPool();

    @Test
    void matchesOldFilterAndMapAcrossSizesAndListTypesOnCallingThread() throws Exception {
        for (final int count : new int[]{0, 1, 16, 500, 501, 4096}) {
            final List<PlayerChunkMapEntry> entries = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                final Entry entry = entry(i % 17 == 16 ? null : chunk(i));
                entry.inRange = (i & 8) != 0;
                entries.add(entry);
            }
            final List<Chunk> expected = (count > 500 ? entries.parallelStream() : entries.stream())
                .filter(entry -> {
                    final Chunk chunk = entry.getChunk();
                    if (chunk == null) return false;
                    if (!chunk.isLightPopulated() && chunk.isTerrainPopulated()) return true;
                    if (!chunk.wasTicked()) return true;
                    return entry.hasPlayerMatchingInRange(128.0D, NOT_SPECTATOR);
                }).map(PlayerChunkMapEntry::getChunk).collect(Collectors.toCollection(ObjectArrayList::new));

            for (final List<PlayerChunkMapEntry> input : Arrays.asList(entries, new LinkedList<>(entries))) {
                for (final PlayerChunkMapEntry entry : entries) ((Entry) entry).caller = Thread.currentThread();
                final Iterator<Chunk> actual = pool.select(input, NOT_SPECTATOR);
                for (final Chunk value : expected) assertSame(value, actual.next());
                exhausted(actual);
            }
        }
    }

    @Test
    void mappingUsesThePostPredicateValueAndSnapshotSurvivesSourceChanges() throws Exception {
        final Chunk replacement = chunk(0);
        final Entry changed = entry(chunk(5));
        changed.inRange = true;
        changed.onRangeCheck = () -> changed.chunk = replacement;
        final Entry unloaded = entry(chunk(5));
        unloaded.inRange = true;
        unloaded.onRangeCheck = () -> unloaded.chunk = null;
        final List<PlayerChunkMapEntry> entries = new ArrayList<>(Arrays.asList(changed, unloaded, changed));
        final Iterator<Chunk> snapshot = pool.select(entries, NOT_SPECTATOR);
        entries.clear();
        changed.chunk = null;
        assertSame(replacement, snapshot.next());
        assertNull(snapshot.next());
        assertSame(replacement, snapshot.next());
        exhausted(snapshot);
    }

    @Test
    void removeAffectsOnlyThePrivateSnapshotEvenAfterBufferReuse() throws Exception {
        final Entry first = entry(chunk(0));
        final Entry last = entry(chunk(0));
        final List<PlayerChunkMapEntry> entries = Arrays.asList(first, last);
        final Iterator<Chunk> snapshot = pool.select(entries, NOT_SPECTATOR);
        assertThrows(IllegalStateException.class, snapshot::remove);
        assertSame(first.chunk, snapshot.next());
        snapshot.remove();
        assertThrows(IllegalStateException.class, snapshot::remove);
        assertSame(last.chunk, snapshot.next());
        exhausted(snapshot);
        final Iterator<Chunk> next = pool.select(entries, NOT_SPECTATOR);
        snapshot.remove();
        assertThrows(IllegalStateException.class, snapshot::remove);
        assertSame(first.chunk, next.next());
        assertSame(last.chunk, next.next());
        exhausted(next);
        for (final List<PlayerChunkMapEntry> empty : Arrays.asList(Collections.<PlayerChunkMapEntry>emptyList(),
            Collections.<PlayerChunkMapEntry>singletonList(entry(null)))) {
            final Iterator<Chunk> none = pool.select(empty, NOT_SPECTATOR);
            exhausted(none);
            assertThrows(IllegalStateException.class, none::remove);
        }
    }

    @Test
    void reentrantAndOverlappingSnapshotsOwnTheirBuffersUntilExhaustion() throws Exception {
        final Entry first = entry(chunk(0));
        final Entry nested = entry(chunk(0));
        final Entry last = entry(chunk(5));
        last.inRange = true;
        last.onRangeCheck = () -> {
            final Iterator<Chunk> inner = pool.select(Collections.singletonList(nested), NOT_SPECTATOR);
            assertSame(nested.chunk, inner.next());
        };
        final Iterator<Chunk> outer = pool.select(Arrays.asList(first, last), NOT_SPECTATOR);
        assertSame(first.chunk, outer.next());
        final List<Iterator<Chunk>> overlapping = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            overlapping.add(pool.select(Collections.singletonList(nested), NOT_SPECTATOR));
        }
        assertTrue(idle().isEmpty());
        for (final Iterator<Chunk> iterator : overlapping) assertSame(nested.chunk, iterator.next());
        assertSame(last.chunk, outer.next());
        assertEquals(2, idle().size());
        for (final Chunk[] buffer : idle()) for (final Chunk value : buffer) assertNull(value);

        final List<Chunk[]> cached = new ArrayList<>(idle());
        final Iterator<Chunk> large = pool.select(Collections.nCopies(16_385, nested), NOT_SPECTATOR);
        large.forEachRemaining(value -> assertSame(nested.chunk, value));
        assertEquals(cached, new ArrayList<>(idle()));
    }

    @Test
    void oversizedAndInterruptedIterationsDoNotPublishLiveBuffers() throws Exception {
        final Entry first = entry(chunk(0));
        final Entry second = entry(chunk(0));
        final Iterator<Chunk> large = pool.select(Collections.nCopies(16_385, first), NOT_SPECTATOR);
        large.forEachRemaining(value -> assertSame(first.chunk, value));
        assertTrue(idle().isEmpty());

        final Iterator<Chunk> interrupted = pool.select(Arrays.asList(first, second), NOT_SPECTATOR);
        final RuntimeException cause = new RuntimeException("consumer");
        assertSame(cause, assertThrows(RuntimeException.class, () -> interrupted.forEachRemaining(value -> {
            assertSame(first.chunk, value);
            throw cause;
        })));
        assertTrue(idle().isEmpty());
        interrupted.remove();
        assertSame(second.chunk, interrupted.next());
        assertEquals(1, idle().size());
    }

    @Test
    void selectionFailureClearsPartialSnapshotAndDoesNotMaskTheCause() throws Exception {
        final Entry first = entry(chunk(0));
        final Entry failing = entry(chunk(5));
        final AssertionError cause = new AssertionError("range check");
        failing.onRangeCheck = () -> { throw cause; };
        assertSame(cause, assertThrows(AssertionError.class, () -> pool.select(Arrays.asList(first, failing), NOT_SPECTATOR)));
        assertEquals(1, idle().size());
        for (final Chunk value : idle().getFirst()) assertNull(value);
        final Iterator<Chunk> next = pool.select(Collections.singletonList(first), NOT_SPECTATOR);
        assertSame(first.chunk, next.next());
        exhausted(next);
    }

    @Test
    void concurrentCallsKeepTheirOwnChunkIdentityAndCallerThread() throws Exception {
        final int threads = 6;
        final CyclicBarrier barrier = new CyclicBarrier(threads);
        final ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            final List<Future<?>> workers = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                workers.add(executor.submit(() -> {
                    final Entry local = entry(chunk(5));
                    local.inRange = true;
                    local.caller = Thread.currentThread();
                    final List<PlayerChunkMapEntry> entries = Collections.nCopies(513, local);
                    for (int pass = 0; pass < 100; pass++) {
                        final Iterator<Chunk> result = pool.select(entries, NOT_SPECTATOR);
                        barrier.await(10, TimeUnit.SECONDS);
                        for (int j = 0; j < entries.size(); j++) assertSame(local.chunk, result.next());
                        assertFalse(result.hasNext());
                    }
                    return null;
                }));
            }
            for (final Future<?> worker : workers) worker.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    private static void exhausted(final Iterator<Chunk> result) {
        assertFalse(result.hasNext());
        assertThrows(NoSuchElementException.class, result::next);
    }

    @SuppressWarnings("unchecked")
    private Deque<Chunk[]> idle() throws Exception {
        final Field field = ChunkTickSnapshotPool.class.getDeclaredField("idle");
        field.setAccessible(true);
        return (Deque<Chunk[]>) field.get(pool);
    }

    private static <T> T allocate(final Class<T> type) throws Exception {
        final Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
    }

    private static TestChunk chunk(final int flags) throws Exception {
        final TestChunk chunk = allocate(TestChunk.class);
        chunk.flags = flags;
        return chunk;
    }

    private static Entry entry(final Chunk chunk) throws Exception {
        final Entry entry = allocate(Entry.class);
        entry.chunk = chunk;
        return entry;
    }

    private static final class TestChunk extends Chunk {
        int flags;
        private TestChunk() { super(null, 0, 0); }
        @Override public boolean isLightPopulated() { return (flags & 1) != 0; }
        @Override public boolean isTerrainPopulated() { return (flags & 2) != 0; }
        @Override public boolean wasTicked() { return (flags & 4) != 0; }
    }

    private static final class Entry extends PlayerChunkMapEntry {
        Chunk chunk;
        boolean inRange;
        Runnable onRangeCheck;
        Thread caller;
        private Entry() { super(null, 0, 0); }

        @Override
        public Chunk getChunk() {
            if (caller != null) assertSame(caller, Thread.currentThread());
            return chunk;
        }

        @Override
        public boolean hasPlayerMatchingInRange(final double range, final Predicate<EntityPlayerMP> predicate) {
            if (caller != null) assertSame(caller, Thread.currentThread());
            assertEquals(128.0D, range);
            assertSame(NOT_SPECTATOR, predicate);
            if (onRangeCheck != null) onRangeCheck.run();
            return inRange;
        }
    }
}
