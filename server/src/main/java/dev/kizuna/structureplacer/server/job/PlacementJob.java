package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.PlacerConfig;
import dev.kizuna.structureplacer.server.cost.CostKind;
import dev.kizuna.structureplacer.server.stock.Stock;
import dev.kizuna.structureplacer.server.stock.StockScanner;
import dev.kizuna.structureplacer.server.stock.Take;
import dev.kizuna.structureplacer.server.stock.Withdrawal;
import dev.kizuna.structureplacer.shared.CellStatus;
import dev.kizuna.structureplacer.shared.PlacedRule;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import dev.kizuna.structureplacer.shared.net.ProgressPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/**
 * 一个玩家的一次放置（规格 §4.6、§6）。只存在内存里；不预留材料，每个 tick 当场重扫来源，
 * 同一 tick 里先扣料、再放方块，中间没有别的游戏逻辑插进来。
 */
public final class PlacementJob {
    private static final long NOT_PAUSED = -1;
    private static final long NOT_DEFERRED = -1;
    private static final int NEVER_DEFERRED = -1;
    /** 每 tick 最多看 blocks_per_tick 的这么多倍格子，免得一长串放回队尾的格占满整个 tick。 */
    private static final int INSPECT_FACTOR = 4;
    /** BS3D 拒绝改写时同一格最多试几次。 */
    private static final int MAX_WITHDRAW_ATTEMPTS = 2;
    private final UUID owner;
    private final GlobalPos anchor;
    private final PlacementRequest request;
    private final Layout layout;
    private final Deque<Pending> queue = new ArrayDeque<>();
    private final Map<StickyKey, Item> sticky = new HashMap<>();
    private final JobReport report;
    private final long startedAt;
    private long pausedSince = NOT_PAUSED;
    private Optional<Component> pause = Optional.empty();
    /** 这次放置一共放下了几格；放回队尾的格靠它判断「之后有没有新方块放下」。 */
    private int placedTotal;

    PlacementJob(ServerPlayer player, PlacementRequest request, Layout layout, long now) {
        this.owner = player.getUUID();
        this.anchor = GlobalPos.of(player.level().dimension(), request.anchor());
        this.request = request;
        this.layout = layout;
        this.report = new JobReport(request.template(), layout.targets().size());
        this.startedAt = now;
        for (Target target : layout.targets()) {
            queue.addLast(new Pending(target, NEVER_DEFERRED, NOT_DEFERRED, 0));
        }
    }

    public UUID owner() {
        return owner;
    }

    public GlobalPos anchor() {
        return anchor;
    }

    public PlacementRequest request() {
        return request;
    }

    public JobReport report() {
        return report;
    }

    /** 放置中的进度，HUD 第二行照它画。 */
    public ProgressPayload progress() {
        return new ProgressPayload(/* active */ true, request.template(), report.resolved(), report.total(), pause);
    }

    /** 任务结束：HUD 收起进度行。 */
    ProgressPayload finished() {
        return new ProgressPayload(/* active */ false, request.template(), report.resolved(), report.total(),
                Optional.empty());
    }

    /** @return 任务该结束时给出原因；还要继续时为空。 */
    Optional<EndReason> tick(ServerPlayer player, PlacerConfig config, long now) {
        Optional<EndReason> lost = lost(player);
        if (lost.isPresent()) {
            return lost;
        }
        ServerLevel level = player.level();
        Optional<String> paused = pauseReason(player, level, config);
        if (paused.isPresent()) {
            return waitPaused(paused.get(), config, now);
        }
        pausedSince = NOT_PAUSED;
        pause = Optional.empty();
        work(new Tick(player, level, config, now, player.isCreative()));
        if (queue.isEmpty()) {
            return Optional.of(EndReason.COMPLETE);
        }
        return Optional.empty();
    }

    void end(EndReason reason, long now) {
        report.end(reason, queue.size(), now - startedAt);
    }

    private Optional<EndReason> lost(ServerPlayer player) {
        if (player.isDeadOrDying() || player.isRemoved()) {
            return Optional.of(EndReason.DIED);
        }
        if (player.isSpectator()) {
            return Optional.of(EndReason.SPECTATOR);
        }
        if (player.level().dimension() != anchor.dimension()) {
            return Optional.of(EndReason.DIMENSION);
        }
        return Optional.empty();
    }

    private Optional<String> pauseReason(ServerPlayer player, ServerLevel level, PlacerConfig config) {
        BoundingBox bounds = layout.placement().bounds();
        if (player.position().distanceTo(Vec3.atCenterOf(bounds.getCenter())) > config.maxDistance()) {
            return Optional.of("structure_placer.pause.too_far");
        }
        if (!level.hasChunksAt(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ())) {
            return Optional.of("structure_placer.pause.unloaded");
        }
        return Optional.empty();
    }

    private Optional<EndReason> waitPaused(String reasonKey, PlacerConfig config, long now) {
        if (pausedSince == NOT_PAUSED) {
            pausedSince = now;
        }
        long timeout = (long) config.pauseTimeoutSeconds() * SharedConstants.TICKS_PER_SECOND;
        long waited = now - pausedSince;
        if (waited >= timeout) {
            return Optional.of(EndReason.TIMEOUT);
        }
        long secondsLeft = (timeout - waited) / SharedConstants.TICKS_PER_SECOND;
        pause = Optional.of(Component.translatable(reasonKey, secondsLeft));
        return Optional.empty();
    }

    private void work(Tick tick) {
        List<Selected> selected = select(tick);
        if (selected.isEmpty()) {
            return;
        }
        Stock stock = stock(tick);
        List<Planned> planned = plan(tick, selected, stock);
        if (!tick.creative() && !withdraw(tick, stock, planned)) {
            return;
        }
        placeAll(tick, planned);
    }

    private Stock stock(Tick tick) {
        // 创造模式不扣料，不用扫。
        if (tick.creative()) {
            return Stock.empty();
        }
        Stock scanned = StockScanner.scan(tick.player(), nearbyRadius(tick.config()));
        report.problems(scanned.problems());
        return scanned;
    }

    private int nearbyRadius(PlacerConfig config) {
        if (request.nearby()) {
            return config.nearbyRadius();
        }
        return 0;
    }

    private List<Selected> select(Tick tick) {
        // 按顺序取格，每格重新读世界；碰到这一 tick 刚放回队尾的格，说明整条队列已经看过一遍。
        int perTick = tick.config().blocksPerTick();
        int budget = perTick * INSPECT_FACTOR;
        List<Selected> selected = new ArrayList<>();
        for (int inspected = 0; inspected < budget && selected.size() < perTick; inspected++) {
            Pending next = queue.peekFirst();
            if (next == null || next.deferredTick() == tick.now()) {
                break;
            }
            queue.pollFirst();
            inspect(tick, next).ifPresent(selected::add);
        }
        return selected;
    }

    private Optional<Selected> inspect(Tick tick, Pending pending) {
        Target target = pending.target();
        BlockPos pos = target.pos();
        BlockState world = tick.level().getBlockState(pos);
        CellStatus status = PlacedRule.status(world, target.state(), request.mode());
        boolean waterOnly = status == CellStatus.NEEDS_WATER;
        boolean cannotHoldWater = waterOnly && !world.hasProperty(BlockStateProperties.WATERLOGGED);
        if (status == CellStatus.PLACED || cannotHoldWater) {
            report.alreadyPlaced();
            return Optional.empty();
        }
        if (status == CellStatus.BLOCKED) {
            report.blocked(pos, world);
            return Optional.empty();
        }
        if (!tick.level().mayInteract(tick.player(), pos)) {
            report.protectedCell(pos);
            return Optional.empty();
        }
        if (waterOnly) {
            return Optional.of(new Selected(pending, world, status));
        }
        if (!tick.creative() && unobtainable(target)) {
            report.unavailable(target.state());
            return Optional.empty();
        }
        CellPlacer.Check check = CellPlacer.check(tick.level(), target, target.state());
        if (check != CellPlacer.Check.OK) {
            defer(pending, check, tick.now());
            return Optional.empty();
        }
        return Optional.of(new Selected(pending, world, status));
    }

    private static boolean unobtainable(Target target) {
        CostKind kind = target.cost().kind();
        return kind == CostKind.FORBIDDEN || kind == CostKind.UNOBTAINABLE;
    }

    private void defer(Pending pending, CellPlacer.Check check, long now) {
        // 放回队尾以后只要又放下了别的方块，就还有机会立住；一格都没放下还是不行，才算真的放不了。
        if (pending.stamp() == placedTotal) {
            report.stuck(pending.target().pos(), check);
            return;
        }
        queue.addLast(pending.deferred(placedTotal, now));
    }

    private List<Planned> plan(Tick tick, List<Selected> selected, Stock stock) {
        var allocator = new Allocator(stock, request.mode(), sticky);
        List<Planned> planned = new ArrayList<>();
        for (Selected cell : selected) {
            Allocation allocation = allocation(tick, allocator, cell);
            if (allocation.state().isEmpty()) {
                report.shortage(allocation.missing());
                continue;
            }
            report.missing(allocation.missing());
            planned.add(new Planned(cell, allocation));
        }
        return planned;
    }

    private static Allocation allocation(Tick tick, Allocator allocator, Selected cell) {
        boolean waterOnly = cell.status() == CellStatus.NEEDS_WATER;
        if (tick.creative() && waterOnly) {
            return Allocation.free(cell.world().setValue(BlockStateProperties.WATERLOGGED, true));
        }
        if (tick.creative()) {
            return Allocation.free(cell.pending().target().state());
        }
        if (waterOnly) {
            return allocator.waterOnly(cell.world());
        }
        return allocator.allocate(cell.pending().target(), cell.world());
    }

    private boolean withdraw(Tick tick, Stock stock, List<Planned> planned) {
        List<Take> takes = new ArrayList<>();
        for (Planned cell : planned) {
            takes.addAll(cell.allocation().takes());
        }
        if (takes.isEmpty() || Withdrawal.commit(tick.player(), stock, takes)) {
            return true;
        }
        // BS3D 拒绝了这笔改写，什么都没扣：这批格放回队首，下个 tick 重扫再试。
        for (Planned cell : planned.reversed()) {
            Pending pending = cell.selected().pending();
            if (pending.withdrawFailures() + 1 >= MAX_WITHDRAW_ATTEMPTS) {
                report.failed(pending.target().pos());
                continue;
            }
            queue.addFirst(pending.withdrawFailed(tick.now()));
        }
        return false;
    }

    private void placeAll(Tick tick, List<Planned> planned) {
        ServerLevel level = tick.level();
        List<BlockPos> placed = new ArrayList<>();
        List<ItemStack> returns = new ArrayList<>();
        for (Planned cell : planned) {
            Target target = cell.selected().pending().target();
            BlockState state = cell.allocation().state().orElseThrow();
            if (!placeable(level, cell, state) || !CellPlacer.place(level, target.pos(), state)) {
                refund(tick.player(), cell.allocation().takes());
                report.failed(target.pos());
                continue;
            }
            placed.add(target.pos());
            returns.addAll(cell.allocation().returns());
            report.placed();
            placedTotal++;
        }
        if (placed.isEmpty()) {
            return;
        }
        CellPlacer.settle(level, placed, layout.footprint());
        BlockPos first = placed.getFirst();
        CellPlacer.playSound(level, first, level.getBlockState(first));
        for (ItemStack stack : returns) {
            tick.player().getInventory().placeItemBackInInventory(stack.copy());
        }
    }

    private static boolean placeable(ServerLevel level, Planned cell, BlockState state) {
        // 只补含水的格不用再查；其余格用最终的状态（石头模式的替代）再查一次。
        if (cell.selected().status() == CellStatus.NEEDS_WATER) {
            return true;
        }
        return CellPlacer.check(level, cell.selected().pending().target(), state) == CellPlacer.Check.OK;
    }

    private static void refund(ServerPlayer player, List<Take> takes) {
        // 放失败的格把扣掉的料塞回背包，塞不下掉在脚下。耐久扣掉的打火石没法退。
        for (Take take : takes) {
            ItemStack stack = take.supply().stack();
            if (!stack.isDamageableItem()) {
                player.getInventory().placeItemBackInInventory(stack.copyWithCount(take.amount()));
            }
        }
    }

    /** 这一 tick 的上下文；creative 取服务端玩家当前的游戏模式。 */
    private record Tick(ServerPlayer player, ServerLevel level, PlacerConfig config, long now, boolean creative) {}

    /**
     * 队列里的一格。stamp 是上次放回队尾时的 placedTotal，deferredTick 是那一 tick 的时间，
     * withdrawFailures 是 BS3D 拒绝改写的次数。
     */
    private record Pending(Target target, int stamp, long deferredTick, int withdrawFailures) {
        Pending deferred(int placedSoFar, long now) {
            return new Pending(target, placedSoFar, now, withdrawFailures);
        }

        Pending withdrawFailed(long now) {
            return new Pending(target, stamp, now, withdrawFailures + 1);
        }
    }

    private record Selected(Pending pending, BlockState world, CellStatus status) {}

    private record Planned(Selected selected, Allocation allocation) {}
}
