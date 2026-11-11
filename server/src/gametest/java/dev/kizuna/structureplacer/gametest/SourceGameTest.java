package dev.kizuna.structureplacer.gametest;

import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** 规格 §12.3 第 3、4、5、6、15 条：从哪些地方扣料、按什么顺序、扣完东西还在不在原处。 */
public final class SourceGameTest {
    /** 玩家站在 STAND (12,1,18)；附近半径 8 格，从眼睛算。 */
    private static final BlockPos USABLE_CHEST = new BlockPos(14, 1, 18);
    private static final BlockPos FAR_CHEST = new BlockPos(2, 1, 18);
    private static final BlockPos LOCKED_CHEST = new BlockPos(16, 1, 18);
    private static final BlockPos BLOCKED_CHEST = new BlockPos(10, 1, 18);
    private static final BlockPos LOOT_CHEST = new BlockPos(12, 1, 20);
    /** 测试 6、15 里用来区分来源的料：lv1 一共 12 段磨制黑石墙。 */
    private static final Item WALL = Items.POLISHED_BLACKSTONE_WALL;
    private static final int PER_SOURCE = 3;
    /** 测试 4、5 里多放的黑石，扣完应剩这么多。 */
    private static final int SPARE = 7;
    private static final int BUNDLE_SLOT = 9;
    private static final int BUNDLE_WALLS = 2;
    private static final int NEARBY_BUNDLE_WALLS = 1;
    private static final int CHEST_BUNDLE_SLOT = 0;
    private static final int CHEST_SHULKER_SLOT = 1;
    private static final int CHEST_LOOSE_SLOT = 1;
    private static final int CHEST_NESTED_SLOT = 2;

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void nearbyChestOnly(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        int total = Materials.total(bill);
        ChestBlockEntity usable = chest(context, USABLE_CHEST);
        ChestBlockEntity far = chest(context, FAR_CHEST);
        ChestBlockEntity locked = chest(context, LOCKED_CHEST);
        lock(locked);
        ChestBlockEntity blocked = chest(context, BLOCKED_CHEST);
        context.setBlock(BLOCKED_CHEST.above(), Blocks.STONE);
        ChestBlockEntity loot = chest(context, LOOT_CHEST);
        for (ChestBlockEntity chest : new ChestBlockEntity[] {usable, far, locked, blocked, loot}) {
            Materials.fill(context, chest, bill);
        }
        // 先放料再挂战利品表：往没开过的战利品箱里 setItem 会先把战利品开出来。
        loot.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        PlacementRequest request = Placing.request(context, Placing.LV1, Placing.ANCHOR, Rotation.NONE,
                MatchMode.EXACT, Placing.Sources.NEARBY);
        Placing.start(context, player, request);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Placing.assertMatches(context, request);
                    context.assertValueEqual(Materials.count(usable), 0, "合格的箱子应被扣空");
                    context.assertValueEqual(Materials.count(far), total, "半径外的箱子不能动");
                    context.assertValueEqual(Materials.count(locked), total, "上锁的箱子不能动");
                    context.assertValueEqual(Materials.count(blocked), total, "被挡住的箱子不能动");
                    context.assertTrue(loot.getLootTable() != null, "没开过的战利品箱不能被开出来");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void bs3dWornContainer(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        String worn = Backpack.wear(player);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        bill.merge(Items.BLACKSTONE, SPARE, Integer::sum);
        String blackstone = "";
        for (ItemStack stack : Materials.stacks(bill)) {
            String id = Backpack.store(context, player, stack);
            if (stack.is(Items.BLACKSTONE)) {
                blackstone = id;
            }
        }
        String spare = blackstone;
        long revision = Backpack.revision(player);
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placing.start(context, player, request);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Placing.assertMatches(context, request);
                    context.assertValueEqual(Backpack.wornIdentity(player), worn, "穿戴容器的 UUID 变了");
                    context.assertTrue(Backpack.revision(player) > revision, "BS3D 修订号没增加");
                    context.assertValueEqual(Backpack.items(player).size(), 1, "扣光的料应从容器里拿掉");
                    ItemStack left = Backpack.stack(player, spare);
                    context.assertTrue(left.is(Items.BLACKSTONE), "剩下的黑石换了实例");
                    context.assertValueEqual(left.getCount(), SPARE, "黑石应正好剩下多放的数量");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void shulkerInsideBs3d(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        String worn = Backpack.wear(player);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        bill.merge(Items.BLACKSTONE, SPARE, Integer::sum);
        ItemStack shulker = Boxes.shulker(Materials.stacks(bill).toArray(ItemStack[]::new));
        String id = Backpack.store(context, player, shulker);
        VolumeProtocol.Item before = Backpack.item(player, id).orElseThrow();
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placing.start(context, player, request);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Placing.assertMatches(context, request);
                    VolumeProtocol.Item after = Backpack.item(player, id)
                            .orElseThrow(() -> context.assertionException("潜影盒不见了"));
                    context.assertValueEqual(after.getCell(), before.getCell(), "潜影盒换了格位");
                    context.assertValueEqual(after.getOrientation(), before.getOrientation(), "潜影盒换了朝向");
                    context.assertValueEqual(Backpack.wornIdentity(player), worn, "穿戴容器的 UUID 变了");
                    var contents = Boxes.shulkerItems(Backpack.stack(player, after));
                    context.assertValueEqual(Boxes.count(contents, Items.BLACKSTONE), SPARE, "潜影盒里剩的黑石");
                    int left = contents.stream().mapToInt(ItemStack::getCount).sum();
                    context.assertValueEqual(left, SPARE, "潜影盒里只该剩多放的黑石");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void sourceOrder(GameTestHelper context) {
        // 每处放 3 段墙，lv1 要 12 段：T1 背包、T2 BS3D、T3 随身的潜影盒和收纳袋正好扣完，T4、T5 不动。
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Backpack.wear(player);
        String stored = Backpack.store(context, player, walls(PER_SOURCE));
        Inventory inventory = player.getInventory();
        int shulkerSlot = BUNDLE_SLOT + 1;
        inventory.setItem(BUNDLE_SLOT, Boxes.bundle(walls(PER_SOURCE)));
        inventory.setItem(shulkerSlot, Boxes.shulker(walls(PER_SOURCE)));
        inventory.add(walls(PER_SOURCE));
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        bill.remove(WALL);
        Materials.give(context, player, bill);
        ChestBlockEntity chest = chest(context, USABLE_CHEST);
        chest.setItem(CHEST_BUNDLE_SLOT, Boxes.bundle(walls(PER_SOURCE)));
        chest.setItem(CHEST_LOOSE_SLOT, walls(PER_SOURCE));
        PlacementRequest request = Placing.request(context, Placing.LV1, Placing.ANCHOR, Rotation.NONE,
                MatchMode.EXACT, Placing.Sources.NEARBY);
        Placing.start(context, player, request);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Placing.assertMatches(context, request);
                    context.assertValueEqual(Materials.count(inventory, WALL), 0, "T1 背包里的墙应先扣完");
                    context.assertTrue(Backpack.item(player, stored).isEmpty(), "T2 BS3D 里的墙应扣完");
                    var bundle = Boxes.bundleItems(inventory.getItem(BUNDLE_SLOT));
                    context.assertValueEqual(Boxes.count(bundle, WALL), 0, "T3 随身收纳袋里的墙应扣完");
                    var shulker = Boxes.shulkerItems(inventory.getItem(shulkerSlot));
                    context.assertValueEqual(Boxes.count(shulker, WALL), 0, "T3 随身潜影盒里的墙应扣完");
                    context.assertValueEqual(chest.getItem(CHEST_LOOSE_SLOT).getCount(), PER_SOURCE, "T4 不该动");
                    var nearby = Boxes.bundleItems(chest.getItem(CHEST_BUNDLE_SLOT));
                    context.assertValueEqual(Boxes.count(nearby, WALL), PER_SOURCE, "T5 不该动");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void bundleSources(GameTestHelper context) {
        // 墙只放在收纳袋里：随身 4 处各 2 段，附近 2 处各 1 段，三层套娃最里层 2 段，一共正好 12 段。
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        String worn = Backpack.wear(player);
        String storedBundle = Backpack.store(context, player, Boxes.bundle(walls(BUNDLE_WALLS)));
        String storedShulker = Backpack.store(context, player, Boxes.shulker(Boxes.bundle(walls(BUNDLE_WALLS))));
        var bundleCell = Backpack.item(player, storedBundle).orElseThrow().getCell();
        var shulkerCell = Backpack.item(player, storedShulker).orElseThrow().getCell();
        Inventory inventory = player.getInventory();
        inventory.setItem(BUNDLE_SLOT, Boxes.bundle(walls(BUNDLE_WALLS)));
        inventory.setItem(Inventory.SLOT_OFFHAND, Boxes.bundle(walls(BUNDLE_WALLS)));
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        bill.remove(WALL);
        Materials.give(context, player, bill);
        ChestBlockEntity chest = bundleChest(context);
        PlacementRequest request = Placing.request(context, Placing.LV1, Placing.ANCHOR, Rotation.NONE,
                MatchMode.EXACT, Placing.Sources.NEARBY);
        Placing.start(context, player, request);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Placing.assertMatches(context, request);
                    emptyBundle(context, inventory.getItem(BUNDLE_SLOT), "背包");
                    emptyBundle(context, inventory.getItem(Inventory.SLOT_OFFHAND), "副手");
                    context.assertValueEqual(Backpack.wornIdentity(player), worn, "穿戴容器的 UUID 变了");
                    var bundleItem = Backpack.item(player, storedBundle).orElseThrow();
                    context.assertValueEqual(bundleItem.getCell(), bundleCell, "BS3D 里的收纳袋换了格位");
                    emptyBundle(context, Backpack.stack(player, bundleItem), "BS3D");
                    var shulkerItem = Backpack.item(player, storedShulker).orElseThrow();
                    context.assertValueEqual(shulkerItem.getCell(), shulkerCell, "BS3D 里的潜影盒换了格位");
                    var carried = Boxes.shulkerItems(Backpack.stack(player, shulkerItem)).getFirst();
                    emptyBundle(context, carried, "BS3D 潜影盒");
                    assertChestDrained(context, chest);
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    /** 附近箱子：一个收纳袋、一个装着收纳袋的潜影盒、一个三层套娃收纳袋，墙都在最里层。 */
    private static ChestBlockEntity bundleChest(GameTestHelper context) {
        ChestBlockEntity chest = chest(context, USABLE_CHEST);
        chest.setItem(CHEST_BUNDLE_SLOT, Boxes.bundle(walls(NEARBY_BUNDLE_WALLS)));
        chest.setItem(CHEST_SHULKER_SLOT, Boxes.shulker(Boxes.bundle(walls(NEARBY_BUNDLE_WALLS))));
        ItemStack inner = Boxes.bundle(walls(BUNDLE_WALLS));
        ItemStack middle = Boxes.bundle(new ItemStack(Items.STRING), inner);
        chest.setItem(CHEST_NESTED_SLOT, Boxes.bundle(new ItemStack(Items.STICK), middle));
        return chest;
    }

    private static void assertChestDrained(GameTestHelper context, ChestBlockEntity chest) {
        emptyBundle(context, chest.getItem(CHEST_BUNDLE_SLOT), "箱子");
        var nearby = Boxes.shulkerItems(chest.getItem(CHEST_SHULKER_SLOT)).getFirst();
        emptyBundle(context, nearby, "箱子潜影盒");
        assertNested(context, chest.getItem(CHEST_NESTED_SLOT));
    }

    private static ItemStack walls(int count) {
        return new ItemStack(WALL, count);
    }

    private static ChestBlockEntity chest(GameTestHelper context, BlockPos relative) {
        context.setBlock(relative, Blocks.CHEST);
        if (context.getLevel().getBlockEntity(context.absolutePos(relative)) instanceof ChestBlockEntity chest) {
            return chest;
        }
        throw context.assertionException(relative, "箱子没有方块实体");
    }

    /** 上锁要在放料之前：读组件时会按组件重写箱子内容。 */
    private static void lock(ChestBlockEntity chest) {
        ItemPredicate key = ItemPredicate.Builder.item().of(BuiltInRegistries.ITEM, Items.TRIPWIRE_HOOK).build();
        ItemStack locked = new ItemStack(Items.CHEST);
        locked.set(DataComponents.LOCK, new LockCode(key));
        chest.applyComponentsFromItemStack(locked);
    }

    /** 收纳袋还是收纳袋，墙扣光了。 */
    private static void emptyBundle(GameTestHelper context, ItemStack bundle, String where) {
        context.assertTrue(bundle.is(Items.BUNDLE), where + "的收纳袋不见了");
        context.assertValueEqual(Boxes.count(Boxes.bundleItems(bundle), WALL), 0, where + "收纳袋里的墙");
    }

    /** 套娃外两层除了里面那个收纳袋，其余东西一样不少；最里层的墙扣光了。 */
    private static void assertNested(GameTestHelper context, ItemStack outer) {
        var outerItems = Boxes.bundleItems(outer);
        context.assertValueEqual(Boxes.count(outerItems, Items.STICK), 1, "外层收纳袋里的木棍");
        ItemStack middle = outerItems.stream().filter(stack -> stack.is(Items.BUNDLE)).findFirst()
                .orElseThrow(() -> context.assertionException("外层收纳袋里的收纳袋不见了"));
        var middleItems = Boxes.bundleItems(middle);
        context.assertValueEqual(Boxes.count(middleItems, Items.STRING), 1, "中层收纳袋里的线");
        ItemStack inner = middleItems.stream().filter(stack -> stack.is(Items.BUNDLE)).findFirst()
                .orElseThrow(() -> context.assertionException("中层收纳袋里的收纳袋不见了"));
        emptyBundle(context, inner, "最里层");
    }
}
