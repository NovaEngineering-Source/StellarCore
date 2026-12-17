package github.kasuminova.stellarcore.asm;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** Uses the production injector annotations/signatures in real Mixin application.
 * The parallel bake body is replaced by a probe so binding and loop suppression
 * can execute without a Minecraft client or renderer. */
public class ModelBakeLocalCaptureIntegrationTest {
    public static Object[] captured;
    public static int calls, popped;
    public static void pop(net.minecraftforge.fml.common.ProgressManager.ProgressBar bar) {
        if (calls != 1) throw new AssertionError("Progress bar closed before parallel bake");
        popped++;
    }
    public static void capture(Object textures, Object missing, Object baked, Object models, Object bar) {
        calls++; captured = new Object[]{textures, missing, baked, models, bar};
    }
    @Test void nativeCaptureGetsInitializedInputsAndSuppressesOnlyTheBakedLoop() throws Exception { fork("normal"); }
    @Test void missingBakeExitAnchorFailsInsteadOfSilentlySkipping() throws Exception { fork("missing-pop"); }
    @Test void missingSerialLoopAnchorFailsInsteadOfDoubleBaking() throws Exception { fork("missing-keyset"); }
    @Test void srgMethodSelectorUsesTheReferenceMap() throws Exception { fork("srg"); }
    @Test void disabledMethodRemappingReproducesTheRuntimeFailure() throws Exception { fork("srg-no-remap"); }
    @Test void exportedRuntimeSrgMethodReceivesBothHooks() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getenv("STELLAR_MODELLOADER_DUMP") != null,
                "Set STELLAR_MODELLOADER_DUMP for final runtime bytecode replay");
        fork("runtime-dump");
    }
    private void fork(String mode) throws Exception {
        Set<String> entries = new LinkedHashSet<>();
        for (ClassLoader loader = getClass().getClassLoader(); loader != null; loader = loader.getParent())
            if (loader instanceof URLClassLoader) for (URL url : ((URLClassLoader) loader).getURLs())
                if (url.getProtocol().equals("file")) entries.add(Paths.get(url.toURI()).toString());
        entries.addAll(Arrays.asList(System.getProperty("java.class.path").split(File.pathSeparator)));
        Path log = Paths.get("build", "model-bake-local-capture-" + mode + ".log").toAbsolutePath();
        Process process = new ProcessBuilder(System.getProperty("stellarcore.test.java8"),
                "-cp", String.join(File.pathSeparator, entries), getClass().getName(), mode)
                .directory(Paths.get("build").toAbsolutePath().toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(45, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("Mixin replay timed out"); }
        String output = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
        if (mode.equals("srg-no-remap")) {
            assertNotEquals(0, process.exitValue(), output);
            assertTrue(output.contains("stellar_core$injectSetupModelRegistry") || output.contains("stellar_core$skipBakedModelLoop"), output);
        } else {
            assertEquals(0, process.exitValue(), output); assertTrue(output.contains("RESULT=PASS"), output);
        }
    }
    public static void main(String[] args) throws Exception {
        String target = "github.kasuminova.stellarcore.asm.integration.BakeLoopTarget";
        String generated = "github.kasuminova.stellarcore.asm.integration.mixin.GeneratedBakeLoopMixin";
        ClassNode mixin = new ClassNode();
        new ClassReader(read("github.kasuminova.stellarcore.mixin.minecraft.forge.parallelmodelloader.MixinModelLoader")).accept(mixin, 0);
        mixin.methods.removeIf(method -> !(method.name.equals("stellar_core$injectSetupModelRegistry") || method.name.equals("stellar_core$skipBakedModelLoop")));
        if (mixin.methods.size() != 2) throw new AssertionError("Missing production bake injectors");
        mixin.name = generated.replace('.', '/'); mixin.superName = "java/lang/Object";
        mixin.interfaces.clear(); mixin.fields.clear(); mixin.innerClasses.clear(); mixin.signature = null;
        for (AnnotationNode annotation : mixin.invisibleAnnotations == null ? Collections.<AnnotationNode>emptyList() : mixin.invisibleAnnotations)
            if (annotation.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) {
                annotation.values = new ArrayList<>(Arrays.asList("value", Arrays.asList(Type.getObjectType(target.replace('.', '/')), Type.getObjectType("net/minecraftforge/client/model/ModelLoader"))));
            }
        boolean srg = args.length > 0 && (args[0].startsWith("srg") || args[0].equals("runtime-dump"));
        String executionMethod = srg ? "func_177570_a" : "setupModelRegistry";
        if (args.length > 0 && args[0].equals("srg-no-remap"))
            for (MethodNode method : mixin.methods) for (AnnotationNode inject : method.visibleAnnotations) {
                if (inject.desc.endsWith("/Inject;") || inject.desc.endsWith("/Redirect;")) {
                    inject.values.add("remap"); inject.values.add(false);
                }
            }
        for (MethodNode method : mixin.methods) {
            if (method.name.equals("stellar_core$injectSetupModelRegistry")) {
                method.instructions.clear(); method.tryCatchBlocks.clear(); method.localVariables = null;
                for (int slot = 2; slot <= 6; slot++) method.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot));
                method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ModelBakeLocalCaptureIntegrationTest.class.getName().replace('.', '/'),
                        "capture", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", false));
                method.instructions.add(new InsnNode(Opcodes.RETURN));
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS); mixin.accept(writer);
        Path resources = Files.createTempDirectory(Paths.get("."), "bake-capture-resources-");
        Path generatedFile = resources.resolve(generated.replace('.', '/') + ".class"); Files.createDirectories(generatedFile.getParent());
        Files.write(generatedFile, writer.toByteArray());
        Files.write(resources.resolve("mixins.bake_capture.json"), ("{\"required\":true,\"minVersion\":\"0.8\",\"package\":\"github.kasuminova.stellarcore.asm.integration.mixin\",\"compatibilityLevel\":\"JAVA_8\",\"refmap\":\"bake_capture.refmap.json\",\"mixins\":[\"GeneratedBakeLoopMixin\"]}").getBytes(StandardCharsets.UTF_8));
        com.google.gson.JsonObject root = new com.google.gson.JsonObject();
        com.google.gson.JsonObject mappings = new com.google.gson.JsonObject();
        // remap=false suppresses this entry at annotation-processing time;
        // it does not disable an already present refmap entry at runtime.
        if (srg && !args[0].equals("srg-no-remap")) {
            com.google.gson.JsonObject selectors = new com.google.gson.JsonObject();
            selectors.addProperty("setupModelRegistry", "func_177570_a");
            mappings.add(generated.replace('.', '/'), selectors);
        }
        root.add("mappings", mappings); root.add("data", new com.google.gson.JsonObject());
        Files.write(resources.resolve("bake_capture.refmap.json"), root.toString().getBytes(StandardCharsets.UTF_8));
        if (srg) {
            // Supply matching class metadata as well as matching transform input.
            // Locals analysis reads metadata through LaunchClassLoader's resources.
            for (String name : new String[]{target, "net.minecraftforge.client.model.ModelLoader"}) {
                Path classFile = resources.resolve(name.replace('.', '/') + ".class");
                Files.createDirectories(classFile.getParent());
                byte[] metadata = args[0].equals("runtime-dump") && name.equals("net.minecraftforge.client.model.ModelLoader")
                        ? runtimeDump() : targetBytes(name, true);
                Files.write(classFile, metadata);
            }
        }
        List<URL> urls = new ArrayList<>(); urls.add(resources.toUri().toURL());
        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) urls.add(new File(entry).toURI().toURL());
        Launch.classLoader = new LaunchClassLoader(urls.toArray(new URL[0])); Launch.blackboard = new HashMap<>();
        Launch.blackboard.put("TweakClasses", new ArrayList<String>()); Launch.blackboard.put("Tweaks", new ArrayList<>());
        for (String prefix : new String[]{"org.spongepowered.asm.", "org.objectweb.asm.", "net.minecraftforge.", "zone.rong.mixinbooter.", ModelBakeLocalCaptureIntegrationTest.class.getName()})
            Launch.classLoader.addClassLoaderExclusion(prefix);
        System.setProperty("fml.coreMods.load", "zone.rong.mixinbooter.MixinBooterPlugin");
        MixinBootstrap.init(); MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT); Mixins.addConfiguration("mixins.bake_capture.json");
        java.lang.reflect.Method phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true); phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        if (transformer == null) {
            java.lang.reflect.Constructor<?> ctor = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer").getDeclaredConstructor();
            ctor.setAccessible(true); transformer = (IMixinTransformer) ctor.newInstance();
        }
        String forgeTarget = "net.minecraftforge.client.model.ModelLoader";
        byte[] forgeInput = args.length > 0 && args[0].equals("runtime-dump")
                ? runtimeDump() : targetBytes(forgeTarget, srg);
        byte[] forgeCode = transformer.transformClassBytes(forgeTarget, forgeTarget, forgeInput);
        ClassNode forgeNode = new ClassNode(); new ClassReader(forgeCode).accept(forgeNode, 0);
        int nativeCalls = 0, redirects = 0;
        for (MethodNode method : forgeNode.methods) if (method.name.equals(executionMethod))
            for (AbstractInsnNode insn : method.instructions.toArray()) if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.name.contains("stellar_core$injectSetupModelRegistry")) nativeCalls++;
                if (call.name.contains("stellar_core$skipBakedModelLoop")) redirects++;
                if (call.owner.contains("LocalRef")) throw new AssertionError("Unexpected LocalRef in bake injection");
            }
        if (nativeCalls != 1 || redirects != 1) throw new AssertionError("Production Forge method did not receive exactly one native callback");
        byte[] originalCode = targetBytes(target, srg);
        if (args.length > 0 && args[0].startsWith("missing-")) {
            ClassNode broken = new ClassNode(); new ClassReader(originalCode).accept(broken, 0);
            for (MethodNode method : broken.methods) if (method.name.equals("setupModelRegistry")) {
                int keysets = 0;
                for (AbstractInsnNode insn : method.instructions.toArray()) if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    boolean remove = args[0].equals("missing-pop") && call.owner.equals("net/minecraftforge/fml/common/ProgressManager") && call.name.equals("pop");
                    if (call.owner.equals("com/google/common/collect/HashMultimap") && call.name.equals("keySet")) {
                        keysets++;
                        if (args[0].equals("missing-keyset") && keysets == 2) {
                            method.instructions.insertBefore(call, new InsnNode(Opcodes.POP));
                            method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Collections", "emptySet", "()Ljava/util/Set;", false));
                        }
                    }
                    if (remove) method.instructions.set(call, new InsnNode(Opcodes.POP));
                }
            }
            ClassWriter brokenWriter = new ClassWriter(0); broken.accept(brokenWriter); originalCode = brokenWriter.toByteArray();
            try {
                transformer.transformClassBytes(target, target, originalCode);
            } catch (Throwable expected) {
                String hook = args[0].equals("missing-pop") ? "stellar_core$injectSetupModelRegistry" : "stellar_core$skipBakedModelLoop";
                for (Throwable cause = expected; cause != null; cause = cause.getCause())
                    if (String.valueOf(cause.getMessage()).contains(hook)) {
                        System.out.println("RESULT=PASS required-hook-failure=" + hook); return;
                    }
                throw expected;
            }
            throw new AssertionError("Required hook silently disappeared: " + args[0]);
        }
        byte[] code = transformer.transformClassBytes(target, target, originalCode);
        ClassNode executable = new ClassNode(); new ClassReader(code).accept(executable, 0);
        for (MethodNode method : executable.methods) for (AbstractInsnNode insn : method.instructions.toArray())
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals("net/minecraftforge/fml/common/ProgressManager") && call.name.equals("pop"))
                    call.owner = ModelBakeLocalCaptureIntegrationTest.class.getName().replace('.', '/');
            }
        ClassWriter executableWriter = new ClassWriter(0); executable.accept(executableWriter); code = executableWriter.toByteArray();
        Class<?> type = new ClassLoader(ModelBakeLocalCaptureIntegrationTest.class.getClassLoader()) {
            Class<?> define(byte[] bytes) { return defineClass(null, bytes, 0, bytes.length); }
        }.define(code);
        Object model = java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class[]{net.minecraftforge.client.model.IModel.class},
                (proxy, method, values) -> method.getName().equals("hashCode") ? System.identityHashCode(proxy) : method.getName().equals("equals") ? proxy == values[0] : null);
        type.getField("model").set(null, model); Object instance = type.getConstructor().newInstance();
        type.getMethod(executionMethod).invoke(instance);
        if (calls != 1 || popped != 1 || captured == null || ((Set<?>) captured[0]).size() != 1 || captured[1] != null || captured[4] != null
                || captured[2] != type.getField("published").get(instance)
                || ((com.google.common.collect.HashMultimap<?, ?>) captured[3]).size() != 1
                || type.getField("progressTotal").getInt(instance) != 1 || type.getField("vanillaIterations").getInt(instance) != 0)
            throw new AssertionError("Wrong native local binding or loop suppression");
        System.out.println("RESULT=PASS");
    }
    private static byte[] runtimeDump() throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(System.getenv("STELLAR_MODELLOADER_DUMP")));
        // Turbo exports a Java 25 class header. The replay analyzes its Java 8
        // instruction shape with legacy ASM; it never defines this runtime class.
        bytes[6] = 0; bytes[7] = 52;
        return bytes;
    }
    private static byte[] targetBytes(String type, boolean srg) throws IOException {
        byte[] bytes = read(type);
        if (!srg) return bytes;
        ClassNode node = new ClassNode(); new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) if (method.name.equals("setupModelRegistry")) method.name = "func_177570_a";
        ClassWriter writer = new ClassWriter(0); node.accept(writer); return writer.toByteArray();
    }
    private static byte[] read(String type) throws IOException {
        try (InputStream input = ModelBakeLocalCaptureIntegrationTest.class.getClassLoader().getResourceAsStream(type.replace('.', '/') + ".class");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; for (int n; (n = input.read(buffer)) != -1;) out.write(buffer, 0, n); return out.toByteArray();
        }
    }
}
