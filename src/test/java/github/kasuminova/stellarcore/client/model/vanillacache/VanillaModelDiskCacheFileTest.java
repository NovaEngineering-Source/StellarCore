package github.kasuminova.stellarcore.client.model.vanillacache;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class VanillaModelDiskCacheFileTest {
    @Test void resolvedIdentityAndRawPayloadRoundTripAndEnvironmentMismatchRejects() throws Exception {
        ResourceLocation model = new ResourceLocation("test:logical"), resource = new ResourceLocation("test:optifine/cit/actual.json");
        byte[] json = "{\"textures\":{}}".getBytes(StandardCharsets.UTF_8), animation = "{}".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        VanillaModelDiskCacheFile.write(new DataOutputStream(bytes), 42,
                Collections.singletonMap(model, new VanillaModelSnapshot(model, json, animation, resource)));
        VanillaModelSnapshot read = VanillaModelDiskCacheFile.read(input(bytes), 42).entries.get(model);
        assertEquals(resource, read.resolvedResource);
        assertArrayEquals(json, read.modelJson); assertArrayEquals(animation, read.armatureJson);
        assertNull(VanillaModelDiskCacheFile.read(input(bytes), 43));
    }

    @Test void oldV3WithoutResolvedIdentityIsRejectedBeforeItsEntriesAreTrusted() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(VanillaModelDiskCacheFile.MAGIC); out.writeInt(3); out.writeLong(42); out.writeInt(100);
        assertNull(VanillaModelDiskCacheFile.read(input(bytes), 42));
    }

    @Test void truncatedV4IsRejectedRatherThanPartiallyLoaded() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(VanillaModelDiskCacheFile.MAGIC); out.writeInt(VanillaModelDiskCacheFile.VERSION);
        out.writeLong(42); out.writeInt(1); out.writeUTF("test:model"); out.writeBoolean(true);
        assertThrows(IOException.class, () -> VanillaModelDiskCacheFile.read(input(bytes), 42));
    }
    private static DataInputStream input(ByteArrayOutputStream bytes) { return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())); }
}
