package dev.kizuna.structureplacer.shared.net;

import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** 选择页的来源下拉：默认藏起原版自带的上千个模板。 */
public enum CatalogFilter {
    DEFAULT,
    WITH_VANILLA,
    WORLD_ONLY;

    private static final IntFunction<CatalogFilter> BY_ID =
            ByIdMap.continuous(CatalogFilter::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, CatalogFilter> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, CatalogFilter::ordinal);

    public CatalogFilter next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public String translationKey() {
        return "structure_placer.filter." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
