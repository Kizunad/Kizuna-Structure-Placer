package dev.kizuna.structureplacer.shared;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import java.util.function.IntFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 石头模式的替代分组。组成员 = 本模组方块标签 + 配置里的增减（{@link GroupOverrides}）；
 * 两端用同一份判断，客户端虚影和服务端扣料对「已放好」的看法一致。
 */
public enum StoneGroup implements StringRepresentable {
    STONE_FULL("stone_full", "stone/full"),
    STONE_STAIRS("stone_stairs", "stone/stairs"),
    STONE_SLABS("stone_slabs", "stone/slabs"),
    STONE_WALLS("stone_walls", "stone/walls"),
    WOOD_FULL("wood_full", "wood/full"),
    WOOD_STAIRS("wood_stairs", "wood/stairs"),
    WOOD_SLABS("wood_slabs", "wood/slabs"),
    WOOD_FENCES("wood_fences", "wood/fences"),
    WOOD_FENCE_GATES("wood_fence_gates", "wood/fence_gates");

    public static final Codec<StoneGroup> CODEC = StringRepresentable.fromEnum(StoneGroup::values);
    private static final IntFunction<StoneGroup> BY_ID =
            ByIdMap.continuous(StoneGroup::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, StoneGroup> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, StoneGroup::ordinal);

    private final String name;
    private final TagKey<Block> tag;

    StoneGroup(String name, String tagPath) {
        this.name = name;
        this.tag = TagKey.create(Registries.BLOCK, PlacerIds.id(tagPath));
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public TagKey<Block> tag() {
        return tag;
    }

    public String translationKey() {
        return "structure_placer.group." + name;
    }

    public boolean contains(BlockState state) {
        return SharedSettings.current().overrides().contains(this, state);
    }

    /** 方块所在的第一个组；不在任何组里的方块只按准确模式放。 */
    public static Optional<StoneGroup> of(BlockState state) {
        for (StoneGroup group : values()) {
            if (group.contains(state)) {
                return Optional.of(group);
            }
        }
        return Optional.empty();
    }

    public static Optional<StoneGroup> byName(String name) {
        for (StoneGroup group : values()) {
            if (group.name.equals(name)) {
                return Optional.of(group);
            }
        }
        return Optional.empty();
    }
}
