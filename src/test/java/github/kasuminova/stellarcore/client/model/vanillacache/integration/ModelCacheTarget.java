package github.kasuminova.stellarcore.client.model.vanillacache.integration;

import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The vanilla loading skeleton, with real resources, JSON parsers and close paths. */
public class ModelCacheTarget {
    protected final IResourceManager resourceManager;
    public ModelCacheTarget(IResourceManager manager) { resourceManager = manager; }
    public IResourceManager manager() { return resourceManager; }
    public ResourceLocation getModelLocation(ResourceLocation location) {
        return new ResourceLocation(location.getNamespace(), "models/" + location.getPath() + ".json");
    }
    public ModelBlock loadModel(ResourceLocation location) throws IOException {
        IResource resource = null;
        Reader reader = null;
        try {
            resource = resourceManager.getResource(getModelLocation(location));
            reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8);
            ModelBlock result = ModelBlock.deserialize(reader);
            result.name = location.toString();
            return result;
        } finally {
            if (reader != null) reader.close();
            if (resource != null) resource.close();
        }
    }
    public ModelBlockDefinition loadMultipartMBD(ResourceLocation location, ResourceLocation file) throws IOException {
        List<ModelBlockDefinition> definitions = new ArrayList<>();
        for (IResource resource : resourceManager.getAllResources(file))
            definitions.add(loadModelBlockDefinition(location, resource));
        return new ModelBlockDefinition(definitions);
    }
    private ModelBlockDefinition loadModelBlockDefinition(ResourceLocation location, IResource resource) throws IOException {
        try (InputStream stream = resource.getInputStream()) {
            return ModelBlockDefinition.parseFromReader(new InputStreamReader(stream, StandardCharsets.UTF_8), location);
        }
    }
}
