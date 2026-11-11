package dev.kizuna.structureplacer.shared.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 预检的格数：total 是结构里的非空气格，placed 已经放好，placeable 按当前存量能放下，
 * blocked 被挡，unexpected 该是空气却有方块，entities 结构里不放的实体。
 */
public record SurveyCounts(int total, int placed, int placeable, int blocked, int unexpected, int entities) {
    public static final StreamCodec<ByteBuf, SurveyCounts> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SurveyCounts::total,
            ByteBufCodecs.VAR_INT, SurveyCounts::placed,
            ByteBufCodecs.VAR_INT, SurveyCounts::placeable,
            ByteBufCodecs.VAR_INT, SurveyCounts::blocked,
            ByteBufCodecs.VAR_INT, SurveyCounts::unexpected,
            ByteBufCodecs.VAR_INT, SurveyCounts::entities,
            SurveyCounts::new);
}
