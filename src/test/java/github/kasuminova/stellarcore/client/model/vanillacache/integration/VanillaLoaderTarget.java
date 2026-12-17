package github.kasuminova.stellarcore.client.model.vanillacache.integration;

import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.animation.ModelBlockAnimation;

public class VanillaLoaderTarget {
    private final ModelCacheTarget target;
    public ModelBlock result;
    public VanillaLoaderTarget(ModelCacheTarget target) { this.target = target; }
    public IModel loadModel(ResourceLocation location) throws Exception {
        ModelBlockAnimation.loadVanillaAnimation(target.manager(),
                new ResourceLocation(location.getNamespace(), "armatures/" + location.getPath() + ".json"));
        result = target.loadModel(location);
        return null;
    }
}
