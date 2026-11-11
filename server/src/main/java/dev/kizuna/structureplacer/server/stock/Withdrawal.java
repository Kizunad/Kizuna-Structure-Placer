package dev.kizuna.structureplacer.server.stock;

import dev.kizuna.backpack3d.server.InventoryAccess;
import dev.kizuna.structureplacer.server.mixin.BundleContentsInvoker;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 把一个 tick 里分配好的扣料真正扣掉（规格 §4.4、§4.6 第 5、6 步）。
 * 同一件外层物品里扣的几笔先合在一起，从最里层往外一层层套回去，每件外层物品只写回一次。
 * BS3D 里的先整笔提交；它被拒绝时什么都没扣，调用方把这批格子放回队列下个 tick 重试。
 */
public final class Withdrawal {
    private Withdrawal() {}

    /** @return 是否扣成功；false 表示 BS3D 拒绝了这笔改写，原版那边也还没动。 */
    public static boolean commit(ServerPlayer player, Stock stock, List<Take> takes) {
        Map<Root, List<Edit>> byRoot = new LinkedHashMap<>();
        for (Take take : takes) {
            Location location = take.supply().location();
            byRoot.computeIfAbsent(location.root(), root -> new ArrayList<>())
                    .add(new Edit(location.path(), take.amount()));
        }
        Map<String, ItemStack> stored = new LinkedHashMap<>();
        byRoot.forEach((root, edits) -> {
            if (root instanceof Root.StoredItem item) {
                stored.put(item.itemId(), apply(stock.storedRoot(item.itemId()), edits));
            }
        });
        if (!stored.isEmpty() && !rewriteStored(player, stock.revision(), stored)) {
            return false;
        }
        // 扫描、分配和这里在同一个 tick 里连续执行，原版槽和箱子里的东西和扫描时一样。
        byRoot.forEach((root, edits) -> {
            switch (root) {
                case Root.PlayerSlot slot -> rewrite(player.getInventory(), slot.slot(), edits);
                case Root.ContainerSlot slot -> rewriteContainer(player, slot, edits);
                case Root.StoredItem ignored -> { }
            }
        });
        player.getInventory().setChanged();
        return true;
    }

    private static boolean rewriteStored(ServerPlayer player, long revision, Map<String, ItemStack> stored) {
        try {
            InventoryAccess.rewriteStored(player, revision, stored);
            return true;
        } catch (IllegalArgumentException rejected) {
            return false;
        }
    }

    private static void rewrite(Inventory inventory, int slot, List<Edit> edits) {
        inventory.setItem(slot, apply(inventory.getItem(slot), edits));
    }

    private static void rewriteContainer(ServerPlayer player, Root.ContainerSlot slot, List<Edit> edits) {
        if (!(player.level().getBlockEntity(slot.pos()) instanceof Container container)) {
            throw new IllegalStateException("扫描到的附近容器在同一 tick 里不见了：" + slot.pos());
        }
        container.setItem(slot.slot(), apply(container.getItem(slot.slot()), edits));
        container.setChanged();
    }

    /** 在 stack 的副本上扣掉 edits，返回改好的栈；扣光了返回空栈。 */
    static ItemStack apply(ItemStack stack, List<Edit> edits) {
        int own = 0;
        Map<Step, List<Edit>> children = new LinkedHashMap<>();
        for (Edit edit : edits) {
            if (edit.path().isEmpty()) {
                own += edit.amount();
                continue;
            }
            children.computeIfAbsent(edit.path().getFirst(), step -> new ArrayList<>()).add(edit.inner());
        }
        ItemStack result = stack.copy();
        if (!children.isEmpty() && StockScanner.shulker(result)) {
            editShulker(result, children);
        } else if (!children.isEmpty()) {
            editBundle(result, children);
        }
        return consume(result, own);
    }

    private static ItemStack consume(ItemStack stack, int amount) {
        if (amount == 0) {
            return stack;
        }
        if (stack.isDamageableItem()) {
            // 打火石这类按耐久扣，磨到头就坏掉。
            int damage = stack.getDamageValue() + amount;
            if (damage >= stack.getMaxDamage()) {
                return ItemStack.EMPTY;
            }
            stack.setDamageValue(damage);
            return stack;
        }
        if (amount > stack.getCount()) {
            throw new IllegalStateException("扣的数量超过物品栈里的数量");
        }
        stack.shrink(amount);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return stack;
    }

    private static void editShulker(ItemStack shulker, Map<Step, List<Edit>> children) {
        // 只改对应那一格，其余格不动，再生成新组件设回去。
        NonNullList<ItemStack> items = NonNullList.withSize(StockScanner.SHULKER_SLOTS, ItemStack.EMPTY);
        shulker.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        children.forEach((step, edits) -> {
            int slot = ((Step.ShulkerSlot) step).slot();
            items.set(slot, apply(items.get(slot), edits));
        });
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    private static void editBundle(ItemStack bundle, Map<Step, List<Edit>> children) {
        // 扣光的项从列表删掉，其余项顺序不变；选中的那一项跟着挪到新下标，它本身扣光了就变成未选中。
        BundleContents contents = bundle.get(DataComponents.BUNDLE_CONTENTS);
        List<ItemStackTemplate> entries = contents.items();
        int selected = contents.getSelectedItemIndex();
        int nextSelected = BundleContents.NO_SELECTED_ITEM_INDEX;
        List<ItemStackTemplate> next = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            Optional<ItemStackTemplate> kept = edited(entries.get(index), children.get(new Step.BundleEntry(index)));
            if (kept.isEmpty()) {
                continue;
            }
            if (index == selected) {
                nextSelected = next.size();
            }
            next.add(kept.get());
        }
        bundle.set(DataComponents.BUNDLE_CONTENTS, BundleContentsInvoker.structurePlacer$create(next, nextSelected));
    }

    /** 收纳袋里的一项扣完以后的样子；没扣的原样返回，扣光了返回空。 */
    private static Optional<ItemStackTemplate> edited(ItemStackTemplate entry, List<Edit> edits) {
        if (edits == null) {
            return Optional.of(entry);
        }
        ItemStack result = apply(entry.create(), edits);
        if (result.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(ItemStackTemplate.fromNonEmptyStack(result));
    }

    /** 对某件物品的一笔扣料：path 是从它往里走的路，amount 是最里层要扣的数。 */
    record Edit(List<Step> path, int amount) {
        Edit inner() {
            return new Edit(path.subList(1, path.size()), amount);
        }
    }
}
