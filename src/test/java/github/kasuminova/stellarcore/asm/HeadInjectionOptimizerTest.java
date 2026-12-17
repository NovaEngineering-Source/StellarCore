package github.kasuminova.stellarcore.asm;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class HeadInjectionOptimizerTest {
    private static final String CI = Type.getInternalName(CallbackInfo.class);
    private static final String CIR = Type.getInternalName(CallbackInfoReturnable.class);
    private static final String MARKER = Type.getDescriptor(InlineHead.class);
    private static final String MIXIN = "replay";

    @Test
    void configTogglesCancellationSideEffectsNullsWideArgumentsAndFinallyMatchMixin() throws Exception {
        final Replay original = replay(false);
        final Replay optimized = replay(true);
        for (final boolean enabled : new boolean[]{false, true, false, true}) {
            for (final Object value : new Object[]{null, Boolean.TRUE, Integer.valueOf(17), Long.valueOf(19), Double.valueOf(3.5), "cached"}) {
                for (final String method : new String[]{"guard", "integer", "wide", "object", "observe"}) {
                    for (final Replay runner : new Replay[]{original, optimized}) {
                        runner.type.getField("enabled").setBoolean(null, enabled);
                        runner.type.getField("cached").set(null, value);
                        runner.type.getField("effects").setInt(null, 0);
                    }
                    assertEquals(original.invoke(method), optimized.invoke(method), method);
                    assertEquals(original.type.getField("effects").getInt(null), optimized.type.getField("effects").getInt(null), method);
                }
            }
        }
    }

    @Test
    void allPrimitiveNullDefaultsAndValuesMatchCallbackInfoReturnable() throws Exception {
        for (final String descriptor : new String[]{"Z", "B", "C", "S", "I", "F", "J", "D", "[I"}) {
            for (final Object value : new Object[]{null, primitiveValue(descriptor)}) {
                final ClassNode owner = read(Type.getInternalName(Fixture.class));
                owner.methods.removeIf(method -> !method.name.equals("object") && !method.name.equals("<init>"));
                final MethodNode handler = owner.methods.stream().filter(method -> method.name.equals("object")).findFirst().get();
                inject(owner, handler, Type.getType(descriptor), false);
                final Replay original = define(owner);
                assertEquals(1, HeadInjectionOptimizer.inline(owner, MIXIN));
                assertNoCallbacks(owner, "run$object");
                final Replay optimized = define(owner);
                for (final Replay runner : new Replay[]{original, optimized}) {
                    runner.type.getField("enabled").setBoolean(null, true);
                    runner.type.getField("cached").set(null, value);
                }
                assertEquals(original.invoke("object"), optimized.invoke("object"));
            }
        }
    }

    @Test
    void rejectedCallbackEscapeLeavesTargetUnchanged() throws Exception {
        final ClassNode owner = read(Type.getInternalName(Fixture.class));
        final MethodNode handler = owner.methods.stream().filter(method -> method.name.equals("guard")).findFirst().get();
        inject(owner, handler, Type.VOID_TYPE, false);
        handler.instructions.insert(new VarInsnNode(Opcodes.ALOAD, 1));
        handler.instructions.insertBefore(handler.instructions.getFirst().getNext(), new MethodInsnNode(Opcodes.INVOKESTATIC,
                "other/Handler", "escape", "(L" + CI + ";)V", false));
        final MethodNode target = owner.methods.get(owner.methods.size() - 1);
        final AbstractInsnNode[] before = target.instructions.toArray();
        assertThrows(IllegalStateException.class, () -> HeadInjectionOptimizer.inline(owner, MIXIN));
        assertArrayEquals(before, target.instructions.toArray());
        assertTrue(owner.methods.contains(handler));
    }

    @Test
    void originalInstructionAndLabelIdentitiesSurviveForDelayedInjectors() throws Exception {
        final ClassNode owner = read(Type.getInternalName(Fixture.class));
        final MethodNode handler = owner.methods.stream().filter(method -> method.name.equals("guard")).findFirst().get();
        inject(owner, handler, Type.VOID_TYPE, false);
        final MethodNode target = owner.methods.get(owner.methods.size()-1);
        final InsnList instructions = target.instructions;
        final LabelNode anchor = new LabelNode();
        final MethodInsnNode operation = new MethodInsnNode(Opcodes.INVOKESTATIC, "foreign/Hook", "work", "()V", false);
        target.instructions.insertBefore(target.instructions.getLast(), anchor);
        target.instructions.insertBefore(target.instructions.getLast(), operation);
        assertEquals(1, HeadInjectionOptimizer.inline(owner, MIXIN));
        assertSame(instructions, target.instructions);
        assertSame(anchor, target.instructions.get(target.instructions.indexOf(anchor)));
        assertSame(operation, target.instructions.get(target.instructions.indexOf(operation)));
        assertNoCallbacks(owner, target.name);
    }

    @Test
    void laterUnsupportedHandlerCannotPartiallyEditEarlierValidTargets() throws Exception {
        final ClassNode owner = read(Type.getInternalName(Fixture.class));
        final MethodNode valid = owner.methods.stream().filter(method -> method.name.equals("guard")).findFirst().get();
        final MethodNode invalid = owner.methods.stream().filter(method -> method.name.equals("object")).findFirst().get();
        inject(owner, valid, Type.VOID_TYPE, false);
        final MethodNode first = owner.methods.get(owner.methods.size()-1);
        inject(owner, invalid, Type.getType(Object.class), false);
        final MethodNode second = owner.methods.get(owner.methods.size()-1);
        invalid.instructions.insert(new VarInsnNode(Opcodes.ALOAD, 1));
        invalid.instructions.insertBefore(invalid.instructions.getFirst().getNext(), new MethodInsnNode(Opcodes.INVOKESTATIC,
                "other/Handler", "escape", "(L" + CIR + ";)V", false));
        final AbstractInsnNode[] a = first.instructions.toArray(), b = second.instructions.toArray();
        assertThrows(IllegalStateException.class, () -> HeadInjectionOptimizer.inline(owner, MIXIN));
        assertArrayEquals(a, first.instructions.toArray()); assertArrayEquals(b, second.instructions.toArray());
        assertTrue(owner.methods.contains(valid)); assertTrue(owner.methods.contains(invalid));
    }

    @Test
    void everySelectedProductionHandlerHasSingleHeadAndPluginAndValidTransformedStack() throws Exception {
        int total = 0;
        final Path resources = Paths.get("src/main/resources");
        try (Stream<Path> configs = Files.list(resources)) {
            for (final Path config : (Iterable<Path>) configs.filter(path -> path.getFileName().toString().startsWith("mixins."))::iterator) {
                final JsonObject json = new JsonParser().parse(new String(Files.readAllBytes(config), StandardCharsets.UTF_8)).getAsJsonObject();
                for (final String category : new String[]{"mixins", "client", "server"}) {
                    if (!json.has(category)) continue;
                    for (final com.google.gson.JsonElement entry : json.getAsJsonArray(category)) {
                        final String name = json.get("package").getAsString() + "." + entry.getAsString();
                        final ClassNode owner = read(name.replace('.', '/'));
                        final List<MethodNode> handlers = new ArrayList<>();
                        for (final MethodNode method : owner.methods) {
                            if (annotation(method.invisibleAnnotations, MARKER) == null) continue;
                            assertEquals(HeadInjectionPlugin.class.getName(), json.get("plugin").getAsString(), name);
                            final AnnotationNode inject = annotation(method.visibleAnnotations, "Lorg/spongepowered/asm/mixin/injection/Inject;");
                            assertNotNull(inject, name + "." + method.name);
                            final List<?> at = (List<?>) value(inject, "at");
                            assertEquals(1, at.size(), name + "." + method.name);
                            assertEquals("HEAD", value((AnnotationNode) at.get(0), "value"));
                            assertNull(value(inject, "locals"), "Captured locals must not be inlined");
                            handlers.add(method);
                        }
                        for (final MethodNode handler : handlers) inject(owner, handler, returnType(handler), true);
                        if (handlers.isEmpty()) continue;
                        assertEquals(handlers.size(), HeadInjectionOptimizer.inline(owner, MIXIN), name);
                        for (final MethodNode handler : handlers) {
                            final MethodNode target = owner.methods.stream().filter(method -> method.name.equals("run$" + handler.name)).findFirst().get();
                            assertNoCallbacks(owner, target.name);
                            new Analyzer<>(new BasicVerifier()).analyze(owner.name, target);
                            total++;
                        }
                    }
                }
            }
        }
        assertTrue(total >= 100, "Expected to validate all selected production heads, got " + total);
        System.out.println("Validated production ASM heads: " + total);
    }

    private static Object primitiveValue(final String descriptor) {
        switch (descriptor) {
            case "Z": return true;
            case "B": return (byte) 2;
            case "C": return 'x';
            case "S": return (short) 3;
            case "I": return 5;
            case "F": return 1.5F;
            case "J": return 7L;
            case "D": return 2.5D;
            default: return new int[]{1, 2};
        }
    }

    private static Type returnType(final MethodNode handler) {
        final Type[] args = Type.getArgumentTypes(handler.desc);
        if (args[args.length - 1].getInternalName().equals(CI)) return Type.VOID_TYPE;
        final String signature = handler.signature.substring(handler.signature.indexOf(CIR + "<") + CIR.length() + 1);
        final String descriptor;
        if (signature.startsWith("[")) descriptor = signature.substring(0, signature.indexOf('>'));
        else {
            final int end = Math.min(signature.indexOf(';'), signature.indexOf('<') < 0 ? Integer.MAX_VALUE : signature.indexOf('<'));
            descriptor = signature.substring(0, end) + ";";
        }
        final List<String> wrappers = Arrays.asList("Boolean", "Character", "Byte", "Short", "Integer", "Float", "Long", "Double");
        final int primitive = wrappers.indexOf(Type.getType(descriptor).getClassName().replace("java.lang.", ""));
        return primitive < 0 ? Type.getType(descriptor) : Type.getType(new String[]{"Z", "C", "B", "S", "I", "F", "J", "D"}[primitive]);
    }

    // Matches CallbackInjector's HEAD emission, including its unused-callback null optimization.
    private static void inject(final ClassNode owner, final MethodNode handler, final Type returned, final boolean unusedNull) {
        if (handler.visibleAnnotations == null) handler.visibleAnnotations = new ArrayList<>();
        final AnnotationNode merged = new AnnotationNode(Type.getDescriptor(MixinMerged.class));
        merged.values = Arrays.asList("mixin", MIXIN, "priority", 1000);
        handler.visibleAnnotations.add(merged);
        final boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        final Type[] args = Type.getArgumentTypes(handler.desc);
        final Type[] targetArgs = Arrays.copyOf(args, args.length - 1);
        final MethodNode target = new MethodNode(Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0), "run$" + handler.name,
                Type.getMethodDescriptor(returned, targetArgs), null, null);
        int callbackVar = isStatic ? 0 : 1;
        for (final Type arg : targetArgs) callbackVar += arg.getSize();
        final String callback = args[args.length - 1].getInternalName();
        boolean used = false;
        for (final AbstractInsnNode insn : handler.instructions.toArray()) {
            if (insn instanceof VarInsnNode && insn.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) insn).var == callbackVar) used = true;
        }
        if (used || !unusedNull) {
            target.visitTypeInsn(Opcodes.NEW, callback);
            target.visitInsn(Opcodes.DUP);
            target.visitLdcInsn(target.name);
            target.visitInsn(Opcodes.ICONST_1);
            target.visitMethodInsn(Opcodes.INVOKESPECIAL, callback, "<init>", "(Ljava/lang/String;Z)V", false);
            target.visitVarInsn(Opcodes.ASTORE, callbackVar);
        }
        if (!isStatic) target.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = isStatic ? 0 : 1;
        for (final Type arg : targetArgs) {
            target.visitVarInsn(arg.getOpcode(Opcodes.ILOAD), slot);
            slot += arg.getSize();
        }
        if (used || !unusedNull) target.visitVarInsn(Opcodes.ALOAD, callbackVar);
        else target.visitInsn(Opcodes.ACONST_NULL);
        target.visitMethodInsn(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, owner.name, handler.name, handler.desc, false);
        if (used) {
            final Label continuation = new Label();
            target.visitVarInsn(Opcodes.ALOAD, callbackVar);
            target.visitMethodInsn(Opcodes.INVOKEVIRTUAL, callback, "isCancelled", "()Z", false);
            target.visitJumpInsn(Opcodes.IFEQ, continuation);
            if (!returned.equals(Type.VOID_TYPE)) {
                target.visitVarInsn(Opcodes.ALOAD, callbackVar);
                target.visitMethodInsn(Opcodes.INVOKEVIRTUAL, callback, returned.getSort() >= Type.ARRAY ? "getReturnValue" : "getReturnValue" + returned.getDescriptor(),
                        returned.getSort() >= Type.ARRAY ? "()Ljava/lang/Object;" : "()" + returned.getDescriptor(), false);
                if (returned.getSort() >= Type.ARRAY) target.visitTypeInsn(Opcodes.CHECKCAST, returned.getInternalName());
            }
            target.visitInsn(returned.getOpcode(Opcodes.IRETURN));
            target.visitLabel(continuation);
        }
        if (!returned.equals(Type.VOID_TYPE)) {
            if (handler.name.equals("wide")) target.visitVarInsn(Opcodes.LLOAD, 1);
            else target.visitInsn(returned.getSort() >= Type.ARRAY ? Opcodes.ACONST_NULL : returned.getSort() == Type.LONG ? Opcodes.LCONST_0
                    : returned.getSort() == Type.DOUBLE ? Opcodes.DCONST_0 : returned.getSort() == Type.FLOAT ? Opcodes.FCONST_0 : Opcodes.ICONST_0);
        }
        target.visitInsn(returned.getOpcode(Opcodes.IRETURN));
        target.visitMaxs(Math.max(8, callbackVar + 3), callbackVar + 1);
        owner.methods.add(target);
    }

    private static Replay replay(final boolean optimized) throws Exception {
        final ClassNode owner = read(Type.getInternalName(Fixture.class));
        for (final MethodNode handler : new ArrayList<>(owner.methods)) {
            if (annotation(handler.invisibleAnnotations, MARKER) != null) inject(owner, handler,
                    handler.name.equals("guard") || handler.name.equals("observe") ? Type.VOID_TYPE
                            : handler.name.equals("integer") ? Type.INT_TYPE : handler.name.equals("wide") ? Type.LONG_TYPE : Type.getType(Object.class), true);
        }
        if (optimized) {
            assertEquals(5, HeadInjectionOptimizer.inline(owner, MIXIN));
            for (final MethodNode method : owner.methods) assertNoCallbacks(owner, method.name);
        }
        return define(owner);
    }

    private static Replay define(final ClassNode owner) throws Exception {
        final String name = "github/kasuminova/stellarcore/replay/Heads";
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        owner.accept(new ClassRemapper(writer, new Remapper() {
            @Override public String map(final String original) { return original.equals(owner.name) ? name : original; }
        }));
        final byte[] bytes = writer.toByteArray();
        final Class<?> type = new ClassLoader(HeadInjectionOptimizerTest.class.getClassLoader()) {
            Class<?> define() { return defineClass(null, bytes, 0, bytes.length); }
        }.define();
        return new Replay(type, type.getConstructor().newInstance());
    }

    private static void assertNoCallbacks(final ClassNode owner, final String methodName) {
        for (final MethodNode method : owner.methods) if (method.name.equals(methodName)) {
            for (final AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof TypeInsnNode) assertFalse(((TypeInsnNode) insn).desc.contains(CI), owner.name + "." + methodName);
                if (insn instanceof MethodInsnNode) assertFalse(((MethodInsnNode) insn).owner.contains(CI), owner.name + "." + methodName);
            }
        }
    }

    private static ClassNode read(final String name) throws Exception {
        try (InputStream input = HeadInjectionOptimizerTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            assertNotNull(input, name);
            final ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.EXPAND_FRAMES);
            return node;
        }
    }

    private static AnnotationNode annotation(final List<AnnotationNode> annotations, final String descriptor) {
        if (annotations != null) for (final AnnotationNode annotation : annotations) if (annotation.desc.equals(descriptor)) return annotation;
        return null;
    }

    private static Object value(final AnnotationNode annotation, final String key) {
        if (annotation.values != null) for (int i = 0; i < annotation.values.size(); i += 2) if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
        return null;
    }

    private static final class Replay {
        private final Class<?> type;
        private final Object entry;
        private Replay(final Class<?> type, final Object entry) { this.type = type; this.entry = entry; }
        private Object invoke(final String handler) throws Exception {
            try {
                if (handler.equals("wide")) return type.getMethod("run$wide", long.class, double.class).invoke(entry, 8L, 2.5);
                return type.getMethod("run$" + handler).invoke(entry);
            } catch (java.lang.reflect.InvocationTargetException e) {
                return e.getCause().getClass();
            }
        }
    }

    public static class Fixture {
        public static boolean enabled;
        public static Object cached;
        public static int effects;

        @InlineHead private void guard(final CallbackInfo ci) {
            if (!enabled) return;
            ci.cancel();
            effects++;
            try { if (cached == null) throw new IllegalArgumentException(); }
            catch (IllegalArgumentException ignored) { effects += 2; }
            finally { effects += 4; }
        }

        @InlineHead private static void integer(final CallbackInfoReturnable<Integer> ci) {
            if (!enabled) return;
            ci.setReturnValue((Integer) cached);
            effects++;
        }

        @InlineHead private void wide(long amount, final double factor, final CallbackInfoReturnable<Long> ci) {
            amount += 3;
            if (!enabled) return;
            ci.setReturnValue((long) (amount * factor));
            ci.setReturnValue((long) (amount * factor) + 1);
            effects++;
        }

        @InlineHead private void object(final CallbackInfoReturnable<Object> ci) {
            if (!enabled) return;
            ci.setReturnValue(cached);
            effects++;
        }

        @InlineHead private static void observe(final CallbackInfo ci) {
            if (enabled) effects++;
        }
    }
}
