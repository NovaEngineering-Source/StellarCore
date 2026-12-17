package github.kasuminova.stellarcore.client.texture;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static github.kasuminova.stellarcore.client.texture.StitcherCacheFile.*;

class StitcherCacheLayoutTest {
    static HolderEntry h(String name, int w, int height) { return new HolderEntry(name, w, height, 1, false, false); }
    static SlotEntry slot(int x, int y, int w, int height, int index) { return new SlotEntry(x, y, w, height, index, Collections.emptyList()); }
    static StitcherCacheFile grid() {
        return StitcherCacheFile.of(Arrays.asList(h("a",32,32),h("b",32,32),h("c",32,32),h("d",32,32)),
                Arrays.asList(slot(0,0,32,32,0),slot(32,0,32,32,1),slot(0,32,32,32,2),slot(32,32,32,32,3)),64,64);
    }
    static StitcherCacheLayout.Repair repair(StitcherCacheFile old, List<HolderEntry> runtime) {
        return StitcherCacheLayout.repair(old, runtime, 32768,32768);
    }
    static Map<String,int[]> placements(StitcherCacheFile data) {
        Map<String,int[]> map = new HashMap<>();
        for (SlotEntry slot : data.slots()) collect(data, slot, map);
        return map;
    }
    static void collect(StitcherCacheFile data, SlotEntry slot, Map<String,int[]> map) {
        if (slot.holder() >= 0) {
            HolderEntry holder = data.holders().get(slot.holder());
            assertNull(map.put(holder.sprite(),new int[]{slot.originX(),slot.originY(),slot.width(),slot.height(),holder.rotated()?1:0}));
        }
        for (SlotEntry child : slot.subSlots()) collect(data,child,map);
    }
    /** Independent pixel occupancy check, including cross-root overlaps. */
    static void safe(StitcherCacheFile data, List<HolderEntry> expected) {
        Map<String,int[]> placed = placements(data);
        Set<String> names = new HashSet<>(); for (HolderEntry h : expected) names.add(h.sprite());
        assertEquals(names, placed.keySet()); assertEquals(expected.size(), data.holders().size());
        BitSet pixels = new BitSet(data.width()*data.height());
        for (int[] p : placed.values()) {
            assertTrue(p[0]>=0 && p[1]>=0 && p[0]+p[2]<=data.width() && p[1]+p[3]<=data.height());
            for(int y=p[1];y<p[1]+p[3];y++) {
                int from=y*data.width()+p[0], end=from+p[2], occupied=pixels.nextSetBit(from);
                assertTrue(occupied<0 || occupied>=end,"overlapping current holders"); pixels.set(from,end);
            }
        }
    }
    static void unchanged(StitcherCacheFile before, StitcherCacheFile after, Set<String> keep) {
        assertEquals(before.width(),after.width()); assertEquals(before.height(),after.height());
        Map<String,int[]> old=placements(before), now=placements(after);
        for(String name:keep) assertArrayEquals(old.get(name),now.get(name),name);
    }
    @Test void replacementsDeletionMergingAndManyGenerationsHaveNoTombstones() {
        StitcherCacheFile old=grid();
        for(int round=0;round<60;round++) {
            List<HolderEntry> current=Arrays.asList(h("a",32,32),h("d",32,32),h("new:"+round,32,32),h("other:"+round,32,32));
            StitcherCacheLayout.Repair plan=repair(old,current);
            assertNull(plan.rejection); assertEquals(2,plan.reused); assertEquals(2,plan.freed); assertEquals(2,plan.removed);
            assertEquals(2,plan.added); assertEquals(0,plan.relocated);
            unchanged(old,plan.layout,new HashSet<>(Arrays.asList("a","d"))); safe(plan.layout,current);
            assertTrue(plan.layout.slots().size()<=6); old=plan.layout;
        }
        StitcherCacheLayout.Repair deletion=repair(old,Collections.singletonList(h("a",32,32)));
        assertNull(deletion.rejection); assertEquals(3,deletion.freed); safe(deletion.layout,Collections.singletonList(h("a",32,32)));
        StitcherCacheLayout.Repair empty=repair(deletion.layout,Collections.emptyList());
        assertNull(empty.rejection); assertEquals(1,empty.layout.slots().size()); assertEquals(-1,empty.layout.slots().get(0).holder());
        StitcherCacheLayout.Repair full=repair(empty.layout,Collections.singletonList(h("whole",64,64)));
        assertNull(full.rejection); safe(full.layout,Collections.singletonList(h("whole",64,64)));
    }
    @Test void resizedAndRescaledItemsRelocateWhileOtherCoordinatesRemainFixed() {
        StitcherCacheFile old=StitcherCacheFile.of(Arrays.asList(h("a",32,32),h("anchor",32,32)),
                Arrays.asList(slot(0,0,32,32,0),slot(32,0,32,32,1)),128,64);
        List<HolderEntry> resized=Arrays.asList(h("a",48,32),h("anchor",32,32));
        StitcherCacheLayout.Repair first=repair(old,resized);
        assertNull(first.rejection); assertEquals(1,first.relocated); assertEquals(1,first.freed); assertEquals(1,first.reused);
        unchanged(old,first.layout,Collections.singleton("anchor")); safe(first.layout,resized);
        List<HolderEntry> scaled=Arrays.asList(new HolderEntry("a",48,32,.5F,false,false,24,16),h("anchor",32,32));
        StitcherCacheLayout.Repair second=repair(first.layout,scaled);
        assertNull(second.rejection); assertEquals(1,second.relocated); unchanged(first.layout,second.layout,Collections.singleton("anchor")); safe(second.layout,scaled);
    }
    @Test void actualPackedSizeChangesAreRepackedEvenWhenRawGeometryIsIdentical() {
        HolderEntry mip=new HolderEntry("mip",17,17,1,false,false,32,32);
        StitcherCacheFile old=StitcherCacheFile.of(Arrays.asList(mip,h("anchor",32,32)),
                Arrays.asList(slot(0,0,32,32,0),slot(32,0,32,32,1)),64,64);
        List<HolderEntry> runtime=Arrays.asList(h("mip",17,17),h("anchor",32,32));
        StitcherCacheLayout.Repair changed=repair(old,runtime);
        assertNull(changed.rejection); assertEquals(1,changed.relocated); assertEquals(1,changed.reused);
        unchanged(old,changed.layout,Collections.singleton("anchor")); safe(changed.layout,runtime);
        assertEquals(17,placements(changed.layout).get("mip")[2]);
        List<HolderEntry> tooBig=Arrays.asList(new HolderEntry("mip",17,17,1,false,false,64,64),h("anchor",32,32));
        StitcherCacheLayout.Repair fail=repair(old,tooBig);
        assertNull(fail.layout); assertTrue(fail.rejection.startsWith("REPAIR_DOES_NOT_FIT"));
        assertEquals(32,placements(old).get("mip")[2]); // source remains immutable after failed planning
    }
    @Test void savedRotationIsRetainedAndNewItemsMayRotateIntoFreedSlots() {
        HolderEntry cached=new HolderEntry("old",16,32,1,false,false,16,32);
        StitcherCacheFile old=StitcherCacheFile.of(Collections.singletonList(cached),Collections.singletonList(slot(0,0,16,32,0)),16,32);
        HolderEntry fresh=new HolderEntry("old",16,32,1,true,false,32,16);
        StitcherCacheLayout.Repair same=repair(old,Collections.singletonList(fresh));
        assertNull(same.rejection); assertEquals(1,same.reused); assertFalse(same.layout.holders().get(0).rotated()); assertTrue(fresh.rotated());
        HolderEntry wide=h("new",32,16);
        StitcherCacheLayout.Repair replacement=repair(old,Collections.singletonList(wide));
        assertNull(replacement.rejection); assertTrue(replacement.layout.holders().get(0).rotated()); assertFalse(wide.rotated());
        safe(replacement.layout,Collections.singletonList(wide));
    }
    @Test void brokenOverlappingLayoutsUnknownPaddingAndAtlasLimitsFallBack() {
        List<HolderEntry> holders=Arrays.asList(h("a",32,32),h("b",32,32));
        StitcherCacheFile overlap=StitcherCacheFile.of(holders,Arrays.asList(slot(0,0,32,32,0),slot(16,16,32,32,1)),64,64);
        assertTrue(repair(overlap,holders).rejection.contains("SLOTS_OVERLAP"));
        StitcherCacheFile crossing=StitcherCacheFile.of(holders,Collections.singletonList(new SlotEntry(0,0,64,64,-1,overlap.slots())),64,64);
        assertTrue(repair(crossing,holders).rejection.contains("SLOTS_OVERLAP"));
        StitcherCacheFile duplicate=StitcherCacheFile.of(Collections.singletonList(h("a",32,32)),Arrays.asList(slot(0,0,32,32,0),slot(32,0,32,32,0)),64,64);
        assertTrue(repair(duplicate,duplicate.holders()).rejection.contains("HOLDER_PLACED_TWICE"));
        StitcherCacheFile padded=StitcherCacheFile.of(Collections.singletonList(h("a",16,16)),Collections.singletonList(slot(0,0,32,32,0)),64,64);
        assertTrue(repair(padded,padded.holders()).rejection.contains("UNKNOWN_SLOT_PADDING"));
        assertTrue(StitcherCacheLayout.repair(grid(),grid().holders(),32,64).rejection.contains("ATLAS_LIMIT"));
        StitcherCacheFile absent=StitcherCacheFile.of(holders,Collections.singletonList(slot(0,0,32,32,0)),64,64);
        assertTrue(repair(absent,holders).rejection.contains("HOLDER_NOT_PLACED"));
    }
    @Test void growthOutsideOriginalAtlasFailsWithoutChangingTheSource() {
        StitcherCacheFile old=grid(); Map<String,int[]> original=placements(old);
        List<HolderEntry> more=new ArrayList<>(old.holders()); more.add(h("cannot_fit",1,1));
        StitcherCacheLayout.Repair fail=repair(old,more);
        assertNull(fail.layout); assertTrue(fail.rejection.contains("REPAIR_DOES_NOT_FIT"));
        for(String name:original.keySet()) assertArrayEquals(original.get(name),placements(old).get(name));
    }
    @Test void v1PackedFootprintMigratesToV2AndV2RoundTrips() throws Exception {
        HolderEntry oldMip=new HolderEntry("mip",17,17,1,false,false,32,32);
        StitcherCacheFile old=StitcherCacheFile.of(Collections.singletonList(oldMip),Collections.singletonList(slot(0,0,32,32,0)),64,64);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(); DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(1); out.writeInt(64); out.writeInt(64); out.writeInt(1); out.writeInt(1);
        out.writeUTF("mip");out.writeInt(17);out.writeInt(17);out.writeFloat(1);out.writeByte(0);
        for(int value:new int[]{0,0,32,32,0,0})out.writeInt(value);
        StitcherCacheFile legacy=StitcherCacheFile.readFrom(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertFalse(legacy.holders().get(0).hasPackedSize());
        StitcherCacheLayout.Repair migrated=repair(legacy,Collections.singletonList(oldMip));
        assertNull(migrated.rejection);assertEquals(1,migrated.reused);
        bytes.reset(); migrated.layout.writeTo(out);
        StitcherCacheFile current=StitcherCacheFile.readFrom(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(32,current.holders().get(0).packedWidth());assertEquals(32,current.holders().get(0).packedHeight());
        unchanged(old,current,Collections.singleton("mip"));safe(current,Collections.singletonList(oldMip));
        // A mip change during v1 migration must not masquerade as unchanged geometry.
        StitcherCacheLayout.Repair ambiguous = repair(legacy,Collections.singletonList(h("mip",17,17)));
        assertNull(ambiguous.layout); assertTrue(ambiguous.rejection.startsWith("LEGACY_PACKED_SIZE_UNCONFIRMED"));
    }
    @Test void realSpellDeltaReusesEveryUnchangedCoordinateAndRealInitialSetCanShrink() throws Exception {
        String before=System.getenv("STELLAR_STITCHER_CACHE_BEFORE"), initial=System.getenv("STELLAR_STITCHER_CACHE_INITIAL");
        assumeTrue(before!=null && initial!=null,"Set real cache snapshot paths");
        StitcherCacheFile old=read(Paths.get(before));
        List<HolderEntry> runtime=runtime(old);
        Set<String> removed=new HashSet<>(Arrays.asList("ancientspellcraft:spells/awaken_tome","ebwizardry:spells/petrify","ebwizardry:spells/vanishing_box"));
        for (HolderEntry oldSpell : runtime) if (removed.contains(oldSpell.sprite())) {
            assertEquals(32, oldSpell.width()); assertEquals(32, oldSpell.height());
            assertEquals(32, oldSpell.packedWidth()); assertEquals(32, oldSpell.packedHeight());
        }
        int size=runtime.size(); runtime.removeIf(h->removed.contains(h.sprite()));assertEquals(3,size-runtime.size());
        for(String name:Arrays.asList("ancientspellcraft:spells/ray_of_enfeeblement","ebwizardry:spells/frost_sigil","ebwizardry:spells/metamorphosis"))runtime.add(h(name,32,32));
        long started=System.nanoTime(); StitcherCacheLayout.Repair spells=repair(old,runtime);
        assertNull(spells.rejection,spells.rejection);assertEquals(old.holders().size()-3,spells.reused);assertEquals(3,spells.removed);assertEquals(3,spells.added);
        Set<String> unchanged=new HashSet<>(placements(old).keySet());unchanged.removeAll(removed);
        unchanged(old,spells.layout,unchanged);safe(spells.layout,runtime);
        assertTrue(Collections.disjoint(removed,placements(spells.layout).keySet()));
        System.out.println("Real recorded 3-spell delta: "+spells.summary()+" planner+checks ms="+(System.nanoTime()-started)/1000000);
        StitcherCacheFile startup=read(Paths.get(initial));
        List<HolderEntry> reload=runtime(old);
        StitcherCacheLayout.Repair shrink=repair(startup,reload);
        assertNull(shrink.rejection,shrink.rejection);assertEquals(reload.size(),shrink.layout.holders().size());
        Set<String> shared=new HashSet<>(placements(startup).keySet());shared.retainAll(placements(old).keySet());
        unchanged(startup,shrink.layout,shared);safe(shrink.layout,reload);
        System.out.println("Real startup-to-reload delta: "+shrink.summary());
    }
    static StitcherCacheFile read(Path file) throws IOException {
        try(InputStream stream=Files.newInputStream(file);DataInputStream in=new DataInputStream(new GZIPInputStream(stream))) {
            assertEquals(MAGIC,in.readInt());return StitcherCacheFile.readFrom(in);
        }
    }
    static List<HolderEntry> runtime(StitcherCacheFile data) {
        Map<String,int[]> placed=placements(data); List<HolderEntry> out=new ArrayList<>();
        for(HolderEntry h:data.holders()) {
            int[] p=placed.get(h.sprite());
            out.add(new HolderEntry(h.sprite(),h.width(),h.height(),h.scale(),h.rotated(),h.empty(),h.hasPackedSize()?h.packedWidth():p[2],h.hasPackedSize()?h.packedHeight():p[3]));
        }
        return out;
    }
}
