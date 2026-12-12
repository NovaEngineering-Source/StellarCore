package github.kasuminova.stellarcore.mixin.ucw;

import github.kasuminova.stellarcore.asm.InlineHead;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.asie.ucw.UCWFakeResourcePack;

import java.io.FileNotFoundException;
import java.io.InputStream;

/**
 * 糟糕的对所有png均返回true
 */
@Mixin(UCWFakeResourcePack.class)
public abstract class MixinUCWFakeResourcePack implements IResourcePack {

    @InlineHead
    @Inject(method = "resourceExists", at = @At("HEAD"), cancellable = true)
    private void stellar_core$restrictResourceExists(final ResourceLocation location, final CallbackInfoReturnable<Boolean> cir) {
        if (location != null && !this.getResourceDomains().contains(location.getNamespace())) {
            cir.setReturnValue(Boolean.FALSE);
        }
    }

    @InlineHead
    @Inject(method = "getInputStream", at = @At("HEAD"))
    private void stellar_core$restrictGetInputStream(final ResourceLocation location, final CallbackInfoReturnable<InputStream> cir) throws FileNotFoundException {
        if (location != null && !this.getResourceDomains().contains(location.getNamespace())) {
            throw new FileNotFoundException(location.toString());
        }
    }

}
