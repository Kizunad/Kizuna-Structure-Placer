package dev.kizuna.structureplacer.shared;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * 结构在世界里的摆法：底面中心 (sx/2, 0, sz/2) 对齐锚点，朝向也绕这一点转，
 * 和原版 StructurePlaceSettings.setRotationPivot 的含义一样，所以转向时虚影不跳位置。
 */
public record Placement(BlockPos anchor, Rotation rotation, Vec3i size) {
    public BlockPos pivot() {
        return new BlockPos(size.getX() / 2, 0, size.getZ() / 2);
    }

    /** 结构内相对坐标 → 世界坐标。 */
    public BlockPos world(BlockPos relative) {
        BlockPos rotated = StructureTemplate.transform(relative, Mirror.NONE, rotation, pivot());
        return anchor.subtract(pivot()).offset(rotated);
    }

    public BlockState state(BlockState template) {
        return template.rotate(rotation);
    }

    public BoundingBox bounds() {
        BlockPos corner = new BlockPos(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        return BoundingBox.fromCorners(world(BlockPos.ZERO), world(corner));
    }
}
