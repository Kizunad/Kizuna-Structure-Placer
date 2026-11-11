package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.shared.Blueprint;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.PlacerItems;
import dev.kizuna.structureplacer.shared.net.AnchorAction;
import dev.kizuna.structureplacer.shared.net.BlueprintUpdatePayload;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

/** 玩家手上的蓝图，主手优先，和服务端找蓝图的顺序一样。 */
public record HeldBlueprint(InteractionHand hand, ItemStack stack, Blueprint data) {
    public static Optional<HeldBlueprint> of(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (PlacerItems.isBlueprint(stack)) {
                return Optional.of(new HeldBlueprint(hand, stack, PlacerItems.blueprint(stack)));
            }
        }
        return Optional.empty();
    }

    public boolean locked() {
        return data.anchor().isPresent();
    }

    /** 锁定在玩家所在维度时的锚点。 */
    public Optional<BlockPos> anchorIn(Level level) {
        return data.anchor()
                .filter(anchor -> anchor.dimension().equals(level.dimension()))
                .map(GlobalPos::pos);
    }

    public void choose(Identifier template, MatchMode mode) {
        send(Optional.of(template), data.rotation(), mode, AnchorAction.KEEP);
    }

    public void rotate(Rotation next) {
        send(Optional.empty(), next, data.mode(), AnchorAction.KEEP);
    }

    public void switchMode(MatchMode next) {
        send(Optional.empty(), data.rotation(), next, AnchorAction.KEEP);
    }

    public void unlock(MatchMode mode) {
        send(Optional.empty(), data.rotation(), mode, AnchorAction.UNLOCK);
    }

    private static void send(Optional<Identifier> template, Rotation rotation, MatchMode mode, AnchorAction anchor) {
        ClientPlayNetworking.send(new BlueprintUpdatePayload(template, rotation, mode, anchor));
    }
}
