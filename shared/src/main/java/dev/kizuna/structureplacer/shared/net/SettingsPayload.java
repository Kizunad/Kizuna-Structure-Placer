package dev.kizuna.structureplacer.shared.net;

import dev.kizuna.structureplacer.shared.PlacerIds;
import dev.kizuna.structureplacer.shared.SharedSettings;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 服务端 → 客户端：进服和 /reload 时同步两端共用的配置，客户端判断「已放好」要和服务端一致。 */
public record SettingsPayload(SharedSettings settings) implements CustomPacketPayload {
    public static final Type<SettingsPayload> TYPE = new Type<>(PlacerIds.id("settings"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SettingsPayload> CODEC =
            SharedSettings.STREAM_CODEC.map(SettingsPayload::new, SettingsPayload::settings);

    @Override
    public Type<SettingsPayload> type() {
        return TYPE;
    }
}
