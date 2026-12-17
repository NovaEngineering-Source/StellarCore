package github.kasuminova.stellarcore.mixin.minecraft.forge.parallelmodelloader;

import com.google.common.base.Joiner;
import com.google.common.collect.HashMultimap;
import com.llamalad7.mixinextras.sugar.Local;
import github.kasuminova.stellarcore.client.integration.railcraft.RCModelBaker;
import github.kasuminova.stellarcore.client.model.AsyncUnsafeModels;
import github.kasuminova.stellarcore.client.model.ModelMapTransfer;
import github.kasuminova.stellarcore.common.config.StellarCoreConfig;
import github.kasuminova.stellarcore.common.util.StellarLog;
import github.kasuminova.stellarcore.mixin.minecraft.forge.AccessorModelLoaderRegistry;
import github.kasuminova.stellarcore.mixin.util.ConcurrentResourceInjector;
import github.kasuminova.stellarcore.mixin.util.DefaultTextureGetter;
import github.kasuminova.stellarcore.mixin.util.StellarCoreModelBakery;
import github.kasuminova.stellarcore.mixin.util.StellarCoreProgressBar;
import github.kasuminova.stellarcore.mixin.util.StellarCoreStateMapper;
import github.kasuminova.stellarcore.shaded.org.jctools.maps.NonBlockingHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockModelShapes;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelBakery;
import net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.BlockStateMapper;
import net.minecraft.client.renderer.block.statemap.IStateMapper;
import net.minecraft.client.renderer.block.statemap.StateMapperBase;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.IRegistry;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.fml.common.FMLLog;
import net.minecraftforge.fml.common.ProgressManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

@SuppressWarnings("MethodMayBeStatic")
@Mixin(ModelLoader.class)
public abstract class MixinModelLoader extends ModelBakery implements StellarCoreModelBakery {

    @Final
    @Mutable
    @Shadow(remap = false)
    private Map<ModelResourceLocation, IModel> stateModels;

    @Final
    @Mutable
    @Shadow(remap = false)
    private Map<ModelResourceLocation, ModelBlockDefinition> multipartDefinitions;

    @Final
    @Mutable
    @Shadow(remap = false)
    private Map<ModelBlockDefinition, IModel> multipartModels;

    @Final
    @Mutable
    @Shadow(remap = false)
    private Map<ResourceLocation, Exception> loadingExceptions;

    @Unique
    private boolean stellar_core$concurrent = true;

    @SuppressWarnings("DataFlowIssue")
    public MixinModelLoader() {
        super(null, null, null);
    }

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void injectInit(final IResourceManager manager, final TextureMap map, final BlockModelShapes shapes, final CallbackInfo ci) {
        stateModels = new NonBlockingHashMap<>();
        multipartDefinitions = new NonBlockingHashMap<>();
        multipartModels = new NonBlockingHashMap<>();
        loadingExceptions = new NonBlockingHashMap<>();
    }

    @Inject(method = "onPostBakeEvent", at = @At("RETURN"), remap = false, require = 1)
    private void stellar_core$releaseLoadingState(final IRegistry<ModelResourceLocation, IBakedModel> registry,
                                                  final CallbackInfo ci) {
        // ModelBakeEvent (including CTM's joined workers) and Forge's missing-model
        // diagnostics have finished. The registry now owns all runtime baked models.
        // Replace rather than clear fastutil tables so their peak capacity is released.
        stateModels = new Object2ObjectOpenHashMap<>(0);
        loadingExceptions = new Object2ObjectOpenHashMap<>(0);
        stellar_core$releaseLoadingScratch();
        // multipartDefinitions/multipartModels and missingModel are also used by
        // late VariantLoader/VanillaLoader requests; keep their existing identities.
    }

    @Shadow(remap = false)
    protected abstract IModel getMissingModel();

    @Unique
    private static <K, V> Map<K, V> stellar_core$copyToDefault(final Map<K, V> source) {
        final Object2ObjectOpenHashMap<K, V> copy = new Object2ObjectOpenHashMap<>(source.size());
        ModelMapTransfer.copy(source, copy);
        return copy;
    }

    @Unique
    private static String stellar_core$bakeMessage(final Set<ModelResourceLocation> locations,
                                                   final AtomicLong nextMessageNanos,
                                                   final AtomicReference<String> lastMessage) {
        if (StellarCoreConfig.FEATURES.vanilla.hideModelLoadingProgress) {
            return "";
        }
        final long now = System.nanoTime();
        if (now < nextMessageNanos.get()) {
            return lastMessage.get();
        }
        nextMessageNanos.set(now + 50_000_000L);
        final String message = "[" + Joiner.on(", ").join(locations) + "]";
        lastMessage.set(message);
        return message;
    }

    @Unique
    private static IBakedModel stellar_core$bakeModel(final IModel model, final DefaultTextureGetter textureGetter) {
        if (AsyncUnsafeModels.contains(model)) {
            synchronized (AsyncUnsafeModels.bakeLock()) {
                return model.bake(model.getDefaultState(), DefaultVertexFormats.ITEM, textureGetter);
            }
        }
        return model.bake(model.getDefaultState(), DefaultVertexFormats.ITEM, textureGetter);
    }

    @Redirect(method = "loadBlocks", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
    private Iterator<Object> stellar_core$injectLoadBlocks(
        List<Block> blocks,
        @Local(name = "blockBar") ProgressManager.ProgressBar blockBar,
        @Local(name = "mapper") BlockStateMapper mapper) {
        long startTime = System.currentTimeMillis();
        stellar_core$toConcurrent();
        stellar_core$forEachStateMapper(mapper, StellarCoreStateMapper::stellar_core$ensureConcurrent);

        final StellarCoreProgressBar progressBar = (StellarCoreProgressBar) blockBar;
        final ReentrantLock barLock = new ReentrantLock();
        final AtomicInteger deferredSteps = new AtomicInteger();
        blocks.parallelStream().forEach(block -> {
            if (barLock.tryLock()) {
                try {
                    progressBar.stellar_core$stepBatch(deferredSteps.getAndSet(0) + 1,
                        StellarCoreConfig.FEATURES.vanilla.hideModelLoadingProgress
                            ? ""
                            : Objects.requireNonNull(block.getRegistryName()).toString());
                } finally {
                    barLock.unlock();
                }
            } else {
                deferredSteps.incrementAndGet();
            }

            IStateMapper stateMapper = ((AccessorBlockStateMapper) mapper).stellar_core$getBlockStateMap().get(block);
            if (stateMapper != null && !(stateMapper instanceof StateMapperBase)) {
                synchronized (stateMapper) {
                    for (ResourceLocation location : mapper.getBlockstateLocations(block)) {
                        loadBlock(mapper, block, location);
                    }
                }
                return;
            }

            for (ResourceLocation location : mapper.getBlockstateLocations(block)) {
                loadBlock(mapper, block, location);
            }
        });
        progressBar.stellar_core$stepBatch(deferredSteps.getAndSet(0), blockBar.getMessage());

        // loadItemModels follows immediately and uses the same concurrent tables.
        // Convert once after both loading phases instead of copying them twice.
        StellarLog.LOG.info("[StellarCore-ParallelModelLoader] Loaded {} block models, took {}ms.", blocks.size(), System.currentTimeMillis() - startTime);
        return Collections.emptyIterator();
    }

    @Unique
    private static void stellar_core$forEachStateMapper(final BlockStateMapper mapper, final Consumer<StellarCoreStateMapper> action) {
        for (final IStateMapper stateMapper : ((AccessorBlockStateMapper) mapper).stellar_core$getBlockStateMap().values()) {
            if (stateMapper instanceof StellarCoreStateMapper) {
                action.accept((StellarCoreStateMapper) stateMapper);
            }
        }
    }

    @Unique
    private void stellar_core$toConcurrent() {
        if (!stellar_core$concurrent) {
            stateModels = new NonBlockingHashMap<>(stateModels);
            multipartDefinitions = new NonBlockingHashMap<>(multipartDefinitions);
            multipartModels = new NonBlockingHashMap<>(multipartModels);
            loadingExceptions = new NonBlockingHashMap<>(loadingExceptions);
            stellar_core$concurrent = true;
            stellar_core$setResourceInjectorsConcurrent(true);
        }
    }

    @Unique
    private void stellar_core$toDefault() {
        stateModels = stellar_core$copyToDefault(stateModels);
        multipartDefinitions = stellar_core$copyToDefault(multipartDefinitions);
        multipartModels = stellar_core$copyToDefault(multipartModels);
        loadingExceptions = stellar_core$copyToDefault(loadingExceptions);
        stellar_core$concurrent = false;
        stellar_core$setResourceInjectorsConcurrent(false);
    }

    @Unique
    private static void stellar_core$setResourceInjectorsConcurrent(final boolean concurrent) {
        final List<IResourcePack> resourcePacks = ((AccessorMinecraftDefaultResourcePacks) Minecraft.getMinecraft())
            .stellar_core$getDefaultResourcePacks();
        for (final IResourcePack resourcePack : resourcePacks) {
            if (resourcePack instanceof ConcurrentResourceInjector injector) {
                if (concurrent) {
                    injector.stellar_core$toConcurrent();
                } else {
                    injector.stellar_core$toDefault();
                }
            }
        }
    }

    // The redirect below skips only the serial loop. Bake at its distinct exit
    // anchor, while bakeBar is still open and before results enter bakedRegistry.
    // Sharing the redirected keySet node makes this callback sensitive to injector
    // ordering in Mixin forks. Both hooks are required so a missing one fails loudly.
    @Inject(method = "setupModelRegistry", require = 1,
        at = @At(value = "INVOKE", target = "Lnet/minecraftforge/fml/common/ProgressManager;pop(Lnet/minecraftforge/fml/common/ProgressManager$ProgressBar;)V", remap = false),
        locals = LocalCapture.CAPTURE_FAILHARD)
    private void stellar_core$injectSetupModelRegistry(
        final CallbackInfoReturnable<IRegistry<ModelResourceLocation, IBakedModel>> ci,
        final Set<ResourceLocation> textures,
        final IBakedModel missingBaked,
        final Map<IModel, IBakedModel> bakedModels,
        final HashMultimap<IModel, ModelResourceLocation> models,
        final ProgressManager.ProgressBar bakeBar) {
        long startTime = System.currentTimeMillis();

        final NonBlockingHashMap<IModel, IBakedModel> bakedModelsConcurrent = new NonBlockingHashMap<>();
        DefaultTextureGetter textureGetter = new DefaultTextureGetter();
        final StellarCoreProgressBar progressBar = (StellarCoreProgressBar) bakeBar;
        final ReentrantLock barLock = new ReentrantLock();
        final AtomicInteger deferredSteps = new AtomicInteger();
        final AtomicLong nextMessageNanos = new AtomicLong();
        final AtomicReference<String> lastMessage = new AtomicReference<>("");
        models.keySet().parallelStream().forEach((model) -> {
            Set<ModelResourceLocation> locations = models.get(model);
            if (barLock.tryLock()) {
                try {
                    progressBar.stellar_core$stepBatch(deferredSteps.getAndSet(0) + 1,
                        stellar_core$bakeMessage(locations, nextMessageNanos, lastMessage));
                } catch (Throwable t) {
                    StellarLog.LOG.error("[StellarCore-ParallelModelLoader] Failed to step the bake bar for {}:", model, t);
                } finally {
                    barLock.unlock();
                }
            } else {
                deferredSteps.incrementAndGet();
            }

            if (model == getMissingModel()) {
                bakedModelsConcurrent.put(model, missingBaked);
                return;
            }

            try {
                IBakedModel loaded = RCModelBaker.load(locations, model, textureGetter);
                if (loaded != null) {
                    bakedModelsConcurrent.put(model, loaded);
                    return;
                }
                bakedModelsConcurrent.put(model, stellar_core$bakeModel(model, textureGetter));
            } catch (Throwable e) {
                if (!StellarCoreConfig.FEATURES.vanilla.shutUpModelLoader || !(e instanceof Exception)) {
                    FMLLog.log.error("Exception baking model for location(s) {}:", "[" + Joiner.on(", ").join(locations) + "]", e);
                }
                bakedModelsConcurrent.put(model, missingBaked);
            }
        });
        progressBar.stellar_core$stepBatch(deferredSteps.getAndSet(0), bakeBar.getMessage());

        StellarLog.LOG.info("[StellarCore-ParallelModelLoader] Baked {} models, took {}ms.", bakedModelsConcurrent.size(), System.currentTimeMillis() - startTime);
        ModelMapTransfer.copy(bakedModelsConcurrent, bakedModels);
    }

    @Redirect(method = "setupModelRegistry", require = 1,
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/HashMultimap;keySet()Ljava/util/Set;", ordinal = 1, remap = false))
    private Set<IModel> stellar_core$skipBakedModelLoop(final HashMultimap<IModel, ModelResourceLocation> models) {
        return Collections.emptySet();
    }

    @Redirect(
        method = "loadItemModels",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/List;iterator()Ljava/util/Iterator;",
            ordinal = 0
        )
    )
    private Iterator<Object> stellar_core$injectLoadItemModels(
        final List<Item> items,
        @Local(name = "itemBar") final ProgressManager.ProgressBar itemBar) {
        stellar_core$toConcurrent();
        stellar_core$ensureReflectInitialized();

        final IModel missingModel = ModelLoaderRegistry.getMissingModel();

        long startTime = System.currentTimeMillis();

        final NonBlockingHashMap<ModelResourceLocation, String> failedVariants = new NonBlockingHashMap<>();

        final StellarCoreProgressBar progressBar = (StellarCoreProgressBar) itemBar;
        final ReentrantLock barLock = new ReentrantLock();
        final AtomicInteger deferredSteps = new AtomicInteger();
        items.parallelStream().forEach(item -> {
            if (barLock.tryLock()) {
                try {
                    progressBar.stellar_core$stepBatch(deferredSteps.getAndSet(0) + 1,
                        StellarCoreConfig.FEATURES.vanilla.hideModelLoadingProgress
                            ? ""
                            : Objects.requireNonNull(item.getRegistryName()).toString());
                } finally {
                    barLock.unlock();
                }
            } else {
                deferredSteps.incrementAndGet();
            }

            final List<String> variantNames = getVariantNames(item);
            for (int i = 0; i < variantNames.size(); i++) {
                final String s = variantNames.get(i);
                ResourceLocation file = getItemLocation(s);
                ModelResourceLocation memory = ModelLoader.getInventoryVariant(s);
                IModel model = missingModel;
                Exception exception = null;
                try {
                    model = ModelLoaderRegistry.getModel(memory);
                } catch (Exception blockstateException) {
                    try {
                        model = ModelLoaderRegistry.getModel(file);
                        AccessorModelLoaderRegistry.stellar_core$addAlias(memory, file);
                    } catch (Exception normalException) {
                        exception = stellar_core$createItemLoadingException(
                            "Could not load item model either from the normal location " + file + " or from the blockstate",
                            normalException,
                            blockstateException
                        );
                    }
                }
                if (exception != null) {
                    if (!StellarCoreConfig.FEATURES.vanilla.shutUpModelLoader) {
                        loadingExceptions.put(memory, exception);
                    }
                    model = AccessorModelLoaderRegistry.stellar_core$getMissingModel(memory, exception);
                    failedVariants.put(memory, s);
                }
                stateModels.put(memory, model);
            }
        });
        progressBar.stellar_core$stepBatch(deferredSteps.getAndSet(0), itemBar.getMessage());

        stellar_core$retryFailedItemModels(failedVariants);

        stellar_core$toDefault();
        StellarLog.LOG.info("[StellarCore-ParallelModelLoader] Loaded {} items models, took {}ms.", items.size(), System.currentTimeMillis() - startTime);
        return Collections.emptyIterator();
    }

    @Unique
    private void stellar_core$retryFailedItemModels(final NonBlockingHashMap<ModelResourceLocation, String> failedVariants) {
        if (failedVariants.isEmpty()) {
            return;
        }

        int recovered = 0;
        for (Map.Entry<ModelResourceLocation, String> entry : failedVariants.entrySet()) {
            final ModelResourceLocation memory = entry.getKey();
            final ResourceLocation file = getItemLocation(entry.getValue());

            this.stellar_core$invalidateBlockDefinition(memory);
            this.stellar_core$invalidateBlockDefinition(file);

            IModel model;
            try {
                model = ModelLoaderRegistry.getModel(memory);
            } catch (Exception blockstateException) {
                try {
                    model = ModelLoaderRegistry.getModel(file);
                    AccessorModelLoaderRegistry.stellar_core$addAlias(memory, file);
                } catch (Exception normalException) {
                    continue;
                }
            }

            loadingExceptions.remove(memory);
            stateModels.put(memory, model);
            recovered++;
        }

        if (recovered > 0) {
            StellarLog.LOG.warn(
                "[StellarCore-ParallelModelLoader] Recovered {} of {} failed item models on serial retry.",
                recovered, failedVariants.size()
            );
        }
    }

    @Unique
    private static MethodHandle stellar_core$ItemLoadingExceptionConstructor = null;

    @Unique
    private static volatile boolean stellar_core$reflectInitialized = false;

    @Unique
    private static ModelLoaderRegistry.LoaderException stellar_core$createItemLoadingException(final String message, final Exception normalException, final Exception blockstateException) {
        try {
            return (ModelLoaderRegistry.LoaderException) stellar_core$ItemLoadingExceptionConstructor.invoke(message, normalException, blockstateException);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Unique
    private static void stellar_core$ensureReflectInitialized() {
        if (stellar_core$reflectInitialized) {
            return;
        }
        synchronized (MixinModelLoader.class) {
            if (stellar_core$reflectInitialized) {
                return;
            }
            stellar_core$initializeReflect();
            stellar_core$reflectInitialized = true;
        }
    }

    @Unique
    private static void stellar_core$initializeReflect() {
        try {
            Class<?> ile = Class.forName("net.minecraftforge.client.model.ModelLoader$ItemLoadingException");
            stellar_core$ItemLoadingExceptionConstructor = MethodHandles.lookup().findConstructor(ile, MethodType.methodType(void.class, String.class, Exception.class, Exception.class));
        } catch (Throwable e) {
            throw new RuntimeException("[StellarCore-ParallelModelLoader] Caught a fatal exception, please report to mod author!", e);
        }
    }

}
