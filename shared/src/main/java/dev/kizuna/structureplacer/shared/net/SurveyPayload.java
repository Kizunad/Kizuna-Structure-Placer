package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 服务端 → 客户端：预检结果，确认页照它画。数字只是参考，真放时每个 tick 按当时的存量重算。 */
public record SurveyPayload(PlacementRequest request, List<MaterialRow> rows, SurveyCounts counts,
                            List<BlockPos> blocked, List<Component> notes) implements CustomPacketPayload {
    public static final Type<SurveyPayload> TYPE = new Type<>(PlacerIds.id("survey"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SurveyPayload> CODEC = StreamCodec.composite(
            PlacementRequest.STREAM_CODEC, SurveyPayload::request,
            MaterialRow.STREAM_CODEC.apply(ByteBufCodecs.list()), SurveyPayload::rows,
            SurveyCounts.STREAM_CODEC, SurveyPayload::counts,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), SurveyPayload::blocked,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), SurveyPayload::notes,
            SurveyPayload::new);

    @Override
    public Type<SurveyPayload> type() {
        return TYPE;
    }

    public boolean complete() {
        return rows.stream().allMatch(row -> row.missing() == 0);
    }
}
