package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 客户端 → 服务端：打开选择页或切换来源时要一份结构列表。 */
public record CatalogRequestPayload(CatalogFilter filter) implements CustomPacketPayload {
    public static final Type<CatalogRequestPayload> TYPE = new Type<>(PlacerIds.id("catalog_request"));
    public static final StreamCodec<ByteBuf, CatalogRequestPayload> CODEC =
            CatalogFilter.STREAM_CODEC.map(CatalogRequestPayload::new, CatalogRequestPayload::filter);

    @Override
    public Type<CatalogRequestPayload> type() {
        return TYPE;
    }
}
