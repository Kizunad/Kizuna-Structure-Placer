package dev.kizuna.structureplacer.server.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 原版判断潜影盒开口有没有被挡住的方法是私有的；附近容器只在玩家自己能打开时才扣料。 */
@Mixin(ShulkerBoxBlock.class)
public interface ShulkerBoxBlockInvoker {
    @Invoker("canOpen")
    static boolean structurePlacer$canOpen(BlockState state, Level level, BlockPos pos,
                                           ShulkerBoxBlockEntity blockEntity) {
        throw new AssertionError("mixin 未应用");
    }
}
