package github.kasuminova.stellarcore.client.texture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.renderer.texture.*;
import static org.junit.jupiter.api.Assertions.*;

/** Runs the cache against real Minecraft packing/slot objects, with the accessor
 * methods supplied by the production holder/slot mixins in an isolated loader. */
class StitcherCacheReplayTest {
    @TempDir Path directory;
    @Test void realPackingCanBeRestoredAcrossTwoGenerations() throws Exception {
        ClassLoader loader = new AccessorLoader(getClass().getClassLoader());
        loader.loadClass(getClass().getName() + "$Replay").getMethod("run", Path.class).invoke(null, directory);
    }
    public static class Replay {
        public static void run(Path directory) throws Exception {
            TextureMap atlas = new TextureMap("test");
            StitcherCache cache = new StitcherCache("replay", atlas, directory.resolve("replay.dat").toFile());
            cache.getCachedSpriteNamesFromFile();
            java.util.concurrent.CompletableFuture<Void> saveGate = new java.util.concurrent.CompletableFuture<>();
            Field queuedWrite = StitcherCache.class.getDeclaredField("writeTask"); queuedWrite.setAccessible(true);
            queuedWrite.set(cache, saveGate);
            try {
            Stitcher first = stitcher();
            Map<String, Boolean> initial = rotations(first);
            first.doStitch();
            Map<String, Boolean> packed = rotations(first);
            assertNotEquals(initial, packed, "Fixture must exercise an actual packing rotation");
            cache.store(holders(first), slots(first), first.getCurrentWidth(), first.getCurrentHeight());
            cache.prepare();
            Stitcher second = stitcher();
            cache.parseTag(second, holders(second));
            assertEquals(StitcherCache.State.AVAILABLE, cache.getCacheState());
            assertEquals(first.getCurrentWidth(), cache.getWidth());
            assertEquals(packed, rotations(second));
            cache.rollback();
            assertEquals(initial, rotations(second), "Fallback must undo cached rotations");
            cache.prepare(); cache.parseTag(second, holders(second));
            assertEquals(StitcherCache.State.AVAILABLE, cache.getCacheState());
            Set<Stitcher.Holder> restored = new HashSet<>();
            for (Stitcher.Slot slot : cache.getSlots()) collect(slot, restored);
            assertEquals(holders(second), restored); // exact runtime instances, including custom sprites
            List<Stitcher.Slot> restoredSlots = new ArrayList<>(cache.getSlots());
            cache.store(holders(second), restoredSlots, cache.getWidth(), cache.getHeight());
            cache.prepare();
            Stitcher third = stitcher();
            cache.parseTag(third, holders(third));
            assertEquals(StitcherCache.State.AVAILABLE, cache.getCacheState());
            // A separate small atlas can restore and save while vanilla's old saves remain blocked.
            StitcherCache heiCache = new StitcherCache("jei", new TextureMap("hei"), directory.resolve("jei.dat").toFile());
            heiCache.getCachedSpriteNamesFromFile();
            Stitcher hei = heiStitcher(); hei.doStitch();
            heiCache.store(holders(hei), slots(hei), hei.getCurrentWidth(), hei.getCurrentHeight());
            ((java.util.concurrent.CompletableFuture<?>) queuedWrite.get(heiCache)).get();
            heiCache.prepare(); Stitcher heiNext = heiStitcher(); heiCache.parseTag(heiNext, holders(heiNext));
            assertEquals(StitcherCache.State.AVAILABLE, heiCache.getCacheState());
            assertEquals(8, heiCache.getWidth()); assertEquals(8, heiCache.getHeight());
            assertFalse(((java.util.concurrent.CompletableFuture<?>) queuedWrite.get(cache)).isDone());
            cache.prepare();
            Stitcher changed = stitcher(true);
            cache.parseTag(changed, holders(changed));
            assertEquals(StitcherCache.State.AVAILABLE, cache.getCacheState());
            Set<Stitcher.Holder> changedLive = new HashSet<>();
            for (Stitcher.Slot slot : cache.getSlots()) collect(slot, changedLive);
            assertEquals(holders(changed), changedLive);
            cache.rollback();
            // A failed local plan leaves live holder rotations and Stitcher state untouched.
            cache.prepare();
            Stitcher tooLarge = stitcher(false, 512);
            TextureAtlasSprite huge = new TextureAtlasSprite("test:new_huge") {};
            huge.setIconWidth(256); huge.setIconHeight(256); tooLarge.addSprite(huge);
            Map<String, Boolean> incoming = rotations(tooLarge);
            cache.parseTag(tooLarge, holders(tooLarge));
            assertEquals(StitcherCache.State.UNAVAILABLE, cache.getCacheState());
            assertEquals(incoming, rotations(tooLarge));
            assertTrue(slots(tooLarge).isEmpty());
            assertEquals(0, tooLarge.getCurrentWidth()); assertEquals(0, tooLarge.getCurrentHeight());
            cache.rollback();
            tooLarge.doStitch(); // the original full pack remains usable after the rejected plan
            assertTrue(tooLarge.getCurrentWidth() <= 512 && tooLarge.getCurrentHeight() <= 512);
            // A logically broken layout must undo rotations before vanilla fallback.
            Stitcher portrait = new Stitcher(64, 64, 0, 0);
            TextureAtlasSprite sprite = new TextureAtlasSprite("test:portrait") {};
            sprite.setIconWidth(16); sprite.setIconHeight(32); portrait.addSprite(sprite);
            Stitcher.Holder portraitHolder = holders(portrait).iterator().next();
            boolean before = portraitHolder.isRotated();
            Field latest = StitcherCache.class.getDeclaredField("latestSnapshot"); latest.setAccessible(true);
            latest.set(cache, StitcherCacheFile.of(Collections.singletonList(new StitcherCacheFile.HolderEntry("test:portrait", 16, 32, 1, !before, false)),
                    Collections.singletonList(new StitcherCacheFile.SlotEntry(0, 0, 8, 8, 0, Collections.emptyList())), 64, 64));
            cache.prepare(); cache.parseTag(portrait, holders(portrait));
            assertEquals(StitcherCache.State.UNAVAILABLE, cache.getCacheState());
            assertEquals(before, portraitHolder.isRotated(), "Failed restore must preserve incoming orientation");
            } finally {
                saveGate.complete(null);
                ((java.util.concurrent.CompletableFuture<?>) queuedWrite.get(cache)).get();
            }
        }
        static Stitcher heiStitcher() {
            Stitcher hei = new Stitcher(64, 64, 0, 0);
            TextureAtlasSprite icon = new TextureAtlasSprite("test:0") {};
            icon.setIconWidth(8); icon.setIconHeight(8); hei.addSprite(icon); return hei;
        }
        static Stitcher stitcher() { return stitcher(false); }
        static Stitcher stitcher(boolean changed) { return stitcher(changed, 256); }
        static Stitcher stitcher(boolean changed, int limit) {
            Stitcher stitcher = new Stitcher(limit, limit, 0, 0);
            Random random = new Random(9);
            for (int i = 0; i < 32; i++) {
                TextureAtlasSprite sprite = new TextureAtlasSprite("test:" + i) {};
                sprite.setIconWidth((1 + random.nextInt(5)) * 8 + (changed && i == 0 ? 8 : 0));
                sprite.setIconHeight((1 + random.nextInt(5)) * 8);
                stitcher.addSprite(sprite);
            }
            return stitcher;
        }
        static Map<String, Boolean> rotations(Stitcher stitcher) throws Exception {
            Map<String, Boolean> result = new HashMap<>();
            for (Stitcher.Holder holder : holders(stitcher)) result.put(holder.getAtlasSprite().getIconName(), holder.isRotated());
            return result;
        }
        static Object value(Stitcher stitcher, String name) throws Exception {
            Field field = Stitcher.class.getDeclaredField(name); field.setAccessible(true); return field.get(stitcher);
        }
        @SuppressWarnings("unchecked") static Set<Stitcher.Holder> holders(Stitcher s) throws Exception {
            return (Set<Stitcher.Holder>) value(s, "setStitchHolders");
        }
        @SuppressWarnings("unchecked") static List<Stitcher.Slot> slots(Stitcher s) throws Exception {
            return (List<Stitcher.Slot>) value(s, "stitchSlots");
        }
        static void collect(Stitcher.Slot slot, Set<Stitcher.Holder> holders) {
            if (slot.getStitchHolder() != null) holders.add(slot.getStitchHolder());
            List<Stitcher.Slot> children = ((github.kasuminova.stellarcore.mixin.util.AccessorStitcherSlot) slot).subSlots();
            if (children != null) for (Stitcher.Slot child : children) collect(child, holders);
        }
    }
    private static class AccessorLoader extends ClassLoader {
        AccessorLoader(ClassLoader parent) { super(parent); }
        @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!(name.startsWith("github.kasuminova.stellarcore.client.texture.StitcherCache")
                    || name.startsWith("net.minecraft.client.renderer.texture.Stitcher")
                    || name.startsWith("github.kasuminova.stellarcore.mixin.util.AccessorStitcher")
                    || name.equals("github.kasuminova.stellarcore.mixin.minecraft.stitcher.AccessorStitcher")))
                return super.loadClass(name, resolve);
            Class<?> type = findLoadedClass(name);
            if (type == null) {
                try {
                    byte[] bytes = read(name);
                    if (name.startsWith("net.minecraft.client.renderer.texture.Stitcher")) bytes = accessors(name, bytes);
                    type = defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) { throw new ClassNotFoundException(name, e); }
            }
            if (resolve) resolveClass(type);
            return type;
        }
        byte[] read(String name) throws IOException {
            try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (in == null) throw new FileNotFoundException(name);
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
                return out.toByteArray();
            }
        }
        byte[] accessors(String name, byte[] bytes) throws IOException {
            ClassNode node = new ClassNode(); new ClassReader(bytes).accept(node, 0);
            if (name.endsWith("$Slot") || name.endsWith("$Holder")) {
                String suffix = name.endsWith("$Slot") ? "Slot" : "Holder";
                node.interfaces.add("github/kasuminova/stellarcore/mixin/util/AccessorStitcher" + suffix);
                ClassNode mixin = new ClassNode();
                new ClassReader(read("github.kasuminova.stellarcore.mixin.minecraft.stitcher.MixinStitcher" + suffix)).accept(mixin, 0);
                for (MethodNode method : mixin.methods) {
                    if (method.name.startsWith("<")) continue;
                    for (AbstractInsnNode insn : method.instructions.toArray())
                        if (insn instanceof FieldInsnNode) ((FieldInsnNode) insn).owner = node.name;
                    node.methods.add(method);
                }
            } else if (!name.contains("$")) {
                node.interfaces.add("github/kasuminova/stellarcore/mixin/minecraft/stitcher/AccessorStitcher");
                for (String field : new String[]{"maxWidth", "maxHeight"}) {
                    MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "get" + Character.toUpperCase(field.charAt(0)) + field.substring(1), "()I", null, null);
                    method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    method.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, field, "I"));
                    method.instructions.add(new InsnNode(Opcodes.IRETURN)); node.methods.add(method);
                }
            }
            ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS); node.accept(out); return out.toByteArray();
        }
    }
}
