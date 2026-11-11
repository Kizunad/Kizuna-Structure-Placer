package dev.kizuna.structureplacer.server.stock;

import net.minecraft.core.BlockPos;

/** 最外层物品放在哪；扣料后最外层物品按这里写回。 */
public sealed interface Root {
    /** 玩家原版槽，槽号同 {@link net.minecraft.world.entity.player.Inventory}。 */
    record PlayerSlot(int slot) implements Root {}

    /** 附近容器的一格。 */
    record ContainerSlot(BlockPos pos, int slot) implements Root {}

    /** BS3D 随身树里的一件普通物品，键是它的实例 UUID，写回走 BS3D 的 rewriteStored。 */
    record StoredItem(String itemId) implements Root {}
}
