package dev.kizuna.structureplacer.server;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * 单元测试没有服务器：引导原版注册表，再补上 26.2 数据重载时才做的物品默认组件绑定，
 * 这样打火石有耐久、收纳袋有内容组件。做法和 BS3D 的 TestRegistries 一样。
 */
public final class TestBootstrap {
    public static final HolderLookup.Provider VANILLA;

    static {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        VANILLA = VanillaRegistries.createLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS
                .build(VANILLA)
                .forEach(DataComponentInitializers.PendingComponents::apply);
        // 26.2 查未绑定的标签会抛异常；测试里没有数据包，方块和物品标签按原版冻结顺序绑成空的再冻结，
        // 分组成员由测试用配置给出。冻结后本 JVM 里不能再登记方块和物品。
        ((MappedRegistry<Block>) BuiltInRegistries.BLOCK).bindAllTagsToEmpty();
        BuiltInRegistries.BLOCK.freeze();
        ((MappedRegistry<Item>) BuiltInRegistries.ITEM).bindAllTagsToEmpty();
        BuiltInRegistries.ITEM.freeze();
    }

    private TestBootstrap() {}

    /** 测试类的 @BeforeAll 里调用一次；真正的工作在类初始化里。 */
    public static void init() {
        // 触发类初始化。
    }
}
