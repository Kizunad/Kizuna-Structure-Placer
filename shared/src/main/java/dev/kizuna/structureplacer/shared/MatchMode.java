package dev.kizuna.structureplacer.shared;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** 准确模式照 NBT 放；石头模式允许同组的石头、木头互相替代。 */
public enum MatchMode implements StringRepresentable {
    EXACT("exact"),
    STONE("stone");

    public static final Codec<MatchMode> CODEC = StringRepresentable.fromEnum(MatchMode::values);
    private static final IntFunction<MatchMode> BY_ID =
            ByIdMap.continuous(MatchMode::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, MatchMode> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, MatchMode::ordinal);

    private final String name;

    MatchMode(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public MatchMode other() {
        if (this == EXACT) {
            return STONE;
        }
        return EXACT;
    }

    public String translationKey() {
        return "structure_placer.mode." + name;
    }
}
