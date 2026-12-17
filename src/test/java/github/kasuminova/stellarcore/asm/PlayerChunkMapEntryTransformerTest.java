package github.kasuminova.stellarcore.asm;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlayerChunkMapEntryTransformerTest {
    private static final String TARGET = "net/minecraft/server/management/PlayerChunkMapEntry";
    private static final String FIXTURE = "github/kasuminova/stellarcore/replay/ChunkChanges";

    @Test
    void actualForgeMethodPreservesMasksAndStopsCoordinateStorageAtThreshold() throws Exception {
        for (final boolean srg : new boolean[]{false, true}) {
            for (final int threshold : new int[]{2, 64, 1000}) {
                final Runner original = new Runner(false, srg, threshold);
                final Runner optimized = new Runner(true, srg, threshold);
                // All sections, duplicates, the exact threshold and array growth beyond it.
                for (int i = 0; i < 300; i++) {
                    final int x = i & 15;
                    final int y = i & 255;
                    final int z = (i >> 4) & 15;
                    for (int duplicate = 0; duplicate < 2; duplicate++) {
                        original.change(x, y, z);
                        optimized.change(x, y, z);
                        assertEquals(original.get("changedSectionFilter"), optimized.get("changedSectionFilter"));
                        assertEquals(Math.min(original.get("changes"), threshold), optimized.get("changes"));
                        assertArrayEquals(Arrays.copyOf(original.blocks(), optimized.get("changes")),
                                Arrays.copyOf(optimized.blocks(), optimized.get("changes")));
                    }
                }
                assertEquals(1, optimized.get("queued"));
                // The same entry can record a fresh batch after update() resets these fields.
                optimized.set("changes", 0);
                optimized.set("changedSectionFilter", 0);
                optimized.change(3, 255, 7);
                assertEquals(1, optimized.get("changes"));
                assertEquals(1 << 15, optimized.get("changedSectionFilter"));
                assertEquals(2, optimized.get("queued"));
            }
        }
    }

    @Test
    void unsentEntriesAndAlreadyClumpedEntriesDoNotStoreCoordinates() throws Exception {
        final Runner runner = new Runner(true, true, 64);
        runner.type.getField(mapped("sentToPlayers", true)).setBoolean(runner.entry, false);
        runner.change(1, 32, 1);
        assertEquals(0, runner.get("changes"));
        assertEquals(0, runner.get("changedSectionFilter"));
        assertEquals(0, runner.get("queued"));

        runner.set("changes", 100);
        runner.change(2, 80, 2);
        assertEquals(0, runner.get("changedSectionFilter"));
        runner.type.getField(mapped("sentToPlayers", true)).setBoolean(runner.entry, true);
        final short[] blocks = runner.blocks();
        runner.change(2, 80, 2);
        assertEquals(100, runner.get("changes"));
        assertEquals(1 << 5, runner.get("changedSectionFilter"));
        assertSame(blocks, runner.blocks());
        assertEquals(0, runner.get("queued"));
    }

    @Test
    void unrelatedClassesAndNullBytesPassThrough() {
        final PlayerChunkMapEntryTransformer transformer = new PlayerChunkMapEntryTransformer();
        final byte[] bytes = {1, 2, 3};
        assertSame(bytes, transformer.transform("other", "other", bytes));
        assertSame(null, transformer.transform(TARGET, TARGET.replace('/', '.'), null));
    }

    private static String mapped(final String name, final boolean srg) {
        if (!srg) return name;
        switch (name) {
            case "sentToPlayers": return "field_187290_j";
            case "changes": return "field_187287_g";
            case "changedSectionFilter": return "field_187288_h";
            case "blockChanged": return "func_187265_a";
            default: return name;
        }
    }

    private static byte[] fixture(final boolean srg) throws Exception {
        try (InputStream input = PlayerChunkMapEntryTransformerTest.class.getClassLoader()
                .getResourceAsStream(TARGET + ".class")) {
            assertNotNull(input);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = input.read(buffer)) != -1;) out.write(buffer, 0, n);
            return fixture(srg, out.toByteArray());
        }
    }

    static byte[] fixture(final boolean srg, final byte[] bytes) throws Exception {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        node.superName = "java/lang/Object";
        node.interfaces.clear();
        node.innerClasses.clear();
        node.fields.removeIf(field -> !Arrays.asList("sentToPlayers", "changes", "changedSectionFilter", "changedBlocks", "chunk").contains(field.name));
        for (final FieldNode field : node.fields) field.access = Opcodes.ACC_PUBLIC;
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "queued", "I", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "threshold", "I", null, null));
        node.methods.removeIf(method -> !method.name.equals("blockChanged"));
        final MethodNode change = node.methods.get(0);
        for (final AbstractInsnNode insn : change.instructions.toArray()) {
            if (insn instanceof FieldInsnNode && ((FieldInsnNode) insn).name.equals("playerChunkMap")) {
                // Use this fixture as the queue receiver, avoiding Minecraft world setup.
                change.instructions.remove(insn);
            } else if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("entryChanged")) {
                final MethodInsnNode call = (MethodInsnNode) insn;
                call.owner = TARGET;
                call.name = "queued";
                call.desc = "(Ljava/lang/Object;)V";
            }
        }
        final MethodNode queue = new MethodNode(Opcodes.ACC_PUBLIC, "queued", "(Ljava/lang/Object;)V", null, null);
        queue.visitVarInsn(Opcodes.ALOAD, 0);
        queue.visitInsn(Opcodes.DUP);
        queue.visitFieldInsn(Opcodes.GETFIELD, TARGET, "queued", "I");
        queue.visitInsn(Opcodes.ICONST_1);
        queue.visitInsn(Opcodes.IADD);
        queue.visitFieldInsn(Opcodes.PUTFIELD, TARGET, "queued", "I");
        queue.visitInsn(Opcodes.RETURN);
        node.methods.add(queue);
        final MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        node.methods.add(init);

        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(new ClassRemapper(writer, new Remapper() {
            @Override
            public String map(final String name) {
                return name.equals(TARGET) ? FIXTURE : name;
            }

            @Override
            public String mapFieldName(final String owner, final String name, final String desc) {
                return owner.equals(TARGET) ? mapped(name, srg) : name;
            }

            @Override
            public String mapMethodName(final String owner, final String name, final String desc) {
                return owner.equals(TARGET) ? mapped(name, srg) : name;
            }
        }));
        return writer.toByteArray();
    }

    private static final class Runner extends ClassLoader {
        private final boolean srg;
        private final Class<?> type;
        private final Object entry;
        private final Method change;

        private Runner(final boolean optimized, final boolean srg, final int threshold) throws Exception {
            this.srg = srg;
            byte[] bytes = fixture(srg);
            if (optimized) bytes = PlayerChunkMapEntryTransformer.coalesceSections(bytes);
            final ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (final MethodNode method : node.methods) {
                for (final AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn instanceof FieldInsnNode) {
                        final FieldInsnNode field = (FieldInsnNode) insn;
                        if (field.owner.equals("net/minecraftforge/common/ForgeModContainer")) {
                            field.owner = FIXTURE;
                            field.name = "threshold";
                        }
                    }
                    if (insn instanceof MethodInsnNode) {
                        assertFalse(((MethodInsnNode) insn).owner.contains("CallbackInfo"));
                    }
                }
            }
            final ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            bytes = writer.toByteArray();
            type = defineClass(null, bytes, 0, bytes.length);
            entry = type.getConstructor().newInstance();
            type.getField(mapped("sentToPlayers", srg)).setBoolean(entry, true);
            type.getField("changedBlocks").set(entry, new short[64]);
            type.getField("threshold").setInt(null, threshold);
            change = type.getMethod(mapped("blockChanged", srg), int.class, int.class, int.class);
        }

        private void change(final int x, final int y, final int z) throws Exception {
            change.invoke(entry, x, y, z);
        }

        private int get(final String field) throws Exception {
            return type.getField(mapped(field, srg)).getInt(entry);
        }

        private void set(final String field, final int value) throws Exception {
            type.getField(mapped(field, srg)).setInt(entry, value);
        }

        private short[] blocks() throws Exception {
            return (short[]) type.getField("changedBlocks").get(entry);
        }
    }
}
