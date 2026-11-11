package dev.kizuna.structureplacer.shared;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Rotation;

/** 两端共用的几种文字：朝向、模式、尺寸、坐标。 */
public final class PlacerText {
    private PlacerText() {}

    public static Component rotation(Rotation rotation) {
        return Component.translatable("structure_placer.rotation." + rotation.getSerializedName());
    }

    public static Component mode(MatchMode mode) {
        return Component.translatable(mode.translationKey());
    }

    public static String size(Vec3i size) {
        return size.getX() + "×" + size.getY() + "×" + size.getZ();
    }

    public static String pos(BlockPos pos) {
        return "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
    }

    public static Component prefixed(Component message) {
        return Component.translatable("structure_placer.chat.prefix").append(" ").append(message);
    }
}
