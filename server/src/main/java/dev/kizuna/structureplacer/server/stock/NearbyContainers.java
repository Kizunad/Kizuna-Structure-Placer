package dev.kizuna.structureplacer.server.stock;

import dev.kizuna.structureplacer.server.mixin.ShulkerBoxBlockInvoker;
import dev.kizuna.structureplacer.shared.PlacerIds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * 找玩家附近、玩家自己本来就能打开的容器（规格 §4.3）。只看已加载的区块，绝不为了找料去加载区块。
 * 半径外一点点的容器也列出来，只给 /placer sources 说明为什么没用它。
 */
public final class NearbyContainers {
    public static final TagKey<Block> SOURCE_CONTAINERS =
            TagKey.create(Registries.BLOCK, PlacerIds.id("source_containers"));
    private static final double REPORT_MARGIN = 4;

    private NearbyContainers() {}

    public static List<Found> find(ServerPlayer player, int radius) {
        List<Found> found = new ArrayList<>();
        if (radius <= 0) {
            return found;
        }
        ServerLevel level = player.level();
        Vec3 eye = player.getEyePosition();
        double reach = radius + REPORT_MARGIN;
        int minChunkX = SectionPos.blockToSectionCoord(eye.x - reach);
        int maxChunkX = SectionPos.blockToSectionCoord(eye.x + reach);
        int minChunkZ = SectionPos.blockToSectionCoord(eye.z - reach);
        int maxChunkZ = SectionPos.blockToSectionCoord(eye.z + reach);
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk != null) {
                    collect(player, chunk, new Sphere(eye, radius, reach), found);
                }
            }
        }
        found.sort(Comparator.comparingDouble(Found::distanceSqr).thenComparing(Found::pos));
        return found;
    }

    private static void collect(ServerPlayer player, LevelChunk chunk, Sphere sphere, List<Found> found) {
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (!(blockEntity instanceof BaseContainerBlockEntity container)
                    || !blockEntity.getBlockState().is(SOURCE_CONTAINERS)) {
                continue;
            }
            BlockPos pos = blockEntity.getBlockPos();
            double distanceSqr = sphere.eye().distanceToSqr(Vec3.atCenterOf(pos));
            if (distanceSqr > sphere.reach() * sphere.reach()) {
                continue;
            }
            Status status = Status.OUT_OF_RANGE;
            if (distanceSqr <= sphere.radius() * sphere.radius()) {
                status = status(player, container);
            }
            found.add(new Found(pos, container, status, distanceSqr));
        }
    }

    static Status status(ServerPlayer player, BaseContainerBlockEntity container) {
        ServerLevel level = player.level();
        BlockPos pos = container.getBlockPos();
        if (!level.mayInteract(player, pos)) {
            return Status.PROTECTED;
        }
        if (container instanceof RandomizableContainer loot && loot.getLootTable() != null) {
            // 还没生成战利品的箱子不能隔空替玩家开出来。
            return Status.LOOT;
        }
        if (!container.canOpen(player)) {
            return Status.LOCKED;
        }
        BlockState state = container.getBlockState();
        if (state.getBlock() instanceof ChestBlock) {
            return chestStatus(player, pos, state);
        }
        if (container instanceof ShulkerBoxBlockEntity shulker
                && !ShulkerBoxBlockInvoker.structurePlacer$canOpen(state, level, pos, shulker)) {
            return Status.BLOCKED;
        }
        return Status.OK;
    }

    private static Status chestStatus(ServerPlayer player, BlockPos pos, BlockState state) {
        // 双箱任一半上方被挡都打不开；另一半上锁或没开过的战利品箱也一样。
        ServerLevel level = player.level();
        if (ChestBlock.isChestBlockedAt(level, pos)) {
            return Status.BLOCKED;
        }
        if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return Status.OK;
        }
        BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
        if (ChestBlock.isChestBlockedAt(level, other)) {
            return Status.BLOCKED;
        }
        if (level.getBlockEntity(other) instanceof BaseContainerBlockEntity half) {
            if (half instanceof RandomizableContainer loot && loot.getLootTable() != null) {
                return Status.LOOT;
            }
            if (!half.canOpen(player)) {
                return Status.LOCKED;
            }
        }
        return Status.OK;
    }

    /** 为什么用或不用这个容器。 */
    public enum Status {
        OK,
        LOCKED,
        BLOCKED,
        LOOT,
        PROTECTED,
        OUT_OF_RANGE;

        public String translationKey() {
            return "structure_placer.container." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record Found(BlockPos pos, BaseContainerBlockEntity container, Status status, double distanceSqr) {}

    private record Sphere(Vec3 eye, double radius, double reach) {}
}
