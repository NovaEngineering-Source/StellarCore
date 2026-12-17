package github.kasuminova.stellarcore.client.model.vanillacache.integration.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.client.model.vanillacache.ModelCacheMixinIntegrationTest;
import github.kasuminova.stellarcore.client.model.vanillacache.integration.ModelCacheTarget;
import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.io.Reader;

/** Exercises a foreign path resolver and post-deserialize rewrite, like CIT. */
@Mixin(ModelCacheTarget.class)
public class ResourcePathMixin {
    @InlineHead
    @Inject(method = "loadModel", at = @At("HEAD"), require = 1)
    private void observe(ResourceLocation location, CallbackInfoReturnable<ModelBlock> callback) {
        ModelCacheMixinIntegrationTest.observations++;
    }

    @WrapOperation(method = "loadModel", at = @At(value = "INVOKE", target =
            "Lgithub/kasuminova/stellarcore/client/model/vanillacache/integration/ModelCacheTarget;getModelLocation(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/util/ResourceLocation;"), require = 1)
    private ResourceLocation path(ModelCacheTarget target, ResourceLocation location, Operation<ResourceLocation> original) {
        return location.getPath().equals("cit") ? ModelCacheMixinIntegrationTest.resolved : original.call(target, location);
    }
    @WrapOperation(method = "loadModel", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/block/model/ModelBlock;deserialize(Ljava/io/Reader;)Lnet/minecraft/client/renderer/block/model/ModelBlock;"), require = 1)
    private ModelBlock rewrite(Reader reader, Operation<ModelBlock> original, @Local IResource resource) {
        ModelBlock result = original.call(reader);
        ModelCacheMixinIntegrationTest.rewrites++;
        ModelCacheMixinIntegrationTest.identified = resource.getResourceLocation();
        ModelCacheMixinIntegrationTest.parsedTexture = result.textures.get("layer0");
        result.textures.put("layer0", "test:rewritten");
        return result;
    }
}
