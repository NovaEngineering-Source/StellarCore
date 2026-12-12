package github.kasuminova.stellarcore.asm.integration.mixin;

import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.asm.integration.HeadTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HeadTarget.class, remap = false)
public class HeadMixin {
    @Shadow public static boolean enabled;
    @Shadow public static int effects;

    @InlineHead
    @Inject(method = "value", at = @At("HEAD"), cancellable = true)
    private void cached(final long amount, final double factor, final CallbackInfoReturnable<String> ci) {
        if (!enabled) return;
        ci.setReturnValue("cached");
        effects += (int) (amount * factor);
    }

    @InlineHead
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void guard(final boolean cancel, final CallbackInfo ci) {
        if (enabled && cancel) {
            ci.cancel();
            effects++;
        }
    }

    @InlineHead
    @Inject(method = "tick", at = @At("HEAD"))
    private void observe(final boolean cancel, final CallbackInfo ci) {
        effects += 2;
    }
}
