package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.cost.Cost;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** 要放的一格：世界坐标、转向后的目标状态和它的用量。 */
record Target(BlockPos pos, BlockState state, Cost cost, PlacementOrder order) {}
