package github.kasuminova.stellarcore.asm;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import net.minecraft.world.chunk.Chunk;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class PlayerChunkMapEntryFFDCompatibilityTest {
    private static final String TARGET = "net/minecraft/server/management/PlayerChunkMapEntry";
    private static final String FFD = "xy177/farmersfuturedelight/core/FFDHeightTransformer";
    private static final String HOOKS = "xy177/farmersfuturedelight/core/FFDHeightHooks";

    @Test void installedFFDTransformerAcceptsBothOrdersAndPreservesSignedMasks() throws Exception {
        String path = System.getenv("STELLAR_FFD_TEST_JAR");
        assumeTrue(path != null && Files.isRegularFile(Paths.get(path)), "Set STELLAR_FFD_TEST_JAR for installed-FFD replay");
        byte[] vanilla;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(TARGET + ".class")) { vanilla = bytes(in); }
        // Extract the real transform method and its helper closure from the installed JAR.
        // No edits to its matching logic, counts, or assertions; unrelated bootstrap is omitted.
        Method ffd;
        try (JarFile jar = new JarFile(path)) {
            ClassNode node = new ClassNode();
            new ClassReader(bytes(jar.getInputStream(jar.getJarEntry(FFD + ".class")))).accept(node, 0);
            Set<String> needed = new HashSet<>(); needed.add("transformPlayerChunkMapEntry([B)[B");
            boolean changed;
            do {
                changed = false;
                for (MethodNode method : node.methods) if (needed.contains(method.name + method.desc)) {
                    for (AbstractInsnNode insn : method.instructions.toArray()) if (insn instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if (call.owner.equals(FFD)) changed |= needed.add(call.name + call.desc);
                    }
                }
            } while (changed);
            node.methods.removeIf(method -> !needed.contains(method.name + method.desc));
            node.fields.removeIf(field -> !(field.name.equals("HOOKS") || field.name.equals("LOGGER")));
            for (FieldNode field : node.fields) field.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            node.interfaces.clear(); node.innerClasses.clear();
            ClassWriter writer = new ClassWriter(0); node.accept(writer);
            Class<?> type = new ClassLoader(getClass().getClassLoader()) {
                Class<?> define(byte[] code) { return defineClass(null, code, 0, code.length); }
            }.define(writer.toByteArray());
            type.getField("HOOKS").set(null, HOOKS);
            type.getField("LOGGER").set(null, org.apache.logging.log4j.LogManager.getLogger("FFD compatibility replay"));
            ffd = type.getDeclaredMethod("transformPlayerChunkMapEntry", byte[].class); ffd.setAccessible(true);
        }
        byte[] baseline = apply(ffd, vanilla);
        byte[] stellarThenFFD = apply(ffd, PlayerChunkMapEntryTransformer.coalesceSections(vanilla));
        byte[] ffdThenStellar = PlayerChunkMapEntryTransformer.coalesceSections(baseline);
        for (boolean srg : new boolean[]{false, true}) for (int threshold : new int[]{2, 64, 1000}) {
            Runner original = new Runner(baseline, srg, threshold);
            Runner first = new Runner(stellarThenFFD, srg, threshold);
            Runner second = new Runner(ffdThenStellar, srg, threshold);
            int expectedMask = 0;
            for (int i = 0; i < 1400; i++) {
                int y = -64 + i % 384, x = i & 15, z = (i >> 4) & 15;
                expectedMask |= 1 << ((y + 64) >> 4);
                for (int duplicate = 0; duplicate < 2; duplicate++) {
                    original.change(x, y, z); first.change(x, y, z); second.change(x, y, z);
                    assertEquals(expectedMask, original.get("changedSectionFilter"));
                    for (Runner optimized : new Runner[]{first, second}) {
                        assertEquals(expectedMask, optimized.get("changedSectionFilter"));
                        assertEquals(Math.min(original.get("changes"), threshold), optimized.get("changes"));
                        assertArrayEquals(Arrays.copyOf(original.blocks(), optimized.get("changes")),
                                Arrays.copyOf(optimized.blocks(), optimized.get("changes")));
                    }
                }
            }
            for (Runner optimized : new Runner[]{first, second}) {
                assertEquals(1, optimized.get("queued"));
                optimized.set("changes", 0); optimized.set("changedSectionFilter", 0);
                optimized.change(1, -64, 1);
                assertEquals(1, optimized.get("changes")); assertEquals(1, optimized.get("changedSectionFilter"));
                assertEquals(2, optimized.get("queued"));
                optimized.set("changes", threshold); optimized.set("changedSectionFilter", 0);
                optimized.change(1, 319, 1);
                assertEquals(1 << 23, optimized.get("changedSectionFilter"));
                optimized.type.getField(srg ? "field_187290_j" : "sentToPlayers").setBoolean(optimized.entry, false);
                optimized.change(1, -64, 1);
                assertEquals(1 << 23, optimized.get("changedSectionFilter"));
            }
        }
    }
    private static byte[] apply(Method method, byte[] input) throws Exception {
        return (byte[]) method.invoke(null, (Object) input);
    }
    private static byte[] bytes(InputStream input) throws IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }
    /** World fixture with FFD's extended range [-64,320); avoids launching Minecraft. */
    public static int storageIndexForChunk(int y, Chunk chunk) { return (y + 64) >> 4; }
    // FFD 1.8.3 passes a section coordinate instead of a block coordinate.
    public static int storageIndexForChunkSection(int sectionY, Chunk chunk) {
        return storageIndexForChunk(sectionY << 4, chunk);
    }
    public static int packLocalBlockChange(int x, int y, int z) {
        return ((x & 15) << 12) | ((z & 15) << 8) | (y & 255) | ((y & 3840) << 8);
    }
    private static final class Runner extends ClassLoader {
        final Class<?> type; final Object entry; final Method method; final boolean srg;
        Runner(byte[] input, boolean srg, int threshold) throws Exception {
            this.srg = srg;
            ClassNode node = new ClassNode();
            new ClassReader(PlayerChunkMapEntryTransformerTest.fixture(srg, input)).accept(node, 0);
            for (MethodNode method : node.methods) for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof FieldInsnNode) {
                    FieldInsnNode field = (FieldInsnNode) insn;
                    if (field.owner.equals("net/minecraftforge/common/ForgeModContainer")) {
                        field.owner = node.name; field.name = "threshold";
                    }
                } else if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.owner.equals(HOOKS)) call.owner = PlayerChunkMapEntryFFDCompatibilityTest.class.getName().replace('.', '/');
                }
            }
            ClassWriter writer = new ClassWriter(0); node.accept(writer); byte[] code = writer.toByteArray();
            type = defineClass(null, code, 0, code.length); entry = type.getConstructor().newInstance();
            type.getField(srg ? "field_187290_j" : "sentToPlayers").setBoolean(entry, true);
            type.getField("changedBlocks").set(entry, new int[64]); type.getField("threshold").setInt(null, threshold);
            method = type.getMethod(srg ? "func_187265_a" : "blockChanged", int.class, int.class, int.class);
        }
        String mapped(String name) {
            if (!srg) return name;
            return name.equals("changes") ? "field_187287_g" : name.equals("changedSectionFilter") ? "field_187288_h" : name;
        }
        int get(String name) throws Exception { return type.getField(mapped(name)).getInt(entry); }
        void set(String name, int value) throws Exception { type.getField(mapped(name)).setInt(entry, value); }
        int[] blocks() throws Exception { return (int[]) type.getField("changedBlocks").get(entry); }
        void change(int x, int y, int z) throws Exception { method.invoke(entry, x, y, z); }
    }
}
