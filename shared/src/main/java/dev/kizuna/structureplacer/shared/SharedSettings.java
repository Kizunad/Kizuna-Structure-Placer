package dev.kizuna.structureplacer.shared;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 两端都要用的几项服务端配置：预览和放置的最远距离、新蓝图的默认模式、分组增减。
 * 服务端读配置后设置，进服和 /reload 时同步给客户端；单机时两端在同一 JVM，读到同一份。
 */
public record SharedSettings(int maxDistance, MatchMode defaultMode, GroupOverrides overrides) {
    private static final int DEFAULT_MAX_DISTANCE = 48;
    public static final SharedSettings DEFAULT =
            new SharedSettings(DEFAULT_MAX_DISTANCE, MatchMode.STONE, GroupOverrides.NONE);
    public static final StreamCodec<RegistryFriendlyByteBuf, SharedSettings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SharedSettings::maxDistance,
            MatchMode.STREAM_CODEC, SharedSettings::defaultMode,
            GroupOverrides.STREAM_CODEC, SharedSettings::overrides,
            SharedSettings::new);

    private static volatile SharedSettings current = DEFAULT;

    public static SharedSettings current() {
        return current;
    }

    public static void set(SharedSettings settings) {
        current = settings;
    }
}
