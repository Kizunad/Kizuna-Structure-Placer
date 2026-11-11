package dev.kizuna.structureplacer.gametest;

import dev.kizuna.structureplacer.server.catalog.LoadedTemplate;
import dev.kizuna.structureplacer.server.cost.Cost;
import dev.kizuna.structureplacer.server.cost.CostTable;
import dev.kizuna.structureplacer.shared.TemplateView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 结构的料单，以及把料塞进背包、数背包里的料。 */
final class Materials {
    private Materials() {}

    /** 生存模式放一个结构要扣的方块物品和桶，按 CostTable 算；火另算。 */
    static Map<Item, Integer> bill(LoadedTemplate template) {
        Map<Item, Integer> bill = new LinkedHashMap<>();
        for (TemplateView.Cell cell : template.view().blocks()) {
            Cost cost = CostTable.cost(cell.state());
            switch (cost.kind()) {
                case ITEM -> bill.merge(cost.item(), cost.count(), Integer::sum);
                case ITEM_AND_BUCKET -> {
                    bill.merge(cost.item(), cost.count(), Integer::sum);
                    bill.merge(cost.bucket(), 1, Integer::sum);
                }
                case BUCKET -> bill.merge(cost.bucket(), 1, Integer::sum);
                default -> {
                    // 火、跟着另一半放的格、不放的格都不在料单里。
                }
            }
        }
        return bill;
    }

    static int total(Map<Item, Integer> bill) {
        return bill.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** 按物品的堆叠上限拆成几堆。 */
    static List<ItemStack> stacks(Map<Item, Integer> bill) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Map.Entry<Item, Integer> entry : bill.entrySet()) {
            int left = entry.getValue();
            while (left > 0) {
                ItemStack stack = new ItemStack(entry.getKey());
                int count = Math.min(left, stack.getMaxStackSize());
                stack.setCount(count);
                stacks.add(stack);
                left -= count;
            }
        }
        return stacks;
    }

    static void give(GameTestHelper context, ServerPlayer player, Map<Item, Integer> bill) {
        for (ItemStack stack : stacks(bill)) {
            String name = stack.toString();
            context.assertTrue(player.getInventory().add(stack), "背包放不下 " + name);
        }
    }

    static void fill(GameTestHelper context, Container container, Map<Item, Integer> bill) {
        List<ItemStack> stacks = stacks(bill);
        context.assertTrue(stacks.size() <= container.getContainerSize(), "容器放不下料单");
        for (int slot = 0; slot < stacks.size(); slot++) {
            container.setItem(slot, stacks.get(slot));
        }
    }

    static int count(Container container, Item item) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** 背包里还剩的所有物品个数。 */
    static int count(Container container) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            count += container.getItem(slot).getCount();
        }
        return count;
    }
}
