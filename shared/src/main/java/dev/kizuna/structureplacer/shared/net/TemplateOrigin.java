package dev.kizuna.structureplacer.shared.net;

import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** 结构文件从哪来：存档 generated、全局目录、数据包、模组 JAR、原版。 */
public enum TemplateOrigin {
    WORLD,
    GLOBAL,
    DATAPACK,
    MOD,
    VANILLA;

    private static final IntFunction<TemplateOrigin> BY_ID =
            ByIdMap.continuous(TemplateOrigin::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, TemplateOrigin> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, TemplateOrigin::ordinal);

    public String translationKey() {
        return "structure_placer.source." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
