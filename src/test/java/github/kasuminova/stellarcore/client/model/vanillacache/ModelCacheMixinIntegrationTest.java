package github.kasuminova.stellarcore.client.model.vanillacache;

import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import net.minecraft.client.resources.*;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.launchwrapper.*;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import java.io.*;
import java.lang.reflect.Method;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real Mixin + MixinExtras pipeline, executing production cache handlers and parsers. */
public class ModelCacheMixinIntegrationTest {
    private static final String BASE = "github.kasuminova.stellarcore.client.model.vanillacache.integration.";
    private static final String TARGET = BASE + "ModelCacheTarget", LOADER = BASE + "VanillaLoaderTarget";
    private static VanillaModelDiskCache active;
    public static ResourceLocation resolved = new ResourceLocation("test:optifine/cit/actual.json"), identified;
    public static int rewrites;
    public static String parsedTexture;
    public static VanillaModelDiskCache cache() { return active; }

    @Test void realWrappersPreserveColdWarmPathsCaptureReloadAndFallback() throws Exception { fork("fixed"); }
    @Test void legacyWholeMethodCopyReproducesLostCaptureWrapper() throws Exception { fork("legacy-inline"); }
    @Test void foreignWrapperAlsoWorksOutsideTheCacheOperation() throws Exception { fork("foreign-last"); }
    @Test void installedModernMixinExtrasAlsoExecutesTheRealOperationChain() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getenv("STELLAR_MIXINEXTRAS_TEST_JAR") != null,
                "Set STELLAR_MIXINEXTRAS_TEST_JAR for installed MixinExtras replay");
        fork("fixed-modern");
    }

    private static void fork(String mode) throws Exception {
        Set<String> paths = new LinkedHashSet<>();
        if (mode.equals("fixed-modern")) paths.add(System.getenv("STELLAR_MIXINEXTRAS_TEST_JAR"));
        for (ClassLoader l = ModelCacheMixinIntegrationTest.class.getClassLoader(); l != null; l = l.getParent())
            if (l instanceof URLClassLoader) for (URL url : ((URLClassLoader) l).getURLs())
                if (url.getProtocol().equals("file")) paths.add(Paths.get(url.toURI()).toString());
        paths.addAll(Arrays.asList(System.getProperty("java.class.path").split(File.pathSeparator)));
        Path log = Paths.get("build", "model-cache-mixin-" + mode + ".log").toAbsolutePath();
        Process process = new ProcessBuilder(System.getProperty("stellarcore.test.java8"), "-cp",
                String.join(File.pathSeparator, paths), ModelCacheMixinIntegrationTest.class.getName(), mode)
                .directory(Paths.get("build").toAbsolutePath().toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(55, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("Cache Mixin test timed out"); }
        String output = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        assertTrue(output.contains("RESULT=PASS"), output);
        if (mode.equals("fixed-modern")) assertTrue(output.contains("version=0.5.5"), output);
    }

    public static void main(String[] args) throws Exception {
        Path generated = Files.createTempDirectory("cache-mixins-");
        String pkg = BASE + "mixin";
        String originalPkg = "github.kasuminova.stellarcore.mixin.minecraft.forge.vanillamodeldiskcache.";
        String[] names = {"MixinModelBakeryBlockstateCache", "MixinModelBakeryModelJsonCapture",
                "MixinModelBakeryVanillaCache", "MixinVanillaLoaderArmatureCache"};
        for (String name : names) {
            ClassNode node = new ClassNode();
            Map<String, String> renames = new HashMap<>();
            renames.put("net/minecraft/client/renderer/block/model/ModelBakery", TARGET.replace('.', '/'));
            renames.put("net/minecraftforge/client/model/ModelLoader$VanillaLoader", LOADER.replace('.', '/'));
            renames.put((originalPkg + name).replace('.', '/'), (pkg + "." + name).replace('.', '/'));
            new ClassReader(bytes(originalPkg + name)).accept(new ClassRemapper(node, new SimpleRemapper(renames)), 0);
            for (AnnotationNode a : node.invisibleAnnotations) annotation(a, renames);
            for (MethodNode method : node.methods) {
                if (method.visibleAnnotations != null) for (AnnotationNode a : method.visibleAnnotations) annotation(a, renames);
                for (AbstractInsnNode insn : method.instructions.toArray())
                    if (insn instanceof FieldInsnNode && insn.getOpcode() == Opcodes.GETSTATIC
                            && ((FieldInsnNode) insn).owner.equals(Type.getInternalName(VanillaModelDiskCache.class))
                            && ((FieldInsnNode) insn).name.equals("INSTANCE"))
                        method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                                Type.getInternalName(ModelCacheMixinIntegrationTest.class), "cache",
                                "()L" + Type.getInternalName(VanillaModelDiskCache.class) + ";", false));
                if (args[0].equals("legacy-inline") && name.equals(names[0]) && method.name.equals("stellar_core$serveFromDiskCache")) {
                    if (method.invisibleAnnotations == null) method.invisibleAnnotations = new ArrayList<>();
                    method.invisibleAnnotations.add(new AnnotationNode("Lgithub/kasuminova/stellarcore/asm/InlineHead;"));
                }
            }
            ClassWriter writer = new ClassWriter(0); node.accept(writer);
            Path path = generated.resolve(node.name + ".class"); Files.createDirectories(path.getParent()); Files.write(path, writer.toByteArray());
        }
        List<String> mixins = new ArrayList<>(Arrays.asList(names));
        mixins.add(args[0].equals("foreign-last") ? mixins.size() : 0, "ResourcePathMixin");
        String config = "{\"required\":true,\"minVersion\":\"0.8\",\"compatibilityLevel\":\"JAVA_8\",\"package\":\"" + pkg
                + "\",\"plugin\":\"github.kasuminova.stellarcore.asm.HeadInjectionPlugin\",\"mixins\":[\""
                + String.join("\",\"", mixins) + "\"]}";
        Files.write(generated.resolve("mixins.model_cache_test.json"), config.getBytes(StandardCharsets.UTF_8));
        List<URL> urls = new ArrayList<>(); urls.add(generated.toUri().toURL());
        for (String path : System.getProperty("java.class.path").split(File.pathSeparator)) urls.add(new File(path).toURI().toURL());
        Launch.classLoader = new LaunchClassLoader(urls.toArray(new URL[0])); Launch.blackboard = new HashMap<>();
        Launch.blackboard.put("TweakClasses", new ArrayList<String>()); Launch.blackboard.put("Tweaks", new ArrayList<>());
        for (String prefix : new String[]{"org.spongepowered.asm.", "org.objectweb.asm.", "net.minecraftforge.", "net.minecraft.",
                "zone.rong.mixinbooter.", ModelCacheMixinIntegrationTest.class.getName(), "github.kasuminova.stellarcore.client.model.vanillacache.ModelCapture",
                "github.kasuminova.stellarcore.client.model.vanillacache.VanillaModelDiskCache", "github.kasuminova.stellarcore.asm.Head", "github.kasuminova.stellarcore.asm.Inline"})
            Launch.classLoader.addClassLoaderExclusion(prefix);
        System.setProperty("fml.coreMods.load", "zone.rong.mixinbooter.MixinBooterPlugin");
        MixinBootstrap.init(); com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        MixinEnvironment.getCurrentEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        Mixins.addConfiguration("mixins.model_cache_test.json");
        Method phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true); phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        if (transformer == null) {
            Constructor<?> c = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer").getDeclaredConstructor();
            c.setAccessible(true); transformer = (IMixinTransformer) c.newInstance();
        }
        Map<String, byte[]> transformed = new HashMap<>();
        for (String target : new String[]{TARGET, LOADER}) transformed.put(target, transformer.transformClassBytes(target, target, bytes(target)));
        ClassLoader executable = new ClassLoader(ModelCacheMixinIntegrationTest.class.getClassLoader()) {
            @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!transformed.containsKey(name)) return super.loadClass(name, resolve);
                Class<?> c = findLoadedClass(name);
                if (c == null) { byte[] code = transformed.get(name); c = defineClass(name, code, 0, code.length); }
                if (resolve) resolveClass(c); return c;
            }
        };
        Class<?> targetClass = executable.loadClass(TARGET), loaderClass = executable.loadClass(LOADER);
        runBehavior(targetClass, loaderClass, args[0].equals("legacy-inline"));
        System.out.println("RESULT=PASS " + args[0]);
    }

    private static void runBehavior(Class<?> type, Class<?> loaderType, boolean legacy) throws Exception {
        Path dir = Files.createTempDirectory("model-cache-behavior-"); long seed = 123;
        java.lang.reflect.Field home = net.minecraftforge.fml.relauncher.FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true); home.set(null, dir.toFile());
        active = new VanillaModelDiskCache(() -> true); active.prepareSync(dir.toFile(), seed);
        Resources resources = new Resources(); resources.model = "{\"textures\":{\"layer0\":\"test:raw\"}}";
        Object target = type.getConstructor(IResourceManager.class).newInstance(resources);
        Object loader = loaderType.getConstructor(type).newInstance(target);
        Method load = loaderType.getMethod("loadModel", ResourceLocation.class);
        ResourceLocation logical = new ResourceLocation("test:cit"), blockFile = new ResourceLocation("test:blockstates/a.json");
        load(load, loader, logical);
        check(rewrites == 1 && resolved.equals(identified) && "test:raw".equals(parsedTexture), "cold foreign path/rewrite lost");
        check(!ModelCapture.isActive(), "scope leaked after delegate load");
        Method blocks = type.getMethod("loadMultipartMBD", ResourceLocation.class, ResourceLocation.class);
        ModelBlockDefinition definition = (ModelBlockDefinition) blocks.invoke(target, logical, blockFile);
        check(definition.hasVariant("normal") && definition.hasVariant("extra"), "resource stack merge changed");
        active.saveAsync(dir.toFile()); active.pendingSave().get(10, TimeUnit.SECONDS);
        BlockstateDiskCacheFile.ReadResult states;
        try (DataInputStream in = input(dir.resolve("stellarcore_blockstate_cache_7b.dat"))) { states = BlockstateDiskCacheFile.read(in, seed); }
        if (legacy) {
            check(states.entries.isEmpty(), "legacy copy did not reproduce orphaned wrapper"); active.shutdownWriter(); return;
        }
        check(states.entries.size() == 1 && states.entries.get(blockFile).parts.length == 2, "blockstate capture empty or incomplete");
        VanillaModelSnapshot snapshot;
        try (DataInputStream in = input(dir.resolve("stellarcore_vanilla_model_cache_7b.dat"))) {
            snapshot = VanillaModelDiskCacheFile.read(in, seed).entries.get(logical);
        }
        check(snapshot != null && resolved.equals(snapshot.resolvedResource), "resolved source not captured");
        check(snapshot.modelJsonText().equals(resources.model), "postprocessed model was cached instead of raw resource");
        ModelBlock previousModel = (ModelBlock) loaderType.getField("result").get(loader);
        for (int i = 0; i < 3; i++) {
            active.onModelCacheCleared(); active.prepareSync(dir.toFile(), seed);
            int before = resources.modelBytes;
            load(load, loader, logical);
            check(resources.modelBytes == before, "warm hit read current JSON bytes");
            check("test:raw".equals(parsedTexture) && "test:rewritten".equals(((ModelBlock) loaderType.getField("result").get(loader)).textures.get("layer0")), "warm rewrite or raw cache changed");
            check(resolved.equals(identified), "warm resource identity changed");
            ModelBlock nextModel = (ModelBlock) loaderType.getField("result").get(loader);
            check(previousModel != nextModel, "mutable model reused across reload"); previousModel = nextModel;
            int blockReads = resources.blockBytes;
            ModelBlockDefinition warm = (ModelBlockDefinition) blocks.invoke(target, logical, blockFile);
            check(warm != definition && warm.hasVariant("normal") && warm.hasVariant("extra"), "shared mutable blockstate or wrong cache result");
            check(resources.blockBytes == blockReads, "warm blockstate reread resources");
        }
        check(rewrites == 4, "postprocessor not executed exactly once per successful load");
        try (DataOutputStream out = output(dir.resolve("stellarcore_blockstate_cache_7b.dat"))) {
            BlockstateDiskCacheFile.write(out, seed, Collections.singletonMap(blockFile,
                    new BlockstateSnapshot(blockFile, new byte[][]{"{bad json".getBytes(StandardCharsets.UTF_8)})));
        }
        active.onModelCacheCleared(); active.prepareSync(dir.toFile(), seed);
        int blockReads = resources.blockBytes;
        ModelBlockDefinition recovered = (ModelBlockDefinition) blocks.invoke(target, logical, blockFile);
        check(resources.blockBytes > blockReads && recovered.hasVariant("extra"), "bad blockstate did not recapture current stack");
        // Mismatched/unknown source and corrupt payload all fall back to the real reader.
        for (ResourceLocation source : Arrays.asList(null, new ResourceLocation("test:wrong"), resolved)) {
            String json = source == resolved ? "{bad json" : "{\"textures\":{\"layer0\":\"test:stale\"}}";
            Map<ResourceLocation, VanillaModelSnapshot> entries = Collections.singletonMap(logical,
                    new VanillaModelSnapshot(logical, json.getBytes(StandardCharsets.UTF_8), null, source));
            try (DataOutputStream out = output(dir.resolve("stellarcore_vanilla_model_cache_7b.dat"))) { VanillaModelDiskCacheFile.write(out, seed, entries); }
            active.onModelCacheCleared(); active.prepareSync(dir.toFile(), seed);
            int before = resources.modelBytes; load(load, loader, logical);
            check(resources.modelBytes > before && "test:raw".equals(parsedTexture), "unsafe source/corrupt cache did not fall back");
        }
        resources.missing = true;
        try { load(load, loader, logical); throw new AssertionError("cached model revived a removed resource"); }
        catch (InvocationTargetException expected) { check(expected.getCause() instanceof FileNotFoundException, "wrong missing-resource failure"); }
        check(!ModelCapture.isActive(), "scope leaked on failure");
        ModelCapture.begin();
        try {
            try { load(load, loader, logical); } catch (InvocationTargetException expected) { /* restore outer scope */ }
            check(ModelCapture.isActive(), "nested loader destroyed outer capture");
        } finally { ModelCapture.end(); }
        resources.missing = false; resources.model = "{\"textures\":{\"layer0\":\"test:new_environment\"}}";
        active.onModelCacheCleared(); active.prepareSync(dir.toFile(), seed + 1);
        load(load, loader, logical);
        check("test:new_environment".equals(parsedTexture), "new environment reused old JSON");
        active.shutdownWriter();
    }

    private static DataInputStream input(Path p) throws IOException { return new DataInputStream(new GZIPInputStream(Files.newInputStream(p))); }
    private static void load(Method load, Object loader, ResourceLocation location) throws Exception {
        // Registry-selected VanillaLoader already owns this scope in production.
        ModelCapture.begin();
        try { load.invoke(loader, location); }
        finally { ModelCapture.end(); }
    }
    private static DataOutputStream output(Path p) throws IOException { return new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(p))); }
    private static void check(boolean b, String message) { if (!b) throw new AssertionError(message); }
    private static byte[] bytes(String name) throws IOException {
        try (InputStream in = ModelCacheMixinIntegrationTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1;) out.write(buf, 0, n); return out.toByteArray();
        }
    }
    private static void annotation(AnnotationNode annotation, Map<String, String> renames) {
        if (annotation.values == null) return;
        for (int i = 1; i < annotation.values.size(); i += 2) annotation.values.set(i, value(annotation.values.get(i), renames));
    }
    @SuppressWarnings("unchecked") private static Object value(Object v, Map<String, String> renames) {
        if (v instanceof AnnotationNode) annotation((AnnotationNode) v, renames);
        else if (v instanceof List) {
            List<Object> list = (List<Object>) v;
            for (int i = 0; i < list.size(); i++) list.set(i, value(list.get(i), renames));
        } else if (v instanceof String) for (Map.Entry<String, String> entry : renames.entrySet())
            v = ((String) v).replace(entry.getKey(), entry.getValue()).replace(entry.getKey().replace('/', '.'), entry.getValue().replace('/', '.'));
        return v;
    }

    private static class Resources implements IResourceManager {
        String model; boolean missing; int modelBytes, blockBytes;
        public Set<String> getResourceDomains() { return Collections.singleton("test"); }
        public IResource getResource(ResourceLocation loc) throws IOException {
            if (missing || !loc.equals(resolved)) throw new FileNotFoundException(loc.toString());
            return resource(loc, model, false);
        }
        public List<IResource> getAllResources(ResourceLocation loc) {
            return Arrays.asList(resource(loc, "{\"variants\":{\"normal\":{\"model\":\"test:a\"}}}", true),
                    resource(loc, "{\"variants\":{\"extra\":{\"model\":\"test:b\"}}}", true));
        }
        private IResource resource(ResourceLocation location, String json, boolean block) {
            return new IResource() {
                public ResourceLocation getResourceLocation() { return location; }
                public InputStream getInputStream() { return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)) {
                    public synchronized int read(byte[] b, int off, int len) { int n = super.read(b, off, len); if (n > 0) { if (block) blockBytes += n; else modelBytes += n; } return n; }
                }; }
                public boolean hasMetadata() { return false; }
                public <T extends IMetadataSection> T getMetadata(String section) { return null; }
                public String getResourcePackName() { return "test-pack"; }
                public void close() {}
            };
        }
    }
}
