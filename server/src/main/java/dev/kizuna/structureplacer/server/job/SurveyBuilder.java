package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.PlacerConfig;
import dev.kizuna.structureplacer.server.catalog.LoadedTemplate;
import dev.kizuna.structureplacer.server.cost.CostKind;
import dev.kizuna.structureplacer.server.stock.NearbyContainers;
import dev.kizuna.structureplacer.server.stock.Stock;
import dev.kizuna.structureplacer.server.stock.StockScanner;
import dev.kizuna.structureplacer.server.stock.Supply;
import dev.kizuna.structureplacer.shared.CellStatus;
import dev.kizuna.structureplacer.shared.PlacedRule;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.net.MaterialRow;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import dev.kizuna.structureplacer.shared.net.SurveyCounts;
import dev.kizuna.structureplacer.shared.net.SurveyPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 预检：照真放的顺序和挑料规则，在一份不提交的扫描结果上把所有待放格走一遍（规格 §2.3 确认页）。
 * 不查支撑，因为还没放的格大多悬空；真放时每个 tick 再按当时的世界和存量重算。
 */
public final class SurveyBuilder {
    /** 确认页「来自」一栏每行最多列几处。 */
    private static final int SOURCE_LIMIT = 4;
    /** 被挡格的坐标最多带这么多个，免得一个大结构把消息撑大；格数照实统计。 */
    private static final int BLOCKED_LIMIT = 64;

    private SurveyBuilder() {}

    public static SurveyPayload build(ServerPlayer player, PlacementRequest request, LoadedTemplate template) {
        var placement = new Placement(request.anchor(), request.rotation(), template.view().size());
        Layout layout = Layout.of(template.view(), placement);
        var walk = new Walk(player, request, stock(player, request));
        for (Target target : layout.targets()) {
            walk.cell(target);
        }
        int unexpected = 0;
        for (BlockPos pos : layout.air()) {
            if (!player.level().getBlockState(pos).isAir()) {
                unexpected++;
            }
        }
        var counts = new SurveyCounts(layout.targets().size(), walk.placed, walk.placeable, walk.blocked.size(),
                unexpected, template.entities());
        List<BlockPos> blocked = walk.blocked.subList(0, Math.min(BLOCKED_LIMIT, walk.blocked.size()));
        return new SurveyPayload(request, walk.rows(), counts, List.copyOf(blocked), walk.notes(template));
    }

    private static Stock stock(ServerPlayer player, PlacementRequest request) {
        // 创造模式不扣料，不用扫。
        if (player.isCreative()) {
            return Stock.empty();
        }
        return StockScanner.scan(player, nearbyRadius(request));
    }

    private static int nearbyRadius(PlacementRequest request) {
        if (request.nearby()) {
            return PlacerConfig.current().nearbyRadius();
        }
        return 0;
    }

    /** 按顺序逐格试分配，同时累计每种材料要多少、缺多少。 */
    private static final class Walk {
        private final ServerLevel level;
        private final PlacementRequest request;
        private final Stock stock;
        private final boolean creative;
        private final ServerPlayer player;
        private final Allocator allocator;
        private final Map<MaterialKey, Tally> totals = new LinkedHashMap<>();
        private final List<BlockPos> blocked = new ArrayList<>();
        private int placed;
        private int placeable;
        private int unavailable;
        private int protectedCells;

        private Walk(ServerPlayer player, PlacementRequest request, Stock stock) {
            this.level = player.level();
            this.request = request;
            this.stock = stock;
            this.creative = player.isCreative();
            this.player = player;
            this.allocator = new Allocator(stock, request.mode(), new HashMap<>());
        }

        private void cell(Target target) {
            BlockState world = level.getBlockState(target.pos());
            CellStatus status = PlacedRule.status(world, target.state(), request.mode());
            boolean waterOnly = status == CellStatus.NEEDS_WATER;
            if (status == CellStatus.PLACED || (waterOnly && !world.hasProperty(BlockStateProperties.WATERLOGGED))) {
                placed++;
                return;
            }
            if (status == CellStatus.BLOCKED) {
                blocked.add(target.pos());
                return;
            }
            if (!level.mayInteract(player, target.pos())) {
                protectedCells++;
                return;
            }
            if (creative) {
                placeable++;
                return;
            }
            CostKind kind = target.cost().kind();
            if (!waterOnly && (kind == CostKind.FORBIDDEN || kind == CostKind.UNOBTAINABLE)) {
                unavailable++;
                return;
            }
            Allocation allocation = allocate(target, world, status);
            for (Need need : allocation.needs()) {
                totals.computeIfAbsent(need.key(), key -> new Tally()).needed += need.count();
            }
            for (Need need : allocation.missing()) {
                totals.computeIfAbsent(need.key(), key -> new Tally()).missing += need.count();
            }
            if (allocation.state().isPresent()) {
                placeable++;
            }
        }

        private Allocation allocate(Target target, BlockState world, CellStatus status) {
            if (status == CellStatus.NEEDS_WATER) {
                return allocator.waterOnly(world);
            }
            return allocator.allocate(target, world);
        }

        private List<MaterialRow> rows() {
            List<MaterialRow> rows = new ArrayList<>();
            totals.forEach((key, tally) -> {
                List<Item> items = items(key);
                int available = items.stream().mapToInt(stock::total).sum();
                int allocated = tally.needed - tally.missing;
                rows.add(new MaterialRow(key.label(), key.icon(), tally.needed, available, allocated, sources(items)));
            });
            return List.copyOf(rows);
        }

        /** 这一行能用哪些物品：一种物品就是它自己，石头模式的组是存量里所有同组的方块物品。 */
        private List<Item> items(MaterialKey key) {
            return switch (key) {
                case MaterialKey.OfItem item -> List.of(item.item());
                case MaterialKey.OfGroup group -> stock.items().stream()
                        .filter(item -> group.group().contains(Block.byItem(item).defaultBlockState()))
                        .toList();
                case MaterialKey.Special special -> special.items();
            };
        }

        private List<Component> sources(List<Item> items) {
            // 同一种物品在同一处的合成一项：「圆石 ×64（背包）」。
            Map<String, Source> merged = new LinkedHashMap<>();
            for (Item item : items) {
                for (Supply supply : stock.matching(item)) {
                    String key = item + "@" + supply.where().getString();
                    Source source = merged.computeIfAbsent(key, ignored -> new Source(item, supply.where()));
                    source.add(Supply.units(supply.stack()));
                }
            }
            List<Component> sources = new ArrayList<>();
            for (Source source : merged.values()) {
                if (sources.size() == SOURCE_LIMIT) {
                    sources.add(Component.translatable("structure_placer.list.ellipsis"));
                    break;
                }
                sources.add(source.text());
            }
            return List.copyOf(sources);
        }

        private List<Component> notes(LoadedTemplate template) {
            List<Component> notes = new ArrayList<>();
            if (creative) {
                notes.add(Component.translatable("structure_placer.survey.creative"));
            }
            if (template.entities() > 0) {
                notes.add(Component.translatable("structure_placer.survey.entities", template.entities()));
            }
            if (unavailable > 0) {
                notes.add(Component.translatable("structure_placer.survey.unavailable", unavailable));
            }
            if (protectedCells > 0) {
                notes.add(Component.translatable("structure_placer.survey.protected", protectedCells));
            }
            long skipped = stock.containers().stream()
                    .filter(found -> found.status() != NearbyContainers.Status.OK)
                    .count();
            if (skipped > 0) {
                notes.add(Component.translatable("structure_placer.survey.skipped_containers", skipped));
            }
            notes.addAll(stock.problems());
            return List.copyOf(notes);
        }
    }

    /** 一种材料合计要几个、缺几个。 */
    private static final class Tally {
        private int needed;
        private int missing;
    }

    /** 「来自」一栏的一项。 */
    private static final class Source {
        private final Item item;
        private final Component where;
        private int count;

        private Source(Item item, Component where) {
            this.item = item;
            this.where = where;
        }

        private void add(int amount) {
            count += amount;
        }

        private Component text() {
            Component name = item.getDefaultInstance().getHoverName();
            return Component.translatable("structure_placer.survey.source", name, count, where);
        }
    }
}
