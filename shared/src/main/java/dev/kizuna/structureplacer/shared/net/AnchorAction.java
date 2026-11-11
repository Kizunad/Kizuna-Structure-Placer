package dev.kizuna.structureplacer.shared.net;

import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** 改蓝图时锚点怎么办：保持，或者解除锁定。 */
public enum AnchorAction {
    KEEP,
    UNLOCK;

    private static final IntFunction<AnchorAction> BY_ID =
            ByIdMap.continuous(AnchorAction::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, AnchorAction> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, AnchorAction::ordinal);
}
