package dev.kizuna.structureplacer.gametest;

import dev.kizuna.structureplacer.server.job.JobManager;
import dev.kizuna.structureplacer.server.job.JobProbe;
import dev.kizuna.structureplacer.server.job.JobReport;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.TemplateView;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** 规格 §12.3 第 1、2、7、8、9、11、13 条：放置结果和扣料。 */
public final class PlacementGameTest {
    /** lv1 里营火在 (2,1,2)，锚点是 (2,0,2)，所以营火总在锚点正上方。 */
    private static final BlockPos LV1_CAMPFIRE = new BlockPos(2, 1, 2);
    /** 测试 7、13 只给一半的黑石楼梯（lv1 一共 14 级）。 */
    private static final int HALF_STAIRS = 7;
    /** 测试 8 的四个锚点，各在场地的一角，玩家站在正中。 */
    private static final List<BlockPos> CORNERS = List.of(
            new BlockPos(6, 1, 6), new BlockPos(17, 1, 6), new BlockPos(6, 1, 17), new BlockPos(17, 1, 17));
    private static final BlockPos MIDDLE = new BlockPos(12, 1, 12);
    /** 测试 9 预先占住的三格（结构里的相对位置）和占着它们的方块。 */
    private static final Map<BlockPos, Block> OCCUPIED = Map.of(
            new BlockPos(1, 0, 1), Blocks.STONE,
            new BlockPos(0, 0, 1), Blocks.STONE,
            new BlockPos(1, 1, 1), Blocks.DIRT);
    /** 石头模式下 lv1 每种方块该换成哪种圆石方块。 */
    private static final Map<Block, Block> COBBLED = Map.of(
            Blocks.BLACKSTONE, Blocks.COBBLESTONE,
            Blocks.BLACKSTONE_STAIRS, Blocks.COBBLESTONE_STAIRS,
            Blocks.BLACKSTONE_SLAB, Blocks.COBBLESTONE_SLAB,
            Blocks.POLISHED_BLACKSTONE_WALL, Blocks.COBBLESTONE_WALL);

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void exactLv1FromInventory(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Materials.give(context, player, Materials.bill(Placing.template(context, Placing.LV1)));
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placing.start(context, player, request);
        finish(context, fixture, () -> {
            Placing.assertMatches(context, request);
            context.assertValueEqual(Materials.count(player.getInventory()), 0, "背包里的料应正好扣完");
        });
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void stoneLv1WithCobblestone(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Map<Item, Integer> cobbled = new LinkedHashMap<>();
        Materials.bill(Placing.template(context, Placing.LV1)).forEach((item, count) ->
                cobbled.put(cobbled(Block.byItem(item)).asItem(), count));
        Materials.give(context, player, cobbled);
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.STONE);
        Placing.start(context, player, request);
        finish(context, fixture, () -> {
            assertCobbled(context, request);
            context.assertValueEqual(Materials.count(player.getInventory()), 0, "圆石系的料应正好扣完");
        });
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void partialListsShortage(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        int stairs = bill.get(Items.BLACKSTONE_STAIRS);
        bill.put(Items.BLACKSTONE_STAIRS, stairs - HALF_STAIRS);
        int given = Materials.total(bill);
        Materials.give(context, player, bill);
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placing.start(context, player, request);
        finish(context, fixture, () -> {
            JobReport report = report(context, player);
            context.assertValueEqual(JobProbe.placed(report), given, "放下的格数应等于扣掉的料数");
            context.assertValueEqual(Placing.matchingCells(context, request), given, "世界里对上的格数");
            context.assertValueEqual(JobProbe.missing(report), Map.of(id(Items.BLACKSTONE_STAIRS), HALF_STAIRS),
                    "缺料清单");
            context.assertValueEqual(JobProbe.shortCells(report), HALF_STAIRS, "缺料格数");
            context.assertValueEqual(Materials.count(player.getInventory()), 0, "给的料应全部用掉");
        });
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void fourRotations(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, MIDDLE);
        Map<Item, Integer> bill = new LinkedHashMap<>();
        Materials.bill(Placing.template(context, Placing.LV1)).forEach((item, count) ->
                bill.put(item, count * Rotation.values().length));
        Materials.give(context, player, bill);
        GameTestSequence sequence = context.startSequence();
        for (Rotation rotation : Rotation.values()) {
            BlockPos corner = CORNERS.get(rotation.ordinal());
            PlacementRequest request = Placing.request(context, Placing.LV1, corner, rotation, MatchMode.EXACT,
                    Placing.Sources.CARRIED);
            sequence.thenExecute(() -> Placing.start(context, player, request))
                    .thenWaitUntil(() -> Placing.assertFinished(context, player))
                    .thenExecute(() -> {
                        Placing.assertMatches(context, request);
                        assertCampfire(context, request);
                    });
        }
        sequence.thenExecute(fixture::close).thenSucceed();
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void blockedCellsKept(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placement placement = Placing.placement(context, request);
        Map<BlockPos, BlockState> targets = targets(context, request);
        Map<Item, Integer> kept = new LinkedHashMap<>();
        OCCUPIED.forEach((relative, block) -> {
            BlockPos pos = placement.world(relative);
            context.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
            kept.merge(targets.get(pos).getBlock().asItem(), 1, Integer::sum);
        });
        Materials.give(context, player, Materials.bill(Placing.template(context, Placing.LV1)));
        Placing.start(context, player, request);
        finish(context, fixture, () -> {
            OCCUPIED.forEach((relative, block) ->
                    context.assertBlockPresent(block, Placing.relative(context, placement.world(relative))));
            List<BlockPos> blocked = JobProbe.blocked(report(context, player));
            context.assertValueEqual(blocked.size(), OCCUPIED.size(), "被挡的格数");
            for (BlockPos relative : OCCUPIED.keySet()) {
                context.assertTrue(blocked.contains(placement.world(relative)), "被挡的格没列出来：" + relative);
            }
            kept.forEach((item, count) ->
                    context.assertValueEqual(Materials.count(player.getInventory(), item), count, "没扣的 " + item));
            context.assertValueEqual(Materials.count(player.getInventory()), OCCUPIED.size(), "只剩被挡格的料");
        });
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void creativeConsumesNothing(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        player.setGameMode(GameType.CREATIVE);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        Materials.give(context, player, bill);
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placing.start(context, player, request);
        finish(context, fixture, () -> {
            Placing.assertMatches(context, request);
            bill.forEach((item, count) ->
                    context.assertValueEqual(Materials.count(player.getInventory(), item), count, "创造模式扣了 " + item));
        });
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void resumeSkipsPlaced(GameTestHelper context) {
        var fixture = new PlacerTestPlayer(context);
        ServerPlayer player = fixture.player;
        fixture.standAt(context, Placing.STAND);
        Map<Item, Integer> bill = Materials.bill(Placing.template(context, Placing.LV1));
        int cells = Materials.total(bill);
        bill.put(Items.BLACKSTONE_STAIRS, bill.get(Items.BLACKSTONE_STAIRS) - HALF_STAIRS);
        Materials.give(context, player, bill);
        PlacementRequest request = Placing.request(context, Placing.LV1, MatchMode.EXACT);
        Placing.start(context, player, request);
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    Materials.give(context, player, Map.of(Items.BLACKSTONE_STAIRS, HALF_STAIRS));
                    Placing.start(context, player, request);
                })
                .thenWaitUntil(() -> Placing.assertFinished(context, player))
                .thenExecute(() -> {
                    JobReport second = report(context, player);
                    context.assertValueEqual(JobProbe.placed(second), HALF_STAIRS, "第二次只放剩下的格");
                    context.assertValueEqual(JobProbe.alreadyPlaced(second), cells - HALF_STAIRS, "已放好的格");
                    Placing.assertMatches(context, request);
                    context.assertValueEqual(Materials.count(player.getInventory()), 0, "补的料应正好用完");
                })
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    /** 等放置结束，做检查，玩家下线，测试成功。 */
    private static void finish(GameTestHelper context, PlacerTestPlayer fixture, Runnable checks) {
        context.startSequence()
                .thenWaitUntil(() -> Placing.assertFinished(context, fixture.player))
                .thenExecute(checks)
                .thenExecute(fixture::close)
                .thenSucceed();
    }

    private static JobReport report(GameTestHelper context, ServerPlayer player) {
        return JobManager.lastReport(player).orElseThrow(() -> context.assertionException("没有放置结果"));
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static Block cobbled(Block block) {
        return COBBLED.getOrDefault(block, block);
    }

    /** 世界坐标 → 结构在这里该放的状态。 */
    private static Map<BlockPos, BlockState> targets(GameTestHelper context, PlacementRequest request) {
        Placement placement = Placing.placement(context, request);
        Map<BlockPos, BlockState> targets = new LinkedHashMap<>();
        for (TemplateView.Cell cell : Placing.template(context, request.template()).view().blocks()) {
            targets.put(placement.world(cell.pos()), placement.state(cell.state()));
        }
        return targets;
    }

    /** 黑石系全换成圆石系，朝向、上下半、墙的连接这些两边都有的属性照抄；营火和铁链原样。 */
    private static void assertCobbled(GameTestHelper context, PlacementRequest request) {
        targets(context, request).forEach((pos, target) -> {
            BlockState actual = context.getLevel().getBlockState(pos);
            Block expected = cobbled(target.getBlock());
            BlockPos relative = Placing.relative(context, pos);
            if (!actual.is(expected)) {
                throw context.assertionException(relative, "应为 %s，实际 %s", expected, actual);
            }
            for (Property<?> property : actual.getProperties()) {
                if (target.hasProperty(property) && !actual.getValue(property).equals(target.getValue(property))) {
                    throw context.assertionException(relative, "%s 没照抄：%s", property.getName(), actual);
                }
            }
        });
    }

    /** lv1 的营火原本朝东，转向以后跟着转。 */
    private static void assertCampfire(GameTestHelper context, PlacementRequest request) {
        BlockPos pos = Placing.placement(context, request).world(LV1_CAMPFIRE);
        Direction facing = request.rotation().rotate(Direction.EAST);
        context.assertBlockProperty(Placing.relative(context, pos), CampfireBlock.FACING, facing);
    }
}
