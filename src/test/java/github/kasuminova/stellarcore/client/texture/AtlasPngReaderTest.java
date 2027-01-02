package github.kasuminova.stellarcore.client.texture;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.PngSizeInfo;
import net.minecraft.client.resources.SimpleResource;
import net.minecraft.client.resources.data.AnimationMetadataSection;
import net.minecraft.client.resources.data.AnimationMetadataSectionSerializer;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtlasPngReaderTest {
    @Test
    void matchesGenericReaderForSmallPaletteAnimatedInterlacedAndLargeRgba() throws IOException {
        final byte[] channel = {0, 32, (byte) 185, (byte) 255};
        final byte[] alpha = {0, (byte) 128, (byte) 255, (byte) 255};
        final IndexColorModel palette = new IndexColorModel(2, 4, channel, channel, channel, alpha);
        final BufferedImage indexed = new BufferedImage(16, 32, BufferedImage.TYPE_BYTE_INDEXED, palette);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 16; x++) indexed.getRaster().setSample(x, y, 0, (x + y) % 4);
        }
        verify(indexed, true, true);
        final BufferedImage argb = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        final Random colors = new Random(77);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) argb.setRGB(x, y, colors.nextInt());
        }
        verify(argb, false, false);
    }

    private static void verify(final BufferedImage source, final boolean animation, final boolean small) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        final ImageWriter writer = ImageIO.getImageWritersByFormatName("PNG").next();
        try (ImageOutputStream target = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(target);
            final ImageWriteParam params = writer.getDefaultWriteParam();
            if (animation) params.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            writer.write(null, new IIOImage(source, null, null), params);
        } finally {
            writer.dispose();
        }
        final byte[] encoded = bytes.toByteArray();
        assertEquals(small, encoded.length < 2048);
        final BufferedImage expected = ImageIO.read(new ByteArrayInputStream(encoded));
        final TextureAtlasSprite sprite = new TextureAtlasSprite("test") {};
        final TestResource resource = new TestResource(encoded, animation);
        final AtlasPngReader reader = AtlasPngReader.forAtlas();
        assertNotNull(reader);
        final BufferedImage actual = reader.read(resource, sprite);
        final int width = expected.getWidth(), height = expected.getHeight();
        assertArrayEquals(expected.getRGB(0, 0, width, height, null, 0, width),
            actual.getRGB(0, 0, width, height, null, 0, width));
        assertEquals(width, sprite.getIconWidth());
        assertEquals(animation ? width : height, sprite.getIconHeight());
        assertEquals(1, resource.opens);
        assertTrue(resource.closed);
        assertEquals(animation, resource.getMetadata("animation") != null);
    }

    @Test
    void closesInputAndRejectsBrokenHeader() {
        final TestResource resource = new TestResource(new byte[20], false);
        final AtlasPngReader reader = AtlasPngReader.forAtlas();
        assertNotNull(reader);
        assertThrows(IOException.class, () -> reader.read(resource, new TextureAtlasSprite("invalid") {}));
        assertTrue(resource.closed);
    }

    @Test
    void nestedReadsTruncationAndPrefixBoundaryDoNotLeakBytesOrReaderState() throws IOException {
        final AtlasPngReader reader = AtlasPngReader.forAtlas();
        assertNotNull(reader);
        final byte[] red = solid(16, 0xffff0011);
        final byte[] blue = solid(32, 0xff1122ff);
        final TextureAtlasSprite nested = new TextureAtlasSprite("nested") {
            @Override public void loadSprite(PngSizeInfo info, boolean animation) throws IOException {
                super.loadSprite(info, animation);
                final BufferedImage inner = reader.read(new TestResource(blue, false), new TextureAtlasSprite("inner") {});
                assertEquals(0xff1122ff, inner.getRGB(31, 31));
            }
        };
        for (int size : new int[]{8191, 8192, 8193, red.length}) {
            final TestResource resource = new TestResource(Arrays.copyOf(red, size), false);
            assertEquals(0xffff0011, reader.read(resource, nested).getRGB(15, 15));
            assertEquals(1, resource.opens);
            assertTrue(resource.closed);
        }
        final TestResource truncated = new TestResource(Arrays.copyOf(blue, 34), false);
        assertThrows(IOException.class, () -> reader.read(truncated, new TextureAtlasSprite("broken") {}));
        assertTrue(truncated.closed);
        assertEquals(0xffff0011, reader.read(new TestResource(red, false), nested).getRGB(0, 0));
    }

    private static byte[] solid(final int size, final int color) throws IOException {
        final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) image.setRGB(x, y, color);
        }
        final ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", encoded);
        return encoded.toByteArray();
    }

    private static final class TestResource extends SimpleResource {
        final byte[] encoded;
        int opens;
        boolean closed;

        TestResource(final byte[] encoded, final boolean animation) {
            super("test", new ResourceLocation("test", "sprite.png"), null, animation
                ? new ByteArrayInputStream("{\"animation\":{\"frametime\":2}}".getBytes(StandardCharsets.UTF_8)) : null, metadata());
            this.encoded = encoded;
        }

        private static MetadataSerializer metadata() {
            final MetadataSerializer serializer = new MetadataSerializer();
            serializer.registerMetadataSectionType(new AnimationMetadataSectionSerializer(), AnimationMetadataSection.class);
            return serializer;
        }

        @Override
        public InputStream getInputStream() {
            opens++;
            return new ByteArrayInputStream(encoded) {
                @Override public void close() { closed = true; }
            };
        }
    }
}
