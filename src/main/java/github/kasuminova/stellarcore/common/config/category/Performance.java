package github.kasuminova.stellarcore.common.config.category;

import net.minecraftforge.common.config.Config;

@SuppressWarnings("CanBeFinal")
public class Performance {

    @Config.LangKey("stellar_core.config.performance.vanilla")
    @Config.Name("Vanilla")
    public final Vanilla vanilla = new Vanilla();

    @Config.LangKey("stellar_core.config.performance.forge")
    @Config.Name("Forge")
    public final Forge forge = new Forge();

    /** These three startup options are the producers for StellarUnpackedDataPool. */
    public boolean usesQuadDataPools() {
        return vanilla.bakedQuadVertexDataCanonicalization || forge.unpackedBakedQuadDataCanonicalization
                || forge.unpackedBakedQuadVertexDataCanonicalization;
    }

    @Config.LangKey("stellar_core.config.performance.appliedEnergistics")
    @Config.Name("AppliedEnergistics")
    public final AppliedEnergistics appliedEnergistics = new AppliedEnergistics();

    @Config.LangKey("stellar_core.config.performance.astralSorcery")
    @Config.Name("AstralSorcery")
    public final AstralSorcery astralSorcery = new AstralSorcery();

    @Config.LangKey("stellar_core.config.performance.avaritia")
    @Config.Name("Avaritia")
    public final Avaritia avaritia = new Avaritia();

    @Config.LangKey("stellar_core.config.performance.biomesOPlenty")
    @Config.Name("BiomesOPlenty")
    public final BiomesOPlenty biomesOPlenty = new BiomesOPlenty();

    @Config.LangKey("stellar_core.config.performance.enderUtilities")
    @Config.Name("EnderUtilities")
    public final EnderUtilities enderUtilities = new EnderUtilities();

    @Config.LangKey("stellar_core.config.performance.extraBotany")
    @Config.Name("ExtraBotany")
    public final ExtraBotany extraBotany = new ExtraBotany();

    @Config.LangKey("stellar_core.config.performance.bloodMagic")
    @Config.Name("BloodMagic")
    public final BloodMagic bloodMagic = new BloodMagic();

    @Config.LangKey("stellar_core.config.performance.botania")
    @Config.Name("Botania")
    public final Botania botania = new Botania();

    @Config.LangKey("stellar_core.config.performance.chisel")
    @Config.Name("Chisel")
    public final Chisel chisel = new Chisel();

    @Config.LangKey("stellar_core.config.performance.ctm")
    @Config.Name("CTM")
    public final CTM ctm = new CTM();

    @Config.LangKey("stellar_core.config.performance.cucumber")
    @Config.Name("Cucumber")
    public final Cucumber cucumber = new Cucumber();

    @Config.LangKey("stellar_core.config.performance.customLoadingScreen")
    @Config.Name("CustomLoadingScreen")
    public final CustomLoadingScreen customLoadingScreen = new CustomLoadingScreen();

    @Config.LangKey("stellar_core.config.performance.ebWizardry")
    @Config.Name("EBWizardry")
    public final EBWizardry ebWizardry = new EBWizardry();

    @Config.LangKey("stellar_core.config.performance.enderCore")
    @Config.Name("EnderCore")
    public final EnderCore enderCore = new EnderCore();

    @Config.LangKey("stellar_core.config.performance.enderIO")
    @Config.Name("EnderIO")
    public final EnderIO enderIO = new EnderIO();

    @Config.LangKey("stellar_core.config.performance.enderIOConduits")
    @Config.Name("EnderIOConduits")
    public final EnderIOConduits enderIOConduits = new EnderIOConduits();

    @Config.LangKey("stellar_core.config.performance.fluxNetworks")
    @Config.Name("FluxNetworks")
    public final FluxNetworks fluxNetworks = new FluxNetworks();

    @Config.LangKey("stellar_core.config.performance.ftbLib")
    @Config.Name("FTBLib")
    public final FTBLib ftbLib = new FTBLib();

    @Config.LangKey("stellar_core.config.performance.ftbQuests")
    @Config.Name("FTBQuests")
    public final FTBQuests ftbQuests = new FTBQuests();

    @Config.LangKey("stellar_core.config.performance.industrialCraft2")
    @Config.Name("IndustrialCraft2")
    public final IndustrialCraft2 industrialCraft2 = new IndustrialCraft2();

    @Config.LangKey("stellar_core.config.performance.inGameInfoXML")
    @Config.Name("InGameInfoXML")
    public final InGameInfoXML inGameInfoXML = new InGameInfoXML();

    @Config.LangKey("stellar_core.config.performance.immersiveEngineering")
    @Config.Name("ImmersiveEngineering")
    public final ImmersiveEngineering immersiveEngineering = new ImmersiveEngineering();

    @Config.LangKey("stellar_core.config.performance.journeyMap")
    @Config.Name("JourneyMap")
    public final JourneyMap journeyMap = new JourneyMap();

    @Config.LangKey("stellar_core.config.performance.libNine")
    @Config.Name("LibNine")
    public final LibNine libNine = new LibNine();

    @Config.LangKey("stellar_core.config.performance.mekanism")
    @Config.Name("Mekanism")
    public final Mekanism mekanism = new Mekanism();

    @Config.LangKey("stellar_core.config.performance.nuclearCraftOverhauled")
    @Config.Name("NuclearCraftOverhauled")
    public final NuclearCraftOverhauled nuclearCraftOverhauled = new NuclearCraftOverhauled();

    @Config.LangKey("stellar_core.config.performance.tConstruct")
    @Config.Name("TConstruct")
    public final TConstruct tConstruct = new TConstruct();

    @Config.LangKey("stellar_core.config.performance.touhouLittleMaid")
    @Config.Name("TouhouLittleMaid")
    public final TouhouLittleMaid tlm = new TouhouLittleMaid();

    public static class Vanilla {

        @Config.Comment("(Client Performance) Reuse GeckoLib dirty trackers within nested and exception-safe animation calls, without retaining bones between calls.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.geckoAnimationTrackers")
        @Config.Name("GeckoAnimationTrackers")
        public boolean geckoAnimationTrackers = true;

        @Config.Comment("(Client Performance) Reuse GeckoLib bone axis queues and sample keyframes without temporary keyframe-location objects.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.geckoAnimationQueues")
        @Config.Name("GeckoAnimationQueues")
        public boolean geckoAnimationQueues = true;

        @Config.Comment("(Load Time) Reuse domain prefixes while scanning GeckoLib animation and model resources without changing discovery order.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.geckoResourceScan")
        @Config.Name("GeckoResourceScan")
        public boolean geckoResourceScan = true;

        @Config.Comment("(Memory) Start the global and tile-entity tessellators at 64 KiB each; normal BufferBuilder growth is preserved.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.tessellatorInitialCapacity")
        @Config.Name("TessellatorInitialCapacity")
        public boolean tessellatorInitialCapacity = true;

        @Config.Comment("(Memory) Start the texture upload buffer at 256 KiB and upload complete row slices; wide textures grow the buffer. Disabled with OptiFine.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.textureUploadBuffer")
        @Config.Name("TextureUploadBuffer")
        public boolean textureUploadBuffer = true;

        @Config.Comment({
            "(Client Performance) Cull vanilla-style particle quads wholly outside the current view frustum.",
            "Uses render size and interpolated position; custom particle renderers retain their own geometry.",
            "Particle spawning and ticking are unchanged."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.particleCulling")
        @Config.Name("ParticleCulling")
        public boolean particleCulling = true;

        @Config.Comment({
                "(Client Performance | Experimental) A feature from Patcher mod, using protocol CC-BY-NC-SA 4.0, if there are any copyright issues, please contact me to remove it.",
                "Dramatically improves performance by limiting the HUD to a specified FPS, may not be compatible with older devices.",
                "May perform strangely with some HUD Mods."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.hudCaching")
        @Config.Name("HudCaching")
        public boolean hudCaching = false;

        @Config.Comment("Select a restricted HUD FPS that is only valid when HudCaching is enabled.")
        @Config.RangeInt(min = 5, max = 240)
        @Config.LangKey("stellar_core.config.performance.vanilla.hudCachingFPSLimit")
        @Config.Name("HudCachingFPSLimit")
        public int hudCachingFPSLimit = 20;

        @Config.Comment({
                "Disable HudCaching in specified dimension IDs.",
                "Example: 0 for Overworld, -1 for Nether, 1 for The End.",
                "Use this to avoid render issues in dimensions with custom rendering."
        })
        @Config.Name("HudCachingDimensionBlacklist")
        public int[] hudCachingDimensionBlacklist = {};

        @Config.Comment({
                "(Client Performance | Experimental) A feature that helps speed up game loading by modifying the model loader's code to enable parallel loading capabilities (5s ~ 40s faster).",
                "Incompatible with some mod's models because they use their own model loader, if you encounter a missing model, please report it to the StellarCore author for manual compatibility.",
                "Compatible model loader: CTM，LibNine，TConstruct",
                "Contrary to VintageFix's DynamicResource functionality and therefore incompatible, you can only choose one."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.parallelModelLoader")
        @Config.Name("ParallelModelLoader")
        public boolean parallelModelLoader = true;

        @Config.Comment({
                "(Client Performance) Clearing the cache after loading a model, significantly reduce memory usage.",
                "But it may cause some mod's models to be messed up after reloading ResourcePacks,",
                "Turning this option off will use more memory.",
                "If you installed FoamFix, FoamFix does the same thing but StellarCore is faster, you may need to turn off the `wipeModelCache` option in foamfix.cfg."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.wipeModelCache")
        @Config.Name("WipeModelCache")
        public boolean wipeModelCache = true;

        @Config.Comment({
                "Predefined blacklist entries shipped by StellarCore.",
                "These entries are merged with ParallelModelLoaderBlackList.",
                "Remove them only if you are sure the loader is thread-safe in your modpack."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.parallelModelLoaderBlackListPredefined")
        @Config.Name("ParallelModelLoaderBlackListPredefined")
        public String[] parallelModelLoaderBlackListPredefined = {
                // Immersive Engineering (0.12-98) custom loaders
                "blusunrize.immersiveengineering.client.models.obj.IEOBJLoader",
                "blusunrize.immersiveengineering.client.models.multilayer.MultiLayerLoader",
                "blusunrize.immersiveengineering.client.models.smart.ConnLoader",
                "blusunrize.immersiveengineering.client.models.smart.FeedthroughLoader",
                "blusunrize.immersiveengineering.client.models.ModelConfigurableSides$Loader",
                // Electroblob's Wizardry (4.3.14) custom loader
                "electroblob.wizardry.client.model.ModelLoaderBookshelf",
        };

        @Config.Comment({
                "Additional blacklist entries. Merged with ParallelModelLoaderBlackListPredefined.",
                "Defining which ModelLoader cannot be safely asynchronized to allow StellarCore to load models",
                "using a synchronous approach, usually requires no modification to it."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.parallelModelLoaderBlackList")
        @Config.Name("ParallelModelLoaderBlackList")
        public String[] parallelModelLoaderBlackList = {};

        @Config.Comment({
                "(Client Performance | Experimental) An feature that uses parallel loading of texture files, improved game loading speed.",
                "If you get a crash when installing with VintageFix, turn this feature off, or turn off the mixins.texturemap option for VintageFix."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.parallelTextureLoad")
        @Config.Name("ParallelTextureLoad")
        public boolean parallelTextureLoad = false;

        @Config.Comment("Read a standard atlas PNG and its metadata from one resource during parallel texture loading.")
        @Config.LangKey("stellar_core.config.performance.vanilla.singleReadAtlasPng")
        @Config.Name("SingleReadAtlasPng")
        public boolean singleReadAtlasPng = true;

        @Config.Comment("(Client Performance) Improve the Map data structures of StateMapperBase to make them faster (~30%).")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.stateMapperBaseImprovements")
        @Config.Name("StateMapperBaseImprovements")
        public boolean stateMapperBase = true;

        @Config.Comment({
                "(Client Performance | Experimental) Cache multipart selector predicates by BlockStateContainer identity.",
                "The cache is scoped to each Selector instance and does not cache predicate application results."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.selectorPredicateCache")
        @Config.Name("SelectorPredicateCache")
        public boolean selectorPredicateCache = false;

        @Config.Comment("(Server Performance) Modified the data structure of capturedBlockSnapshots to a LinkedList to help improve insertion and deletion performance.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.capturedBlockSnapshotsImprovements")
        @Config.Name("CapturedBlockSnapshotsImprovements")
        public boolean capturedBlockSnapshots = false;

        @Config.Comment({
                "(Client/Server Performance) Use long instead of BlockPos to store TileEntities, optimising memory usage and potentially improving performance.",
                "Conflicts with UniversalTweaks - 'Tile Entity Map' options and StellarCore maybe overrides them."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.chunkTileEntityMapImprovements")
        @Config.Name("ChunkTileEntityMapImprovements")
        public boolean chunkTEMap = false;

        @Config.Comment("(Client/Server Performance | Experimental) Cache the TileEntity state of the IBlockState in a chunk to improve performance.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.chunkTileEntityCache")
        @Config.Name("ChunkTileEntityCache")
        public boolean chunkTECache = false;

        @Config.Comment("(Client/Server Performance) Improving Chunk Performance with Improved Data Structures.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.chunkTileEntityQueueImprovements")
        @Config.Name("ChunkTileEntityQueueImprovements")
        public boolean chunkTEQueue = true;

        @Config.Comment("(Server Performance) Improving the performance of ClassInheritanceMultiMap (up to ~40%).")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.classInheritanceMultiMapImprovements")
        @Config.Name("ClassInheritanceMultiMapImprovements")
        public boolean classMultiMap = true;

        @Config.Comment("(Server Performance) Improving EntityTracker Performance with Improved Data Structures.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.entityTrackerImprovements")
        @Config.Name("EntityTrackerImprovements")
        public boolean entitytracker = true;

        @Config.Comment("(Server Performance) Include Y distance checks when tracking entities.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.entityTrackerIncludeY")
        @Config.Name("EntityTrackerIncludeY")
        public boolean entitytrackerIncludeY = false;

        @Config.Comment("(Server Performance) Improving WorldServer#getPendingBlockUpdates Performance with Improved Data Structures.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.worldServerGetPendingBlockUpdatesImprovements")
        @Config.Name("WorldServerGetPendingBlockUpdatesImprovements")
        public boolean worldServerGetPendingBlockUpdates = true;

        @Config.Comment("(Client Performance) Improving PropertyEnum#hashCode Performance with hashCode cache.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.propertyEnumHashCodeCache")
        @Config.Name("PropertyEnumHashCodeCache")
        public boolean propertyEnumHashCodeCache = true;

        @Config.Comment("(Client/Server Performance) Optimize BoundingBox intersect check.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.boundingBoxIntersectCheck")
        @Config.Name("BoundingBoxIntersectCheck")
        public boolean boundingBoxIntersectCheck = true;

        @Config.Comment("(Server Performance) Improving BlockStateContainer$BlockStateImplementation#hashCode Performance with hashCode cache.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.blockStateImplementationHashCodeCache")
        @Config.Name("BlockStateImplementationHashCodeCache")
        public boolean blockStateImplementationHashCodeCache = true;

        @Config.Comment({
                "(Client/Server Performance) Improve the data structure of NBTTagCompound and NBTTagList and optimise the performance of matching, fetching and copying.",
                "May conflict with other mods optimised for NBT.",
                "Known to conflict with CensoredASM's `optimizeNBTTagCompoundBackingMap` and `nbtBackingMapStringCanonicalization` option.",
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.nbtTagImprovements")
        @Config.Name("NBTTagImprovements")
        public boolean nbtTag = true;

        @Config.Comment({
                "(Client/Server Performance) Cache constants -32768 - 32767 of NBTTagByte, NBTTagInt, NBTTagLong, NBTTagFloat, NBTTagDouble using constant pool.",
                "Like IntegerCache in the JVM, improves memory usage and reduces object creation overhead.",
                "Note: Some mods may not comply with the specification causing NBTBase to be loaded prematurely, so there may be a higher probability of problems with this feature.",
                "Incompatible with old version of Quark (< r1.6-189), which modifies the bytecode of the NBTTag class too early.",
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.nbtPrimitiveConstantsPool")
        @Config.Name("NBTPrimitiveConstantsPool")
        public boolean nbtPrimitiveConstantsPool = true;

        @Config.Comment({
                "(Client/Server Performance | Experimental) Asynchronous loading of ItemStack's Capability to improve performance.",
                "Conflict with CensoredASM's `delayItemStackCapabilityInit` option.",
                "Deprecated: unstable, use at your own risk."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.asyncItemStackCapabilityInit")
        @Config.Name("AsyncItemStackCapabilityInit")
        public boolean asyncItemStackCapabilityInit = false;

        @Config.Comment("(Client/Server Performance | Experimental) Replaces the internal default ArrayList of NonNullList with an ObjectArrayList (may not work).")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.nonNullListImprovements")
        @Config.Name("NonNullListImprovements")
        public boolean nonNullList = true;

        @Config.Comment("(Client Performance) As the configuration name says, use at your own risk.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.noGLError")
        @Config.Name("NoGLError")
        public boolean noGlError = false;

        @Config.Comment({
                "(Client Performance | Sodium Feature) Making all immediate chunk updates always deferred helps improve intermittent ",
                "low FPS conditions, but potentially leads to rendering delays."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.alwaysDeferChunkUpdates")
        @Config.Name("AlwaysDeferChunkUpdates")
        public boolean alwaysDeferChunkUpdates = false;

        @Config.Comment({
                "(Client Performance) Enabling Stitcher caching improves the game loading speed.",
                "The main principle is to cache the Stitcher's splicing results and save them to the hard drive for next time reading, so",
                "you need to pre-launch the game once before you can see the effect.",
                "Not compatible with VintageFix's DynamicResource, but should work well with VintageFix's TurboStitcher."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.stitcherCache")
        @Config.Name("StitcherCache")
        public boolean stitcherCache = false;

        @Config.Comment({
                "(Client Performance) Caches the state of existence of each resource file in the ResourcePack,",
                "improve the speed of model loading, if you encounter the game can not be loaded or display anomaly, turn off this option."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.resourceExistStateCache")
        @Config.Name("ResourceExistStateCache")
        public boolean resourceExistStateCache = true;

        @Config.Comment("Skip per-path miss caching when every mutable resource pack already covers the namespace.")
        @Config.LangKey("stellar_core.config.performance.vanilla.skipCoveredResourceNamespaces")
        @Config.Name("SkipCoveredResourceNamespaces")
        public boolean skipCoveredResourceNamespaces = true;

        @Config.Comment({
                "(Client Performance | Experimental) Pre-scan directory-based resource packs to build an existence index,",
                "reducing Windows/NTFS File.exists/isFile overhead during model/texture loading.",
                "Only effective when ResourceExistStateCache is enabled."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.directoryResourcePackIndex")
        @Config.Name("DirectoryResourcePackIndex")
        public boolean directoryResourcePackIndex = true;

        @Config.Comment({
                "(Client Performance | Experimental) Pre-scan archive-based resource packs (mod jars, zipped packs)",
                "to build a complete entry-name index, so resource lookups no longer contend for the ZipFile monitor",
                "during model/texture loading.",
                "Only effective when ResourceExistStateCache is enabled."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.archiveResourcePackIndex")
        @Config.Name("ArchiveResourcePackIndex")
        public boolean archiveResourcePackIndex = true;

        @Config.Comment({
                "(Client/Server Performance) Reuse random-tick buffers, select candidates in parallel, and run block callbacks on the server thread.",
                "Note: Possibly affecting the random logic of the original game."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.parallelRandomBlockTicker")
        @Config.Name("ParallelRandomBlockTicker")
        public boolean parallelRandomBlockTicker = false;

        @Config.Comment("(Client/Server Performance) Improved `World#isValid` judgement performance while preserving World build-height checks, minor performance improvements.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.worldBlockPosJudgement")
        @Config.Name("WorldBlockPosJudgement")
        public boolean worldBlockPosJudgement = true;

        @Config.RequiresMcRestart
        @Config.Comment("(Client Performance) Improved BlockPart data structure, improve memory usage with a more efficient map.")
        @Config.LangKey("stellar_core.config.performance.vanilla.blockPartDataStructureImprovements")
        @Config.Name("BlockPartDataStructureImprovements")
        public boolean blockPartDataStructure = true;

        @Config.RequiresMcRestart
        @Config.Comment({
                "(Client Performance) Modify the data structure of ModelBlock's textures map to improve performance and reduce memory usage.",
                "This feature requires CensoredASM mod.",
                "Known to be incompatible with DynamicTrees."
        })
        @Config.LangKey("stellar_core.config.performance.vanilla.modelBlockStringCanonicalization")
        @Config.Name("ModelBlockStringCanonicalization")
        public boolean modelBlockStringCanonicalization = false;

        @Config.Comment({
                "(Client Performance | Experimental) Deduplicate vertexData array to optimise memory usage.",
                "Works in most cases, but may cause rendering issues with models in some mods."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.bakedQuadVertexDataCanonicalization")
        @Config.Name("BakedQuadVertexDataCanonicalization")
        public boolean bakedQuadVertexDataCanonicalization = false;

        @Config.Comment({
                "(Client Performance | Experimental) BakedQuad deduplication of SimpleBakedModel to optimise memory usage.",
                "Works in most cases, but may cause rendering issues with models in some mods."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.simpleBakedModelCanonicalization")
        @Config.Name("SimpleBakedModelCanonicalization")
        public boolean simpleBakedModelCanonicalization = false;

        @Config.Comment({
                "(Client Performance | Experimental) Replace packed UnpackedBakedQuad objects after their unpacked data has been dropped.",
                "Disabled by default because it trades model loading work for a smaller object footprint."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.compactPackedUnpackedBakedQuads")
        @Config.Name("CompactPackedUnpackedBakedQuads")
        public boolean compactPackedUnpackedBakedQuads = false;

        @Config.Comment("(Client Performance) Deduplicate BlockFaceUV `uvs` array to optimise memory usage.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.blockFaceUVsCanonicalization")
        @Config.Name("BlockFaceUVsCanonicalization")
        public boolean blockFaceUVsCanonicalization = true;

        @Config.Comment({
                "(Client/Server Performance) Deduplicate internal strings of ResourceLocation to reduce memory usage.",
                "When installed with CensoredASM, turn off the `resourceLocationCanonicalization` feature of CensoredASM.",
                "StellarCore already has backend integration for it.",
                "Note: This feature may have a large impact on load times."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.resourceLocationCanonicalization")
        @Config.Name("ResourceLocationCanonicalization")
        public boolean resourceLocationCanonicalization = true;

        @Config.Comment({
                "(Client/Server Performance) ResourceLocationCanonicalization Available when enabled, makes the operation process asynchronous,",
                "dramatically reduces the impact on startup time, but uses more memory (mainly in client model loading, very much more memory) during loading,",
                "and the memory returns to normal after loading is complete."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.vanilla.resourceLocationCanonicalizationAsync")
        @Config.Name("ResourceLocationCanonicalizationAsync")
        public boolean resourceLocationCanonicalizationAsync = false;

    }

    public static class Forge {

        @Config.Comment("(Load Time | Memory) Parse language files without per-line lists or unnecessary format matchers, preserving Forge escaped properties.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.languageLoading")
        @Config.Name("LanguageLoading")
        public boolean languageLoading = true;

        @Config.Comment("(Memory) Release the 16 MiB upload buffer after the splash thread finishes, restoring it if splash starts again.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.releaseSplashUploadBuffer")
        @Config.Name("ReleaseSplashUploadBuffer")
        public boolean releaseSplashUploadBuffer = true;

        @Config.Comment({
            "(Client Memory) Start per-item metadata maps at one entry instead of allocating space for 16.",
            "Maps retain their normal fastutil type and grow for items with more metadata variants."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.itemModelMesherCapacity")
        @Config.Name("ItemModelMesherCapacity")
        public boolean itemModelMesherCapacity = true;

        @Config.Comment({
                "(Client/Server Performance) ASMDataTable Annotation Map builds use half of the CPU instead of all of it,",
                "helping to improve the computer freezing problem at game startup, but potentially causing the game to take longer to load."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.asmDataTableCPUUsageImprovements")
        @Config.Name("ASMDataTableCPUUsageImprovements")
        public boolean asmDataTable = false;

        @Config.Comment("(Client/Server Performance) Improved performance of ASMModParser in parsing bytecode, improved startup speed (~1 ~ 5 seconds).")
        @Config.LangKey("stellar_core.config.performance.forge.asmModParserImprovements")
        @Config.Name("ASMModParserImprovements")
        public boolean asmModParser = true;

        @Config.Comment("(Client/Server Performance) ChunkManager optimisation, improves performance in more player environments.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.chunkManager")
        @Config.Name("ChunkManager")
        public boolean chunkManager = true;

        @Config.Comment("(Server Performance) After Forge's clumping threshold, only track changed sections instead of individual block coordinates.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.coalesceChunkBlockChanges")
        @Config.Name("CoalesceChunkBlockChanges")
        public boolean coalesceChunkBlockChanges = true;

        @Config.Comment({
                "(Client Performance | Experimental) Deduplicate unpackedData array to optimise memory usage, with significant optimisation for some mods.",
                "Works in most cases, but may cause rendering issues with models in some mods."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.unpackedBakedQuadDataCanonicalization")
        @Config.Name("UnpackedBakedQuadDataCanonicalization")
        public boolean unpackedBakedQuadDataCanonicalization = false;

        @Config.Comment({
                "Adjust the optimisation level of the `UnpackedBakedQuadDataCanonicalization` option, the higher the level",
                "the better the results but the higher the probability of encountering problems, normally a setting of 2 is sufficient...",
                "Higher levels consume more CPU performance.",
                "This option can be adjusted while the game is running, but restarting the game is highly recommended."
        })
        @Config.SlidingOption
        @Config.RequiresMcRestart
        @Config.RangeInt(min = 1, max = 3)
        @Config.LangKey("stellar_core.config.performance.forge.unpackedBakedQuadDataCanonicalizationLevel")
        @Config.Name("UnpackedBakedQuadDataCanonicalizationLevel")
        public int unpackedBakedQuadDataCanonicalizationLevel = 1;

        @Config.Comment({
                "(Client Performance | Experimental) Pack UnpackedBakedQuad into vertexData at construction,",
                "intern the packed int[] and drop the unpacked float[][][] immediately.",
                "Packed pipe() follows LightUtil.putBakedQuad and preserves the homogeneous position coordinate.",
                "Works in most cases, but may cause rendering issues with models in some mods."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.unpackedBakedQuadVertexDataCanonicalization")
        @Config.Name("UnpackedBakedQuadVertexDataCanonicalization")
        public boolean unpackedBakedQuadVertexDataCanonicalization = true;

        @Config.Comment("When writing to Capability's NBT, if the returned NBT is empty, no content is written, which may help improve performance.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.deallocateEmptyCapabilityNBT")
        @Config.Name("DeallocateEmptyCapabilityNBT")
        public boolean deallocateEmptyCapabilityNBT = true;

        @Config.Comment({
                "(Client/Server Performance) Replace OreDictionary's boxed collections with fastutil primitive ones",
                "(name -> id map, stack hash -> ore id lists) and rewrite the hot methods to work on int directly.",
                "Removes Integer boxing and array unboxing from getOreID/getOreIDs/rebakeMap.",
                "Disable this if another mod reflects on OreDictionary's internal field types."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.oreDictionaryPrimitiveCollections")
        @Config.Name("OreDictionaryPrimitiveCollections")
        public boolean oreDictionary = true;

        @Config.Comment({
                "(Client Performance) Share the IModel produced by OBJModel.process/retexture when the same model is",
                "processed with the same arguments again, instead of building an equal copy every time.",
                "Forge asks every blockstate variant to process+retexture its model, so a single .obj referenced by N",
                "variants yields N identical IModels. Only object identity changes, never the model itself."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.objModelVariantCache")
        @Config.Name("ObjModelVariantCache")
        public boolean objModelVariantCache = true;

        @Config.Comment({
                "(Client Performance) Share the IBakedModel produced by OBJModel.bake for the same model state.",
                "Only has an effect together with ObjModelVariantCache: without shared IModels every bake call has its",
                "own receiver and the cache never hits. Only object identity changes, never the model itself."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.objModelBakeCache")
        @Config.Name("ObjModelBakeCache")
        public boolean objModelBakeCache = true;

        @Config.Comment({
                "(Client Performance) The same idea for the vanilla JSON model wrapper",
                "(net.minecraftforge.client.model.ModelLoader$VanillaModelWrapper.retexture): a blockstate variant that",
                "overrides \"textures\" otherwise gets a fully copied ModelBlock, elements and face maps for every variant.",
                "Only object identity changes, never the model itself."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.vanillaModelVariantCache")
        @Config.Name("VanillaModelVariantCache")
        public boolean vanillaModelVariantCache = true;

        @Config.Comment({
                "(Client Performance | Experimental) Cache raw vanilla JSON model bytes to disk, so subsequent",
                "game restarts with the same mod list can skip the resource-pack scan + JSON parse for vanilla-",
                "format models. Snapshot stores SHA-256 of model + armature JSON and re-validates against the live",
                "resource manager at load time, so toggling resource packs (which overrides models per-file) is",
                "still picked up correctly. Mod updates invalidate the whole file because the cache file name is",
                "keyed on a fingerprint of the mod list.",
                "Only pure-vanilla JSON models are cached; OBJ / B3D / CTM / custom loaders are untouched.",
                "The first run with this feature enabled populates the cache; speedup is visible from the second run."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.forge.vanillaModelDiskCache")
        @Config.Name("VanillaModelDiskCache")
        public boolean vanillaModelDiskCache = true;

    }

    public static class AstralSorcery {

        @Config.Comment("(Server Performance) Add optional updates to the block to improve network bandwidth usage.")
        @Config.LangKey("stellar_core.config.performance.astralSorcery.tileNetworkSkyboundImprovements")
        @Config.Name("TileNetworkSkyboundImprovements")
        public boolean tileNetworkSkybound = true;

    }

    public static class Avaritia {

        @Config.Comment("(Server Performance) Removing some unnecessary Server to Client synchronization helps ease network bandwidth usage.")
        @Config.LangKey("stellar_core.config.performance.avaritia.tileBaseImprovements")
        @Config.Name("TileBaseImprovements")
        public boolean tileBase = true;

        @Config.Comment("(Client / Server Performance) Speed up recipe loading with parallel loading.")
        @Config.LangKey("stellar_core.config.performance.avaritia.avaritiaRecipeManagerImprovements")
        @Config.Name("AvaritiaRecipeManagerImprovements")
        public boolean avaritiaRecipeManager = true;

    }

    public static class BiomesOPlenty {

        @Config.Comment("(Client/Server Performance) Block them from doing network operations in the main thread.")
        @Config.LangKey("stellar_core.config.performance.biomesOPlenty.trailManagerAsync")
        @Config.Name("TrailManagerAsync")
        public boolean trailManager = true;

    }

    public static class AppliedEnergistics {

        @Config.Comment({
                "(Client/Server Performance) Allocate ItemList's per-item variant record map with a small initial capacity.",
                "AE2 builds one Reference2ObjectOpenHashMap per (ItemList, Item) pair, and fastutil's no-arg constructor",
                "reserves 16 entries, i.e. two 32-element arrays for a map that almost always holds a single entry."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.appliedEnergistics.smallVariantRecordMap")
        @Config.Name("SmallVariantRecordMap")
        public boolean smallVariantRecordMap = true;

    }

    public static class Cucumber {

        @Config.Comment("(Client/Server Performance) Block them from doing network operations in the main thread.")
        @Config.LangKey("stellar_core.config.performance.cucumber.vanillaPacketDispatcherImprovements")
        @Config.Name("VanillaPacketDispatcherImprovements")
        public boolean vanillaPacketDispatcher = false;

        @Config.Comment({
                "When a block is updated, how many players within range can receive its update?",
                "Only works if VanillaPacketDispatcherImprovements is enabled, and only works on mods that use the Cucumber lib."
        })
        @Config.LangKey("stellar_core.config.performance.cucumber.tileEntityUpdateRange")
        @Config.Name("TileEntityUpdateRange")
        public float tileEntityUpdateRange = 16F;

    }

    public static class EnderUtilities {

        @Config.Comment("(Memory) Compose Nullifier item models from baked geometry without retaining the model loader or unbaked model tables.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.enderUtilities.nullifierModel")
        @Config.Name("NullifierModel")
        public boolean nullifierModel = true;

        @Config.Comment("(Server Performance) Improvements to the way UtilItemModular loads items to slightly improve performance.")
        @Config.LangKey("stellar_core.config.performance.enderUtilities.utilItemModularImprovements")
        @Config.Name("UtilItemModularImprovements")
        public boolean utilItemModular = true;

    }

    public static class ExtraBotany {

        @Config.Comment("(Client/Server Performance) Block them from doing network operations in the main thread.")
        @Config.LangKey("stellar_core.config.performance.extraBotany.persistentVariableHandlerAsync")
        @Config.Name("PersistentVariableHandlerAsync")
        public boolean persistentVariableHandler = true;

    }

    public static class BloodMagic {

        @Config.Comment("(Server Performance) Removing some unnecessary Server to Client synchronization helps ease network bandwidth usage.")
        @Config.LangKey("stellar_core.config.performance.bloodMagic.bloodAltarImprovements")
        @Config.Name("BloodAltarImprovements")
        public boolean bloodAltar = true;

    }

    public static class Botania {

        @Config.Comment("(Server Performance) A feature with some side effects to make sparks use less performance through dynamic Tick acceleration.")
        @Config.LangKey("stellar_core.config.performance.botania.sparkEntityImprovements")
        @Config.Name("SparkEntityImprovements")
        public boolean sparkImprovements = false;

        @Config.Comment("(Server Performance) Improvements to the way Alf Portals work to slightly improve performance.")
        public boolean alfPortalImprovements = true;

        @Config.Comment("(Server Performance) Improvements to the way Pylons work to slightly improve performance.")
        public boolean pylonImprovements = true;

        @Config.Comment("(Server Performance) Improvements to the way Rune Altars work to slightly improve performance.")
        public boolean runeAltarImprovements = true;

        @Config.Comment({
                "What is the maximum working interval of the sparks? They will eventually be accelerated to 1 tick.",
                "Only works if SparkEntityImprovements is enabled."
        })
        @Config.RangeInt(min = 2, max = 60)
        @Config.LangKey("stellar_core.config.performance.botania.sparkMaxWorkDelay")
        @Config.Name("SparkMaxWorkDelay")
        public int sparkMaxWorkDelay = 20;

    }

    public static class Chisel {

        @Config.Comment({
                "(Server Performance) A feature with some side effects that improves the performance of Auto Chisel's recipe search",
                "and makes the interval between searches for recipes increase."
        })
        @Config.LangKey("stellar_core.config.performance.chisel.autoChiselImprovements")
        @Config.Name("AutoChiselImprovements")
        public boolean autoChiselImprovements = true;

        @Config.Comment({
                "What is the maximum recipe search interval of the Auto Chisels? They will eventually be accelerated to 20 tick.",
                "Only works if AutoChiselImprovements is enabled."
        })
        @Config.RangeInt(min = 20, max = 100)
        @Config.LangKey("stellar_core.config.performance.chisel.autoChiselMaxWorkDelay")
        @Config.Name("AutoChiselMaxWorkDelay")
        public int autoChiselMaxWorkDelay = 100;

    }

    public static class CTM {

        @Config.Comment({
                "(Client Performance | Experimental) A feature that loads CTM's Metadata data faster (~60%) using parallelStream,",
                "usually with few conflict issues. If enabling this feature causes a problem, please report it immediately."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.ctm.textureMetadataHandlerImprovements")
        @Config.Name("TextureMetadataHandlerImprovements")
        public boolean textureMetadataHandler = false;

    }

    public static class CustomLoadingScreen {

        @Config.Comment("(Client Performance) Clean up their mapping after the game has finished loading to improve memory usage.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.customLoadingScreen.textureCleanup")
        @Config.Name("TextureCleanup")
        public boolean splashProgress = true;

        @Config.Comment("(Recommend) (Client Performance) We'll never know why we have to wait an extra (20*5)ms for each module loaded.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.customLoadingScreen.modLoadingListenerImprovements")
        @Config.Name("ModLoadingListenerImprovements")
        public boolean modLoadingListener = true;

    }

    public static class EBWizardry {

        @Config.Comment({
                "(Server Performance) Improved event listening performance for DispenserCastingData, required mc restart.",
                "Incompatible with TickCentral mod, alternative optimisations are used when installing with this mod.",
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.ebWizardry.dispenserCastingDataImprovements")
        @Config.Name("DispenserCastingDataImprovements")
        public boolean dispenserCastingData = false;

    }

    public static class EnderCore {

        @Config.Comment({
                "(Server Performance) Improve the speed of matching materials such as items using caching and special data structures",
                "to improve the performance of EnderIO Machines overall, with a slight increase in memory usage."
        })
        @Config.LangKey("stellar_core.config.performance.enderCore.thingsImprovements")
        @Config.RequiresMcRestart
        @Config.Name("ThingsImprovements")
        public boolean things = true;

        @Config.Comment({
                "(Server Performance) Improve the speed of matching materials such as items using caching and special data structures",
                "to improve the performance of EnderIO Machines overall, with a slight increase in memory usage."
        })
        @Config.LangKey("stellar_core.config.performance.enderCore.oreThingImprovements")
        @Config.Name("OreThingImprovements")
        public boolean oreThing = true;

    }

    public static class EnderIO {

        @Config.Comment("(Load Time | Memory) Index alloy inputs as unordered item multisets instead of storing every input permutation.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.enderIO.alloyRecipeIndex")
        @Config.Name("AlloyRecipeIndex")
        public boolean alloyRecipeIndex = true;

        @Config.Comment("(Server Performance) Compare captured mob IDs without constructing CapturedMob objects or copying entity NBT for obelisk filters.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.enderIO.mobFilter")
        @Config.Name("MobFilter")
        public boolean mobFilter = true;

        @Config.Comment("(Server Performance) Removing some unnecessary parts to improve performance, may affect the use of the Profiler.")
        @Config.LangKey("stellar_core.config.performance.enderIO.itemToolsImprovements")
        @Config.Name("ItemToolsImprovements")
        public boolean itemTools = true;

        @Config.Comment("(Server Performance) Remove some unnecessary judgments to improve performance (may have side effects).")
        @Config.LangKey("stellar_core.config.performance.enderIO.tileEntityBaseImprovements")
        @Config.Name("TileEntityBaseImprovements")
        public boolean tileEntityBase = true;

        @Config.Comment("(Server Performance) Improve recipe search speed with caching.")
        @Config.LangKey("stellar_core.config.performance.enderIO.recipeImprovements")
        @Config.Name("RecipeImprovements")
        public boolean recipe = true;

        @Config.Comment("(Server Performance) Improve the performance of item determination in FarmerStation using caching (mainly related to the canPlant() method).")
        @Config.LangKey("stellar_core.config.performance.enderIO.farmerImprovements")
        @Config.Name("FarmerImprovements")
        public boolean commune = true;

        @Config.Comment("(Server Performance) Cache CapacitorKey#getLegacyName, which otherwise allocates a new lowercased String on every call.")
        @Config.LangKey("stellar_core.config.performance.enderIO.capacitorKeyLegacyNameCache")
        @Config.Name("CapacitorKeyLegacyNameCache")
        public boolean capacitorKeyLegacyNameCache = true;

    }

    public static class EnderIOConduits {

        @Config.Comment("(Server Performance) Removing some unnecessary parts to improve performance, may affect the use of the Profiler.")
        @Config.LangKey("stellar_core.config.performance.enderIOConduits.abstractConduitImprovements")
        @Config.Name("AbstractConduitImprovements")
        public boolean abstractConduit = true;

        @Config.Comment("(Server Performance) Removing some unnecessary parts to improve performance, may affect the use of the Profiler.")
        @Config.LangKey("stellar_core.config.performance.enderIOConduits.tileConduitBundleImprovements")
        @Config.Name("TileConduitBundleImprovements")
        public boolean tileConduitBundle = true;

        @Config.Comment("(Server Performance) Improved the hashCode() method of NetworkTankKey, which can improve the performance of the EnderIO Conduit Network.")
        @Config.LangKey("stellar_core.config.performance.enderIOConduits.networkTankKeyHashCodeCache")
        @Config.Name("NetworkTankKeyHashCodeCache")
        public boolean networkTankKeyHashCodeCache = true;

        @Config.Comment("(Server Performance) Improved some data structures, slight performance improvements.")
        @Config.LangKey("stellar_core.config.performance.enderIOConduits.enderLiquidConduitNetworkTankMap")
        @Config.Name("EnderLiquidConduitNetworkTankMap")
        public boolean enderLiquidConduitNetworkTankMap = true;

        @Config.Comment("(Server Performance | Experimental) Rewriting the eio conduit energy network computation logic to improve performance using multithreading.")
        @Config.LangKey("stellar_core.config.performance.enderIOConduits.networkPowerManagerImprovements")
        @Config.Name("NetworkPowerManagerImprovements")
        public boolean networkPowerManager = true;

    }

    public static class FluxNetworks {

        @Config.Comment("(Server Performance | Experimental) Rewriting the flux network calculation logic to improve performance using multithreading.")
        @Config.LangKey("stellar_core.config.performance.fluxNetworks.parallelNetworkCalculation")
        @Config.Name("ParallelNetworkCalculation")
        public boolean parallelNetworkCalculation = false;

        @Config.Comment("(Server Performance) Removing the secondary judgement of energy transfer may help improve performance.")
        @Config.LangKey("stellar_core.config.performance.fluxNetworks.connectionTransferImprovements")
        @Config.Name("ConnectionTransferImprovements")
        public boolean connectionTransfer = true;

    }

    public static class FTBLib {

        @Config.Comment("(Server Performance) Improved some of the judgments so that it doesn't consume a lot of time sending network packets.")
        @Config.LangKey("stellar_core.config.performance.ftbLib.invUtilsForceUpdateImprovements")
        @Config.Name("InvUtilsForceUpdateImprovements")
        public boolean invUtilForceUpdate = true;

    }

    public static class FTBQuests {

        @Config.Comment("(Server Performance) Improved performance of item quest checking (but may result in longer intervals between quest checks).")
        @Config.LangKey("stellar_core.config.performance.ftbQuests.questInventoryListenerImprovements")
        @Config.Name("QuestInventoryListenerImprovements")
        public boolean questInventoryListener = false;

    }

    public static class IndustrialCraft2 {

        @Config.RequiresMcRestart
        @Config.Comment("(Server Performance | Experimental) Rewriting the ic2 energy network computation logic to improve performance using multithreading.")
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.energyCalculatorLegImprovements")
        @Config.Name("EnergyCalculatorLegImprovements")
        public boolean energyCalculatorLeg = true;

        @Config.RequiresMcRestart
        @Config.Comment({
                "(Server Performance | Experimental) Select IC2 EnergyCalculatorLeg parallel mode.",
                "AUTO: Automatically choose a safe mode based on the loaded environment (e.g. uses SEMI_ASYNC when Galacticraft is loaded).",
                "FULL_ASYNC: Fully parallel. May crash with mods that are not thread-safe (e.g. Galacticraft).",
                "SEMI_ASYNC: Fallback parallel. Avoids calling external energy tiles' methods off-thread, improving compatibility at the cost of performance."
        })
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.energyCalculatorLegParallelMode")
        @Config.Name("EnergyCalculatorLegParallelMode")
        public EnergyCalculatorLegParallelMode energyCalculatorLegParallelMode = EnergyCalculatorLegParallelMode.AUTO;

        public enum EnergyCalculatorLegParallelMode {
            AUTO,
            FULL_ASYNC,
            SEMI_ASYNC
        }

        @Config.Comment("(Server Performance) Improved some data structures, slight performance improvements.")
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.gridDataImprovements")
        @Config.Name("GridDataImprovements")
        public boolean energyCalculatorLegGridData = true;

        @Config.Comment("(Server Performance) Improved some data structures, slight performance improvements.")
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.energyNetLocalImprovements")
        @Config.Name("EnergyNetLocalImprovements")
        public boolean energyNetLocal = true;

//        @Config.Comment("(Server Performance) Improve EnergyNetLocal#getIoTile and EnergyNetLocal#getSubTile fetching speed to optimise performance to some extent.")
//        @Config.Name("GetIoAndSubTileEnergyNetLocalImprovements")
//        public boolean getIoAndSubTile = true;

        @Config.Comment("(Server Performance) Improved some data structures, slight performance improvements.")
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.gridImprovements")
        @Config.Name("GridImprovements")
        public boolean grid = true;

        @Config.Comment("(Server Performance) Allows you to adjust the working speed of the Ejector / Pulling Module.")
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.itemUpgradeModuleImprovements")
        @Config.Name("ItemUpgradeModuleImprovements")
        public boolean itemUpgradeModule = false;

        @Config.Comment({
                "Work speed of Ejector / Pulling Module.",
                "Only works if ItemUpgradeModuleImprovements is enabled."
        })
        @Config.LangKey("stellar_core.config.performance.industrialCraft2.itemUpgradeModuleWorkDelay")
        @Config.Name("ItemUpgradeModuleWorkDelay")
        public int itemUpgradeModuleWorkDelay = 5;

    }

    public static class InGameInfoXML {

        @Config.Comment({
                "(Client Performance) Limit the rendering FPS of InGameInfoXML to significantly improve performance (similar to HUDCaching),",
                "may not be compatible with older devices."
        })
        @Config.LangKey("stellar_core.config.performance.inGameInfoXML.hudFramebuffer")
        @Config.Name("HUDFramebuffer")
        public boolean hudFrameBuffer = false;

        @Config.LangKey("stellar_core.config.performance.inGameInfoXML.hudfps")
        @Config.Name("HUDFPS")
        @Config.Comment("Select a restricted HUD FPS that is only valid when HUDFramebuffer is enabled.")
        @Config.RangeInt(min = 5, max = 60)
        public int hudFrameRate = 10;

    }

    public static class ImmersiveEngineering {

        @Config.Comment({
                "(Server Performance) Blocking the IE Mechanical Block from triggering a full block update when transferring energy may improve performance.",
                "But if strange block states appear try turning off this option."
        })
        @Config.LangKey("stellar_core.config.performance.immersiveEngineering.energyTransferNoUpdate")
        @Config.Name("EnergyTransferNoUpdate")
        public boolean energyTransferNoUpdate = true;

    }

    public static class JourneyMap {

        @Config.Comment("(Client Performance) JourneyMap chunk data access (ChunkMD). Only loads on JourneyMap 6.0+.")
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.journeyMap.mapperOptimizations")
        @Config.Name("MapperOptimizations")
        public boolean mapperOptimizations = true;

    }

    public static class LibNine {

        @Config.Comment({
                "(Client Performance) Cache the result of L9Models#isOfType to improve game loading speed.",
                "This feature requires Vanilla#ResourceExistStateCache option."
        })
        @Config.LangKey("stellar_core.config.performance.libNine.l9ModelsIsOfTypeCache")
        @Config.RequiresMcRestart
        @Config.Name("L9ModelsIsOfTypeCache")
        public boolean l9ModelsIsOfTypeCache = true;

    }

    public static class Mekanism {

        @Config.Comment({
                "(Server Performance) Performance improvements on data structures.",
                "MEKCEu already includes this feature, so installing MEKCEu will automatically disable it."
        })
        @Config.LangKey("stellar_core.config.performance.mekanism.pipeUtilsImprovements")
        @Config.Name("PipeUtilsImprovements")
        public boolean pipeUtils = true;

        @Config.Comment({
                "(Server Performance) Performance improvements on data structures.",
                "MEKCEu already includes this feature, so installing MEKCEu will automatically disable it."
        })
        @Config.LangKey("stellar_core.config.performance.mekanism.energyNetworkImprovements")
        @Config.Name("EnergyNetworkImprovements")
        public boolean energyNetwork = true;

        @Config.Comment({
                "(Server Performance) Performance improvements on data structures.",
                "MEKCEu already includes this feature, so installing MEKCEu will automatically disable it."
        })
        @Config.LangKey("stellar_core.config.performance.mekanism.frequencyImprovements")
        @Config.Name("FrequencyImprovements")
        public boolean frequency = true;

    }

    public static class NuclearCraftOverhauled {

        @Config.Comment({
                "(Server Performance) Improvements search performance of basic recipes.",
                "Requires disable processor.smart_processor_input option at nuclearcraft.cfg."
        })
        @Config.LangKey("stellar_core.config.performance.nuclearCraftOverhauled.basicRecipeSearchImprovements")
        @Config.Name("BasicRecipeSearchImprovements")
        public boolean basicRecipeImprovements = true;

    }

    public static class TConstruct {

        @Config.Comment("(Server Performance) Improvements in the search performance of Melting recipes.")
        @Config.LangKey("stellar_core.config.performance.tConstruct.meltingRecipeSearchImprovements")
        @Config.Name("MeltingRecipeSearchImprovements")
        public boolean meltingRecipeSearch = true;

        @Config.Comment("(Server Performance) Improvements in the search performance of Table Casing recipes.")
        @Config.LangKey("stellar_core.config.performance.tConstruct.tableCastingRecipeSearchImprovements")
        @Config.Name("TableCastingRecipeSearchImprovements")
        public boolean tableCastingSearch = true;

        @Config.Comment("(Server Performance) Improvements in the search performance of Basin Casing recipes.")
        @Config.LangKey("stellar_core.config.performance.tConstruct.basinCastingRecipeSearchImprovements")
        @Config.Name("BasinCastingRecipeSearchImprovements")
        public boolean basinCastingSearch = true;

        @Config.Comment("(Server Performance) Improvements in the search performance of Smeltery Alloy Casing recipes.")
        @Config.LangKey("stellar_core.config.performance.tConstruct.tileSmelteryAlloyRecipeSearchImprovements")
        @Config.Name("TileSmelteryAlloyRecipeSearchImprovements")
        public boolean tileSmelteryAlloyRecipeSearch = true;

        @Config.Comment("(Server Performance) Smeltery What is the maximum number of recipes that can be completed per tick?")
        @Config.RangeInt(min = 1, max = 100)
        @Config.LangKey("stellar_core.config.performance.tConstruct.tileSmelteryMaxAlloyRecipePerTick")
        @Config.Name("TileSmelteryMaxAlloyRecipePerTick")
        public int tileSmelteryMaxAlloyRecipePerTick = 5;

        @Config.Comment({
                "(Client Performance) Parallelizes the material texture generation of CustomTextureCreator, and",
                "precomputes the tool part base texture set to avoid repeated model lookups.",
                "TConstruct generates one sprite for every (base texture, material) pair inside its own",
                "TextureStitchEvent.Pre handler, which costs 7-15 seconds in large modpacks.",
                "Requires ResourceExistStateCache to be enabled, otherwise the parallel path is skipped."
        })
        @Config.RequiresMcRestart
        @Config.LangKey("stellar_core.config.performance.tConstruct.parallelMaterialTextureGen")
        @Config.Name("ParallelMaterialTextureGen")
        public boolean parallelMaterialTextureGen = true;

    }

    public static class TouhouLittleMaid {

        @Config.Comment("(Client Performance) Enable model data Canonicalization to improve TLM model memory usage.")
        @Config.RequiresMcRestart
        public boolean modelDataCanonicalization = true;

        @Config.Comment("(Client Performance) Enable TexturedQuadFloat data Canonicalization to improve TLM model memory usage.")
        @Config.RequiresMcRestart
        public boolean texturedQuadFloatCanonicalization = true;

    }

}
