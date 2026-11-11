package dev.kizuna.structureplacer.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.kizuna.structureplacer.server.TestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 锚点和结构原点在四个朝向下的换算。用 5×3×7 这种长宽不同的尺寸，转 90° 时长宽要对调。
 * 底面中心 (2, 0, 3) 无论怎么转都落在锚点上。
 */
final class PlacementTest {
    private static final Vec3i SIZE = new Vec3i(5, 3, 7);
    private static final BlockPos ANCHOR = new BlockPos(100, 64, -20);
    private static final BlockPos PIVOT = new BlockPos(2, 0, 3);
    private static final BlockPos FAR_CORNER = new BlockPos(4, 2, 6);

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.init();
    }

    @Test
    void pivotStaysOnAnchorInEveryRotation() {
        for (Rotation rotation : Rotation.values()) {
            Placement placement = new Placement(ANCHOR, rotation, SIZE);
            assertEquals(ANCHOR, placement.world(PIVOT), rotation.getSerializedName());
        }
    }

    @Test
    void originMovesAroundPivot() {
        assertEquals(ANCHOR.offset(-2, 0, -3), world(Rotation.NONE, BlockPos.ZERO));
        assertEquals(ANCHOR.offset(3, 0, -2), world(Rotation.CLOCKWISE_90, BlockPos.ZERO));
        assertEquals(ANCHOR.offset(2, 0, 3), world(Rotation.CLOCKWISE_180, BlockPos.ZERO));
        assertEquals(ANCHOR.offset(-3, 0, 2), world(Rotation.COUNTERCLOCKWISE_90, BlockPos.ZERO));
    }

    @Test
    void farCornerMovesAroundPivot() {
        assertEquals(ANCHOR.offset(2, 2, 3), world(Rotation.NONE, FAR_CORNER));
        assertEquals(ANCHOR.offset(-3, 2, 2), world(Rotation.CLOCKWISE_90, FAR_CORNER));
        assertEquals(ANCHOR.offset(-2, 2, -3), world(Rotation.CLOCKWISE_180, FAR_CORNER));
        assertEquals(ANCHOR.offset(3, 2, -2), world(Rotation.COUNTERCLOCKWISE_90, FAR_CORNER));
    }

    @Test
    void boundsSwapWidthAndDepthOnQuarterTurns() {
        BoundingBox straight = new Placement(ANCHOR, Rotation.NONE, SIZE).bounds();
        assertEquals(SIZE.getX(), straight.getXSpan());
        assertEquals(SIZE.getZ(), straight.getZSpan());
        BoundingBox turned = new Placement(ANCHOR, Rotation.CLOCKWISE_90, SIZE).bounds();
        assertEquals(SIZE.getZ(), turned.getXSpan());
        assertEquals(SIZE.getY(), turned.getYSpan());
        assertEquals(SIZE.getX(), turned.getZSpan());
    }

    @Test
    void stateTurnsWithStructure() {
        BlockState stairs = Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        Placement placement = new Placement(ANCHOR, Rotation.CLOCKWISE_90, SIZE);
        assertEquals(Direction.EAST, placement.state(stairs).getValue(StairBlock.FACING));
    }

    private static BlockPos world(Rotation rotation, BlockPos relative) {
        return new Placement(ANCHOR, rotation, SIZE).world(relative);
    }
}
