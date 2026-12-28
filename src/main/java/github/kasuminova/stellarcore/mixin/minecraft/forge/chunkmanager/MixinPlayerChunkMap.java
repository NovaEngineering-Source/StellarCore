package github.kasuminova.stellarcore.mixin.minecraft.forge.chunkmanager;

import com.google.common.base.Predicate;
import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.common.world.ChunkTickSnapshotPool;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Iterator;
import java.util.List;

@Mixin(PlayerChunkMap.class)
public class MixinPlayerChunkMap {

    @Shadow
    @Final
    private static Predicate<EntityPlayerMP> NOT_SPECTATOR;

    @Shadow
    @Final
    private List<PlayerChunkMapEntry> entries;

    @InlineHead
    @Inject(method = "getChunkIterator", at = @At("HEAD"), cancellable = true)
    private void injectGetChunkIterator(final CallbackInfoReturnable<Iterator<Chunk>> cir) {
        cir.setReturnValue(ChunkTickSnapshotPool.INSTANCE.select(entries, NOT_SPECTATOR));
    }

}
