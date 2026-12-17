package github.kasuminova.stellarcore.mixin.minecraft.stitcher;

import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.client.texture.StitcherCache;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.renderer.texture.ITextureMapPopulator;
import net.minecraft.client.renderer.texture.TextureMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureMap.class)
public class MixinTextureMap {
    @InlineHead
    @Inject(method = "loadSprites", at = @At("HEAD"))
    private void injectLoadSpritesResetTracker(final IResourceManager resourceManager,
                                               final ITextureMapPopulator iconCreatorIn, final CallbackInfo ci) {
        stellar_core$prepareCache();
        // Cached names cannot establish current registrations or select custom loaders.
        // The current populator alone establishes the sprite set, including removals.
    }

    @Inject(method = "loadTextureAtlas", at = @At("HEAD"))
    private void injectLoadTextureAtlasPrepare(final IResourceManager resourceManager, final CallbackInfo ci) {
        // Also cover mods which invoke loadTextureAtlas without loadSprites.
        stellar_core$prepareCache();
    }

    @Unique
    private void stellar_core$prepareCache() {
        final TextureMap self = (TextureMap) (Object) this;
        final StitcherCache cache = StitcherCache.getCacheFor(self);
        if (cache != null) cache.prepare();
        StitcherCache.setActiveMap(cache == null ? null : self);
    }
}
