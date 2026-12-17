package github.kasuminova.stellarcore.common.world;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import javax.annotation.Nullable;

/** Queries a known chunk without loading another chunk or assuming a build-height range. */
public final class ChunkBlockStateAccess {
    private ChunkBlockStateAccess() { }

    @Nullable
    public static IBlockState getIfValid(final Chunk chunk, final int x, final int y, final int z) {
        if (chunk == null) return null;
        final BlockPos.PooledMutableBlockPos pos = BlockPos.PooledMutableBlockPos.retain(x, y, z);
        try {
            return chunk.getWorld().isValid(pos) ? chunk.getBlockState(x & 15, y, z & 15) : null;
        } finally {
            // The mutable position stays retained throughout validation and the query.
            pos.release();
        }
    }
}
