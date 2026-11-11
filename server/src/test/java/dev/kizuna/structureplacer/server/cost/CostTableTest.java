package dev.kizuna.structureplacer.server.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.kizuna.structureplacer.server.TestBootstrap;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 规格 §4.2 用量表里几类特殊方块。 */
final class CostTableTest {
    private static final int THREE_CANDLES = 3;
    private static final int RIPE = 7;
    private static final int FLOWING = 3;

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.init();
    }

    @Test
    void doubleSlabTakesTwoSlabs() {
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        Cost cost = CostTable.cost(slab);
        assertEquals(CostKind.ITEM, cost.kind());
        assertEquals(Items.STONE_SLAB, cost.item());
        assertEquals(2, cost.count());
    }

    @Test
    void candlesCountFromState() {
        BlockState candles = Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, THREE_CANDLES);
        Cost cost = CostTable.cost(candles);
        assertEquals(Items.CANDLE, cost.item());
        assertEquals(THREE_CANDLES, cost.count());
    }

    @Test
    void upperDoorHalfFollowsLowerHalf() {
        BlockState lower = Blocks.OAK_DOOR.defaultBlockState();
        BlockState upper = lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        assertEquals(CostKind.ITEM, CostTable.cost(lower).kind());
        assertEquals(1, CostTable.cost(lower).count());
        Cost cost = CostTable.cost(upper);
        assertEquals(CostKind.FREE, cost.kind());
        assertEquals(0, cost.count());
        assertEquals(Optional.of(Direction.DOWN), cost.partner());
    }

    @Test
    void bedHeadFollowsFoot() {
        BlockState head = Blocks.BED.red().defaultBlockState()
                .setValue(BedBlock.FACING, Direction.EAST)
                .setValue(BedBlock.PART, BedPart.HEAD);
        Cost cost = CostTable.cost(head);
        assertEquals(CostKind.FREE, cost.kind());
        assertEquals(Optional.of(Direction.WEST), cost.partner());
    }

    @Test
    void waterSourceTakesBucketAndFlowingWaterIsSkipped() {
        Cost source = CostTable.cost(Blocks.WATER.defaultBlockState());
        assertEquals(CostKind.BUCKET, source.kind());
        assertEquals(Items.WATER_BUCKET, source.bucket());
        BlockState flowing = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, FLOWING);
        assertEquals(CostKind.SKIP, CostTable.cost(flowing).kind());
    }

    @Test
    void filledCauldronTakesCauldronAndBucket() {
        Cost cost = CostTable.cost(Blocks.WATER_CAULDRON.defaultBlockState());
        assertEquals(CostKind.ITEM_AND_BUCKET, cost.kind());
        assertEquals(Items.CAULDRON, cost.item());
        assertEquals(Items.WATER_BUCKET, cost.bucket());
    }

    @Test
    void ripeCropIsPlantedFromSeed() {
        BlockState ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, RIPE);
        Cost cost = CostTable.cost(ripe);
        assertEquals(Items.WHEAT_SEEDS, cost.item());
        assertEquals(0, cost.state().getValue(CropBlock.AGE));
    }

    @Test
    void fireUsesFireKind() {
        assertEquals(CostKind.FIRE, CostTable.cost(Blocks.FIRE.defaultBlockState()).kind());
        assertEquals(CostKind.FIRE, CostTable.cost(Blocks.SOUL_FIRE.defaultBlockState()).kind());
    }

    @Test
    void waterloggedSlabStillTakesOneSlab() {
        // 含水用的水桶由分配时另外扣，用量表只管方块本身。
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        Cost cost = CostTable.cost(slab);
        assertEquals(CostKind.ITEM, cost.kind());
        assertEquals(1, cost.count());
    }

    @Test
    void pistonHeadIsSkipped() {
        assertEquals(CostKind.SKIP, CostTable.cost(Blocks.PISTON_HEAD.defaultBlockState()).kind());
    }
}
