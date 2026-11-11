package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

/** 客户端 → 服务端：选结构、转向、换模式、解除锁定。服务端检查后改手上蓝图的数据组件。 */
public record BlueprintUpdatePayload(Optional<Identifier> template, Rotation rotation, MatchMode mode,
                                     AnchorAction anchor) implements CustomPacketPayload {
    public static final Type<BlueprintUpdatePayload> TYPE = new Type<>(PlacerIds.id("blueprint_update"));
    public static final StreamCodec<ByteBuf, BlueprintUpdatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(Identifier.STREAM_CODEC), BlueprintUpdatePayload::template,
            Rotation.STREAM_CODEC, BlueprintUpdatePayload::rotation,
            MatchMode.STREAM_CODEC, BlueprintUpdatePayload::mode,
            AnchorAction.STREAM_CODEC, BlueprintUpdatePayload::anchor,
            BlueprintUpdatePayload::new);

    @Override
    public Type<BlueprintUpdatePayload> type() {
        return TYPE;
    }
}
