package github.kasuminova.stellarcore.common.util;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BlockPosCollectionsHeightTest {
    @Test void signedPackedPositionsKeepCurrentExtendedHeightsDistinct() {
        BlockPosSet set = new BlockPosSet();
        BlockPos2IntMap ints = new BlockPos2IntMap();
        BlockPos2ValueMap<String> values = new BlockPos2ValueMap<>();
        Set<BlockPos> expected = new HashSet<>();
        for (int y : new int[]{-2048, -64, -1, 0, 255, 256, 319, 2047}) {
            BlockPos pos = new BlockPos(-17, y, 33);
            assertEquals(pos, BlockPos.fromLong(pos.toLong()));
            set.add(pos); ints.put(pos, y); values.put(pos, "y=" + y); expected.add(pos);
        }
        assertEquals(expected, new HashSet<>(set)); assertEquals(expected, ints.keySet()); assertEquals(expected, values.keySet());
        for (BlockPos pos : expected) {
            assertTrue(set.contains(pos)); assertEquals(pos.getY(), ints.getInt(pos)); assertEquals("y=" + pos.getY(), values.get(pos));
        }
    }
}
