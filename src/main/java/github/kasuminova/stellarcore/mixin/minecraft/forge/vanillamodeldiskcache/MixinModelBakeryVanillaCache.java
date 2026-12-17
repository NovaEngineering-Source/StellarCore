package github.kasuminova.stellarcore.mixin.minecraft.forge.vanillamodeldiskcache;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import github.kasuminova.stellarcore.client.model.vanillacache.VanillaModelDiskCache;
import net.minecraft.client.renderer.block.model.ModelBakery;
import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.Reader;

@Mixin(ModelBakery.class)
public abstract class MixinModelBakeryVanillaCache {

    @Final
    @Shadow
    protected IResourceManager resourceManager;

    /**
     * How long the model loader waits for the background cache pipeline before
     * giving up on it. The pipeline starts back in construction() and normally
     * finishes long before models are needed, so this is almost always zero. When
     * it has not finished, the remaining work is one file read, which is still far
     * cheaper than loading thousands of models the slow way.
     */
    @Unique
    private static final long AWAIT_PREPARED_MILLIS = 5000L;

    @WrapOperation(method = "loadModel", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/block/model/ModelBlock;deserialize(Ljava/io/Reader;)Lnet/minecraft/client/renderer/block/model/ModelBlock;"), require = 1)
    private ModelBlock stellar_core$serveFromDiskCache(final Reader reader, final Operation<ModelBlock> original,
                                                       @Local(argsOnly = true) final ResourceLocation location,
                                                       @Local final IResource resource) {
        final VanillaModelDiskCache cache = VanillaModelDiskCache.INSTANCE;
        if (stellarCore$isBuiltin(location) || resource == null) {
            return original.call(reader);
        }
        try {
            // Only the first model can block here; once the pipeline is done this
            // is just an isDone() check.
            if (!cache.isPrepared()) {
                cache.awaitPrepared(AWAIT_PREPARED_MILLIS);
            }
        } catch (Throwable ignored) {
            // The disk cache must never break the load pipeline.
        }
        // Keep path resolution, the real IResource and every deserialize wrapper
        // in the chain. A HEAD return bypassed CIT rewriting and file identification.
        return cache.loadModel(location, resource.getResourceLocation(), reader, next -> original.call(next));
    }

    @Inject(method = "loadModel", at = @At("RETURN"))
    private void stellar_core$captureSnapshot(final ResourceLocation location,
                                              final CallbackInfoReturnable<ModelBlock> cir) {
        final VanillaModelDiskCache cache = VanillaModelDiskCache.INSTANCE;
        if (stellarCore$isBuiltin(location)) {
            return;
        }
        if (cir.getReturnValue() == null) {
            return;
        }
        try {
            cache.captureFrom(location, resourceManager);
        } catch (Throwable ignored) {
        }
    }

    @Unique
    private static boolean stellarCore$isBuiltin(final ResourceLocation location) {
        return location.getPath().startsWith("builtin/");
    }
}
