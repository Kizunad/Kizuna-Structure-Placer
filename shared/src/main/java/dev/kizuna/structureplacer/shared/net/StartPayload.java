package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 客户端 → 服务端：确认页上点了开始；服务端重新检查一遍再建任务。 */
public record StartPayload(PlacementRequest request) implements CustomPacketPayload {
    public static final Type<StartPayload> TYPE = new Type<>(PlacerIds.id("start"));
    public static final StreamCodec<ByteBuf, StartPayload> CODEC =
            PlacementRequest.STREAM_CODEC.map(StartPayload::new, StartPayload::request);

    @Override
    public Type<StartPayload> type() {
        return TYPE;
    }
}
