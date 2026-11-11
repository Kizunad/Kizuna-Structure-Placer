package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.server.PlacerConfig;
import dev.kizuna.structureplacer.server.catalog.LoadedTemplate;
import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.PlacerItems;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 所有进行中的放置任务，每个玩家最多一个，只在内存里。
 * 服务端每个 tick 结束时推进一次；下线、死亡、换维度、变旁观者马上结束，服务器关闭时直接丢掉。
 */
public final class JobManager {
    private static final int PROGRESS_INTERVAL = 10;
    private static final Map<UUID, PlacementJob> JOBS = new LinkedHashMap<>();
    private static final Map<UUID, JobReport> LAST_REPORTS = new HashMap<>();

    private JobManager() {}

    public static Optional<PlacementJob> job(ServerPlayer player) {
        return Optional.ofNullable(JOBS.get(player.getUUID()));
    }

    public static Optional<JobReport> lastReport(ServerPlayer player) {
        return Optional.ofNullable(LAST_REPORTS.get(player.getUUID()));
    }

    /**
     * 开始放置；请求已经过 {@link dev.kizuna.structureplacer.server.RequestCheck} 检查。
     * @param hand 拿着蓝图的那只手，蓝图会锁在锚点上；命令开始的放置没有蓝图。
     * @return 不能开始时的原因
     */
    public static Optional<Component> start(ServerPlayer player, PlacementRequest request, LoadedTemplate template,
                                            Optional<InteractionHand> hand) {
        if (JOBS.containsKey(player.getUUID())) {
            return Optional.of(Component.translatable("structure_placer.error.busy"));
        }
        var placement = new Placement(request.anchor(), request.rotation(), template.view().size());
        Layout layout = Layout.of(template.view(), placement);
        var job = new PlacementJob(player, request, layout, player.level().getServer().getTickCount());
        JOBS.put(player.getUUID(), job);
        hand.ifPresent(used -> lock(player, used, job));
        ServerPlayNetworking.send(player, job.progress());
        return Optional.empty();
    }

    public static boolean cancel(ServerPlayer player) {
        PlacementJob job = JOBS.get(player.getUUID());
        if (job == null) {
            return false;
        }
        finish(player, job, EndReason.CANCELLED, player.level().getServer().getTickCount());
        return true;
    }

    public static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        PlacerConfig config = PlacerConfig.current();
        for (PlacementJob job : List.copyOf(JOBS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(job.owner());
            if (player == null) {
                finishOffline(job, now);
                continue;
            }
            Optional<EndReason> ending = job.tick(player, config, now);
            if (ending.isPresent()) {
                finish(player, job, ending.get(), now);
            } else if (now % PROGRESS_INTERVAL == 0) {
                ServerPlayNetworking.send(player, job.progress());
            }
        }
    }

    /** 下线时马上结束；结果留着，下次上线可以用 /placer report 看。 */
    public static void disconnect(ServerPlayer player) {
        PlacementJob job = JOBS.get(player.getUUID());
        if (job != null) {
            finishOffline(job, player.level().getServer().getTickCount());
        }
    }

    /** 服务器关闭：任务直接丢掉，不发消息；已经放下的方块和蓝图上的锚点都还在。 */
    public static void clear() {
        JOBS.clear();
        LAST_REPORTS.clear();
    }

    private static void finish(ServerPlayer player, PlacementJob job, EndReason reason, long now) {
        JOBS.remove(job.owner());
        job.end(reason, now);
        JobReport report = job.report();
        LAST_REPORTS.put(job.owner(), report);
        ServerPlayNetworking.send(player, job.finished());
        report.summary().forEach(player::sendSystemMessage);
        if (reason == EndReason.COMPLETE && report.allPlaced()) {
            unlock(player, job);
        }
    }

    private static void finishOffline(PlacementJob job, long now) {
        JOBS.remove(job.owner());
        job.end(EndReason.LOGOUT, now);
        LAST_REPORTS.put(job.owner(), job.report());
    }

    private static void lock(ServerPlayer player, InteractionHand hand, PlacementJob job) {
        // 锁定后虚影固定在锚点，补料回来右键接着放，不用重新对位。
        ItemStack stack = player.getItemInHand(hand);
        Blueprint data = PlacerItems.blueprint(stack);
        Blueprint locked = data.withRotation(job.request().rotation()).withMode(job.request().mode());
        stack.set(PlacerItems.BLUEPRINT_DATA, locked.lockedAt(job.anchor()));
    }

    private static void unlock(ServerPlayer player, PlacementJob job) {
        // 全部放好以后，锁在这个锚点上的蓝图自动解锁，回到跟随准星。
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!PlacerItems.isBlueprint(stack)) {
                continue;
            }
            Blueprint data = PlacerItems.blueprint(stack);
            boolean sameTemplate = data.template().equals(Optional.of(job.request().template()));
            if (sameTemplate && data.anchor().equals(Optional.of(job.anchor()))) {
                stack.set(PlacerItems.BLUEPRINT_DATA, data.unlocked());
            }
        }
    }
}
