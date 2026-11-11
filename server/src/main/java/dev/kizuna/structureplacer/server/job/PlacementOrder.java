package dev.kizuna.structureplacer.server.job;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 放置顺序的大类，照原版 StructureTemplate 的分法再加上流体和火：
 * 完整方块先放，好让火把、地毯这类有地方附着；流体最后，免得水先流进还没放方块的格子。
 */
enum PlacementOrder {
    FULL_BLOCK,
    OTHER,
    BLOCK_ENTITY,
    FLUID,
    FIRE;

    static PlacementOrder of(BlockState state) {
        if (state.getBlock() instanceof BaseFireBlock) {
            return FIRE;
        }
        if (state.getBlock() instanceof LiquidBlock) {
            return FLUID;
        }
        if (state.hasBlockEntity()) {
            return BLOCK_ENTITY;
        }
        boolean fullShape = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (!state.getBlock().hasDynamicShape() && fullShape) {
            return FULL_BLOCK;
        }
        return OTHER;
    }
}
