package dev.kizuna.structureplacer.shared;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 配置文件对分组标签的增减，套在标签之后；随 {@link SharedSettings} 同步给客户端。 */
public record GroupOverrides(Map<StoneGroup, Set<Block>> added, Map<StoneGroup, Set<Block>> removed) {
    public static final GroupOverrides NONE = new GroupOverrides(Map.of(), Map.of());
    private static final StreamCodec<RegistryFriendlyByteBuf, Map<StoneGroup, Set<Block>>> GROUP_MAP =
            ByteBufCodecs.map(
                    size -> new EnumMap<>(StoneGroup.class),
                    StoneGroup.STREAM_CODEC,
                    ByteBufCodecs.collection(HashSet::new, ByteBufCodecs.registry(Registries.BLOCK)));
    public static final StreamCodec<RegistryFriendlyByteBuf, GroupOverrides> STREAM_CODEC = StreamCodec.composite(
            GROUP_MAP, GroupOverrides::added,
            GROUP_MAP, GroupOverrides::removed,
            GroupOverrides::new);

    boolean contains(StoneGroup group, BlockState state) {
        Block block = state.getBlock();
        if (removed.getOrDefault(group, Set.of()).contains(block)) {
            return false;
        }
        return state.is(group.tag()) || added.getOrDefault(group, Set.of()).contains(block);
    }
}
