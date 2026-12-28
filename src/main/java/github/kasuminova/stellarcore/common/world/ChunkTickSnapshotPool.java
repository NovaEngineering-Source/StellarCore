package github.kasuminova.stellarcore.common.world;

import com.google.common.base.Predicate;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/** Only cleared, idle buffers are shared. Each outstanding iterator owns its snapshot. */
public final class ChunkTickSnapshotPool {
    public static final ChunkTickSnapshotPool INSTANCE = new ChunkTickSnapshotPool();

    private static final int MAX_IDLE_ARRAYS = 2;
    private static final int MAX_IDLE_CAPACITY = 16_384;
    private final ArrayDeque<Chunk[]> idle = new ArrayDeque<>(MAX_IDLE_ARRAYS);

    ChunkTickSnapshotPool() {
    }

    public Iterator<Chunk> select(final List<PlayerChunkMapEntry> entries, final Predicate<EntityPlayerMP> notSpectator) {
        final int count = entries.size();
        if (count == 0) {
            return Collections.emptyIterator();
        }
        Chunk[] chunks = borrow(count);
        int size = 0;
        try {
            // Read live player and chunk state on the caller's thread, outside the pool lock.
            for (final PlayerChunkMapEntry entry : entries) {
                final Chunk chunk = entry.getChunk();
                if (chunk != null && ((!chunk.isLightPopulated() && chunk.isTerrainPopulated())
                    || !chunk.wasTicked() || entry.hasPlayerMatchingInRange(128.0D, notSpectator))) {
                    if (size == chunks.length) {
                        // A replacement list can grow between size() and iterator().
                        chunks = Arrays.copyOf(chunks, Math.multiplyExact(size, 2));
                    }
                    // Preserve the old filter().map(getChunk) if a callback changed the entry.
                    chunks[size++] = entry.getChunk();
                }
            }
        } catch (final RuntimeException | Error failure) {
            Arrays.fill(chunks, 0, size, null);
            recycle(chunks);
            throw failure;
        }
        if (size == 0) {
            recycle(chunks);
            return Collections.emptyIterator();
        }
        return new Snapshot(chunks, size);
    }

    private Chunk[] borrow(final int count) {
        if (count > MAX_IDLE_CAPACITY) {
            return new Chunk[count];
        }
        synchronized (idle) {
            final Chunk[] chunks = idle.pollLast();
            if (chunks != null && chunks.length >= count) {
                return chunks;
            }
        }
        // Leave headroom for small view-distance or player movement changes.
        return new Chunk[Integer.highestOneBit(Math.max(8, count - 1)) << 1];
    }

    private void recycle(final Chunk[] chunks) {
        if (chunks.length <= MAX_IDLE_CAPACITY) {
            synchronized (idle) {
                if (idle.size() < MAX_IDLE_ARRAYS) {
                    idle.addLast(chunks);
                }
            }
        }
    }

    private final class Snapshot implements Iterator<Chunk> {
        private final int size;
        private Chunk[] chunks;
        private int index;
        private boolean removable;

        private Snapshot(final Chunk[] chunks, final int size) {
            this.chunks = chunks;
            this.size = size;
        }

        @Override
        public boolean hasNext() {
            return index < size;
        }

        @Override
        public Chunk next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            final Chunk value = chunks[index];
            chunks[index++] = null;
            removable = true;
            if (index == size) {
                final Chunk[] completed = chunks;
                chunks = null;
                recycle(completed);
            }
            return value;
        }

        @Override
        public void remove() {
            if (!removable) {
                throw new IllegalStateException();
            }
            // next() already detached this element from the private, forward-only snapshot.
            removable = false;
        }
    }
}
