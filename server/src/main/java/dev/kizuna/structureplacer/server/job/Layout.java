package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.cost.CostTable;
import dev.kizuna.structureplacer.server.cost.Cost;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.TemplateView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 结构摆到世界里以后的样子：按放置顺序排好的目标格、该是空气的格，以及结构占的全部格（含空气）。
 * 占格用来区分「结构外的邻居」：放完一批只更新结构外面的邻居，结构里的格保持 NBT 写的状态。
 */
record Layout(Placement placement, List<Target> targets, List<BlockPos> air, Set<BlockPos> footprint) {
    private static final Comparator<Target> ORDER = Comparator.comparing(Target::order)
            .thenComparingInt(target -> target.pos().getY())
            .thenComparingInt(target -> target.pos().getX())
            .thenComparingInt(target -> target.pos().getZ());

    static Layout of(TemplateView view, Placement placement) {
        List<Target> targets = new ArrayList<>();
        Set<BlockPos> footprint = new HashSet<>();
        for (TemplateView.Cell cell : view.blocks()) {
            BlockPos pos = placement.world(cell.pos());
            footprint.add(pos);
            BlockState state = placement.state(cell.state());
            Cost cost = CostTable.cost(state);
            if (cost.placeable()) {
                targets.add(new Target(pos, state, cost, PlacementOrder.of(state)));
            }
        }
        targets.sort(ORDER);
        List<BlockPos> air = new ArrayList<>();
        for (BlockPos relative : view.air()) {
            BlockPos pos = placement.world(relative);
            footprint.add(pos);
            air.add(pos);
        }
        return new Layout(placement, List.copyOf(targets), List.copyOf(air), Set.copyOf(footprint));
    }
}
