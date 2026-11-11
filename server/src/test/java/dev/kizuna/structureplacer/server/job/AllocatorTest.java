package dev.kizuna.structureplacer.server.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.kizuna.structureplacer.server.TestBootstrap;
import dev.kizuna.structureplacer.server.cost.CostTable;
import dev.kizuna.structureplacer.server.stock.Stock;
import dev.kizuna.structureplacer.server.stock.Supply;
import dev.kizuna.structureplacer.server.stock.Take;
import dev.kizuna.structureplacer.server.stock.TestStocks;
import dev.kizuna.structureplacer.server.stock.Tier;
import dev.kizuna.structureplacer.shared.GroupOverrides;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.SharedSettings;
import dev.kizuna.structureplacer.shared.StoneGroup;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 挑料：找料顺序、石头模式的「原方块优先 → 黏住的替代 → 属性兼容的新替代」，以及火、含水和缺料。
 * 单元测试里没有数据包标签，分组成员用配置的「增加」项给出。
 */
final class AllocatorTest {
    private static final int PLENTY = 10;
    private static final int FEW = 3;
    private static final int TWO = 2;

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.init();
        Map<StoneGroup, Set<Block>> added = Map.of(
                StoneGroup.STONE_STAIRS,
                Set.of(Blocks.BLACKSTONE_STAIRS, Blocks.COBBLESTONE_STAIRS, Blocks.STONE_BRICK_STAIRS),
                StoneGroup.STONE_WALLS, Set.of(Blocks.BLACKSTONE_WALL, Blocks.COBBLESTONE_WALL),
                StoneGroup.WOOD_FULL, Set.of(Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.OAK_PLANKS));
        SharedSettings defaults = SharedSettings.DEFAULT;
        SharedSettings.set(new SharedSettings(defaults.maxDistance(), defaults.defaultMode(),
                new GroupOverrides(added, Map.of())));
    }

    @AfterAll
    static void reset() {
        SharedSettings.set(SharedSettings.DEFAULT);
    }

    @Test
    void takesTiersInScanOrder() {
        TestStocks builder = TestStocks.builder();
        for (Tier tier : Tier.values()) {
            builder.add(tier, new ItemStack(Items.STONE));
        }
        Allocator allocator = allocator(builder.build(), MatchMode.EXACT);
        List<Tier> order = new ArrayList<>();
        for (int i = 0; i < Tier.values().length; i++) {
            Allocation allocation = allocate(allocator, Blocks.STONE.defaultBlockState());
            order.add(allocation.takes().getFirst().supply().tier());
        }
        assertEquals(List.of(Tier.values()), order);
    }

    @Test
    void doubleSlabSplitsAcrossSupplies() {
        Stock stock = TestStocks.builder()
                .add(Tier.INVENTORY, new ItemStack(Items.STONE_SLAB))
                .add(Tier.NEARBY, new ItemStack(Items.STONE_SLAB))
                .build();
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        Allocation allocation = allocate(allocator(stock, MatchMode.EXACT), slab);
        assertTrue(allocation.state().isPresent());
        assertEquals(List.of(Tier.INVENTORY, Tier.NEARBY), allocation.takes().stream()
                .map(take -> take.supply().tier())
                .toList());
    }

    @Test
    void shortageTakesNothing() {
        Stock stock = TestStocks.builder().add(Tier.INVENTORY, new ItemStack(Items.STONE_SLAB)).build();
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        Allocation allocation = allocate(allocator(stock, MatchMode.EXACT), slab);
        assertTrue(allocation.state().isEmpty());
        assertEquals(List.of(new Need(new MaterialKey.OfItem(Items.STONE_SLAB), TWO)), allocation.missing());
        assertEquals(1, stock.available(Items.STONE_SLAB));
    }

    @Test
    void stoneModeUsesOriginalFromAnyTierFirst() {
        Stock stock = TestStocks.builder()
                .add(Tier.INVENTORY, new ItemStack(Items.COBBLESTONE_STAIRS, PLENTY))
                .add(Tier.NEARBY_BOXES, new ItemStack(Items.BLACKSTONE_STAIRS))
                .build();
        BlockState stairs = Blocks.BLACKSTONE_STAIRS.defaultBlockState();
        Allocation allocation = allocate(allocator(stock, MatchMode.STONE), stairs);
        assertEquals(Blocks.BLACKSTONE_STAIRS, allocation.state().orElseThrow().getBlock());
        assertEquals(Tier.NEARBY_BOXES, allocation.takes().getFirst().supply().tier());
    }

    @Test
    void stoneModeCopiesStairProperties() {
        Stock stock = TestStocks.builder().add(Tier.INVENTORY, new ItemStack(Items.COBBLESTONE_STAIRS)).build();
        BlockState original = Blocks.BLACKSTONE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.EAST)
                .setValue(StairBlock.HALF, Half.TOP)
                .setValue(StairBlock.SHAPE, StairsShape.OUTER_LEFT);
        BlockState placed = allocate(allocator(stock, MatchMode.STONE), original).state().orElseThrow();
        assertEquals(Blocks.COBBLESTONE_STAIRS, placed.getBlock());
        assertEquals(Direction.EAST, placed.getValue(StairBlock.FACING));
        assertEquals(Half.TOP, placed.getValue(StairBlock.HALF));
        assertEquals(StairsShape.OUTER_LEFT, placed.getValue(StairBlock.SHAPE));
    }

    @Test
    void stickyChoiceAvoidsCheckerboard() {
        // 两种替代一样多，先按 ID 挑中圆石楼梯；之后即使石砖楼梯更多也继续用圆石，直到用完。
        Stock stock = TestStocks.builder()
                .add(Tier.INVENTORY, new ItemStack(Items.COBBLESTONE_STAIRS, FEW))
                .add(Tier.INVENTORY, new ItemStack(Items.STONE_BRICK_STAIRS, FEW))
                .build();
        Allocator allocator = allocator(stock, MatchMode.STONE);
        List<Block> placed = new ArrayList<>();
        for (int i = 0; i <= FEW; i++) {
            placed.add(allocate(allocator, Blocks.BLACKSTONE_STAIRS.defaultBlockState()).state().orElseThrow()
                    .getBlock());
        }
        assertEquals(List.of(Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_STAIRS,
                Blocks.STONE_BRICK_STAIRS), placed);
    }

    @Test
    void compatiblePropertiesWinOverQuantity() {
        // 原木有 axis：同样有 axis 的云杉原木比数量更多的橡木木板优先。
        Stock stock = TestStocks.builder()
                .add(Tier.INVENTORY, new ItemStack(Items.OAK_PLANKS, PLENTY))
                .add(Tier.INVENTORY, new ItemStack(Items.SPRUCE_LOG, TWO))
                .build();
        BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        BlockState placed = allocate(allocator(stock, MatchMode.STONE), log).state().orElseThrow();
        assertEquals(Blocks.SPRUCE_LOG, placed.getBlock());
        assertEquals(Direction.Axis.X, placed.getValue(RotatedPillarBlock.AXIS));
    }

    @Test
    void logAxisIsDroppedOnPlanks() {
        BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        assertEquals(Blocks.OAK_PLANKS.defaultBlockState(), Allocator.substitute(log, Blocks.OAK_PLANKS));
    }

    @Test
    void wallConnectionsAreCopied() {
        BlockState wall = Blocks.BLACKSTONE_WALL.defaultBlockState()
                .setValue(WallBlock.NORTH, WallSide.LOW)
                .setValue(WallBlock.EAST, WallSide.TALL)
                .setValue(WallBlock.UP, false);
        BlockState copied = Allocator.substitute(wall, Blocks.COBBLESTONE_WALL);
        assertEquals(WallSide.LOW, copied.getValue(WallBlock.NORTH));
        assertEquals(WallSide.TALL, copied.getValue(WallBlock.EAST));
        assertEquals(false, copied.getValue(WallBlock.UP));
    }

    @Test
    void fireUsesFlintAndSteelBeforeFireCharge() {
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        Stock stock = TestStocks.builder()
                .add(Tier.INVENTORY, new ItemStack(Items.FIRE_CHARGE))
                .add(Tier.NEARBY, flint)
                .build();
        Allocation allocation = allocate(allocator(stock, MatchMode.EXACT), Blocks.FIRE.defaultBlockState());
        Take take = allocation.takes().getFirst();
        assertEquals(Items.FLINT_AND_STEEL, take.supply().stack().getItem());
        assertEquals(1, take.amount());
        Supply charge = stock.matching(Items.FIRE_CHARGE).getFirst();
        assertEquals(1, charge.remaining());
    }

    @Test
    void waterloggingTakesBucketAndReturnsEmptyOne() {
        Stock stock = TestStocks.builder()
                .add(Tier.INVENTORY, new ItemStack(Items.STONE_SLAB))
                .add(Tier.INVENTORY, new ItemStack(Items.WATER_BUCKET))
                .build();
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        Allocation allocation = allocate(allocator(stock, MatchMode.EXACT), slab);
        assertTrue(allocation.state().orElseThrow().getValue(BlockStateProperties.WATERLOGGED));
        assertEquals(TWO, allocation.takes().size());
        assertEquals(Items.BUCKET, allocation.returns().getFirst().getItem());
    }

    @Test
    void missingBucketStillPlacesDryBlock() {
        Stock stock = TestStocks.builder().add(Tier.INVENTORY, new ItemStack(Items.STONE_SLAB)).build();
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        Allocation allocation = allocate(allocator(stock, MatchMode.EXACT), slab);
        assertEquals(false, allocation.state().orElseThrow().getValue(BlockStateProperties.WATERLOGGED));
        assertEquals(List.of(new Need(MaterialKey.Special.WATERLOGGING, 1)), allocation.missing());
    }

    private static Allocator allocator(Stock stock, MatchMode mode) {
        return new Allocator(stock, mode, new HashMap<>());
    }

    private static Allocation allocate(Allocator allocator, BlockState state) {
        Target target = new Target(BlockPos.ZERO, state, CostTable.cost(state), PlacementOrder.of(state));
        return allocator.allocate(target, Blocks.AIR.defaultBlockState());
    }
}
