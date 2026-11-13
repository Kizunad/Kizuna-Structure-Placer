package dev.kizuna.structureplacer.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;

/** 结构蓝图的配方：拿到纸或青金石之前配方书里没有，先拿到哪样都解锁。 */
public final class RecipeUnlockGameTest {
    private static final ResourceKey<Recipe<?>> BLUEPRINT = ResourceKey.create(Registries.RECIPE,
            Identifier.parse("structure_placer:blueprint"));

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void paperUnlocksBlueprintRecipe(GameTestHelper context) {
        unlockedBy(context, new ItemStack(Items.PAPER));
    }

    @GameTest(structure = Placing.ARENA, maxTicks = Placing.MAX_TICKS)
    public void lapisUnlocksBlueprintRecipe(GameTestHelper context) {
        unlockedBy(context, new ItemStack(Items.LAPIS_LAZULI));
    }

    private static void unlockedBy(GameTestHelper context, ItemStack material) {
        // 和捡起来一样进背包；背包变动在菜单同步时报给进度，进度奖励把配方加进配方书。
        try (PlacerTestPlayer tester = new PlacerTestPlayer(context)) {
            var player = tester.player;
            context.assertFalse(player.getRecipeBook().contains(BLUEPRINT), "没拿材料就有了蓝图配方");
            player.getInventory().add(material);
            player.inventoryMenu.broadcastChanges();
            context.assertTrue(player.getRecipeBook().contains(BLUEPRINT), "拿到 " + material + " 没解锁蓝图配方");
        }
        context.succeed();
    }
}
