package github.kasuminova.stellarcore.mixin.minecraft.hudcaching;

import github.kasuminova.stellarcore.asm.InlineHead;
import github.kasuminova.stellarcore.client.hudcaching.HUDCaching;
import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Framebuffer.class)
public class FramebufferMixin_HUDCaching {

    @InlineHead
    @Inject(method = "bindFramebuffer", at = @At("HEAD"), cancellable = true)
    private void patcher$bindHUDCachingBuffer(boolean viewport, CallbackInfo ci) {
        final Framebuffer framebuffer = (Framebuffer) (Object) this;
        if (HUDCaching.renderingCacheOverride && framebuffer == Minecraft.getMinecraft().getFramebuffer()) {
            HUDCaching.framebuffer.bindFramebuffer(viewport);
            ci.cancel();
        }
    }
}
