package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.MatchMode;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

/** 客户端只发意图：哪个结构、锚点、朝向、模式、这次是否从附近容器取料；其余都由服务端自己算。 */
public record PlacementRequest(
        Identifier template, BlockPos anchor, Rotation rotation, MatchMode mode, boolean nearby) {
    public static final StreamCodec<ByteBuf, PlacementRequest> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, PlacementRequest::template,
            BlockPos.STREAM_CODEC, PlacementRequest::anchor,
            Rotation.STREAM_CODEC, PlacementRequest::rotation,
            MatchMode.STREAM_CODEC, PlacementRequest::mode,
            ByteBufCodecs.BOOL, PlacementRequest::nearby,
            PlacementRequest::new);

    public PlacementRequest withMode(MatchMode next) {
        return new PlacementRequest(template, anchor, rotation, next, nearby);
    }

    public PlacementRequest withNearby(boolean next) {
        return new PlacementRequest(template, anchor, rotation, mode, next);
    }
}
