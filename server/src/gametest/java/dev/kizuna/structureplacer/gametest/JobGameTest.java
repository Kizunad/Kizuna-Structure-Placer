package dev.kizuna.structureplacer.gametest;

import dev.kizuna.structureplacer.server.job.JobManager;
import dev.kizuna.structureplacer.server.job.JobProbe;
import dev.kizuna.structureplacer.server.job.JobReport;
import dev.kizuna.structureplacer.server.job.PlacementJob;
import dev.kizuna.structureplacer.server.stock.Stock;
import dev.kizuna.structureplacer.server.stock.StockScanner;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

/** 规格 §12.3 第 10、12、14 条，以及收纳袋层数、遍历个数这两个上限。 */
public final class JobGameTest {
    /** 开始以后先让任务跑这么多 tick，lv3 每 tick 16 格，这时远没放完。 */
    private static final int RUNNING_TICKS = 2;
    private static final int PAUSED_TICKS = 5;
    private static final int RESUMED_TICKS = 3;
    /** 走到这么远，离结构中心超过 max_distance（48）。 */
    private static final int FAR_AWAY = 100;
    private static final int LV3_WATER = 8;
    private static final int FIRES = 3;
    private static final BlockPos SECOND_PIT = new BlockPos(12, 1, 4);
    private static final Item WALL = Items.POLISHED_BLACKSTONE_WALL;
    /** 套娃测试：16 层还找得到，17 层就不找了。 */
    private static final int DEEPEST_FOUND = StockScanner.MAX_BOX_DEPTH;
    /** 遍历上限测试：每个收纳袋塞这么多条单个物品，36 个槽加起来远超 4096。 */
    private static final int ENTRIES_PER_BUNDLE = 200;

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void dropMaterialsMidJob(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV3));
        int given = Materials.total(bill);
        Materials.give(context, player, bill);
        PlacementRequest request = Placing.request(context, Placing.LV3, MatchMode.EXACT);
        Placing.start(context, player, request);
        AtomicInteger dropped = new AtomicInteger();
        List<ItemEntity> onGround = new ArrayList<>();
        context.startSequence()
                .thenIdle(RUNNING_TICKS)
                .thenExecute(() -> {
                    context.assertTrue(JobManager.job(player).isPresent(), "lv3 应该还没放完");
                    dropped.set(dropAll(player, onGround));
                })
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    JobReport report = JobManager.lastReport(player).orElseThrow();
                    int placed = JobProbe.placed(report);
                    int total = report.total();
                    context.assertValueEqual(placed, given - dropped.get(), "放下的格数应等于扣掉的料数");
                    context.assertValueEqual(Placing.matchingCells(context, request), placed, "世界里放下的方块数");
                    context.assertValueEqual(groundCount(onGround), dropped.get(), "地上的掉落物应都还在");
                    context.assertValueEqual(JobProbe.shortCells(report), total - placed, "缺料清单应列出剩下的格");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void waterBuckets(GameTestHelper context) {
        // lv3 顺时针转 90°：大结构要分好几个 tick；8 格水扣 8 个水桶，还回 8 个空桶。
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV3));
        context.assertValueEqual(bill.get(Items.WATER_BUCKET), LV3_WATER, "lv3 的水桶数");
        Materials.give(context, player, bill);
        PlacementRequest request = Placing.request(context, Placing.LV3, Placing.ANCHOR, Rotation.CLOCKWISE_90,
                MatchMode.EXACT, Placing.Sources.CARRIED);
        Placing.start(context, player, request);
        context.startSequence()
                .thenIdle(RUNNING_TICKS)
                .thenExecute(() -> context.assertTrue(JobManager.job(player).isPresent(), "lv3 不该一个 tick 放完"))
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Placing.assertMatches(context, request);
                    Inventory inventory = player.getInventory();
                    context.assertValueEqual(Materials.count(inventory, Items.WATER_BUCKET), 0, "水桶应全部扣掉");
                    context.assertValueEqual(Materials.count(inventory, Items.BUCKET), LV3_WATER, "空桶应全部还回");
                    context.assertValueEqual(Materials.count(inventory), LV3_WATER, "背包里只剩空桶");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void fireWearsFlintAndSteel(GameTestHelper context) {
        // 第一次只有打火石：每格火扣 1 点耐久；第二次只有火焰弹：每格火扣 1 个。
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Inventory inventory = player.getInventory();
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.FIRE_PIT));
        Materials.give(context, player, bill);
        inventory.add(new ItemStack(Items.FLINT_AND_STEEL));
        PlacementRequest first = Placing.request(context, Placing.FIRE_PIT, MatchMode.EXACT);
        PlacementRequest second = Placing.request(context, Placing.FIRE_PIT, SECOND_PIT, Rotation.NONE,
                MatchMode.EXACT, Placing.Sources.CARRIED);
        Placing.start(context, player, first);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    assertFires(context, first);
                    ItemStack flint = find(context, inventory, Items.FLINT_AND_STEEL);
                    context.assertValueEqual(flint.getDamageValue(), FIRES, "打火石应按格扣耐久");
                    inventory.clearContent();
                    Materials.give(context, player, bill);
                    inventory.add(new ItemStack(Items.FIRE_CHARGE, FIRES));
                    Placing.start(context, player, second);
                })
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    assertFires(context, second);
                    context.assertValueEqual(Materials.count(inventory), 0, "火焰弹和下界岩应正好扣完");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void pauseAndLogout(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Materials.give(context, player, Materials.bill(Placing.template(context, Placing.LV3)));
        PlacementRequest request = Placing.request(context, Placing.LV3, MatchMode.EXACT);
        Placing.start(context, player, request);
        AtomicInteger resolved = new AtomicInteger();
        BlockPos far = Placing.STAND.offset(FAR_AWAY, 0, 0);
        context.startSequence()
                .thenIdle(RUNNING_TICKS)
                .thenExecute(() -> fixture.standAt(context, far))
                .thenIdle(1)
                .thenExecute(() -> resolved.set(job(context, player).report().resolved()))
                .thenIdle(PAUSED_TICKS)
                .thenExecute(() -> {
                    PlacementJob job = job(context, player);
                    context.assertValueEqual(job.report().resolved(), resolved.get(), "走远以后还在放");
                    context.assertTrue(job.progress().pause().isPresent(), "进度里没有暂停原因");
                    fixture.standAt(context, Placing.STAND);
                })
                .thenIdle(RESUMED_TICKS)
                .thenExecute(() -> {
                    context.assertTrue(job(context, player).report().resolved() > resolved.get(), "回来以后没接着放");
                    fixture.close();
                })
                .thenWaitUntil(() -> context.assertTrue(JobManager.job(player).isEmpty(), "下线以后任务还在"))
                .thenExecute(() -> {
                    JobReport report = JobManager.lastReport(player).orElseThrow();
                    context.assertValueEqual(JobProbe.reason(report), "LOGOUT", "结束原因");
                    int placed = JobProbe.placed(report);
                    context.assertTrue(placed > 0 && placed < report.total(), "下线时应只放了一部分");
                    context.assertValueEqual(Placing.matchingCells(context, request), placed, "已放的方块应留着");
                })
                .thenSucceed();
    }

    @GameTest(structure = Placing.ARENA)
    public void boxDepthLimit(GameTestHelper context) {
        // 背包槽里的收纳袋算第 1 层：墙在第 16 层还能找到，在第 17 层就不找了。
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        Inventory inventory = player.getInventory();
        inventory.setItem(0, nested(DEEPEST_FOUND, new ItemStack(WALL)));
        inventory.setItem(1, nested(DEEPEST_FOUND + 1, new ItemStack(WALL)));
        Stock stock = StockScanner.scan(player, 0);
        context.assertValueEqual(stock.total(WALL), 1, "只该找到第 16 层的墙");
        fixture.close();
        context.succeed();
    }

    @GameTest(structure = Placing.ARENA)
    public void visitLimit(GameTestHelper context) {
        // 36 个槽各放一个装满单个圆石的收纳袋，墙放在最后才打开的那个（快捷栏最后一格）的末尾：
        // 遍历到 4096 个物品栈就停，墙找不到。
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        Inventory inventory = player.getInventory();
        List<ItemStackTemplate> filler = new ArrayList<>();
        for (int entry = 0; entry < ENTRIES_PER_BUNDLE; entry++) {
            filler.add(new ItemStackTemplate(Items.COBBLESTONE, 1));
        }
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            inventory.setItem(slot, bundle(filler));
        }
        List<ItemStackTemplate> last = new ArrayList<>(filler);
        last.add(new ItemStackTemplate(WALL, 1));
        inventory.setItem(Inventory.getSelectionSize() - 1, bundle(last));
        Stock stock = StockScanner.scan(player, 0);
        context.assertValueEqual(stock.total(WALL), 0, "超过遍历上限的物品不该找到");
        context.assertTrue(stock.total(Items.COBBLESTONE) < StockScanner.MAX_VISITED_STACKS, "圆石数应被上限截住");
        context.assertFalse(stock.problems().isEmpty(), "超过上限应记一条问题");
        fixture.close();
        context.succeed();
    }

    private static PlacementJob job(GameTestHelper context, ServerPlayer player) {
        return JobManager.job(player).orElseThrow(() -> context.assertionException("任务提前结束了"));
    }

    /** 把背包里的东西全丢在地上，掉落物不许再被捡起来；返回丢了几个物品（空桶不算）。 */
    private static int dropAll(ServerPlayer player, List<ItemEntity> onGround) {
        Inventory inventory = player.getInventory();
        int dropped = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.removeItemNoUpdate(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (!stack.is(Items.BUCKET)) {
                dropped += stack.getCount();
            }
            ItemEntity entity = player.drop(stack, false /* throwRandomly */, false /* retainOwnership */);
            if (entity != null) {
                entity.setNeverPickUp();
                entity.setUnlimitedLifetime();
                onGround.add(entity);
            }
        }
        return dropped;
    }

    /** 地上还在的掉落物里有几个物品（空桶不算）；合并到别的掉落物里的那份跟着别的算。 */
    private static int groundCount(List<ItemEntity> entities) {
        int count = 0;
        for (ItemEntity entity : entities) {
            ItemStack stack = entity.getItem();
            if (entity.isAlive() && !stack.is(Items.BUCKET)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void assertFires(GameTestHelper context, PlacementRequest request) {
        // 火每 tick 都可能长大一级，只看是不是火、底下的下界岩在不在。
        Placement placement = Placing.placement(context, request);
        for (int x = 0; x < FIRES; x++) {
            BlockPos base = Placing.relative(context, placement.world(new BlockPos(x, 0, 0)));
            context.assertBlockPresent(Blocks.NETHERRACK, base);
            context.assertBlockPresent(Blocks.FIRE, base.above());
        }
    }

    private static ItemStack bundle(List<ItemStackTemplate> entries) {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(entries));
        return bundle;
    }

    /** 按物品找背包里的那一格；耐久变了的物品组件也变了，不能用 findSlotMatchingItem。 */
    private static ItemStack find(GameTestHelper context, Inventory inventory, Item item) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                return stack;
            }
        }
        throw context.assertionException("背包里没有 %s", item);
    }

    /** 一层套一层的收纳袋，最里面放着 content；depth 是收纳袋的层数。 */
    private static ItemStack nested(int depth, ItemStack content) {
        ItemStack inside = content;
        for (int level = 0; level < depth; level++) {
            inside = bundle(List.of(ItemStackTemplate.fromNonEmptyStack(inside)));
        }
        return inside;
    }
}
