package github.kasuminova.stellarcore.asm.integration;

import com.google.common.collect.HashMultimap;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.IRegistry;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.fml.common.ProgressManager.ProgressBar;
import java.util.*;

public class BakeLoopTarget {
    public static IModel model;
    public int progressTotal, vanillaIterations;
    public Map<IModel, IBakedModel> published;
    public IRegistry<ModelResourceLocation, IBakedModel> setupModelRegistry() {
        Set<ResourceLocation> textures = Collections.singleton(new ResourceLocation("test:texture"));
        IBakedModel missingBaked = null;
        Map<IModel, IBakedModel> bakedModels = new HashMap<>();
        HashMultimap<IModel, ModelResourceLocation> models = HashMultimap.create();
        models.put(model, new ModelResourceLocation("test:model"));
        ProgressBar bakeBar = barFor(models.keySet().size());
        for (IModel entry : models.keySet()) { vanillaIterations++; bakedModels.put(entry, missingBaked); }
        net.minecraftforge.fml.common.ProgressManager.pop(bakeBar);
        published = bakedModels;
        return null;
    }
    private ProgressBar barFor(int count) { progressTotal = count; return null; }
}
