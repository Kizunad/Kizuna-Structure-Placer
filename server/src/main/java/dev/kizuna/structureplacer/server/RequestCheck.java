package dev.kizuna.structureplacer.server;

import dev.kizuna.structureplacer.server.catalog.LoadedTemplate;
import dev.kizuna.structureplacer.server.catalog.TemplateCatalog;
import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.PlacerItems;
import dev.kizuna.structureplacer.shared.net.PlacementRequest;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/**
 * 服务端对每条放置请求的检查（规格 §7）。客户端只发意图，结构、锚点、范围都在这里重新核对；
 * 锁定的蓝图以蓝图上记的锚点和朝向为准，请求里的值不算数。
 */
public final class RequestCheck {
    private RequestCheck() {}

    /** 请求从哪来：右键蓝图要求手里拿着对应的蓝图，命令不要求。 */
    public enum Origin {
        BLUEPRINT,
        COMMAND
    }

    public sealed interface Result permits Valid, Invalid {}

    /** @param hand 拿着蓝图的那只手；命令来的请求为空。 */
    public record Valid(PlacementRequest request, LoadedTemplate template, Optional<InteractionHand> hand)
            implements Result {}

    public record Invalid(Component reason) implements Result {}

    public static Result check(ServerPlayer player, PlacementRequest request, Origin origin) {
        if (player.isDeadOrDying() || player.isSpectator() || !player.mayBuild()) {
            return invalid("cannot_build");
        }
        Optional<InteractionHand> hand = hand(player, request, origin);
        if (origin == Origin.BLUEPRINT && hand.isEmpty()) {
            return invalid("no_blueprint");
        }
        PlacementRequest effective = hand.map(used -> locked(player, used, request)).orElse(request);
        Optional<LoadedTemplate> template = TemplateCatalog.load(player.level().getServer(), effective.template());
        if (template.isEmpty()) {
            return invalid("unknown_template", effective.template().toString());
        }
        int blocks = template.get().view().blockCount();
        int limit = PlacerConfig.current().maxTemplateBlocks();
        if (blocks == 0) {
            return invalid("empty_template");
        }
        if (blocks > limit) {
            return invalid("too_large", blocks, limit);
        }
        Optional<Component> outOfReach = reach(player, effective, template.get());
        if (outOfReach.isPresent()) {
            return new Invalid(outOfReach.get());
        }
        return new Valid(effective, template.get(), hand);
    }

    /** 命令开始的放置不看手上的蓝图，也不锁定它。 */
    private static Optional<InteractionHand> hand(ServerPlayer player, PlacementRequest request, Origin origin) {
        return switch (origin) {
            case BLUEPRINT -> blueprintHand(player, request);
            case COMMAND -> Optional.empty();
        };
    }

    /** 主手优先，其次副手：拿着的蓝图选的正是这个结构。 */
    private static Optional<InteractionHand> blueprintHand(ServerPlayer player, PlacementRequest request) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            boolean matches = PlacerItems.blueprint(stack).template().equals(Optional.of(request.template()));
            if (PlacerItems.isBlueprint(stack) && matches) {
                return Optional.of(hand);
            }
        }
        return Optional.empty();
    }

    private static PlacementRequest locked(ServerPlayer player, InteractionHand hand, PlacementRequest request) {
        // 锁定在本维度的蓝图：锚点和朝向取蓝图上记的；锁在别的维度的照常按请求走。
        Blueprint data = PlacerItems.blueprint(player.getItemInHand(hand));
        Optional<GlobalPos> anchor = data.anchor().filter(pos -> pos.dimension() == player.level().dimension());
        if (anchor.isEmpty()) {
            return request;
        }
        return new PlacementRequest(request.template(), anchor.get().pos(), data.rotation(), request.mode(),
                request.nearby());
    }

    private static Optional<Component> reach(ServerPlayer player, PlacementRequest request, LoadedTemplate template) {
        // 锚点离眼睛不超过 max_distance，整个包围盒在世界高度和边界以内，涉及的区块都已加载。
        ServerLevel level = player.level();
        int maxDistance = PlacerConfig.current().maxDistance();
        if (player.getEyePosition().distanceTo(Vec3.atCenterOf(request.anchor())) > maxDistance) {
            return Optional.of(message("too_far", maxDistance));
        }
        BoundingBox bounds = new Placement(request.anchor(), request.rotation(), template.view().size()).bounds();
        if (level.isOutsideBuildHeight(bounds.minY()) || level.isOutsideBuildHeight(bounds.maxY())) {
            return Optional.of(message("build_height"));
        }
        BlockPos min = new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ());
        BlockPos max = new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ());
        if (!level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)) {
            return Optional.of(message("world_border"));
        }
        if (!level.hasChunksAt(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ())) {
            return Optional.of(message("unloaded"));
        }
        return Optional.empty();
    }

    private static Invalid invalid(String key, Object... args) {
        return new Invalid(message(key, args));
    }

    private static Component message(String key, Object... args) {
        return Component.translatable("structure_placer.error." + key, args);
    }
}
