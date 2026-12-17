package github.kasuminova.stellarcore.mixin.minecraft.world_pos_judgement;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorldHeightDelegationTest {
    @Test void validityUsesTargetHeightMethodForVanillaAndExtendedWorlds() {
        TargetWorld world = new TargetWorld();
        for (int[] range : new int[][]{{0, 256}, {-64, 320}, {-128, 512}}) {
            world.min = range[0]; world.max = range[1];
            for (int y : new int[]{-129, -128, -65, -64, -1, 0, 255, 256, 319, 320, 511, 512}) {
                BlockPos pos = new BlockPos(0, y, 0);
                int before = world.calls;
                assertEquals(y >= world.min && y < world.max, world.isValid(pos), "height " + y);
                assertSame(pos, world.lastPosition);
                assertEquals(before + 1, world.calls); // one target call, no self-recursion
            }
        }
    }

    @Test void horizontalBoundsRemainIndependentOfWorldHeight() {
        TargetWorld world = new TargetWorld(); world.min = -64; world.max = 320;
        assertTrue(world.isValid(new BlockPos(-30000000, -64, -30000000)));
        assertTrue(world.isValid(new BlockPos(29999999, 319, 29999999)));
        assertFalse(world.isValid(new BlockPos(-30000001, 0, 0)));
        assertFalse(world.isValid(new BlockPos(30000000, 0, 0)));
        assertFalse(world.isValid(new BlockPos(0, 0, -30000001)));
        assertFalse(world.isValid(new BlockPos(0, 0, 30000000)));
        assertFalse(world.isValid(new BlockPos(0, -65, 0)));
        assertFalse(world.isValid(new BlockPos(0, 320, 0)));
    }

    // Supplies the method which the @Shadow binds to on the target World. Its
    // bounds deliberately change on the same instance, ruling out a cached range.
    private static final class TargetWorld extends MixinWorld {
        int min, max, calls;
        BlockPos lastPosition;
        @Override public boolean isOutsideBuildHeight(BlockPos pos) {
            calls++; lastPosition = pos;
            return pos.getY() < min || pos.getY() >= max;
        }
    }
}
