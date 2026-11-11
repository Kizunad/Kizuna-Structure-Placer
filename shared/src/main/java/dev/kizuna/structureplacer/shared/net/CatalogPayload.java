package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 服务端 → 客户端：结构列表。专用服务器上客户端看不到服务器的 generated 目录，列表只能由服务端给。 */
public record CatalogPayload(CatalogFilter filter, List<CatalogEntry> entries) implements CustomPacketPayload {
    public static final Type<CatalogPayload> TYPE = new Type<>(PlacerIds.id("catalog"));
    public static final StreamCodec<ByteBuf, CatalogPayload> CODEC = StreamCodec.composite(
            CatalogFilter.STREAM_CODEC, CatalogPayload::filter,
            CatalogEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), CatalogPayload::entries,
            CatalogPayload::new);

    @Override
    public Type<CatalogPayload> type() {
        return TYPE;
    }
}
