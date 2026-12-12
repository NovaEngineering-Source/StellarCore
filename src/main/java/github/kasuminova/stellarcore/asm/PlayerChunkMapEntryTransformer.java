package github.kasuminova.stellarcore.asm;

import github.kasuminova.stellarcore.common.config.StellarCoreConfig;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class PlayerChunkMapEntryTransformer implements IClassTransformer {
    private static final String TARGET = "net.minecraft.server.management.PlayerChunkMapEntry";

    @Override
    public byte[] transform(final String name, final String transformedName, final byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)
                || !StellarCoreConfig.PERFORMANCE.forge.coalesceChunkBlockChanges) {
            return basicClass;
        }
        return coalesceSections(basicClass);
    }

    static byte[] coalesceSections(final byte[] basicClass) {
        final ClassNode owner = new ClassNode();
        new ClassReader(basicClass).accept(owner, 0);
        // This transformer can run before Forge's deobfuscation transformer. Resolve
        // Notch names through Forge while retaining the names present in these bytes.
        final String sent = field(owner, "sentToPlayers", "field_187290_j", "Z");
        final String changes = field(owner, "changes", "field_187287_g", "I");
        final String sections = field(owner, "changedSectionFilter", "field_187288_h", "I");

        for (final MethodNode method : owner.methods) {
            if (!method.desc.equals("(III)V") || !(method.name.equals("blockChanged")
                    || method.name.equals("func_187265_a")
                    || FMLDeobfuscatingRemapper.INSTANCE.mapMethodName(owner.name, method.name, method.desc).equals("func_187265_a"))) {
                continue;
            }
            // Forge sends whole sections once the threshold is reached. Further block
            // coordinates only need to extend the mask, without scanning/growing the array.
            final LabelNode original = new LabelNode();
            final InsnList guard = new InsnList();
            guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
            guard.add(new FieldInsnNode(Opcodes.GETFIELD, owner.name, sent, "Z"));
            guard.add(new JumpInsnNode(Opcodes.IFEQ, original));
            guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
            guard.add(new FieldInsnNode(Opcodes.GETFIELD, owner.name, changes, "I"));
            guard.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraftforge/common/ForgeModContainer", "clumpingThreshold", "I"));
            guard.add(new JumpInsnNode(Opcodes.IF_ICMPLT, original));
            guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
            guard.add(new InsnNode(Opcodes.DUP));
            guard.add(new FieldInsnNode(Opcodes.GETFIELD, owner.name, sections, "I"));
            guard.add(new InsnNode(Opcodes.ICONST_1));
            guard.add(new VarInsnNode(Opcodes.ILOAD, 2));
            guard.add(new InsnNode(Opcodes.ICONST_4));
            guard.add(new InsnNode(Opcodes.ISHR));
            guard.add(new InsnNode(Opcodes.ISHL));
            guard.add(new InsnNode(Opcodes.IOR));
            guard.add(new FieldInsnNode(Opcodes.PUTFIELD, owner.name, sections, "I"));
            guard.add(new InsnNode(Opcodes.RETURN));
            guard.add(original);
            // Preserve existing frames; computing them would resolve Minecraft classes
            // through the class loader while they are still being transformed.
            guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(guard);

            final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            owner.accept(writer);
            return writer.toByteArray();
        }
        throw new IllegalStateException("Missing PlayerChunkMapEntry.blockChanged(III)V");
    }

    private static String field(final ClassNode owner, final String mcp, final String srg, final String desc) {
        for (final FieldNode field : owner.fields) {
            if (field.desc.equals(desc) && (field.name.equals(mcp) || field.name.equals(srg)
                    || FMLDeobfuscatingRemapper.INSTANCE.mapFieldName(owner.name, field.name, field.desc).equals(srg))) {
                return field.name;
            }
        }
        throw new IllegalStateException("Missing PlayerChunkMapEntry field: " + mcp);
    }
}
