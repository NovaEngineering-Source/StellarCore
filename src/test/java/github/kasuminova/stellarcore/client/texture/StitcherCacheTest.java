package github.kasuminova.stellarcore.client.texture;

import github.kasuminova.stellarcore.mixin.util.AccessorStitcherHolder;
import github.kasuminova.stellarcore.mixin.util.AccessorStitcherSlot;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class StitcherCacheTest {
    @TempDir Path directory;

    private static StitcherCacheFile.HolderEntry holder(String name, int width, int height, boolean rotated) {
        return new StitcherCacheFile.HolderEntry(name, width, height, 1, rotated, false);
    }
    private static StitcherCacheFile layout(String name) {
        return StitcherCacheFile.of(Collections.singletonList(holder(name, 16, 16, false)),
                Collections.singletonList(new StitcherCacheFile.SlotEntry(0, 0, 16, 16, 0, Collections.emptyList())), 32, 32);
    }
    private File file(String name) { return directory.resolve(name + ".dat").toFile(); }
    private static Field field(String name) throws Exception {
        Field field = StitcherCache.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
    private static void waitForWrite(StitcherCache cache) throws Exception {
        ((CompletableFuture<?>) field("writeTask").get(cache)).get(10, java.util.concurrent.TimeUnit.SECONDS);
    }
    private static void write(File file, StitcherCacheFile data) throws Exception {
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(file)))) {
            out.writeInt(StitcherCacheFile.MAGIC);
            data.writeTo(out);
        }
    }
    @Test void compactNamesAndInitialReadSurvivePrepare() throws Exception {
        File file = file("vanilla");
        write(file, layout("test:a"));
        StitcherCache cache = new StitcherCache("vanilla", new net.minecraft.client.renderer.texture.TextureMap("test"), file);
        cache.prepare();
        assertEquals(Collections.singleton("test:a"), cache.getCachedSpriteNamesFromFile());
        cache.prepare();
        assertEquals(Collections.singleton("test:a"), cache.getCachedSpriteNamesFromFile());
    }
    @Test void legacyNamesRemainReadableAndLayoutMigratesSafely() throws Exception {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList holders = new NBTTagList();
        NBTTagCompound holder = new NBTTagCompound();
        holder.setString("sprite", "test:legacy");
        holders.appendTag(holder);
        root.setTag("holders", holders);
        root.setInteger("width", 32);
        root.setInteger("height", 32);
        File file = file("legacy");
        try (OutputStream out = new FileOutputStream(file)) {
            net.minecraft.nbt.CompressedStreamTools.writeCompressed(root, out);
        }
        // A plain test JVM has no Forge launcher to set the MCP/SRG reflection mode.
        Field deobfuscated = net.minecraftforge.fml.relauncher.CoreModManager.class.getDeclaredField("deobfuscatedEnvironment");
        deobfuscated.setAccessible(true);
        boolean previous = deobfuscated.getBoolean(null);
        deobfuscated.setBoolean(null, true);
        try {
            StitcherCache cache = new StitcherCache("legacy", new net.minecraft.client.renderer.texture.TextureMap("test"), file);
            assertEquals(Collections.singleton("test:legacy"), cache.getCachedSpriteNamesFromFile());
            assertNull(StitcherCacheFile.fromNBT(root).match(Collections.singletonList(holder("test:legacy", 16, 16, false)), 64, 64));
        } finally {
            deobfuscated.setBoolean(null, previous);
        }
    }
    @Test void holderChangesAndAtlasLimitsInvalidateButAdditionsAreReturned() {
        StitcherCacheFile data = layout("test:a");
        List<StitcherCacheFile.HolderEntry> same = Collections.singletonList(holder("test:a", 16, 16, false));
        assertEquals(Collections.emptyList(), data.match(same, 32, 32));
        assertEquals(Collections.singletonList("test:b"), data.match(Arrays.asList(same.get(0), holder("test:b", 16, 16, false)), 32, 32));
        assertNull(data.match(Collections.emptyList(), 32, 32));
        assertNull(data.match(Collections.singletonList(holder("test:a", 32, 16, false)), 32, 32));
        assertNull(data.match(Collections.singletonList(holder("test:a", 16, 32, false)), 32, 32));
        assertEquals(Collections.emptyList(), data.match(Collections.singletonList(holder("test:a", 16, 16, true)), 32, 32));
        assertNull(data.match(Collections.singletonList(new StitcherCacheFile.HolderEntry("test:a", 16, 16, .5F, false, false)), 32, 32));
        assertNull(data.match(same, 16, 32));
        assertNull(data.match(same, 32, 16));
    }
    @Test void snapshotSurvivesBlockedPreviousSaveAndAtlasCachesStaySeparate() throws Exception {
        StitcherCache vanilla = new StitcherCache("vanilla", new net.minecraft.client.renderer.texture.TextureMap("test"), file("vanilla"));
        StitcherCache hei = new StitcherCache("jei", new net.minecraft.client.renderer.texture.TextureMap("test"), file("jei"));
        vanilla.prepare(); hei.prepare();
        vanilla.getCachedSpriteNamesFromFile(); hei.getCachedSpriteNamesFromFile();
        CompletableFuture<Void> gate = new CompletableFuture<>();
        field("writeTask").set(vanilla, gate);
        FakeHolder a = new FakeHolder("test:a");
        FakeSlot slotA = new FakeSlot(a);
        vanilla.store(Collections.singleton(a), Collections.singletonList(slotA), 32, 32);
        a.rotate(); slotA.value = null; // mutating live objects cannot affect the queued snapshot
        vanilla.prepare();
        assertEquals(Collections.singleton("test:a"), vanilla.getCachedSpriteNamesFromFile());
        StitcherCacheFile frozen = (StitcherCacheFile) field("data").get(vanilla);
        assertFalse(frozen.holders().get(0).rotated());
        assertEquals(0, frozen.slots().get(0).holder());
        FakeHolder b = new FakeHolder("test:b");
        vanilla.store(Collections.singleton(b), Collections.singletonList(new FakeSlot(b)), 32, 32);
        vanilla.prepare();
        assertEquals(Collections.singleton("test:b"), vanilla.getCachedSpriteNamesFromFile());
        assertTrue(hei.getCachedSpriteNamesFromFile().isEmpty());
        FakeHolder icon = new FakeHolder("hei:icon");
        hei.store(Collections.singleton(icon), Collections.singletonList(new FakeSlot(icon)), 32, 32);
        waitForWrite(hei); // HEI is not held up by vanilla's blocked disk queue.
        hei.prepare();
        assertEquals(Collections.singleton("hei:icon"), hei.getCachedSpriteNamesFromFile());
        assertEquals(Collections.singleton("test:b"), vanilla.getCachedSpriteNamesFromFile());
        assertFalse(((CompletableFuture<?>) field("writeTask").get(vanilla)).isDone());
        gate.complete(null);
        waitForWrite(vanilla);
        assertEquals(Collections.singleton("test:b"), vanilla.getCachedSpriteNamesFromFile());
        StitcherCache reread = new StitcherCache("vanilla", new net.minecraft.client.renderer.texture.TextureMap("test"), file("vanilla"));
        assertEquals(Collections.singleton("test:b"), reread.getCachedSpriteNamesFromFile());
    }
    @Test void missingCorruptAndParseFailuresFallBackAndCanSaveAgain() throws Exception {
        File file = file("broken");
        StitcherCache cache = new StitcherCache("broken", new net.minecraft.client.renderer.texture.TextureMap("test"), file);
        assertTrue(cache.getCachedSpriteNamesFromFile().isEmpty());
        assertEquals(StitcherCache.State.UNAVAILABLE, cache.getCacheState());
        try (FileOutputStream out = new FileOutputStream(file)) { out.write(1); }
        cache.prepare();
        assertTrue(cache.getCachedSpriteNamesFromFile().isEmpty());
        assertEquals(StitcherCache.State.UNAVAILABLE, cache.getCacheState());
        write(file, layout("test:a"));
        cache.prepare();
        cache.parseTag(new Stitcher(32, 32, 0, 0), Collections.emptySet());
        assertEquals(StitcherCache.State.UNAVAILABLE, cache.getCacheState());
        cache.clear();
        FakeHolder a = new FakeHolder("test:a");
        cache.store(Collections.singleton(a), Collections.singletonList(new FakeSlot(a)), 32, 32);
        cache.prepare();
        assertEquals(Collections.singleton("test:a"), cache.getCachedSpriteNamesFromFile());
        waitForWrite(cache);
    }
    @Test void immutableTreesAndMalformedLayouts() {
        List<StitcherCacheFile.HolderEntry> holders = new ArrayList<>();
        holders.add(holder("test:a", 16, 16, false));
        List<StitcherCacheFile.SlotEntry> slots = new ArrayList<>();
        slots.add(new StitcherCacheFile.SlotEntry(30, 0, 16, 16, 0, Collections.emptyList()));
        StitcherCacheFile data = StitcherCacheFile.of(holders, slots, 32, 32);
        holders.clear(); slots.clear();
        assertEquals(1, data.holders().size());
        assertNull(data.match(data.holders(), 32, 32));
        assertThrows(UnsupportedOperationException.class, () -> data.slots().clear());
    }
    @Test void saveFailureKeepsNextGenerationUsable() throws Exception {
        File target = file("directory-instead-of-file");
        StitcherCache cache = new StitcherCache("failure", new net.minecraft.client.renderer.texture.TextureMap("test"), target);
        cache.getCachedSpriteNamesFromFile();
        assertTrue(target.mkdir());
        // Nonempty directory cannot be replaced by the completed temporary file.
        java.nio.file.Files.write(target.toPath().resolve("child"), new byte[]{1});
        FakeHolder a = new FakeHolder("test:a");
        cache.store(Collections.singleton(a), Collections.singletonList(new FakeSlot(a)), 32, 32);
        waitForWrite(cache);
        cache.prepare();
        assertEquals(Collections.singleton("test:a"), cache.getCachedSpriteNamesFromFile());
        java.nio.file.Files.delete(target.toPath().resolve("child"));
        java.nio.file.Files.delete(target.toPath());
        FakeHolder b = new FakeHolder("test:b");
        cache.store(Collections.singleton(b), Collections.singletonList(new FakeSlot(b)), 32, 32);
        waitForWrite(cache);
        StitcherCache reread = new StitcherCache("failure", new net.minecraft.client.renderer.texture.TextureMap("test"), target);
        assertEquals(Collections.singleton("test:b"), reread.getCachedSpriteNamesFromFile());
    }

    private static class FakeHolder extends Stitcher.Holder implements AccessorStitcherHolder {
        FakeHolder(String name) { super(sprite(name), 0); }
        private static TextureAtlasSprite sprite(String name) {
            TextureAtlasSprite sprite = new TextureAtlasSprite(name) {};
            sprite.setIconWidth(16); sprite.setIconHeight(16);
            return sprite;
        }
        public int realWidth() { return 16; }
        public int realHeight() { return 16; }
        public float scaleFactor() { return 1; }
    }
    private static class FakeSlot extends Stitcher.Slot implements AccessorStitcherSlot {
        Stitcher.Holder value;
        FakeSlot(Stitcher.Holder holder) { super(0, 0, 16, 16); value = holder; }
        public Stitcher.Holder getStitchHolder() { return value; }
        public int width() { return 16; }
        public int height() { return 16; }
        public List<Stitcher.Slot> subSlots() { return Collections.emptyList(); }
        public Stitcher.Holder holder() { return value; }
        public void setHolder(Stitcher.Holder holder) { value = holder; }
        public void setSubSlots(List<Stitcher.Slot> slots) { throw new UnsupportedOperationException(); }
    }
}
