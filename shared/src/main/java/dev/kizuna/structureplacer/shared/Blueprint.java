package dev.kizuna.structureplacer.shared;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

/**
 * 蓝图物品上的数据组件：选定的结构、朝向、匹配模式，以及锁定时的锚点。
 * 都存在物品上，下线不丢，一张蓝图记一个结构。
 */
public record Blueprint(Optional<Identifier> template, Rotation rotation, MatchMode mode, Optional<GlobalPos> anchor) {
    public static final Codec<Blueprint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.optionalFieldOf("template").forGetter(Blueprint::template),
            Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(Blueprint::rotation),
            MatchMode.CODEC.optionalFieldOf("mode", MatchMode.STONE).forGetter(Blueprint::mode),
            GlobalPos.CODEC.optionalFieldOf("anchor").forGetter(Blueprint::anchor)
    ).apply(instance, Blueprint::new));

    public static final StreamCodec<ByteBuf, Blueprint> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(Identifier.STREAM_CODEC), Blueprint::template,
            Rotation.STREAM_CODEC, Blueprint::rotation,
            MatchMode.STREAM_CODEC, Blueprint::mode,
            ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), Blueprint::anchor,
            Blueprint::new);

    /** 还没选过结构的蓝图；模式取配置的默认值。 */
    public static Blueprint empty(MatchMode mode) {
        return new Blueprint(Optional.empty(), Rotation.NONE, mode, Optional.empty());
    }

    public Blueprint withTemplate(Identifier id) {
        return new Blueprint(Optional.of(id), rotation, mode, Optional.empty());
    }

    public Blueprint withRotation(Rotation next) {
        return new Blueprint(template, next, mode, anchor);
    }

    public Blueprint withMode(MatchMode next) {
        return new Blueprint(template, rotation, next, anchor);
    }

    public Blueprint lockedAt(GlobalPos pos) {
        return new Blueprint(template, rotation, mode, Optional.of(pos));
    }

    public Blueprint unlocked() {
        return new Blueprint(template, rotation, mode, Optional.empty());
    }
}
