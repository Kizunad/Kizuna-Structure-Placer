package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import dev.kizuna.structureplacer.shared.TemplateView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 服务端 → 客户端：结构内容，只带非空气格。 */
public record TemplatePayload(TemplateView view) implements CustomPacketPayload {
    public static final Type<TemplatePayload> TYPE = new Type<>(PlacerIds.id("template"));
    public static final StreamCodec<FriendlyByteBuf, TemplatePayload> CODEC =
            TemplateView.STREAM_CODEC.map(TemplatePayload::new, TemplatePayload::view);

    @Override
    public Type<TemplatePayload> type() {
        return TYPE;
    }
}
