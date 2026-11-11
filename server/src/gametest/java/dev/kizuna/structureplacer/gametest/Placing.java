package dev.kizuna.structureplacer.gametest;

import dev.kizuna.structureplacer.server.RequestCheck;
import dev.kizuna.structureplacer.server.catalog.LoadedTemplate;
import dev.kizuna.structureplacer.server.catalog.TemplateCatalog;
import dev.kizuna.structureplacer.server.job.JobManager;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.TemplateView;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 测试里怎么开始一次放置、怎么等它结束、怎么核对世界。
 * 请求走和命令一样的服务端检查，再交给 JobManager；之后每 tick 由服务器正常推进。
 */
final class Placing {
    static final String ARENA = "structure_placer_gametest:arena";
    static final Identifier LV1 = Identifier.fromNamespaceAndPath("structure_placer_test", "potion-lv1");
    static final Identifier LV2 = Identifier.fromNamespaceAndPath("structure_placer_test", "potion-lv2");
    static final Identifier LV3 = Identifier.fromNamespaceAndPath("structure_placer_test", "potion-lv3-auto");
    static final Identifier FIRE_PIT = Identifier.fromNamespaceAndPath("structure_placer_gametest", "fire_pit");
    /** 场地 24×17×24，地板在 y=0；结构的锚点放在场地中线偏北，玩家站在南边。 */
    static final BlockPos ANCHOR = new BlockPos(12, 1, 8);
    static final BlockPos STAND = new BlockPos(12, 1, 18);
    /** lv1 放在 lv3 的位置也够大；一次放置的 tick 上限按 lv3 估。 */
    static final int MAX_TICKS = 400;

    private Placing() {}

    /** 料从哪找：只找身上，或者连附近容器一起找。 */
    enum Sources {
        CARRIED,
        NEARBY
    }

    static PlacementRequest request(GameTestHelper context, Identifier template, BlockPos relativeAnchor,
                                    Rotation rotation, MatchMode mode, Sources sources) {
        BlockPos anchor = context.absolutePos(relativeAnchor);
        return new PlacementRequest(template, anchor, rotation, mode, sources == Sources.NEARBY);
    }

    static PlacementRequest request(GameTestHelper context, Identifier template, MatchMode mode) {
        return request(context, template, ANCHOR, Rotation.NONE, mode, Sources.CARRIED);
    }

    static void start(GameTestHelper context, ServerPlayer player, PlacementRequest request) {
        RequestCheck.Result result = RequestCheck.check(player, request, RequestCheck.Origin.COMMAND);
        if (result instanceof RequestCheck.Invalid invalid) {
            throw context.assertionException(invalid.reason());
        }
        var valid = (RequestCheck.Valid) result;
        Optional<Component> refused = JobManager.start(player, valid.request(), valid.template(), Optional.empty());
        if (refused.isPresent()) {
            throw context.assertionException(refused.get());
        }
    }

    static void assertFinished(GameTestHelper context, ServerPlayer player) {
        context.assertTrue(JobManager.job(player).isEmpty(), "放置还没结束");
    }

    static LoadedTemplate template(GameTestHelper context, Identifier id) {
        Optional<LoadedTemplate> template = TemplateCatalog.load(context.getLevel().getServer(), id);
        if (template.isEmpty()) {
            throw context.assertionException("找不到测试结构 %s", id);
        }
        return template.get();
    }

    /**
     * 世界坐标 → 场地内相对坐标。原版 26.2 的 GameTestHelper.relativePos 在测试不转向时多转了 180°，
     * 和 absolutePos 对不上；这里的测试都不转向，直接减去场地原点。
     */
    static BlockPos relative(GameTestHelper context, BlockPos absolute) {
        return absolute.subtract(context.absolutePos(BlockPos.ZERO));
    }

    static Placement placement(GameTestHelper context, PlacementRequest request) {
        LoadedTemplate template = template(context, request.template());
        return new Placement(request.anchor(), request.rotation(), template.view().size());
    }

    /** 每一格都等于 NBT 转向后的状态；结构里缺的模组方块读成空气，不在格子列表里。 */
    static void assertMatches(GameTestHelper context, PlacementRequest request) {
        Placement placement = placement(context, request);
        for (TemplateView.Cell cell : template(context, request.template()).view().blocks()) {
            BlockPos pos = placement.world(cell.pos());
            BlockState expected = placement.state(cell.state());
            BlockState actual = context.getLevel().getBlockState(pos);
            if (!actual.equals(expected)) {
                throw context.assertionException(relative(context, pos), "应为 %s，实际 %s", expected, actual);
            }
        }
    }

    /** 结构里的格有几格已经和 NBT 一样。 */
    static int matchingCells(GameTestHelper context, PlacementRequest request) {
        Placement placement = placement(context, request);
        int matching = 0;
        for (TemplateView.Cell cell : template(context, request.template()).view().blocks()) {
            BlockState expected = placement.state(cell.state());
            if (context.getLevel().getBlockState(placement.world(cell.pos())).equals(expected)) {
                matching++;
            }
        }
        return matching;
    }
}
