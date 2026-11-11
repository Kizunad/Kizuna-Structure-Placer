package dev.kizuna.structureplacer.shared;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 蓝图物品、它的数据组件和本模组的创造页。两端在主入口里各注册一次。 */
public final class PlacerItems {
    public static final Identifier BLUEPRINT_ID = PlacerIds.id("blueprint");
    public static final Identifier TAB_ID = PlacerIds.id("main");
    public static final DataComponentType<Blueprint> BLUEPRINT_DATA = registerComponent();
    public static final BlueprintItem BLUEPRINT = registerItem();

    private PlacerItems() {}

    public static void register() {
        // 组件和物品在类加载时已注册；这里建创造页，条目直接用注册好的实例。
        CreativeModeTab tab = FabricCreativeModeTab.builder()
                .title(Component.translatable("itemGroup.structure_placer.main"))
                .icon(() -> new ItemStack(BLUEPRINT))
                .displayItems((context, output) -> output.accept(BLUEPRINT))
                .build();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB_ID, tab);
    }

    /** 蓝图上的数据；没选过结构的蓝图没有组件，模式取配置的默认值。 */
    public static Blueprint blueprint(ItemStack stack) {
        Blueprint data = stack.get(BLUEPRINT_DATA);
        if (data == null) {
            return Blueprint.empty(SharedSettings.current().defaultMode());
        }
        return data;
    }

    public static boolean isBlueprint(ItemStack stack) {
        return stack.is(BLUEPRINT);
    }

    private static DataComponentType<Blueprint> registerComponent() {
        DataComponentType.Builder<Blueprint> builder = DataComponentType.builder();
        builder.persistent(Blueprint.CODEC);
        builder.networkSynchronized(Blueprint.STREAM_CODEC);
        return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, BLUEPRINT_ID, builder.build());
    }

    private static BlueprintItem registerItem() {
        Item.Properties properties = new Item.Properties();
        properties.stacksTo(1);
        properties.setId(ResourceKey.create(Registries.ITEM, BLUEPRINT_ID));
        return Registry.register(BuiltInRegistries.ITEM, BLUEPRINT_ID, new BlueprintItem(properties));
    }
}
