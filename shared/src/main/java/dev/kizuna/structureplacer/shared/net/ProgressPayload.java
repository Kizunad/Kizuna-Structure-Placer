package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 服务端 → 客户端：放置进度，每 10 tick 一次；任务结束时 active 为假，HUD 收起进度行。 */
public record ProgressPayload(boolean active, Identifier template, int done, int total,
                              Optional<Component> pause) implements CustomPacketPayload {
    public static final Type<ProgressPayload> TYPE = new Type<>(PlacerIds.id("progress"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProgressPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ProgressPayload::active,
            Identifier.STREAM_CODEC, ProgressPayload::template,
            ByteBufCodecs.VAR_INT, ProgressPayload::done,
            ByteBufCodecs.VAR_INT, ProgressPayload::total,
            ComponentSerialization.OPTIONAL_STREAM_CODEC, ProgressPayload::pause,
            ProgressPayload::new);

    @Override
    public Type<ProgressPayload> type() {
        return TYPE;
    }
}
