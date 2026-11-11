package dev.kizuna.structureplacer.server.job;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 往世界里写方块（规格 §5）。每格按 NBT 的状态直接写，不让邻格重算连接；
 * 一批写完以后只更新结构外面的邻居，再给每格发一次邻居通知，让沙子下落、水开始流。
 */
final class CellPlacer {
    /** 只通知客户端、形状已知：不触发邻居更新，结构里的楼梯、墙保持 NBT 写的连接。 */
    static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** 和原版 BlockItem 放方块时的音量、音调一样。 */
    private static final float VOLUME_OFFSET = 1.0F;
    private static final float VOLUME_DIVISOR = 2.0F;
    private static final float PITCH_SCALE = 0.8F;

    private CellPlacer() {}

    /** 放之前的检查：另一半在不在、立不立得住、会不会掉、有没有活物挡着。 */
    static Check check(ServerLevel level, Target target, BlockState state) {
        BlockPos pos = target.pos();
        Optional<Direction> partner = target.cost().partner();
        if (partner.isPresent() && !level.getBlockState(pos.relative(partner.get())).is(state.getBlock())) {
            return Check.UNSUPPORTED;
        }
        if (!state.canSurvive(level, pos)) {
            return Check.UNSUPPORTED;
        }
        if (state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()))) {
            return Check.UNSUPPORTED;
        }
        if (!level.isUnobstructed(state, pos, CollisionContext.empty())) {
            return Check.ENTITY;
        }
        return Check.OK;
    }

    static boolean place(ServerLevel level, BlockPos pos, BlockState state) {
        return level.setBlock(pos, state, PLACE_FLAGS);
    }

    /** 一批放完以后：结构外的邻居按新方块重算形状，再给每格发邻居通知。 */
    static void settle(ServerLevel level, List<BlockPos> placed, Set<BlockPos> footprint) {
        for (BlockPos pos : placed) {
            BlockState state = level.getBlockState(pos);
            for (Direction direction : Direction.values()) {
                BlockPos neighborPos = pos.relative(direction);
                if (!footprint.contains(neighborPos)) {
                    reshape(level, neighborPos, direction.getOpposite(), pos, state);
                }
            }
        }
        for (BlockPos pos : placed) {
            level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        }
    }

    private static void reshape(ServerLevel level, BlockPos pos, Direction towards, BlockPos placedPos,
                                BlockState placed) {
        BlockState state = level.getBlockState(pos);
        BlockState updated = state.updateShape(level, level, pos, towards, placedPos, placed, level.getRandom());
        if (updated != state) {
            Block.updateOrDestroy(state, updated, level, pos, PLACE_FLAGS);
        }
    }

    /** 一个 tick 只响一次，不然一次放 16 格会响成一片。 */
    static void playSound(ServerLevel level, BlockPos pos, BlockState state) {
        SoundType sound = state.getSoundType();
        float volume = (sound.getVolume() + VOLUME_OFFSET) / VOLUME_DIVISOR;
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, volume, sound.getPitch() * PITCH_SCALE);
    }

    enum Check {
        OK,
        /** 立不住、下面悬空，或者跟着放的另一半还没放。 */
        UNSUPPORTED,
        /** 方块的碰撞箱和活物重叠，放下去会让人窒息。 */
        ENTITY
    }
}
