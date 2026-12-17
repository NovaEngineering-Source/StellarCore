package github.kasuminova.stellarcore.client.texture;

import java.util.*;
import static github.kasuminova.stellarcore.client.texture.StitcherCacheFile.*;

/** Pure layout planning: no live holder, atlas, pixel data, or generation is mutated. */
final class StitcherCacheLayout {
    private final StitcherCacheFile source;
    private final List<HolderEntry> runtime;
    private final Map<String, Integer> indexes = new HashMap<>();
    private final HolderEntry[] output;
    private final boolean[] kept;
    private final List<SlotEntry> occupied = new ArrayList<>();
    private List<Rect> free = new ArrayList<>();
    private int reused, freed, removed, relocated, added, merged;
    private String legacyIncompatibility;

    private StitcherCacheLayout(StitcherCacheFile source, List<HolderEntry> runtime) {
        this.source = source; this.runtime = runtime;
        this.output = new HolderEntry[runtime.size()]; this.kept = new boolean[runtime.size()];
    }

    static Repair repair(StitcherCacheFile source, List<HolderEntry> runtime, int maxWidth, int maxHeight) {
        return new StitcherCacheLayout(source, runtime).plan(maxWidth, maxHeight);
    }

    private Repair plan(int maxWidth, int maxHeight) {
        // Validate the old snapshot as a complete, disjoint layout before releasing anything.
        Match check = source.validate(source.holders(), maxWidth, maxHeight);
        if (check.rejection != null) return Repair.reject("BROKEN_OR_INCOMPATIBLE_LAYOUT " + check.rejection);
        for (int i = 0; i < runtime.size(); i++) {
            HolderEntry h = runtime.get(i);
            if (indexes.put(h.sprite(), i) != null) return Repair.reject("DUPLICATE_RUNTIME_SPRITE sprite=" + h.sprite());
            if (h.width() <= 0 || h.height() <= 0 || !Float.isFinite(h.scale()) || h.scale() <= 0
                    || h.packedWidth() <= 0 || h.packedHeight() <= 0)
                return Repair.reject("RUNTIME_GEOMETRY_INVALID sprite=" + h.sprite());
        }
        for (SlotEntry slot : source.slots()) visit(slot);
        if (legacyIncompatibility != null) return Repair.reject(legacyIncompatibility);
        collectGaps(new Rect(0, 0, source.width(), source.height()), source.slots());
        free = merge(free);
        final Set<String> oldNames = new HashSet<>();
        for (HolderEntry h : source.holders()) oldNames.add(h.sprite());
        final List<Integer> pending = new ArrayList<>();
        for (int i = 0; i < runtime.size(); i++) if (!kept[i]) pending.add(i);
        // A complete resource environment replacement is better handled by vanilla.
        if (reused == 0 && pending.size() > 256) return Repair.reject("NO_COMPATIBLE_ANCHORS runtime=" + pending.size());
        pending.sort((a, b) -> {
            HolderEntry x = runtime.get(a), y = runtime.get(b);
            int area = Long.compare((long) y.packedWidth() * y.packedHeight(), (long) x.packedWidth() * x.packedHeight());
            return area != 0 ? area : x.sprite().compareTo(y.sprite());
        });
        for (int index : pending) {
            HolderEntry h = runtime.get(index);
            Placement place = find(h);
            if (place == null) { free = merge(free); place = find(h); }
            if (place == null) return Repair.reject("REPAIR_DOES_NOT_FIT sprite=" + h.sprite() + " packed="
                    + h.packedWidth() + "x" + h.packedHeight() + " atlas=" + source.width() + "x" + source.height());
            Rect region = free.remove(place.freeIndex);
            HolderEntry oriented = h.oriented(place.rotated);
            output[index] = oriented;
            occupied.add(new SlotEntry(region.x, region.y, oriented.packedWidth(), oriented.packedHeight(), index, Collections.emptyList()));
            split(region, oriented.packedWidth(), oriented.packedHeight());
            if (oldNames.contains(h.sprite())) relocated++; else added++;
        }
        free = merge(free);
        // Flatten the partition. Only live holders receive indexes; obsolete names,
        // dead branches and history-dependent tombstones never reach the next snapshot.
        for (Rect r : free) occupied.add(new SlotEntry(r.x, r.y, r.w, r.h, noHolder(), Collections.emptyList()));
        StitcherCacheFile result = StitcherCacheFile.of(Arrays.asList(output), occupied, source.width(), source.height());
        Match verified = result.validate(result.holders(), maxWidth, maxHeight);
        if (verified.rejection != null) return Repair.reject("REPAIRED_LAYOUT_INVALID " + verified.rejection);
        return new Repair(result, null, reused, freed, removed, relocated, added, merged, free.size());
    }

    private void visit(SlotEntry slot) {
        if (slot.holder() >= 0) {
            HolderEntry old = source.holders().get(slot.holder());
            Integer index = indexes.get(old.sprite());
            if (index != null) {
                HolderEntry now = runtime.get(index);
                int oldW = old.hasPackedSize() ? old.packedWidth() : slot.width();
                int oldH = old.hasPackedSize() ? old.packedHeight() : slot.height();
                // v1 has no packed-size metadata: an occupied leaf is the old
                // allocation footprint. Require exact equality for safe migration.
                boolean sameRaw = old.width() == now.width() && old.height() == now.height() && old.scale() == now.scale();
                if (!old.hasPackedSize() && sameRaw && (now.packedWidth(old.rotated()) != oldW || now.packedHeight(old.rotated()) != oldH)) {
                    // v1 cannot distinguish old mip alignment from padding owned by
                    // another stitcher. Full-pack once, then v2 records the footprint.
                    if (legacyIncompatibility == null) legacyIncompatibility = "LEGACY_PACKED_SIZE_UNCONFIRMED sprite=" + old.sprite()
                            + " leaf=" + oldW + "x" + oldH + " current=" + now.packedWidth(old.rotated()) + "x" + now.packedHeight(old.rotated());
                }
                if (sameRaw && now.packedWidth(old.rotated()) == oldW && now.packedHeight(old.rotated()) == oldH) {
                    HolderEntry oriented = now.oriented(old.rotated());
                    output[index] = oriented; kept[index] = true; reused++;
                    occupied.add(new SlotEntry(slot.originX(), slot.originY(), oriented.packedWidth(), oriented.packedHeight(), index, Collections.emptyList()));
                    return;
                }
            } else removed++;
            freed++; free.add(rect(slot));
        } else if (slot.subSlots().isEmpty()) {
            free.add(rect(slot));
        } else {
            for (SlotEntry child : slot.subSlots()) visit(child);
            collectGaps(rect(slot), slot.subSlots());
        }
    }

    /** Missing child/root regions are free space too, including power-of-two atlas slack. */
    private void collectGaps(Rect parent, List<SlotEntry> children) {
        long area = 0;
        for (SlotEntry child : children) area += (long) child.width() * child.height();
        if (area == (long) parent.w * parent.h) return;
        List<Rect> gaps = new ArrayList<>(); gaps.add(parent);
        for (SlotEntry child : children) {
            List<Rect> next = new ArrayList<>();
            for (Rect gap : gaps) subtract(gap, rect(child), next);
            gaps = next;
        }
        free.addAll(gaps);
    }

    private static void subtract(Rect r, Rect cut, List<Rect> result) {
        int left = Math.max(r.x, cut.x), top = Math.max(r.y, cut.y);
        int right = Math.min(r.x + r.w, cut.x + cut.w), bottom = Math.min(r.y + r.h, cut.y + cut.h);
        if (left >= right || top >= bottom) { result.add(r); return; }
        add(result, r.x, r.y, r.w, top - r.y);
        add(result, r.x, bottom, r.w, r.y + r.h - bottom);
        add(result, r.x, top, left - r.x, bottom - top);
        add(result, right, top, r.x + r.w - right, bottom - top);
    }

    private Placement find(HolderEntry h) {
        Placement best = null;
        long bestWaste = Long.MAX_VALUE;
        int bestShort = Integer.MAX_VALUE;
        for (int i = 0; i < free.size(); i++) {
            Rect r = free.get(i);
            for (int orientation = 0; orientation < 2; orientation++) {
                boolean rotation = orientation == 0 ? h.rotated() : !h.rotated();
                int w = h.packedWidth(rotation), height = h.packedHeight(rotation);
                if (w > r.w || height > r.h) continue;
                long waste = (long) r.w * r.h - (long) w * height;
                int shortSide = Math.min(r.w - w, r.h - height);
                if (best == null || waste < bestWaste || waste == bestWaste && shortSide < bestShort) {
                    best = new Placement(i, rotation); bestWaste = waste; bestShort = shortSide;
                }
            }
        }
        return best;
    }

    private void split(Rect r, int w, int h) {
        if (r.w - w > r.h - h) {
            add(free, r.x + w, r.y, r.w - w, r.h);
            add(free, r.x, r.y + h, w, r.h - h);
        } else {
            add(free, r.x + w, r.y, r.w - w, h);
            add(free, r.x, r.y + h, r.w, r.h - h);
        }
    }

    private List<Rect> merge(List<Rect> input) {
        List<Rect> result = input;
        for (int round = 0; round < 32; round++) {
            int before = result.size();
            result = mergeAxis(mergeAxis(result, true), false);
            merged += before - result.size();
            if (result.size() == before) break;
        }
        return result;
    }

    private static List<Rect> mergeAxis(List<Rect> input, boolean horizontal) {
        input.sort(horizontal ? Comparator.comparingInt((Rect r) -> r.y).thenComparingInt(r -> r.h).thenComparingInt(r -> r.x)
                : Comparator.comparingInt((Rect r) -> r.x).thenComparingInt(r -> r.w).thenComparingInt(r -> r.y));
        List<Rect> out = new ArrayList<>(input.size());
        for (Rect r : input) {
            Rect last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && (horizontal ? last.y == r.y && last.h == r.h && last.x + last.w == r.x
                    : last.x == r.x && last.w == r.w && last.y + last.h == r.y)) {
                out.set(out.size() - 1, new Rect(last.x, last.y, horizontal ? last.w + r.w : last.w, horizontal ? last.h : last.h + r.h));
            } else out.add(r);
        }
        return out;
    }

    private static Rect rect(SlotEntry s) { return new Rect(s.originX(), s.originY(), s.width(), s.height()); }
    private static void add(List<Rect> list, int x, int y, int w, int h) { if (w > 0 && h > 0) list.add(new Rect(x, y, w, h)); }
    private static final class Rect {
        final int x, y, w, h;
        Rect(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }
    }
    private static final class Placement {
        final int freeIndex; final boolean rotated;
        Placement(int freeIndex, boolean rotated) { this.freeIndex = freeIndex; this.rotated = rotated; }
    }
    static final class Repair {
        final StitcherCacheFile layout;
        final String rejection;
        final int reused, freed, removed, relocated, added, merged, freeSlots;
        Repair(StitcherCacheFile layout, String rejection, int reused, int freed, int removed, int relocated, int added, int merged, int freeSlots) {
            this.layout = layout; this.rejection = rejection; this.reused = reused; this.freed = freed; this.removed = removed;
            this.relocated = relocated; this.added = added; this.merged = merged; this.freeSlots = freeSlots;
        }
        static Repair reject(String reason) { return new Repair(null, reason, 0, 0, 0, 0, 0, 0, 0); }
        String summary() { return "reused=" + reused + " freed=" + freed + " removed=" + removed + " relocated=" + relocated
                + " added=" + added + " merged=" + merged + " freeSlots=" + freeSlots; }
    }
}
