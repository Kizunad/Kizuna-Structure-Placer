package dev.kizuna.structureplacer.shared.net;

import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** 列表里的一行；原版结构选中前不加载，尺寸和方块数为空。 */
public record CatalogEntry(Identifier id, TemplateOrigin source, String detail, Optional<Vec3i> size, int blocks) {
    public static final StreamCodec<ByteBuf, CatalogEntry> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, CatalogEntry::id,
            TemplateOrigin.STREAM_CODEC, CatalogEntry::source,
            ByteBufCodecs.STRING_UTF8, CatalogEntry::detail,
            ByteBufCodecs.optional(Vec3i.STREAM_CODEC), CatalogEntry::size,
            ByteBufCodecs.VAR_INT, CatalogEntry::blocks,
            CatalogEntry::new);
}
