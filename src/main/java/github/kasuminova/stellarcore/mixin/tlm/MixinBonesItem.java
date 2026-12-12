package github.kasuminova.stellarcore.mixin.tlm;

import com.github.tartaricacid.touhoulittlemaid.client.model.pojo.BonesItem;
import com.github.tartaricacid.touhoulittlemaid.client.model.pojo.CubesItem;
import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.client.pool.TLMCubesItemPool;
import github.kasuminova.stellarcore.common.config.StellarCoreConfig;
import github.kasuminova.stellarcore.mixin.util.CanonicalizationCubesItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = BonesItem.class, remap = false)
public class MixinBonesItem {

    @Shadow
    private List<Float> pivot;

    @Shadow
    private List<Float> rotation;

    @Shadow
    private List<CubesItem> cubes;

    @Unique
    private boolean stellar_core$canonicalized = false;

    @InlineHead
    @Inject(method = "getCubes", at = @At("HEAD"))
    private void injectGetCubes(final CallbackInfoReturnable<List<CubesItem>> cir) {
        stellar_core$canonicalize();
    }

    @InlineHead
    @Inject(method = "getPivot", at = @At("HEAD"))
    private void injectGetPivot(final CallbackInfoReturnable<List<Float>> cir) {
        stellar_core$canonicalize();
    }

    @InlineHead
    @Inject(method = "getRotation", at = @At("HEAD"))
    private void injectGetRotation(final CallbackInfoReturnable<List<Float>> cir) {
        stellar_core$canonicalize();
    }

    @Unique
    private void stellar_core$canonicalize() {
        if (!StellarCoreConfig.PERFORMANCE.tlm.modelDataCanonicalization) {
            return;
        }
        if (!stellar_core$canonicalized) {
            TLMCubesItemPool.INSTANCE.canonicalizeAsync(pivot, canonicalizedPivot -> pivot = canonicalizedPivot);
            TLMCubesItemPool.INSTANCE.canonicalizeAsync(rotation, canonicalizedRotation -> rotation = canonicalizedRotation);
            if (cubes != null) { // 我草，真有 null
                for (final CubesItem cube : cubes) {
                    ((CanonicalizationCubesItem) cube).stellar_core$canonicalize();
                }
            }
            stellar_core$canonicalized = true;
        }
    }

}
