package dev.kizuna.structureplacer.server.stock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.kizuna.structureplacer.server.TestBootstrap;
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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 扣料改写潜影盒和收纳袋：只减数量或删掉扣光的项，其余东西、顺序和选中项都保持。 */
final class WithdrawalTest {
    private static final int FIVE = 5;
    private static final int THREE = 3;
    private static final int TWO = 2;
    private static final int FOUR = 4;
    private static final int SHULKER_SLOT = 5;
    private static final int STACK = 10;

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.init();
    }

    @Test
    void shrinkingAnEntryKeepsOrder() {
        ItemStack bundle = bundle(BundleContents.NO_SELECTED_ITEM_INDEX,
                new ItemStack(Items.STONE, FIVE), new ItemStack(Items.DIRT, THREE), new ItemStack(Items.SAND, TWO));
        ItemStack result = Withdrawal.apply(bundle, List.of(edit(TWO, entry(1))));
        assertEquals(List.of(template(Items.STONE, FIVE), template(Items.DIRT, 1), template(Items.SAND, TWO)),
                entries(result));
    }

    @Test
    void drainedEntryIsRemoved() {
        ItemStack bundle = bundle(BundleContents.NO_SELECTED_ITEM_INDEX,
                new ItemStack(Items.STONE, FIVE), new ItemStack(Items.DIRT, THREE), new ItemStack(Items.SAND, TWO));
        ItemStack result = Withdrawal.apply(bundle, List.of(edit(THREE, entry(1))));
        assertEquals(List.of(template(Items.STONE, FIVE), template(Items.SAND, TWO)), entries(result));
    }

    @Test
    void selectionFollowsItsEntry() {
        ItemStack bundle = bundle(TWO,
                new ItemStack(Items.STONE, FIVE), new ItemStack(Items.DIRT, THREE), new ItemStack(Items.SAND, TWO));
        assertEquals(Items.SAND, selected(bundle));
        ItemStack result = Withdrawal.apply(bundle, List.of(edit(THREE, entry(1))));
        assertEquals(1, result.get(DataComponents.BUNDLE_CONTENTS).getSelectedItemIndex());
        assertEquals(Items.SAND, selected(result));
    }

    @Test
    void drainingSelectedEntryClearsSelection() {
        ItemStack bundle = bundle(1,
                new ItemStack(Items.STONE, FIVE), new ItemStack(Items.DIRT, THREE), new ItemStack(Items.SAND, TWO));
        ItemStack result = Withdrawal.apply(bundle, List.of(edit(THREE, entry(1))));
        assertEquals(BundleContents.NO_SELECTED_ITEM_INDEX,
                result.get(DataComponents.BUNDLE_CONTENTS).getSelectedItemIndex());
    }

    @Test
    void nestedBundlesChangeOnlyInnermost() {
        ItemStack inner = bundle(BundleContents.NO_SELECTED_ITEM_INDEX, new ItemStack(Items.SAND, FOUR));
        ItemStack middle = bundle(BundleContents.NO_SELECTED_ITEM_INDEX, new ItemStack(Items.DIRT, TWO), inner);
        ItemStack outer = bundle(BundleContents.NO_SELECTED_ITEM_INDEX, new ItemStack(Items.STONE, 1), middle);
        ItemStack result = Withdrawal.apply(outer, List.of(edit(1, entry(1), entry(1), entry(0))));
        List<ItemStackTemplate> outerEntries = entries(result);
        assertEquals(template(Items.STONE, 1), outerEntries.get(0));
        List<ItemStackTemplate> middleEntries = entries(outerEntries.get(1).create());
        assertEquals(template(Items.DIRT, TWO), middleEntries.get(0));
        List<ItemStackTemplate> innerEntries = entries(middleEntries.get(1).create());
        assertEquals(List.of(template(Items.SAND, THREE)), innerEntries);
    }

    @Test
    void shulkerKeepsOtherSlots() {
        NonNullList<ItemStack> items = NonNullList.withSize(StockScanner.SHULKER_SLOTS, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.DIRT));
        items.set(SHULKER_SLOT, new ItemStack(Items.STONE, STACK));
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        ItemStack result = Withdrawal.apply(shulker, List.of(edit(FOUR, new Step.ShulkerSlot(SHULKER_SLOT))));
        NonNullList<ItemStack> after = NonNullList.withSize(StockScanner.SHULKER_SLOTS, ItemStack.EMPTY);
        result.get(DataComponents.CONTAINER).copyInto(after);
        assertEquals(Items.SHULKER_BOX, result.getItem());
        assertTrue(ItemStack.matches(new ItemStack(Items.DIRT), after.get(0)));
        assertTrue(ItemStack.matches(new ItemStack(Items.STONE, STACK - FOUR), after.get(SHULKER_SLOT)));
    }

    @Test
    void flintAndSteelWearsDown() {
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        ItemStack result = Withdrawal.apply(flint, List.of(edit(TWO)));
        assertEquals(TWO, result.getDamageValue());
        ItemStack worn = Withdrawal.apply(flint, List.of(edit(flint.getMaxDamage())));
        assertTrue(worn.isEmpty());
    }

    @Test
    void originalStackIsNotChanged() {
        ItemStack bundle = bundle(BundleContents.NO_SELECTED_ITEM_INDEX, new ItemStack(Items.STONE, FIVE));
        Withdrawal.apply(bundle, List.of(edit(TWO, entry(0))));
        assertEquals(List.of(template(Items.STONE, FIVE)), entries(bundle));
    }

    private static ItemStack bundle(int selected, ItemStack... contents) {
        List<ItemStackTemplate> templates = new ArrayList<>();
        for (ItemStack stack : contents) {
            templates.add(ItemStackTemplate.fromNonEmptyStack(stack));
        }
        var mutable = new BundleContents.Mutable(new BundleContents(templates));
        if (selected != BundleContents.NO_SELECTED_ITEM_INDEX) {
            mutable.toggleSelectedItem(selected);
        }
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable());
        return bundle;
    }

    private static List<ItemStackTemplate> entries(ItemStack bundle) {
        return bundle.get(DataComponents.BUNDLE_CONTENTS).items();
    }

    private static Item selected(ItemStack bundle) {
        return bundle.get(DataComponents.BUNDLE_CONTENTS).getSelectedItem().item().value();
    }

    private static ItemStackTemplate template(Item item, int count) {
        return new ItemStackTemplate(item, count);
    }

    private static Step entry(int index) {
        return new Step.BundleEntry(index);
    }

    private static Withdrawal.Edit edit(int amount, Step... path) {
        return new Withdrawal.Edit(List.of(path), amount);
    }
}
