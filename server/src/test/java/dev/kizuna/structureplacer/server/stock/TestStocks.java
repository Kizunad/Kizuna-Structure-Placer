package dev.kizuna.structureplacer.server.stock;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 测试用的假扫描结果：按加入的顺序排，就像扫描器按 T1 到 T5 的顺序找到它们。 */
public final class TestStocks {
    private final Stock.Scan scan = new Stock.Scan();

    private TestStocks() {}

    public static TestStocks builder() {
        return new TestStocks();
    }

    public TestStocks add(Tier tier, ItemStack stack) {
        Location location = Location.of(new Root.PlayerSlot(scan.supplies.size()));
        scan.supplies.add(new Supply(tier, location, stack, Component.literal(tier.name())));
        return this;
    }

    public Stock build() {
        return new Stock(scan);
    }
}
