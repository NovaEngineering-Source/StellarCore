package github.kasuminova.stellarcore.asm;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises real Mixin emission and its postApply/frame-writing pipeline in isolated JVMs. */
public class HeadMixinIntegrationTest {
    @Test
    void realMixinApplicationPreservesMultipleHeadOrderAndConfigurationGates() throws Exception {
        final String baseline = fork("baseline");
        assertEquals(baseline, fork("optimized"));
        assertEquals("RESULT=original:3:0;original:3:0;original:3:0;", fork("disabled"));
    }

    private static String fork(final String mode) throws Exception {
        final Set<String> entries = new LinkedHashSet<>();
        for (ClassLoader loader = HeadMixinIntegrationTest.class.getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader) for (final URL url : ((URLClassLoader) loader).getURLs()) {
                if (url.getProtocol().equals("file")) entries.add(Paths.get(url.toURI()).toString());
            }
        }
        entries.addAll(java.util.Arrays.asList(System.getProperty("java.class.path").split(File.pathSeparator)));
        final Path log = Paths.get("build", "inline-head-integration-" + mode + ".log");
        final Process process = new ProcessBuilder(Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", String.join(File.pathSeparator, entries), HeadMixinIntegrationTest.class.getName(), mode)
                .directory(Paths.get("build").toAbsolutePath().toFile())
                .redirectErrorStream(true).redirectOutput(log.toAbsolutePath().toFile()).start();
        if (!process.waitFor(45, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("Mixin integration timed out: " + mode);
        }
        final String output = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return java.util.Arrays.stream(output.split("\\R")).filter(line -> line.startsWith("RESULT=")).findFirst()
                .orElseThrow(() -> new AssertionError(output));
    }

    public static void main(final String[] args) throws Exception {
        final List<URL> urls = new ArrayList<>();
        for (final String entry : System.getProperty("java.class.path").split(File.pathSeparator)) urls.add(new File(entry).toURI().toURL());
        Launch.classLoader = new LaunchClassLoader(urls.toArray(new URL[0]));
        Launch.blackboard = new HashMap<>();
        Launch.blackboard.put("TweakClasses", new ArrayList<String>());
        Launch.blackboard.put("Tweaks", new ArrayList<>());
        Launch.classLoader.addClassLoaderExclusion("org.spongepowered.asm.");
        Launch.classLoader.addClassLoaderExclusion("org.objectweb.asm.");
        Launch.classLoader.addClassLoaderExclusion("net.minecraftforge.");
        Launch.classLoader.addClassLoaderExclusion("zone.rong.mixinbooter.");
        Launch.classLoader.addClassLoaderExclusion("github.kasuminova.stellarcore.asm.Head");
        Launch.classLoader.addClassLoaderExclusion("github.kasuminova.stellarcore.asm.Inline");
        // The harness supplies the transformer; do not launch Forge's coremod discovery.
        System.setProperty("fml.coreMods.load", "zone.rong.mixinbooter.MixinBooterPlugin");
        MixinBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        if (!args[0].equals("disabled")) Mixins.addConfiguration(args[0].equals("optimized") ? "mixins.inline_head_test.json" : "mixins.inline_head_baseline.json");
        final java.lang.reflect.Method phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        if (transformer == null) {
            final java.lang.reflect.Constructor<?> constructor = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer").getDeclaredConstructor();
            constructor.setAccessible(true);
            transformer = (IMixinTransformer) constructor.newInstance();
        }
        final String name = "github.kasuminova.stellarcore.asm.integration.HeadTarget";
        final byte[] original;
        try (InputStream input = HeadMixinIntegrationTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            original = readBytes(input);
        }
        final byte[] bytes = transformer.transformClassBytes(name, name, original);
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int callbacks = 0;
        for (final MethodNode method : node.methods) for (final AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof TypeInsnNode && ((TypeInsnNode) insn).desc.contains("/CallbackInfo")) callbacks++;
        }
        if (args[0].equals("baseline") && callbacks == 0) throw new AssertionError("Baseline mixin was not applied");
        if (!args[0].equals("baseline") && callbacks != 0) throw new AssertionError("Callback allocation remains: " + callbacks);
        final Class<?> type = new ClassLoader(HeadMixinIntegrationTest.class.getClassLoader()) {
            Class<?> define() { return defineClass(null, bytes, 0, bytes.length); }
        }.define();
        final Object target = type.getConstructor().newInstance();
        final StringBuilder result = new StringBuilder("RESULT=");
        for (final boolean enabled : new boolean[]{false, true, false}) {
            type.getField("enabled").setBoolean(null, enabled);
            type.getField("calls").setInt(null, 0);
            type.getField("effects").setInt(null, 0);
            final Object value = type.getMethod("value", long.class, double.class).invoke(target, 8L, 2.5D);
            type.getMethod("tick", boolean.class).invoke(target, true);
            type.getMethod("tick", boolean.class).invoke(target, false);
            result.append(value).append(':').append(type.getField("calls").getInt(null)).append(':').append(type.getField("effects").getInt(null)).append(';');
        }
        System.out.println(result);
    }

    private static byte[] readBytes(final InputStream input) throws Exception {
        final java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        final byte[] buffer = new byte[4096];
        for (int length; (length = input.read(buffer)) != -1;) output.write(buffer, 0, length);
        return output.toByteArray();
    }
}
