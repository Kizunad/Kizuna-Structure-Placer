package dev.kizuna.structureplacer.server.stock;

import dev.kizuna.backpack3d.item.ContainerItems;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.protocol.StackCodec;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol;
import dev.kizuna.backpack3d.server.InventoryAccess;
import dev.kizuna.structureplacer.shared.PlacerItems;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 按 T1–T5 的顺序扫一遍玩家能用的材料（规格 §4.1）。每个 tick 当场重扫，不预留：
 * 玩家中途丢料、捡料、往箱子里放东西，下一个 tick 都会算进去。
 */
public final class StockScanner {
    /** 原版收纳袋每套一层多占 1/16，最多套 16 层；更深只可能是存档坏了。 */
    public static final int MAX_BOX_DEPTH = 16;
    /** 整个遍历最多看这么多物品栈，和 Weights 的 WeightCalculator 一样。 */
    public static final int MAX_VISITED_STACKS = 4096;
    public static final int SHULKER_SLOTS = ShulkerBoxBlockEntity.CONTAINER_SIZE;
    private static final int FIRST_ARMOR_SLOT = Inventory.INVENTORY_SIZE;
    private static final Logger LOG = LoggerFactory.getLogger("structure_placer/stock");
    private static final AtomicBoolean WARNED_DEPTH = new AtomicBoolean();
    private static final AtomicBoolean WARNED_VISITS = new AtomicBoolean();
    private static final AtomicBoolean WARNED_BACKPACK = new AtomicBoolean();

    private StockScanner() {}

    public static Stock scan(ServerPlayer player, int nearbyRadius) {
        var walk = new Walk(player);
        List<Holder> carriedBoxes = new ArrayList<>();
        walk.inventory(carriedBoxes);
        walk.backpack(carriedBoxes);
        for (Holder holder : carriedBoxes) {
            walk.box(holder, Tier.CARRIED_BOXES, 1);
        }
        List<Holder> nearbyBoxes = new ArrayList<>();
        walk.nearby(nearbyRadius, nearbyBoxes);
        for (Holder holder : nearbyBoxes) {
            walk.box(holder, Tier.NEARBY_BOXES, 1);
        }
        return new Stock(walk.scan);
    }

    /** 不能当材料用的：蓝图、BS3D 容器和穿戴物、装着东西的潜影盒和收纳袋、带方块实体数据的物品。 */
    public static boolean usable(ItemStack stack) {
        return !stack.isEmpty()
                && !PlacerItems.isBlueprint(stack)
                && !backpackItem(stack)
                && !holdsItems(stack)
                && !stack.has(DataComponents.BLOCK_ENTITY_DATA);
    }

    static boolean backpackItem(ItemStack stack) {
        return ContainerItems.definition(stack) != null || WearableItems.definition(stack) != null;
    }

    /** 物品组件里装着东西的潜影盒或收纳袋：只遍历，不当材料。 */
    static boolean box(ItemStack stack) {
        return shulker(stack) || bundle(stack);
    }

    static boolean shulker(ItemStack stack) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        return Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock
                && contents != null
                && contents.nonEmptyItemCopyStream().findAny().isPresent();
    }

    private static boolean bundle(ItemStack stack) {
        BundleContents contents = stack.get(DataComponents.BUNDLE_CONTENTS);
        return contents != null && !contents.isEmpty();
    }

    private static boolean holdsItems(ItemStack stack) {
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        boolean filled = container != null && container.nonEmptyItemCopyStream().findAny().isPresent();
        return filled || bundle(stack);
    }

    /** 等着往里找的潜影盒或收纳袋：它在哪、外层叫什么。 */
    private record Holder(ItemStack stack, Location location, Component where) {}

    private static final class Walk {
        private final ServerPlayer player;
        private final HolderLookup.Provider registries;
        private final Stock.Scan scan = new Stock.Scan();
        private int visited;

        private Walk(ServerPlayer player) {
            this.player = player;
            this.registries = player.registryAccess();
        }

        private void inventory(List<Holder> boxes) {
            // T1：先主背包，再快捷栏，最后副手；快捷栏里正在用的料最后才扣。盔甲槽不碰。
            Inventory inventory = player.getInventory();
            int hotbar = Inventory.getSelectionSize();
            Component main = Component.translatable("structure_placer.where.inventory");
            for (int slot = hotbar; slot < FIRST_ARMOR_SLOT; slot++) {
                direct(inventory.getItem(slot), Location.of(new Root.PlayerSlot(slot)), Tier.INVENTORY, main, boxes);
            }
            Component hotbarName = Component.translatable("structure_placer.where.hotbar");
            for (int slot = 0; slot < hotbar; slot++) {
                Location location = Location.of(new Root.PlayerSlot(slot));
                direct(inventory.getItem(slot), location, Tier.INVENTORY, hotbarName, boxes);
            }
            Component offhand = Component.translatable("structure_placer.where.offhand");
            Location offhandSlot = Location.of(new Root.PlayerSlot(Inventory.SLOT_OFFHAND));
            direct(inventory.getItem(Inventory.SLOT_OFFHAND), offhandSlot, Tier.INVENTORY, offhand, boxes);
        }

        private void backpack(List<Holder> boxes) {
            // T2：BS3D 树读坏了就整层跳过，连同这一层底下的潜影盒，日志只警告一次。
            int supplyMark = scan.supplies.size();
            int boxMark = boxes.size();
            var stored = new LinkedHashMap<String, ItemStack>();
            try {
                InventoryAccess.Snapshot snapshot = InventoryAccess.snapshot(player);
                var backpack = new BackpackWalk(stored, boxes);
                backpack.roots(snapshot);
                scan.storedRoots.putAll(stored);
                scan.revision = snapshot.equipment().getRevision();
            } catch (RuntimeException failure) {
                scan.supplies.subList(supplyMark, scan.supplies.size()).clear();
                boxes.subList(boxMark, boxes.size()).clear();
                scan.problems.add(Component.translatable("structure_placer.problem.backpack"));
                if (!WARNED_BACKPACK.getAndSet(true)) {
                    LOG.warn("读取 {} 的 BS3D 背包失败，这次不从 BS3D 扣料", player.getScoreboardName(), failure);
                }
            }
        }

        private void nearby(int radius, List<Holder> boxes) {
            // T4：由近到远；只用玩家自己本来就能打开的容器。
            for (NearbyContainers.Found found : NearbyContainers.find(player, radius)) {
                scan.containers.add(found);
                if (found.status() != NearbyContainers.Status.OK) {
                    continue;
                }
                BaseContainerBlockEntity container = found.container();
                Component name = container.getName();
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    Location location = Location.of(new Root.ContainerSlot(found.pos(), slot));
                    direct(container.getItem(slot), location, Tier.NEARBY, name, boxes);
                }
            }
        }

        private void direct(ItemStack stack, Location location, Tier tier, Component where, List<Holder> boxes) {
            // 直接放在这一层的物品：材料记下来，潜影盒和收纳袋留到下一层再往里找。
            if (stack.isEmpty() || !visit() || backpackItem(stack)) {
                return;
            }
            if (StockScanner.box(stack)) {
                boxes.add(new Holder(stack.copy(), location, inside(where, stack)));
                return;
            }
            if (usable(stack)) {
                scan.supplies.add(new Supply(tier, location, stack.copy(), where));
            }
        }

        private void box(Holder holder, Tier tier, int depth) {
            ItemStack box = holder.stack();
            if (shulker(box)) {
                NonNullList<ItemStack> items = NonNullList.withSize(SHULKER_SLOTS, ItemStack.EMPTY);
                box.get(DataComponents.CONTAINER).copyInto(items);
                for (int slot = 0; slot < items.size(); slot++) {
                    child(items.get(slot), holder.location().then(new Step.ShulkerSlot(slot)), holder, tier, depth);
                }
                return;
            }
            List<ItemStackTemplate> entries = box.get(DataComponents.BUNDLE_CONTENTS).items();
            for (int index = 0; index < entries.size(); index++) {
                Location location = holder.location().then(new Step.BundleEntry(index));
                child(entries.get(index).create(), location, holder, tier, depth);
            }
        }

        private void child(ItemStack stack, Location location, Holder holder, Tier tier, int depth) {
            // 套着的收纳袋（以及用命令塞进去的潜影盒）跟外层同一层，接着往里找。
            if (stack.isEmpty() || !visit() || backpackItem(stack)) {
                return;
            }
            if (StockScanner.box(stack)) {
                if (depth >= MAX_BOX_DEPTH) {
                    warnDepth();
                    return;
                }
                box(new Holder(stack, location, inside(holder.where(), stack)), tier, depth + 1);
                return;
            }
            if (usable(stack)) {
                scan.supplies.add(new Supply(tier, location, stack.copy(), holder.where()));
            }
        }

        private boolean visit() {
            visited++;
            if (visited <= MAX_VISITED_STACKS) {
                return true;
            }
            if (visited == MAX_VISITED_STACKS + 1) {
                scan.problems.add(Component.translatable("structure_placer.problem.too_many", MAX_VISITED_STACKS));
                if (!WARNED_VISITS.getAndSet(true)) {
                    LOG.warn("{} 身边的物品栈超过 {} 个，后面的不再找", player.getScoreboardName(), MAX_VISITED_STACKS);
                }
            }
            return false;
        }

        private void warnDepth() {
            if (!WARNED_DEPTH.getAndSet(true)) {
                LOG.warn("{} 的收纳袋套了超过 {} 层，更深的不再找", player.getScoreboardName(), MAX_BOX_DEPTH);
            }
        }

        private static Component inside(Component outer, ItemStack inner) {
            return outer.copy().append(" › ").append(inner.getHoverName());
        }

        /** T2 的遍历：照 Weights 的写法，限制嵌套层数和容器个数，UUID 重复当损坏处理。 */
        private final class BackpackWalk {
            private final Map<String, ItemStack> stored;
            private final List<Holder> boxes;
            private final Set<String> identities = new HashSet<>();

            private BackpackWalk(Map<String, ItemStack> stored, List<Holder> boxes) {
                this.stored = stored;
                this.boxes = boxes;
            }

            private void roots(InventoryAccess.Snapshot snapshot) {
                // 先身上穿戴的（按存档顺序），再原版槽里拿着的（按槽号）。
                for (var worn : snapshot.equipment().getWornList()) {
                    container(StackCodec.decode(worn.getStackNbt(), registries), 0);
                }
                for (var worn : snapshot.equipment().getWornWearablesList()) {
                    ItemStack stack = StackCodec.decode(worn.getStackNbt(), registries);
                    if (ContainerItems.definition(stack) != null) {
                        container(stack, 0);
                    }
                }
                List<ItemStack> slots = snapshot.playerSlots();
                for (int slot = 0; slot < slots.size(); slot++) {
                    boolean armor = slot >= FIRST_ARMOR_SLOT && slot < Inventory.SLOT_OFFHAND;
                    if (!armor && ContainerItems.definition(slots.get(slot)) != null) {
                        container(slots.get(slot), 0);
                    }
                }
            }

            private void container(ItemStack stack, int depth) {
                if (depth > ContainerItems.MAX_NESTING_DEPTH) {
                    throw new IllegalArgumentException("BS3D 容器嵌套层数超过上限");
                }
                boolean repeated = !identities.add(ContainerItems.identity(stack));
                if (repeated || identities.size() > ContainerItems.MAX_CONTAINERS) {
                    throw new IllegalArgumentException("BS3D 容器身份重复或数量超过上限");
                }
                List<ItemStack> children = new ArrayList<>();
                for (VolumeProtocol.Item item : ContainerItems.contents(stack).getItemsList()) {
                    ItemStack child = StackCodec.decode(item.getStackNbt(), registries);
                    if (ContainerItems.definition(child) != null) {
                        children.add(child);
                        continue;
                    }
                    stored.put(item.getId(), child);
                    Location location = Location.of(new Root.StoredItem(item.getId()));
                    direct(child, location, Tier.BACKPACK, stack.getHoverName(), boxes);
                }
                for (ItemStack child : children) {
                    container(child, depth + 1);
                }
            }
        }
    }
}
