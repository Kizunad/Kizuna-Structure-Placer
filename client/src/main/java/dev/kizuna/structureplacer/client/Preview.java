package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.PlacedRule;
import dev.kizuna.structureplacer.shared.Placement;
import dev.kizuna.structureplacer.shared.TemplateView;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 每个客户端 tick 算一次的预览：拿着哪张蓝图、锚点在哪、哪些格还要放、哪些格被挡。
 * HUD、虚影和右键都读这一份，所以看到的虚影就是右键要放的位置。
 * 「已经放好」用和服务端同一条规则（{@link PlacedRule}）在客户端这份世界上算。
 */
public final class Preview {
    private static final float PICK_PARTIAL_TICK = 1.0F;
    private static Frame current = Frame.idle(State.NONE, Optional.empty());

    private Preview() {}

    public static Frame current() {
        return current;
    }

    public static void update(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            current = Frame.idle(State.NONE, Optional.empty());
            return;
        }
        Optional<HeldBlueprint> held = HeldBlueprint.of(minecraft.player);
        current = held.map(blueprint -> frame(minecraft, blueprint))
                .orElse(Frame.idle(State.NONE, Optional.empty()));
    }

    private static Frame frame(Minecraft minecraft, HeldBlueprint held) {
        Blueprint data = held.data();
        if (data.template().isEmpty()) {
            return Frame.idle(State.EMPTY, Optional.of(held));
        }
        Optional<TemplateView> view = ClientState.template(data.template().get());
        if (view.isEmpty()) {
            return Frame.idle(State.LOADING, Optional.of(held));
        }
        Optional<BlockPos> anchor = anchor(minecraft, held);
        if (anchor.isEmpty()) {
            State state = State.NO_TARGET;
            if (held.locked()) {
                state = State.ELSEWHERE;
            }
            return Frame.idle(state, Optional.of(held));
        }
        Placement placement = new Placement(anchor.get(), data.rotation(), view.get().size());
        return cells(minecraft.level, held, placement, view.get());
    }

    private static Optional<BlockPos> anchor(Minecraft minecraft, HeldBlueprint held) {
        // 锁定后虚影固定在锚点；没锁定时跟着准星，落在被看那一面外侧的那一格。
        if (held.locked()) {
            return held.anchorIn(minecraft.level);
        }
        HitResult hit = minecraft.player.pick(ClientConfig.current().reach(), PICK_PARTIAL_TICK,
                /* hitFluids */ false);
        if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult block) {
            return Optional.of(block.getBlockPos().relative(block.getDirection()));
        }
        return Optional.empty();
    }

    private static Frame cells(ClientLevel level, HeldBlueprint held, Placement placement, TemplateView view) {
        List<Ghost> ghosts = new ArrayList<>();
        List<BlockPos> blocked = new ArrayList<>();
        int placed = 0;
        for (TemplateView.Cell cell : view.blocks()) {
            BlockPos pos = placement.world(cell.pos());
            BlockState target = placement.state(cell.state());
            switch (PlacedRule.status(level.getBlockState(pos), target, held.data().mode())) {
                case PLACED -> placed++;
                case BLOCKED -> blocked.add(pos);
                case OPEN, NEEDS_WATER -> ghosts.add(new Ghost(pos, target));
            }
        }
        return new Frame(State.READY, Optional.of(held), Optional.of(placement), List.copyOf(ghosts),
                List.copyOf(blocked), placed, view.blockCount());
    }

    /** 预览处在哪一步；只有 READY 时有锚点和格子。 */
    public enum State {
        /** 手上没有蓝图。 */
        NONE,
        /** 蓝图还没选结构。 */
        EMPTY,
        /** 结构内容还在路上，或者太大服务端不发。 */
        LOADING,
        /** 准星没对着可预览距离内的方块。 */
        NO_TARGET,
        /** 锁定在别的维度。 */
        ELSEWHERE,
        READY
    }

    public record Ghost(BlockPos pos, BlockState state) {}

    public record Frame(State state, Optional<HeldBlueprint> held, Optional<Placement> placement,
                        List<Ghost> ghosts, List<BlockPos> blocked, int placed, int total) {
        static Frame idle(State state, Optional<HeldBlueprint> held) {
            return new Frame(state, held, Optional.empty(), List.of(), List.of(), 0, 0);
        }
    }
}
