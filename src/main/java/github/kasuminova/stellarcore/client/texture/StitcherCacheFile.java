package github.kasuminova.stellarcore.client.texture;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.TreeMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

final class StitcherCacheFile {

    static final int MAGIC = 0x53435331;

    static final int VERSION = 2;

    private static final int FLAG_ROTATED = 1;
    private static final int FLAG_EMPTY = 2;

    private static final int NO_HOLDER = -1;

    private final List<HolderEntry> holders;
    private final List<SlotEntry> slots;
    private final int width;
    private final int height;

    private StitcherCacheFile(final List<HolderEntry> holders, final List<SlotEntry> slots, final int width,
                              final int height) {
        this.holders = Collections.unmodifiableList(new ArrayList<>(holders));
        this.slots = Collections.unmodifiableList(new ArrayList<>(slots));
        this.width = width;
        this.height = height;
    }

    static StitcherCacheFile of(final List<HolderEntry> holders, final List<SlotEntry> slots, final int width,
                                final int height) {
        return new StitcherCacheFile(holders, slots, width, height);
    }

    List<HolderEntry> holders() {
        return this.holders;
    }

    List<SlotEntry> slots() {
        return this.slots;
    }

    int width() {
        return this.width;
    }

    int height() {
        return this.height;
    }

    /** Null means invalid; otherwise names of runtime additions to allocate. */
    List<String> match(final List<HolderEntry> runtime, final int maxWidth, final int maxHeight) {
        return validate(runtime, maxWidth, maxHeight).extras;
    }

    Match validate(final List<HolderEntry> runtime, final int maxWidth, final int maxHeight) {
        if (width <= 0 || height <= 0) return Match.reject("ATLAS_INVALID atlas=" + width + "x" + height);
        if (width > maxWidth || height > maxHeight)
            return Match.reject("ATLAS_LIMIT atlas=" + width + "x" + height + " limit=" + maxWidth + "x" + maxHeight);
        if (Integer.bitCount(width) != 1 || Integer.bitCount(height) != 1)
            return Match.reject("ATLAS_NOT_POWER_OF_TWO atlas=" + width + "x" + height);
        final Map<String, HolderEntry> targets = new HashMap<>();
        for (final HolderEntry holder : runtime) {
            if (targets.put(holder.sprite(), holder) != null)
                return Match.reject("DUPLICATE_RUNTIME_SPRITE " + describe(holder));
        }
        // Saved rotation is applied when restoring slots. A newly constructed holder
        // can have a different initial orientation with identical resource geometry.
        final Set<String> names = new HashSet<>();
        for (final HolderEntry cached : holders) {
            if (!names.add(cached.sprite())) return Match.reject("DUPLICATE_CACHED_SPRITE " + describe(cached));
            final HolderEntry target = targets.remove(cached.sprite());
            if (target == null) return Match.reject("CACHED_SPRITE_ABSENT cached={" + describe(cached) + "} runtime=absent");
            if (cached.width() <= 0 || cached.height() <= 0)
                return Match.reject("CACHED_HOLDER_INVALID cached={" + describe(cached) + "} runtime={" + describe(target) + "}");
            if (cached.width() != target.width() || cached.height() != target.height())
                return Match.reject("HOLDER_SIZE_CHANGED cached={" + describe(cached) + "} runtime={" + describe(target) + "}");
            if (!Float.isFinite(cached.scale()) || cached.scale() <= 0)
                return Match.reject("CACHED_SCALE_INVALID cached={" + describe(cached) + "} runtime={" + describe(target) + "}");
            if (cached.scale() != target.scale())
                return Match.reject("HOLDER_SCALE_CHANGED cached={" + describe(cached) + "} runtime={" + describe(target) + "}");
        }
        final Set<Integer> placed = new HashSet<>();
        for (final SlotEntry slot : slots) {
            final String failure = validateSlot(slot, 0, 0, width, height, placed);
            if (failure != null) return Match.reject(failure);
        }
        final String overlap = overlapping(slots);
        if (overlap != null) return Match.reject(overlap);
        if (placed.size() != holders.size()) {
            for (int i = 0; i < holders.size(); i++) if (!placed.contains(i))
                return Match.reject("HOLDER_NOT_PLACED index=" + i + " " + describe(holders.get(i))
                        + " placed=" + placed.size() + " cached=" + holders.size());
        }
        return new Match(new ArrayList<>(targets.keySet()), null);
    }

    private String validateSlot(final SlotEntry slot, final int x, final int y, final int w, final int h,
                                final Set<Integer> placed) {
        if (slot.width() <= 0 || slot.height() <= 0) return "SLOT_SIZE_INVALID " + describe(slot);
        if (slot.originX() < x || slot.originY() < y
                || (long) slot.originX() + slot.width() > (long) x + w
                || (long) slot.originY() + slot.height() > (long) y + h)
            return "SLOT_OUTSIDE_PARENT " + describe(slot) + " parent=" + x + "," + y + " " + w + "x" + h;
        if (slot.holder() != NO_HOLDER) {
            if (slot.holder() < 0 || slot.holder() >= holders.size())
                return "SLOT_HOLDER_INDEX_INVALID " + describe(slot) + " cached=" + holders.size();
            final HolderEntry entry = holders.get(slot.holder());
            if (!slot.subSlots().isEmpty()) return "SLOT_HOLDER_HAS_CHILDREN " + describe(slot) + " " + describe(entry);
            if (!placed.add(slot.holder())) return "HOLDER_PLACED_TWICE " + describe(slot) + " " + describe(entry);
            final int packedW = entry.hasPackedSize() ? entry.packedWidth() : Math.max(1, (int) ((entry.rotated() ? entry.height() : entry.width()) * entry.scale()));
            final int packedH = entry.hasPackedSize() ? entry.packedHeight() : Math.max(1, (int) ((entry.rotated() ? entry.width() : entry.height()) * entry.scale()));
            if (packedW <= 0 || packedH <= 0 || packedW > slot.width() || packedH > slot.height())
                return "HOLDER_PACKED_OUTSIDE_SLOT " + describe(slot) + " " + describe(entry) + " packed=" + packedW + "x" + packedH;
            if (entry.hasPackedSize() && (packedW != slot.width() || packedH != slot.height()))
                return "UNKNOWN_SLOT_PADDING " + describe(slot) + " " + describe(entry) + " packed=" + packedW + "x" + packedH;
        }
        for (final SlotEntry child : slot.subSlots()) {
            final String failure = validateSlot(child, slot.originX(), slot.originY(), slot.width(), slot.height(), placed);
            if (failure != null) return failure;
        }
        return overlapping(slot.subSlots());
    }

    /** Sibling disjointness plus parent containment implies disjoint leaves. */
    private static String overlapping(final List<SlotEntry> slots) {
        if (slots.size() < 2) return null;
        if (slots.size() <= 8) {
            for (int i = 0; i < slots.size(); i++) for (int j = i + 1; j < slots.size(); j++) {
                SlotEntry a = slots.get(i), b = slots.get(j);
                if (a.originX() < (long) b.originX() + b.width() && b.originX() < (long) a.originX() + a.width()
                        && a.originY() < (long) b.originY() + b.height() && b.originY() < (long) a.originY() + a.height())
                    return "SLOTS_OVERLAP " + describe(a) + " other={" + describe(b) + "}";
            }
            return null;
        }
        final List<SlotEntry> ordered = new ArrayList<>(slots);
        ordered.sort(Comparator.comparingInt(SlotEntry::originX));
        final PriorityQueue<SlotEntry> endings = new PriorityQueue<>(Comparator.comparingLong(s -> (long) s.originX() + s.width()));
        final TreeMap<Integer, SlotEntry> active = new TreeMap<>();
        for (final SlotEntry slot : ordered) {
            while (!endings.isEmpty() && (long) endings.peek().originX() + endings.peek().width() <= slot.originX()) {
                final SlotEntry ended = endings.remove();
                active.remove(ended.originY());
            }
            final Map.Entry<Integer, SlotEntry> lower = active.floorEntry(slot.originY());
            final Map.Entry<Integer, SlotEntry> upper = active.ceilingEntry(slot.originY());
            final SlotEntry other = lower != null && (long) lower.getValue().originY() + lower.getValue().height() > slot.originY()
                    ? lower.getValue() : upper != null && upper.getKey() < (long) slot.originY() + slot.height() ? upper.getValue() : null;
            if (other != null) return "SLOTS_OVERLAP " + describe(slot) + " other={" + describe(other) + "}";
            active.put(slot.originY(), slot); endings.add(slot);
        }
        return null;
    }

    private static String describe(final HolderEntry holder) {
        return "sprite=" + holder.sprite() + " size=" + holder.width() + "x" + holder.height()
                + " scale=" + holder.scale() + " rotated=" + holder.rotated() + " missing=" + holder.empty()
                + " packed=" + holder.packedWidth() + "x" + holder.packedHeight();
    }

    private static String describe(final SlotEntry slot) {
        return "slot=" + slot.originX() + "," + slot.originY() + " " + slot.width() + "x" + slot.height()
                + " holder=" + slot.holder() + " children=" + slot.subSlots().size();
    }

    static final class Match {
        final List<String> extras;
        final String rejection;
        private Match(final List<String> extras, final String rejection) {
            this.extras = extras;
            this.rejection = rejection;
        }
        private static Match reject(final String reason) { return new Match(null, reason); }
    }

    /** Legacy NBT omitted holder geometry. Keep names readable, but force a safe full
     * stitch once to migrate rather than infer old dimensions from current resources. */
    static StitcherCacheFile fromNBT(final NBTTagCompound tag) {
        final List<HolderEntry> holders = new ArrayList<>();
        final Map<String, Integer> indexes = new HashMap<>();
        final NBTTagList holderTags = tag.getTagList("holders", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < holderTags.tagCount(); i++) {
            final NBTTagCompound holder = holderTags.getCompoundTagAt(i);
            final String sprite = holder.getString("sprite");
            indexes.put(sprite, i);
            holders.add(new HolderEntry(sprite, 0, 0,
                    0, holder.getBoolean("rotated"), holder.getBoolean("empty")));
        }
        final NBTTagList slotTags = tag.getTagList("slots", Constants.NBT.TAG_COMPOUND);
        final List<SlotEntry> slots = new ArrayList<>();
        for (int i = 0; i < slotTags.tagCount(); i++) slots.add(slotFromNBT(slotTags.getCompoundTagAt(i), indexes));
        return of(holders, slots, tag.getInteger("width"), tag.getInteger("height"));
    }

    private static SlotEntry slotFromNBT(final NBTTagCompound tag, final Map<String, Integer> indexes) {
        final NBTTagList children = tag.getTagList("subSlots", Constants.NBT.TAG_COMPOUND);
        final List<SlotEntry> subSlots = new ArrayList<>();
        for (int i = 0; i < children.tagCount(); i++) subSlots.add(slotFromNBT(children.getCompoundTagAt(i), indexes));
        final int holder = tag.getBoolean("holderEmpty") ? NO_HOLDER : indexes.getOrDefault(tag.getString("holder"), -2);
        return new SlotEntry(tag.getInteger("originX"), tag.getInteger("originY"), tag.getInteger("width"),
                tag.getInteger("height"), holder, subSlots);
    }

    void writeTo(final DataOutputStream out) throws IOException {
        out.writeInt(VERSION);
        out.writeInt(this.width);
        out.writeInt(this.height);
        out.writeInt(this.holders.size());
        out.writeInt(this.slots.size());
        for (final HolderEntry holder : this.holders) {
            out.writeUTF(holder.sprite());
            out.writeInt(holder.width());
            out.writeInt(holder.height());
            out.writeFloat(holder.scale());
            out.writeByte((holder.rotated() ? FLAG_ROTATED : 0) | (holder.empty() ? FLAG_EMPTY : 0));
            if (holder.packedWidth() <= 0 || holder.packedHeight() <= 0) throw new IOException("Unknown packed size; repair legacy layout before migration");
            out.writeInt(holder.packedWidth()); out.writeInt(holder.packedHeight());
        }
        for (final SlotEntry slot : this.slots) {
            writeSlot(out, slot);
        }
    }

    static StitcherCacheFile readFrom(final DataInputStream in) throws IOException {
        final int version = in.readInt();
        if (version != 1 && version != VERSION) {
            throw new IOException("Unsupported stitcher cache version " + version);
        }
        final int width = in.readInt();
        final int height = in.readInt();
        final int holderCount = in.readInt();
        final int slotCount = in.readInt();
        if (holderCount < 0 || slotCount < 0) {
            throw new IOException("Negative stitcher cache entry count");
        }

        final List<HolderEntry> holders = new ArrayList<>(holderCount);
        for (int i = 0; i < holderCount; i++) {
            final String sprite = in.readUTF();
            final int holderWidth = in.readInt();
            final int holderHeight = in.readInt();
            final float scale = in.readFloat();
            final int flags = in.readByte();
            final int packedWidth = version >= 2 ? in.readInt() : -1;
            final int packedHeight = version >= 2 ? in.readInt() : -1;
            if (version >= 2 && (packedWidth <= 0 || packedHeight <= 0)) throw new IOException("Invalid packed holder size");
            holders.add(new HolderEntry(sprite, holderWidth, holderHeight, scale,
                (flags & FLAG_ROTATED) != 0, (flags & FLAG_EMPTY) != 0, packedWidth, packedHeight));
        }

        final List<SlotEntry> slots = new ArrayList<>(slotCount);
        for (int i = 0; i < slotCount; i++) {
            slots.add(readSlot(in));
        }
        return new StitcherCacheFile(holders, slots, width, height);
    }

    private static void writeSlot(final DataOutputStream out, final SlotEntry slot) throws IOException {
        out.writeInt(slot.originX());
        out.writeInt(slot.originY());
        out.writeInt(slot.width());
        out.writeInt(slot.height());
        out.writeInt(slot.holder());
        out.writeInt(slot.subSlots().size());
        for (final SlotEntry subSlot : slot.subSlots()) {
            writeSlot(out, subSlot);
        }
    }

    private static SlotEntry readSlot(final DataInputStream in) throws IOException {
        final int originX = in.readInt();
        final int originY = in.readInt();
        final int width = in.readInt();
        final int height = in.readInt();
        final int holder = in.readInt();
        final int subSlotCount = in.readInt();
        if (subSlotCount < 0) {
            throw new IOException("Negative sub-slot count");
        }
        final List<SlotEntry> subSlots = new ArrayList<>(subSlotCount);
        for (int i = 0; i < subSlotCount; i++) {
            subSlots.add(readSlot(in));
        }
        return new SlotEntry(originX, originY, width, height, holder, subSlots);
    }

    static int noHolder() {
        return NO_HOLDER;
    }

    static final class HolderEntry {

        private final String sprite;
        private final int width;
        private final int height;
        private final float scale;
        private final boolean rotated;
        private final boolean empty;
        private final int packedWidth;
        private final int packedHeight;

        HolderEntry(final String sprite, final int width, final int height, final float scale, final boolean rotated,
                    final boolean empty) {
            this(sprite, width, height, scale, rotated, empty,
                    Math.max(1, (int) ((rotated ? height : width) * scale)),
                    Math.max(1, (int) ((rotated ? width : height) * scale)));
        }

        HolderEntry(final String sprite, final int width, final int height, final float scale, final boolean rotated,
                    final boolean empty, final int packedWidth, final int packedHeight) {
            this.sprite = sprite;
            this.width = width;
            this.height = height;
            this.scale = scale;
            this.rotated = rotated;
            this.empty = empty;
            this.packedWidth = packedWidth;
            this.packedHeight = packedHeight;
        }

        boolean hasPackedSize() { return packedWidth != -1 || packedHeight != -1; }
        int packedWidth() { return packedWidth; }
        int packedHeight() { return packedHeight; }
        int packedWidth(boolean rotation) { return rotation == rotated ? packedWidth : packedHeight; }
        int packedHeight(boolean rotation) { return rotation == rotated ? packedHeight : packedWidth; }
        HolderEntry oriented(boolean rotation) {
            return new HolderEntry(sprite, width, height, scale, rotation, empty, packedWidth(rotation), packedHeight(rotation));
        }

        String sprite() {
            return this.sprite;
        }

        int width() {
            return this.width;
        }

        int height() {
            return this.height;
        }

        float scale() {
            return this.scale;
        }

        boolean rotated() {
            return this.rotated;
        }

        boolean empty() {
            return this.empty;
        }

    }

    static final class SlotEntry {

        private final int originX;
        private final int originY;
        private final int width;
        private final int height;
        private final int holder;
        private final List<SlotEntry> subSlots;

        SlotEntry(final int originX, final int originY, final int width, final int height, final int holder,
                  final List<SlotEntry> subSlots) {
            this.originX = originX;
            this.originY = originY;
            this.width = width;
            this.height = height;
            this.holder = holder;
            this.subSlots = subSlots.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(subSlots));
        }

        int originX() {
            return this.originX;
        }

        int originY() {
            return this.originY;
        }

        int width() {
            return this.width;
        }

        int height() {
            return this.height;
        }

        int holder() {
            return this.holder;
        }

        List<SlotEntry> subSlots() {
            return this.subSlots;
        }

    }

}
