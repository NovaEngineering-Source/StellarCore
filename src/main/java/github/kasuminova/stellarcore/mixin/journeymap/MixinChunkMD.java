package github.kasuminova.stellarcore.mixin.journeymap;

import github.kasuminova.stellarcore.common.world.ChunkBlockStateAccess;
import journeymap.client.model.chunk.ChunkMD;
import journeymap.client.model.chunk.ChunkRenderContext;
import journeymap.common.Journeymap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ChunkMD.class, remap = false)
public abstract class MixinChunkMD {
    @Shadow public abstract int toWorldX(int localX);
    @Shadow public abstract int toWorldZ(int localZ);

    /**
     * @author circulation
     * @reason Reuse the render context's loaded chunks and the actual World's height checks.
     */
    @Overwrite
    public IBlockState getBlockState(final int localX, final int y, final int localZ) {
        if (localX < 0 || localX > 15 || localZ < 0 || localZ > 15) {
            Journeymap.getLogger().warn("Expected local coords, got global coords");
        }
        final int x = this.toWorldX(localX);
        final int z = this.toWorldZ(localZ);
        final ChunkMD chunkMD = ChunkRenderContext.instance().getChunkMD(ChunkPos.asLong(x >> 4, z >> 4));
        if (chunkMD == null || !chunkMD.hasChunk()) return Blocks.AIR.getDefaultState();
        final IBlockState state = ChunkBlockStateAccess.getIfValid(chunkMD.getChunk(), x, y, z);
        return state == null ? Blocks.AIR.getDefaultState() : state;
    }
}
