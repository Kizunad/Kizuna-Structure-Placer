package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.shared.PlacerText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 一次放置的结果：放了多少、缺什么料、哪些格没放以及为什么。
 * 放置中逐格记，结束时定下原因和用时；聊天里只列每类的前几项，`/placer report` 打全部。
 */
public final class JobReport {
    private static final int PREVIEW_ITEMS = 3;
    private static final String REPORT_COMMAND = "/placer report";
    private final Identifier template;
    private final int total;
    private final Map<MaterialKey, Integer> missing = new LinkedHashMap<>();
    private final Map<Block, Integer> unavailable = new LinkedHashMap<>();
    private final List<Cell> blocked = new ArrayList<>();
    private final List<BlockPos> unsupported = new ArrayList<>();
    private final List<BlockPos> entities = new ArrayList<>();
    private final List<BlockPos> protectedCells = new ArrayList<>();
    private final List<BlockPos> failed = new ArrayList<>();
    private final Set<Component> problems = new LinkedHashSet<>();
    private int placed;
    /** 缺料的格：没放的，加上放了但没含上水的。 */
    private int shortCells;
    private int alreadyPlaced;
    private int resolved;
    private int unprocessed;
    private long elapsedTicks;
    private EndReason reason = EndReason.CANCELLED;

    JobReport(Identifier template, int total) {
        this.template = template;
        this.total = total;
    }

    void placed() {
        placed++;
        resolved++;
    }

    void alreadyPlaced() {
        alreadyPlaced++;
        resolved++;
    }

    void blocked(BlockPos pos, BlockState world) {
        blocked.add(new Cell(pos, world.getBlock()));
        resolved++;
    }

    void protectedCell(BlockPos pos) {
        protectedCells.add(pos);
        resolved++;
    }

    void unavailable(BlockState state) {
        unavailable.merge(state.getBlock(), 1, Integer::sum);
        resolved++;
    }

    void stuck(BlockPos pos, CellPlacer.Check check) {
        if (check == CellPlacer.Check.ENTITY) {
            entities.add(pos);
        } else {
            unsupported.add(pos);
        }
        resolved++;
    }

    void failed(BlockPos pos) {
        failed.add(pos);
        resolved++;
    }

    /** 料不够、这格不放了。 */
    void shortage(List<Need> needs) {
        missing(needs);
        resolved++;
    }

    /** 记下缺的料，格子本身照样放（含水缺水桶）。 */
    void missing(List<Need> needs) {
        if (needs.isEmpty()) {
            return;
        }
        shortCells++;
        for (Need need : needs) {
            missing.merge(need.key(), need.count(), Integer::sum);
        }
    }

    void problems(List<Component> found) {
        problems.addAll(found);
    }

    void end(EndReason ending, int left, long ticks) {
        reason = ending;
        unprocessed = left;
        elapsedTicks = ticks;
    }

    public int resolved() {
        return resolved;
    }

    public int total() {
        return total;
    }

    public Identifier template() {
        return template;
    }

    EndReason reason() {
        return reason;
    }

    int placedCount() {
        return placed;
    }

    int alreadyPlacedCount() {
        return alreadyPlaced;
    }

    int shortCells() {
        return shortCells;
    }

    Map<MaterialKey, Integer> missingMaterials() {
        return Map.copyOf(missing);
    }

    List<BlockPos> blockedCells() {
        return blocked.stream().map(Cell::pos).toList();
    }

    /** 每一格都放好了：没有缺料、没有被挡，也没有提前结束。 */
    boolean allPlaced() {
        return placed + alreadyPlaced == total && missing.isEmpty();
    }

    /** 聊天里的摘要，每类只列前几项，列不全时末尾带「点此看全部」。 */
    public List<Component> summary() {
        return lines(PREVIEW_ITEMS);
    }

    /** `/placer report` 打的全部内容。 */
    public List<Component> full() {
        return lines(Integer.MAX_VALUE);
    }

    private List<Component> lines(int limit) {
        long seconds = elapsedTicks / SharedConstants.TICKS_PER_SECOND;
        Component title = Component.translatable(reason.translationKey(), PlacerText.structure(template),
                placed + alreadyPlaced, total, seconds);
        List<Component> lines = new ArrayList<>();
        lines.add(PlacerText.prefixed(title));
        detail(lines, "missing", shortCells, list(missing.entrySet(), limit, JobReport::countEntry));
        detail(lines, "unavailable", total(unavailable), list(unavailable.entrySet(), limit, JobReport::blockEntry));
        detail(lines, "blocked", blocked.size(), list(blocked, limit, JobReport::cellEntry));
        detail(lines, "unsupported", unsupported.size(), list(unsupported, limit, JobReport::posEntry));
        detail(lines, "entities", entities.size(), list(entities, limit, JobReport::posEntry));
        detail(lines, "protected", protectedCells.size(), list(protectedCells, limit, JobReport::posEntry));
        detail(lines, "failed", failed.size(), list(failed, limit, JobReport::posEntry));
        countLine(lines, "already", alreadyPlaced);
        countLine(lines, "unprocessed", unprocessed);
        for (Component problem : problems) {
            lines.add(indented(problem.copy()));
        }
        if (longestList() > limit) {
            lines.add(indented(more()));
        }
        return List.copyOf(lines);
    }

    private static void detail(List<Component> lines, String kind, int count, Component entries) {
        if (count > 0) {
            lines.add(indented(Component.translatable("structure_placer.report." + kind, count, entries)));
        }
    }

    private static void countLine(List<Component> lines, String kind, int count) {
        if (count > 0) {
            lines.add(indented(Component.translatable("structure_placer.report." + kind, count)));
        }
    }

    private int longestList() {
        return IntStream.of(missing.size(), unavailable.size(), blocked.size(), unsupported.size(), entities.size(),
                protectedCells.size(), failed.size()).max().orElse(0);
    }

    private static <T> Component list(Iterable<T> entries, int limit, Function<T, Component> show) {
        MutableComponent joined = Component.empty();
        int shown = 0;
        for (T entry : entries) {
            if (shown == limit) {
                joined.append(Component.translatable("structure_placer.list.ellipsis"));
                break;
            }
            if (shown > 0) {
                joined.append(Component.translatable("structure_placer.list.separator"));
            }
            joined.append(show.apply(entry));
            shown++;
        }
        return joined;
    }

    private static Component countEntry(Map.Entry<MaterialKey, Integer> entry) {
        return Component.translatable("structure_placer.report.count", entry.getKey().label(), entry.getValue());
    }

    private static Component blockEntry(Map.Entry<Block, Integer> entry) {
        return Component.translatable("structure_placer.report.count", entry.getKey().getName(), entry.getValue());
    }

    private static Component cellEntry(Cell cell) {
        return Component.translatable("structure_placer.report.cell",
                PlacerText.pos(cell.pos()), cell.block().getName());
    }

    private static Component posEntry(BlockPos pos) {
        return Component.literal(PlacerText.pos(pos));
    }

    private static int total(Map<Block, Integer> counts) {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    private static Component indented(MutableComponent line) {
        return Component.literal("  ").append(line);
    }

    private static MutableComponent more() {
        MutableComponent link = Component.translatable("structure_placer.report.more");
        link.withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(REPORT_COMMAND)));
        link.withStyle(ChatFormatting.AQUA, ChatFormatting.UNDERLINE);
        return link;
    }

    /** 被挡的格：坐标和挡着它的方块。 */
    private record Cell(BlockPos pos, Block block) {}
}
