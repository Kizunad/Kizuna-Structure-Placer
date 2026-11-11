package dev.kizuna.structureplacer.gametest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** 做测试用的潜影盒和收纳袋，并读出里面的东西。 */
final class Boxes {
    private Boxes() {}

    static ItemStack shulker(ItemStack... contents) {
        NonNullList<ItemStack> items = NonNullList.withSize(ShulkerBoxBlockEntity.CONTAINER_SIZE, ItemStack.EMPTY);
        for (int slot = 0; slot < contents.length; slot++) {
            items.set(slot, contents[slot]);
        }
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return shulker;
    }

    static ItemStack bundle(ItemStack... contents) {
        List<ItemStackTemplate> templates = new ArrayList<>();
        for (ItemStack stack : contents) {
            templates.add(ItemStackTemplate.fromNonEmptyStack(stack));
        }
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(templates));
        return bundle;
    }

    static List<ItemStack> shulkerItems(ItemStack shulker) {
        NonNullList<ItemStack> items = NonNullList.withSize(ShulkerBoxBlockEntity.CONTAINER_SIZE, ItemStack.EMPTY);
        ItemContainerContents contents = shulker.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.copyInto(items);
        return items;
    }

    static List<ItemStack> bundleItems(ItemStack bundle) {
        BundleContents contents = bundle.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        return contents.items().stream().map(ItemStackTemplate::create).toList();
    }

    /** 收纳袋或潜影盒里某种物品一共几个（只看这一层）。 */
    static int count(List<ItemStack> items, Item item) {
        return items.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }
}
