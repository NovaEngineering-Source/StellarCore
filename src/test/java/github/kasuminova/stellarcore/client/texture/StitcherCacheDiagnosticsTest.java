package github.kasuminova.stellarcore.client.texture;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class StitcherCacheDiagnosticsTest {
    static StitcherCacheFile.HolderEntry holder(String name, int width, int height, float scale) {
        return new StitcherCacheFile.HolderEntry(name, width, height, scale, false, false);
    }
    static StitcherCacheFile.SlotEntry slot(int x, int y, int w, int h, int holder) {
        return new StitcherCacheFile.SlotEntry(x, y, w, h, holder, Collections.emptyList());
    }
    static StitcherCacheFile data(List<StitcherCacheFile.HolderEntry> holders, List<StitcherCacheFile.SlotEntry> slots) {
        return StitcherCacheFile.of(holders, slots, 32, 32);
    }
    static void rejected(String reason, StitcherCacheFile data, List<StitcherCacheFile.HolderEntry> runtime, int maxW, int maxH) {
        StitcherCacheFile.Match match = data.validate(runtime, maxW, maxH);
        assertNull(match.extras); assertNotNull(match.rejection);
        assertTrue(match.rejection.startsWith(reason), match.rejection);
    }
    @Test void eachRejectionBranchIdentifiesTheFirstInvalidInput() {
        StitcherCacheFile.HolderEntry a = holder("test:a", 16, 16, 1);
        List<StitcherCacheFile.HolderEntry> same = Collections.singletonList(a);
        List<StitcherCacheFile.SlotEntry> slots = Collections.singletonList(slot(0, 0, 16, 16, 0));
        StitcherCacheFile valid = data(same, slots);
        rejected("ATLAS_INVALID", StitcherCacheFile.of(same, slots, 0, 32), same, 32, 32);
        rejected("ATLAS_LIMIT", valid, same, 16, 32);
        rejected("ATLAS_NOT_POWER_OF_TWO", StitcherCacheFile.of(same, slots, 24, 32), same, 32, 32);
        rejected("DUPLICATE_RUNTIME_SPRITE", valid, Arrays.asList(a, a), 32, 32);
        rejected("DUPLICATE_CACHED_SPRITE", data(Arrays.asList(a, a), slots), same, 32, 32);
        rejected("CACHED_SPRITE_ABSENT", valid, Collections.emptyList(), 32, 32);
        rejected("CACHED_HOLDER_INVALID", data(Collections.singletonList(holder("test:a", 0, 16, 1)), slots), same, 32, 32);
        rejected("HOLDER_SIZE_CHANGED", valid, Collections.singletonList(holder("test:a", 32, 16, 1)), 32, 32);
        rejected("CACHED_SCALE_INVALID", data(Collections.singletonList(holder("test:a", 16, 16, Float.NaN)), slots), same, 32, 32);
        rejected("HOLDER_SCALE_CHANGED", valid, Collections.singletonList(holder("test:a", 16, 16, .5F)), 32, 32);
        rejected("SLOT_SIZE_INVALID", data(same, Collections.singletonList(slot(0, 0, 0, 16, 0))), same, 32, 32);
        rejected("SLOT_OUTSIDE_PARENT", data(same, Collections.singletonList(slot(24, 0, 16, 16, 0))), same, 32, 32);
        rejected("SLOT_HOLDER_INDEX_INVALID", data(same, Collections.singletonList(slot(0, 0, 16, 16, 2))), same, 32, 32);
        rejected("SLOT_HOLDER_HAS_CHILDREN", data(same, Collections.singletonList(new StitcherCacheFile.SlotEntry(0, 0, 32, 32, 0, slots))), same, 32, 32);
        rejected("HOLDER_PLACED_TWICE", data(same, Arrays.asList(slot(0, 0, 16, 16, 0), slot(16, 0, 16, 16, 0))), same, 32, 32);
        rejected("HOLDER_NOT_PLACED", data(same, Collections.emptyList()), same, 32, 32);
        assertTrue(valid.validate(same, 32, 32).extras.isEmpty());
    }
    @Test void sameCountWithDifferentNamesRemainsInvalidAndPrintsTheMissingSprite() {
        StitcherCacheFile data = data(Collections.singletonList(holder("wizard:old_spell", 16, 16, 1)),
                Collections.singletonList(slot(0, 0, 16, 16, 0)));
        StitcherCacheFile.Match match = data.validate(Collections.singletonList(holder("wizard:new_spell", 16, 16, 1)), 32, 32);
        assertNull(match.extras);
        assertTrue(match.rejection.contains("CACHED_SPRITE_ABSENT"));
        assertTrue(match.rejection.contains("sprite=wizard:old_spell"));
        assertTrue(match.rejection.contains("size=16x16 scale=1.0"));
        assertTrue(match.rejection.contains("runtime=absent"));
    }
    @Test void actualCacheDeltaReportsARealMissingNameWhileBothLayoutsRemainValid() throws Exception {
        String before = System.getenv("STELLAR_STITCHER_CACHE_BEFORE");
        String after = System.getenv("STELLAR_STITCHER_CACHE_AFTER");
        assumeTrue(before != null && after != null, "Set cache snapshot paths for live-pack replay");
        StitcherCacheFile first = read(Paths.get(before)); StitcherCacheFile second = read(Paths.get(after));
        assertNotNull(first.validate(first.holders(), 32768, 32768).extras);
        assertNotNull(second.validate(second.holders(), 32768, 32768).extras);
        Set<String> current = new HashSet<>(); for (StitcherCacheFile.HolderEntry h : second.holders()) current.add(h.sprite());
        String missing = first.holders().stream().map(StitcherCacheFile.HolderEntry::sprite)
                .filter(name -> !current.contains(name)).findFirst().orElseThrow(AssertionError::new);
        StitcherCacheFile.Match match = first.validate(second.holders(), 32768, 32768);
        assertNull(match.extras);
        assertTrue(match.rejection.startsWith("CACHED_SPRITE_ABSENT"), match.rejection);
        assertTrue(match.rejection.contains("sprite=" + missing), match.rejection);
    }
    static StitcherCacheFile read(Path path) throws IOException {
        try (InputStream file = Files.newInputStream(path); DataInputStream in = new DataInputStream(new GZIPInputStream(file))) {
            assertEquals(StitcherCacheFile.MAGIC, in.readInt()); return StitcherCacheFile.readFrom(in);
        }
    }
}
