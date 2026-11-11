package dev.kizuna.structureplacer.shared;

import java.util.Optional;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 「已经放好」的判定，两端共用。
 * 准确模式要同一方块、属性一样；石头模式要同组、两边共有的属性一样。
 * 作物的 age 不比较；目标含水而世界里不含水时报 {@link CellStatus#NEEDS_WATER}。
 */
public final class PlacedRule {
    private static final String AGE = "age";

    private PlacedRule() {}

    public static CellStatus status(BlockState world, BlockState target, MatchMode mode) {
        if (matches(world, target, mode)) {
            if (wantsWater(target) && !wantsWater(world)) {
                return CellStatus.NEEDS_WATER;
            }
            return CellStatus.PLACED;
        }
        if (world.canBeReplaced()) {
            return CellStatus.OPEN;
        }
        return CellStatus.BLOCKED;
    }

    static boolean matches(BlockState world, BlockState target, MatchMode mode) {
        Block block = world.getBlock();
        if (block == target.getBlock()) {
            return sharedPropertiesEqual(world, target);
        }
        if (mode == MatchMode.EXACT) {
            return false;
        }
        Optional<StoneGroup> group = StoneGroup.of(target);
        return group.isPresent() && group.get().contains(world) && sharedPropertiesEqual(world, target);
    }

    private static boolean sharedPropertiesEqual(BlockState world, BlockState target) {
        // 两个方块同名的属性才比较；含水另算，age 不算。
        for (Property<?> property : target.getProperties()) {
            String name = property.getName();
            if (name.equals(AGE) || property == BlockStateProperties.WATERLOGGED) {
                continue;
            }
            Property<?> other = world.getBlock().getStateDefinition().getProperty(name);
            if (other != null && !valueName(world, other).equals(valueName(target, property))) {
                return false;
            }
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    public static boolean wantsWater(BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED);
    }
}
