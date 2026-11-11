package dev.kizuna.structureplacer.shared.net;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;

/**
 * 确认页的一行材料。准确模式一种物品一行；石头模式下能替代的格按「类别·形状」合成一行。
 * needed 是要放的格合计要几个，available 是来源里一共有几个，allocated 是按真实顺序试扣后能扣到几个。
 */
public record MaterialRow(Component name, Item icon, int needed, int available, int allocated,
                          List<Component> sources) {
    public static final StreamCodec<RegistryFriendlyByteBuf, MaterialRow> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC, MaterialRow::name,
            ByteBufCodecs.registry(Registries.ITEM), MaterialRow::icon,
            ByteBufCodecs.VAR_INT, MaterialRow::needed,
            ByteBufCodecs.VAR_INT, MaterialRow::available,
            ByteBufCodecs.VAR_INT, MaterialRow::allocated,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), MaterialRow::sources,
            MaterialRow::new);

    public int missing() {
        return needed - allocated;
    }
}
