package dev.kizuna.structureplacer.shared;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * 结构蓝图。右键只在客户端起作用：Shift+右键开选择页，对着方块右键先预检再弹确认页。
 * 服务端什么都不做，真正的改动都走网络消息，由服务端重新检查后执行。
 */
public final class BlueprintItem extends Item {
    public BlueprintItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            BlueprintHooks.handler().use(player, hand);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            BlueprintHooks.handler().useOn(context);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        Blueprint blueprint = PlacerItems.blueprint(stack);
        if (blueprint.template().isEmpty()) {
            tooltip.accept(Component.translatable("structure_placer.tooltip.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        String id = blueprint.template().get().toString();
        tooltip.accept(Component.translatable("structure_placer.tooltip.template", id).withStyle(ChatFormatting.GRAY));
        Component rotation = PlacerText.rotation(blueprint.rotation());
        tooltip.accept(Component.translatable("structure_placer.tooltip.rotation", rotation)
                .withStyle(ChatFormatting.GRAY));
        Component mode = PlacerText.mode(blueprint.mode());
        tooltip.accept(Component.translatable("structure_placer.tooltip.mode", mode).withStyle(ChatFormatting.GRAY));
        if (blueprint.anchor().isPresent()) {
            GlobalPos anchor = blueprint.anchor().get();
            String where = PlacerText.pos(anchor.pos()) + " " + anchor.dimension().identifier();
            tooltip.accept(Component.translatable("structure_placer.tooltip.anchor", where)
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
