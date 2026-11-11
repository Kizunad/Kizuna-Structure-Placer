package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.stock.Take;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 一格的分配结果。state 为空表示料不够、这格不放；不为空时照它放。
 * needs 是这格要的料（确认页按它合计「需要」），missing 是没拿到的，
 * 含水缺水桶时方块照样放，只在 missing 里记一笔。returns 是放好以后还给玩家的空桶。
 */
record Allocation(Optional<BlockState> state, List<Need> needs, List<Need> missing, List<Take> takes,
                  List<ItemStack> returns) {
    /** 创造模式：不扣料，照给定状态放。 */
    static Allocation free(BlockState state) {
        return new Allocation(Optional.of(state), List.of(), List.of(), List.of(), List.of());
    }

    /** 分配时一边找一边往里记，最后定型。 */
    static final class Draft {
        private final List<Need> needs = new ArrayList<>();
        private final List<Need> missing = new ArrayList<>();
        private final List<Take> takes = new ArrayList<>();
        private final List<ItemStack> returns = new ArrayList<>();

        void need(MaterialKey key, int count) {
            needs.add(new Need(key, count));
        }

        void miss(MaterialKey key, int count) {
            missing.add(new Need(key, count));
        }

        void took(List<Take> taken) {
            takes.addAll(taken);
        }

        void giveBack(ItemStack stack) {
            returns.add(stack);
        }

        Allocation place(BlockState state) {
            return new Allocation(Optional.of(state), List.copyOf(needs), List.copyOf(missing), List.copyOf(takes),
                    List.copyOf(returns));
        }

        Allocation shortage() {
            return new Allocation(Optional.empty(), List.copyOf(needs), List.copyOf(missing), List.of(), List.of());
        }
    }
}
