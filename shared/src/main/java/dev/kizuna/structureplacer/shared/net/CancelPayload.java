package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 客户端 → 服务端：取消自己的放置任务。 */
public record CancelPayload() implements CustomPacketPayload {
    public static final CancelPayload INSTANCE = new CancelPayload();
    public static final Type<CancelPayload> TYPE = new Type<>(PlacerIds.id("cancel"));
    public static final StreamCodec<ByteBuf, CancelPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<CancelPayload> type() {
        return TYPE;
    }
}
