package dev.kizuna.structureplacer.server.cost;

import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 一格的用量：扣什么物品、几个，另外要不要桶；state 是生存模式下实际放的状态（作物 age 归零）。
 * partner 是跟着放的另一半所在方向，比如门上半要等下面的门放好。
 */
public record Cost(CostKind kind, Item item, int count, Item bucket, BlockState state,
                   Optional<Direction> partner) {
    static Cost of(CostKind kind, BlockState state) {
        return new Cost(kind, Items.AIR, 0, Items.AIR, state, Optional.empty());
    }

    static Cost items(Item item, int count, BlockState state) {
        return new Cost(CostKind.ITEM, item, count, Items.AIR, state, Optional.empty());
    }

    static Cost withBucket(CostKind kind, Item item, Item bucket, BlockState state) {
        return new Cost(kind, item, 1, bucket, state, Optional.empty());
    }

    static Cost free(BlockState state, Direction partner) {
        return new Cost(CostKind.FREE, Items.AIR, 0, Items.AIR, state, Optional.of(partner));
    }

    /** 这一格会不会放进世界（生存拿不到的格在创造模式下照样放）。 */
    public boolean placeable() {
        return kind != CostKind.SKIP;
    }
}
