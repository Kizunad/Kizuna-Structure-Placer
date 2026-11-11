package dev.kizuna.structureplacer.server.cost;

import dev.kizuna.structureplacer.shared.PlacerIds;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;

/** 规格 §4.2 的用量表：方块状态 → 生存模式下要扣的料。表里没覆盖的特殊方块按「一个方块物品」算。 */
public final class CostTable {
    public static final TagKey<Block> SURVIVAL_FORBIDDEN =
            TagKey.create(Registries.BLOCK, PlacerIds.id("survival_forbidden"));
    private static final String AGE = "age";
    private static final int DOUBLE_SLAB_ITEMS = 2;
    /** 数量就写在状态里的方块：蜡烛、海泡菜、海龟蛋、花簇、落叶堆、雪层。 */
    private static final List<IntegerProperty> COUNTED = List.of(
            BlockStateProperties.CANDLES,
            BlockStateProperties.PICKLES,
            BlockStateProperties.EGGS,
            BlockStateProperties.FLOWER_AMOUNT,
            BlockStateProperties.SEGMENT_AMOUNT,
            BlockStateProperties.LAYERS);
    private static final Map<Block, Item> CAULDRON_BUCKETS = Map.of(
            Blocks.WATER_CAULDRON, Items.WATER_BUCKET,
            Blocks.LAVA_CAULDRON, Items.LAVA_BUCKET,
            Blocks.POWDER_SNOW_CAULDRON, Items.POWDER_SNOW_BUCKET);

    private CostTable() {}

    public static Cost cost(BlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.PISTON_HEAD || block == Blocks.MOVING_PISTON) {
            return Cost.of(CostKind.SKIP, state);
        }
        if (block instanceof LiquidBlock) {
            return fluid(state);
        }
        Optional<Direction> partner = partner(state);
        if (partner.isPresent()) {
            return Cost.free(state, partner.get());
        }
        if (state.is(SURVIVAL_FORBIDDEN)) {
            return Cost.of(CostKind.FORBIDDEN, state);
        }
        if (block instanceof BaseFireBlock) {
            return Cost.of(CostKind.FIRE, state);
        }
        if (block == Blocks.POWDER_SNOW) {
            return Cost.withBucket(CostKind.BUCKET, Items.AIR, Items.POWDER_SNOW_BUCKET, state);
        }
        Item cauldronBucket = CAULDRON_BUCKETS.get(block);
        if (cauldronBucket != null) {
            return Cost.withBucket(CostKind.ITEM_AND_BUCKET, Items.CAULDRON, cauldronBucket, state);
        }
        Item item = block.asItem();
        if (item == Items.AIR) {
            return Cost.of(CostKind.UNOBTAINABLE, state);
        }
        return Cost.items(item, count(state), youngest(state));
    }

    private static Cost fluid(BlockState state) {
        // 只放源头；流动的水和熔岩自己会流过来。
        FluidState fluid = state.getFluidState();
        if (!fluid.isSource()) {
            return Cost.of(CostKind.SKIP, state);
        }
        Item bucket = fluid.getType().getBucket();
        if (bucket == Items.AIR) {
            return Cost.of(CostKind.UNOBTAINABLE, state);
        }
        return Cost.withBucket(CostKind.BUCKET, Items.AIR, bucket, state);
    }

    /** 门、高花的上半等下半，床头等床尾；另一半所在的方向。 */
    private static Optional<Direction> partner(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return Optional.of(Direction.DOWN);
        }
        if (state.hasProperty(BlockStateProperties.BED_PART)
                && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
            return Optional.of(BedBlock.getConnectedDirection(state));
        }
        return Optional.empty();
    }

    private static int count(BlockState state) {
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)
                && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
            return DOUBLE_SLAB_ITEMS;
        }
        for (IntegerProperty property : COUNTED) {
            if (state.hasProperty(property)) {
                return state.getValue(property);
            }
        }
        if (state.getBlock() instanceof MultifaceBlock) {
            return Math.max(1, MultifaceBlock.availableFaces(state).size());
        }
        return 1;
    }

    /** 带 age 的方块一律从最小值放，避免用种子直接换成熟作物。 */
    static BlockState youngest(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(AGE)) {
                return minimum(state, property);
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState minimum(BlockState state, Property<T> property) {
        T lowest = property.getPossibleValues().stream().min(Comparable::compareTo).orElseThrow();
        return state.setValue(property, lowest);
    }
}
