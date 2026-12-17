package github.kasuminova.stellarcore.client.texture;

import github.kasuminova.stellarcore.common.util.LargeNBTUtils;
import github.kasuminova.stellarcore.common.util.StellarLog;
import github.kasuminova.stellarcore.mixin.minecraft.stitcher.AccessorStitcher;
import github.kasuminova.stellarcore.mixin.util.AccessorStitcherHolder;
import github.kasuminova.stellarcore.mixin.util.AccessorStitcherSlot;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class StitcherCache {

    private static final String CACHE_FILE_NAME = "config" + File.separator + "stellarcore_stitcher_cache_{}.dat";
    private static final Map<TextureMap, StitcherCache> CREATED_STITCHER_CACHE = new Reference2ObjectOpenHashMap<>();

    private static TextureMap activeMapToStitch = null;

    private final String name;
    private final File cacheFile;
    private final Map<String, Stitcher.Holder> holders = new Object2ObjectOpenHashMap<>();
    private final List<Stitcher.Slot> slots = new ObjectArrayList<>();
    private final List<Stitcher.Holder> rotatedForCache = new ObjectArrayList<>();
    private final TextureMap cacheFor;

    private Future<Void> readTask;
    private CompletableFuture<Void> writeTask = CompletableFuture.completedFuture(null);
    private StitcherCacheFile latestSnapshot;

    private StitcherCacheFile data = null;

    private NBTTagCompound readTag = null;

    private volatile Set<String> cachedSpriteNamesFromFile = null;

    private int width = 0;
    private int height = 0;

    private State cacheState = State.UNKNOWN;

    private StitcherCache(final String name, final TextureMap cacheFor) {
        this(name, cacheFor, new File(CACHE_FILE_NAME.replace("{}", name)));
    }

    StitcherCache(final String name, final TextureMap cacheFor, final File cacheFile) {
        this.name = name;
        this.cacheFile = cacheFile;
        this.cacheFor = cacheFor;
        this.readTask = CompletableFuture.runAsync(this::readFromFile);
        StellarLog.LOG.info("[StellarCore-StitcherCache] Created stitcher cache for `{}`.", name);
        StellarLog.LOG.info("[StellarCore-StitcherCache] Stitcher file cache `{}` reader task started.", name);
    }

    public static StitcherCache create(final String name, final TextureMap cacheFor) {
        StitcherCache cache = CREATED_STITCHER_CACHE.get(cacheFor);
        if (cache != null) {
            return cache;
        }
        cache = new StitcherCache(name, cacheFor);
        CREATED_STITCHER_CACHE.put(cacheFor, cache);
        return cache;
    }

    public static boolean hasCacheFor(final TextureMap textureMap) {
        return CREATED_STITCHER_CACHE.containsKey(textureMap);
    }

    public static StitcherCache getCacheFor(final TextureMap textureMap) {
        return CREATED_STITCHER_CACHE.get(textureMap);
    }

    public static StitcherCache getActiveCache() {
        if (activeMapToStitch == null) {
            return null;
        }
        return CREATED_STITCHER_CACHE.get(activeMapToStitch);
    }

    public static void setActiveMap(final TextureMap activeMap) {
        StitcherCache.activeMapToStitch = activeMap;
    }

    
    /** Prepare a fresh generation on the loading thread, without waiting for disk writes. */
    public void prepare() {
        checkReadTaskState();
        if (latestSnapshot == null && cacheState == State.TAG_READY) return;
        clear();
        if (latestSnapshot != null) {
            data = latestSnapshot;
            cacheState = State.TAG_READY;
        } else {
            readTask = CompletableFuture.runAsync(this::readFromFile);
        }
    }

    /** Freeze live holders and slot trees on the loading thread. */
    public void store(final Set<Stitcher.Holder> holders, final List<Stitcher.Slot> slots,
                      final int width, final int height) {
        try {
            cache(holders, slots, width, height);
            final StitcherCacheFile snapshot = toCacheFile();
            latestSnapshot = snapshot;
            enqueueWrite(snapshot);
        } catch (RuntimeException failure) {
            StellarLog.LOG.warn("[StellarCore-StitcherCache] Could not snapshot completed atlas; keeping the previous cache.", failure);
        } finally {
            clear();
        }
    }

    private void enqueueWrite(final StitcherCacheFile snapshot) {
        // Per-atlas ordering; writers never mutate generation state.
        writeTask = writeTask.handle((ignored, failure) -> null)
                .thenRunAsync(() -> writeToFile(snapshot));
    }

    private void writeToFile(final StitcherCacheFile snapshot) {
        final File temporary = new File(cacheFile.getParentFile(), cacheFile.getName() + ".tmp");
        try {
            Files.createDirectories(cacheFile.toPath().toAbsolutePath().getParent());
            try (FileOutputStream fileOut = new FileOutputStream(temporary);
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(fileOut)))) {
                out.writeInt(StitcherCacheFile.MAGIC);
                snapshot.writeTo(out);
            }
            try {
                Files.move(temporary.toPath(), cacheFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            StellarLog.LOG.info("[StellarCore-StitcherCache] Successfully wrote stitcher cache file to `{}`.", cacheFile.getAbsolutePath());
        } catch (Throwable e) {
            StellarLog.LOG.error("[StellarCore-StitcherCache] Failed to write stitcher cache file!", e);
            if (temporary.exists() && !temporary.delete()) {
                StellarLog.LOG.warn("[StellarCore-StitcherCache] Could not remove temporary cache file `{}`.", temporary.getAbsolutePath());
            }
        }
    }

    private StitcherCacheFile toCacheFile() {
        final List<StitcherCacheFile.HolderEntry> holderEntries = new ArrayList<>(this.holders.size());
        final Object2IntMap<String> holderIndexes = new Object2IntOpenHashMap<>(this.holders.size());
        holderIndexes.defaultReturnValue(-1);
        for (final Stitcher.Holder holder : this.holders.values()) {
            final AccessorStitcherHolder accessor = (AccessorStitcherHolder) holder;
            final String sprite = holder.getAtlasSprite().getIconName();
            holderIndexes.put(sprite, holderEntries.size());
            
            
            holderEntries.add(new StitcherCacheFile.HolderEntry(sprite, accessor.realWidth(), accessor.realHeight(),
                accessor.scaleFactor(), holder.isRotated(), holder.getAtlasSprite() == cacheFor.getMissingSprite(), holder.getWidth(), holder.getHeight()));
        }
        final List<StitcherCacheFile.SlotEntry> slotEntries = new ArrayList<>(this.slots.size());
        for (final Stitcher.Slot slot : this.slots) {
            slotEntries.add(toSlotEntry(slot, holderIndexes));
        }
        return StitcherCacheFile.of(holderEntries, slotEntries, this.width, this.height);
    }

    private static StitcherCacheFile.SlotEntry toSlotEntry(final Stitcher.Slot slot,
                                                           final Object2IntMap<String> holderIndexes) {
        final AccessorStitcherSlot accessor = (AccessorStitcherSlot) slot;
        final Stitcher.Holder holder = slot.getStitchHolder();
        final int holderIndex;
        if (holder == null) {
            holderIndex = StitcherCacheFile.noHolder();
        } else {
            var i = holderIndexes.getInt(holder.getAtlasSprite().getIconName());
            holderIndex = i == -1 ? StitcherCacheFile.noHolder() : i;
        }
        final List<Stitcher.Slot> subSlots = accessor.subSlots();
        final List<StitcherCacheFile.SlotEntry> subEntries =
            subSlots == null || subSlots.isEmpty() ? Collections.emptyList() : new ArrayList<>(subSlots.size());
        if (subSlots != null) {
            for (final Stitcher.Slot subSlot : subSlots) {
                subEntries.add(toSlotEntry(subSlot, holderIndexes));
            }
        }
        return new StitcherCacheFile.SlotEntry(slot.getOriginX(), slot.getOriginY(), accessor.width(),
            accessor.height(), holderIndex, subEntries);
    }

    private void readFromFile() {
        data = null;
        readTag = null;
        cachedSpriteNamesFromFile = null;
        if (!cacheFile.exists()) {
            this.cacheState = State.UNAVAILABLE;
            StellarLog.LOG.info("[StellarCore-StitcherCache] Stitcher cache file is unavailable (File not found).");
            return;
        }

        try {
            if (isCompactCache()) {
                try (FileInputStream fileIn = new FileInputStream(cacheFile);
                     DataInputStream in = new DataInputStream(new GZIPInputStream(fileIn))) {
                    in.readInt();
                    this.data = StitcherCacheFile.readFrom(in);
                }
            } else {
                try (FileInputStream fis = new FileInputStream(cacheFile)) {
                    this.readTag = LargeNBTUtils.readCompressed(fis);
                }
            }
            this.cacheState = State.TAG_READY;
            this.cachedSpriteNamesFromFile = null;
            StellarLog.LOG.info("[StellarCore-StitcherCache] Successfully read stitcher cache file from `{}`.", cacheFile.getAbsolutePath());
        } catch (Throwable e) {
            this.data = null;
            this.readTag = null;
            this.cacheState = State.UNAVAILABLE;
            StellarLog.LOG.warn("[StellarCore-StitcherCache] Failed to read stitcher cache file, it may be broken.", e);
            
            
            if (!cacheFile.delete()) {
                StellarLog.LOG.warn("[StellarCore-StitcherCache] Could not remove broken cache file `{}`.", cacheFile.getAbsolutePath());
            }
        }
    }

    private boolean isCompactCache() throws IOException {
        try (FileInputStream fileIn = new FileInputStream(cacheFile);
             DataInputStream in = new DataInputStream(new GZIPInputStream(fileIn))) {
            return in.readInt() == StitcherCacheFile.MAGIC;
        }
    }

    
    public Set<String> getCachedSpriteNamesFromFile() {
        checkReadTaskState();

        if (cacheState != State.TAG_READY || (data == null && readTag == null)) {
            return Collections.emptySet();
        }

        Set<String> cached = this.cachedSpriteNamesFromFile;
        if (cached != null) {
            return cached;
        }

        if (this.data != null) {
            final List<StitcherCacheFile.HolderEntry> entries = this.data.holders();
            final ObjectOpenHashSet<String> spriteNames = new ObjectOpenHashSet<>(entries.size());
            for (final StitcherCacheFile.HolderEntry entry : entries) {
                spriteNames.add(entry.sprite());
            }
            this.cachedSpriteNamesFromFile = spriteNames;
            return spriteNames;
        }

        NBTTagList holdersTagList = readTag.getTagList("holders", Constants.NBT.TAG_COMPOUND);
        ObjectOpenHashSet<String> spriteNames = new ObjectOpenHashSet<>(holdersTagList.tagCount());
        for (int i = 0; i < holdersTagList.tagCount(); i++) {
            NBTTagCompound holderTag = holdersTagList.getCompoundTagAt(i);
            spriteNames.add(holderTag.getString("sprite"));
        }

        this.cachedSpriteNamesFromFile = spriteNames;
        return spriteNames;
    }

    public void parseTag(final Stitcher stitcher, final Set<Stitcher.Holder> targetHolders) {
        checkReadTaskState();

        if (cacheState != State.TAG_READY) {
            return;
        }

        try {
            if (this.data != null) {
                parseData(stitcher, targetHolders);
                return;
            }
            data = StitcherCacheFile.fromNBT(readTag);
            parseData(stitcher, targetHolders);
        } catch (Throwable e) {
            restoreHolderRotations();
            cacheState = State.UNAVAILABLE;
            holders.clear();
            slots.clear();
            StellarLog.LOG.warn("[StellarCore-StitcherCache] Failed to parse stitcher cache file, it may be broken.", e);
        } finally {
            
            
            
            this.data = null;
            this.readTag = null;
            this.cachedSpriteNamesFromFile = null;
        }
    }

    
    private void parseData(final Stitcher stitcher, final Set<Stitcher.Holder> targetHolders) {
        final List<StitcherCacheFile.HolderEntry> runtime = new ArrayList<>(targetHolders.size());
        final Map<String, Stitcher.Holder> targets = new Object2ObjectOpenHashMap<>();
        for (final Stitcher.Holder target : targetHolders) {
            final AccessorStitcherHolder accessor = (AccessorStitcherHolder) target;
            final String sprite = target.getAtlasSprite().getIconName();
            targets.put(sprite, target);
            runtime.add(new StitcherCacheFile.HolderEntry(sprite, accessor.realWidth(), accessor.realHeight(),
                    accessor.scaleFactor(), target.isRotated(), target.getAtlasSprite() == cacheFor.getMissingSprite(),
                    target.getWidth(), target.getHeight()));
        }
        final AccessorStitcher accessor = (AccessorStitcher) stitcher;
        final StitcherCacheLayout.Repair repair = StitcherCacheLayout.repair(data, runtime, accessor.getMaxWidth(), accessor.getMaxHeight());
        if (repair.layout == null) {
            StellarLog.LOG.info("[StellarCore-StitcherCache] Layout rejected: {}; cached holders {}, runtime holders {}, atlas {}x{}, limit {}x{}.",
                    repair.rejection, data.holders().size(), runtime.size(), data.width(), data.height(), accessor.getMaxWidth(), accessor.getMaxHeight());
            cacheState = State.UNAVAILABLE;
            return;
        }
        data = repair.layout;
        fromData(targets);
        this.cacheState = State.AVAILABLE;
        StellarLog.LOG.info("[StellarCore-StitcherCache] Layout repaired for `{}`: {}, atlas {}x{}; layout only, pixels loaded from current resources.",
                name, repair.summary(), width, height);
        StellarLog.LOG.info("[StellarCore-StitcherCache] Stitcher cache parsed, state: {}.", this.cacheState);
    }

    private void fromData(final Map<String, Stitcher.Holder> targets) {
        this.holders.clear();
        this.slots.clear();

        
        final List<StitcherCacheFile.HolderEntry> entries = this.data.holders();
        final List<Stitcher.Holder> materialised = new ArrayList<>(entries.size());
        for (final StitcherCacheFile.HolderEntry entry : entries) {
            final Stitcher.Holder holder = targets.get(entry.sprite());
            // Rotation is a packing decision, not the fresh holder's initial state.
            // Apply the saved choice to the live holder only after geometry matches.
            if (holder.isRotated() != entry.rotated()) {
                holder.rotate();
                rotatedForCache.add(holder);
            }
            materialised.add(holder);
            if (holder != null) {
                this.holders.put(holder.getAtlasSprite().getIconName(), holder);
            }
        }

        final List<StitcherCacheFile.SlotEntry> slotEntries = this.data.slots();
        for (final StitcherCacheFile.SlotEntry slotEntry : slotEntries) {
            this.slots.add(materialiseSlot(slotEntry, materialised));
        }

        this.width = this.data.width();
        this.height = this.data.height();
    }

    private Stitcher.Slot materialiseSlot(final StitcherCacheFile.SlotEntry entry,
                                          final List<Stitcher.Holder> holders) {
        final Stitcher.Slot slot = new Stitcher.Slot(entry.originX(), entry.originY(), entry.width(), entry.height());
        final AccessorStitcherSlot slotAccessor = (AccessorStitcherSlot) slot;

        if (!entry.subSlots().isEmpty()) {
            final List<Stitcher.Slot> subSlots = new ArrayList<>(entry.subSlots().size());
            for (final StitcherCacheFile.SlotEntry subEntry : entry.subSlots()) {
                subSlots.add(materialiseSlot(subEntry, holders));
            }
            slotAccessor.setSubSlots(subSlots);
        }

        final int holderIndex = entry.holder();
        if (holderIndex >= 0 && holderIndex < holders.size()) {
            final Stitcher.Holder holder = holders.get(holderIndex);
            if (holder == null || holder.getWidth() != entry.width() || holder.getHeight() != entry.height()) {
                throw new IllegalArgumentException("Cached holder does not fit slot");
            }
            slotAccessor.setHolder(holder);
        }

        return slot;
    }

    
    private void cache(Set<Stitcher.Holder> holders, List<Stitcher.Slot> slots, int width, int height) {
        this.holders.clear();
        this.slots.clear();
        holders.forEach(holder -> this.holders.put(holder.getAtlasSprite().getIconName(), holder));
        this.slots.addAll(slots);
        this.width = width;
        this.height = height;
        this.cacheState = State.AVAILABLE;
    }
    
    public void rollback() {
        restoreHolderRotations();
        clear();
    }

    private void restoreHolderRotations() {
        for (final Stitcher.Holder holder : rotatedForCache) holder.rotate();
        rotatedForCache.clear();
    }

    public void clear() {
        rotatedForCache.clear();
        this.holders.clear();
        this.slots.clear();
        this.data = null;
        this.readTag = null;
        this.cachedSpriteNamesFromFile = null;
        this.width = 0;
        this.height = 0;
        this.cacheState = State.UNKNOWN;
    }

    public String getName() {
        return name;
    }

    public File getCacheFile() {
        return cacheFile;
    }

    public State getCacheState() {
        return cacheState;
    }

    public TextureMap getCacheFor() {
        return cacheFor;
    }

    public List<Stitcher.Slot> getSlots() {
        return slots;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    /**
     * The horizontal extent the given top-level slots actually occupy.
     *
     * <p>The dimensions this cache stores are the <em>atlas</em> size: the extent
     * the layout occupied, rounded up to a power of two at the end of the stitch.
     * Allocation has to resume from the extent itself. Resuming from the rounded
     * size means the first extra tile crosses that power-of-two boundary, and the
     * closing round-up doubles the atlas &mdash; growth the caller then rejects,
     * throwing the cache away and re-stitching every sprite.</p>
     */
    public static int occupiedWidth(final List<Stitcher.Slot> slots) {
        int extent = 0;
        for (final Stitcher.Slot slot : slots) {
            final int edge = slot.getOriginX() + ((AccessorStitcherSlot) slot).width();
            if (edge > extent) {
                extent = edge;
            }
        }
        return extent;
    }

    /** Vertical counterpart of {@link #occupiedWidth}. */
    public static int occupiedHeight(final List<Stitcher.Slot> slots) {
        int extent = 0;
        for (final Stitcher.Slot slot : slots) {
            final int edge = slot.getOriginY() + ((AccessorStitcherSlot) slot).height();
            if (edge > extent) {
                extent = edge;
            }
        }
        return extent;
    }

    private void checkReadTaskState() {
        if (readTask != null) {
            try {
                readTask.get();
                readTask = null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while reading stitcher cache", e);
            } catch (java.util.concurrent.ExecutionException e) {
                cacheState = State.UNAVAILABLE;
                readTask = null;
                StellarLog.LOG.error("[StellarCore-StitcherCache] Failed to read stitcher cache file!", e);
            }
        }
    }

    public enum State {
        UNKNOWN,
        TAG_READY,
        AVAILABLE,
        UNAVAILABLE,
    }

}
