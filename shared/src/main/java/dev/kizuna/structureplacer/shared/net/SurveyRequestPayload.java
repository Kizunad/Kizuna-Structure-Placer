package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 客户端 → 服务端：右键后要一次预检，结果用来弹确认页。 */
public record SurveyRequestPayload(PlacementRequest request) implements CustomPacketPayload {
    public static final Type<SurveyRequestPayload> TYPE = new Type<>(PlacerIds.id("survey_request"));
    public static final StreamCodec<ByteBuf, SurveyRequestPayload> CODEC =
            PlacementRequest.STREAM_CODEC.map(SurveyRequestPayload::new, SurveyRequestPayload::request);

    @Override
    public Type<SurveyRequestPayload> type() {
        return TYPE;
    }
}
