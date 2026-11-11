package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 客户端 → 服务端：要某个结构的内容，用来画虚影和列材料。 */
public record TemplateRequestPayload(Identifier id) implements CustomPacketPayload {
    public static final Type<TemplateRequestPayload> TYPE = new Type<>(PlacerIds.id("template_request"));
    public static final StreamCodec<ByteBuf, TemplateRequestPayload> CODEC =
            Identifier.STREAM_CODEC.map(TemplateRequestPayload::new, TemplateRequestPayload::id);

    @Override
    public Type<TemplateRequestPayload> type() {
        return TYPE;
    }
}
