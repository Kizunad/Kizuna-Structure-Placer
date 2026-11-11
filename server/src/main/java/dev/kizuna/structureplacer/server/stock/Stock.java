package dev.kizuna.structureplacer.server.stock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 一次扫描的结果：所有可用材料按找料顺序排好，另外记下 BS3D 的修订号和 BS3D 里外层物品的副本。
 * 只在同一个服务端 tick 里使用：扫完、分配、扣料、放方块中间没有别的游戏逻辑插进来。
 */
public final class Stock {
    private final List<Supply> supplies;
    private final Map<Item, List<Supply>> byItem = new LinkedHashMap<>();
    private final Map<String, ItemStack> storedRoots;
    private final long revision;
    private final List<Component> problems;
    private final List<NearbyContainers.Found> containers;

    Stock(Scan scan) {
        this.supplies = List.copyOf(scan.supplies);
        this.storedRoots = Map.copyOf(scan.storedRoots);
        this.revision = scan.revision;
        this.problems = List.copyOf(scan.problems);
        this.containers = List.copyOf(scan.containers);
        for (Supply supply : supplies) {
            byItem.computeIfAbsent(supply.stack().getItem(), item -> new ArrayList<>()).add(supply);
        }
    }

    /** 创造模式不扣料，用空的存量。 */
    public static Stock empty() {
        return new Stock(new Scan());
    }

    public List<Supply> supplies() {
        return supplies;
    }

    public List<Supply> matching(Item item) {
        return byItem.getOrDefault(item, List.of());
    }

    public int available(Item item) {
        int total = 0;
        for (Supply supply : matching(item)) {
            total += supply.remaining();
        }
        return total;
    }

    /** 扫描时一共有多少，不管这一 tick 已经分出去多少。 */
    public int total(Item item) {
        int total = 0;
        for (Supply supply : matching(item)) {
            total += Supply.units(supply.stack());
        }
        return total;
    }

    public Set<Item> items() {
        return byItem.keySet();
    }

    /** BS3D 里外层物品扫描时的样子，按实例 UUID 取；扣料时在它的副本上改。 */
    public ItemStack storedRoot(String itemId) {
        ItemStack root = storedRoots.get(itemId);
        if (root == null) {
            throw new IllegalStateException("扫描结果里没有这件 BS3D 物品：" + itemId);
        }
        return root;
    }

    public long revision() {
        return revision;
    }

    public List<Component> problems() {
        return problems;
    }

    public List<NearbyContainers.Found> containers() {
        return containers;
    }

    /** 扫描过程中逐步填的可变数据，扫完交给 {@link Stock} 定型。 */
    static final class Scan {
        final List<Supply> supplies = new ArrayList<>();
        final Map<String, ItemStack> storedRoots = new LinkedHashMap<>();
        final List<Component> problems = new ArrayList<>();
        final List<NearbyContainers.Found> containers = new ArrayList<>();
        long revision;
    }
}
