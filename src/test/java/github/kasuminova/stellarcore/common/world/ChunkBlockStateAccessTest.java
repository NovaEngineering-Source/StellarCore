package github.kasuminova.stellarcore.common.world;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;
import java.lang.reflect.*;
import static org.junit.jupiter.api.Assertions.*;

class ChunkBlockStateAccessTest {
    private static <T> T allocate(Class<T> type) throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true);
        return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
    }
    @Test void delegatesSignedHeightAndKeepsFullYWithLocalXZ() throws Exception {
        HeightWorld world = allocate(HeightWorld.class);
        LoadedChunk chunk = allocate(LoadedChunk.class); chunk.world = world;
        chunk.state = (IBlockState) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{IBlockState.class},
                (proxy, method, args) -> { throw new UnsupportedOperationException(method.getName()); });
        for (int[] range : new int[][]{{0,256}, {-64,320}, {-4096,4096}}) {
            world.min = range[0]; world.max = range[1];
            for (int y : new int[]{-4096,-2049,-64,-1,0,255,256,319,320,2048,4095,4096}) {
                int reads = chunk.reads, checks = world.checks;
                IBlockState state = ChunkBlockStateAccess.getIfValid(chunk, -17, y, 33);
                assertEquals(checks + 1, world.checks);
                if (y >= world.min && y < world.max) {
                    assertSame(chunk.state, state); assertEquals(reads + 1, chunk.reads);
                    assertEquals(15, chunk.localX); assertEquals(1, chunk.localZ); assertEquals(y, chunk.y);
                } else {
                    assertNull(state); assertEquals(reads, chunk.reads);
                }
            }
        }
        assertNull(ChunkBlockStateAccess.getIfValid(null, 0, 0, 0));
        assertNull(ChunkBlockStateAccess.getIfValid(chunk, 30000000, 0, 0));
        assertNull(ChunkBlockStateAccess.getIfValid(chunk, 0, 0, -30000001));
    }
    @Test void queryFailureReleasesPositionAndDoesNotAffectNextQuery() throws Exception {
        HeightWorld world = allocate(HeightWorld.class); world.min = -64; world.max = 320;
        LoadedChunk chunk = allocate(LoadedChunk.class); chunk.world = world;
        chunk.fail = true;
        assertThrows(IllegalStateException.class, () -> ChunkBlockStateAccess.getIfValid(chunk, 1, -64, 2));
        chunk.fail = false;
        ChunkBlockStateAccess.getIfValid(chunk, 7, 319, 9);
        assertEquals(7, chunk.localX); assertEquals(319, chunk.y); assertEquals(9, chunk.localZ);
        assertEquals(2, world.checks);
    }
    private static class HeightWorld extends World {
        int min, max, checks;
        HeightWorld() { super(null, null, null, null, false); }
        public boolean isOutsideBuildHeight(BlockPos pos) { checks++; return pos.getY() < min || pos.getY() >= max; }
        protected IChunkProvider createChunkProvider() { return null; }
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { throw new AssertionError("Must not load chunks"); }
    }
    private static class LoadedChunk extends Chunk {
        HeightWorld world; IBlockState state; int reads, localX, localZ, y; boolean fail;
        LoadedChunk() { super(null, 0, 0); }
        public World getWorld() { return world; }
        public IBlockState getBlockState(int x, int y, int z) {
            reads++; this.localX = x; this.y = y; this.localZ = z;
            if (fail) throw new IllegalStateException("test query failure");
            return state;
        }
    }
}
