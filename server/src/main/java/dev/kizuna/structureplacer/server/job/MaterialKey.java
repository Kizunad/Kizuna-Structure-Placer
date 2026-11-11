package dev.kizuna.structureplacer.server.job;

import dev.kizuna.structureplacer.shared.StoneGroup;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** 材料表和缺料清单的一行：一种物品、石头模式的一个组、火，或者含水用的水桶。 */
sealed interface MaterialKey permits MaterialKey.OfItem, MaterialKey.OfGroup, MaterialKey.Special {
    Component label();

    Item icon();

    record OfItem(Item item) implements MaterialKey {
        @Override
        public Component label() {
            return item.getDefaultInstance().getHoverName();
        }

        @Override
        public Item icon() {
            return item;
        }
    }

    record OfGroup(StoneGroup group) implements MaterialKey {
        @Override
        public Component label() {
            return Component.translatable(group.translationKey());
        }

        @Override
        public Item icon() {
            return switch (group) {
                case STONE_FULL -> Items.COBBLESTONE;
                case STONE_STAIRS -> Items.COBBLESTONE_STAIRS;
                case STONE_SLABS -> Items.COBBLESTONE_SLAB;
                case STONE_WALLS -> Items.COBBLESTONE_WALL;
                case WOOD_FULL -> Items.OAK_PLANKS;
                case WOOD_STAIRS -> Items.OAK_STAIRS;
                case WOOD_SLABS -> Items.OAK_SLAB;
                case WOOD_FENCES -> Items.OAK_FENCE;
                case WOOD_FENCE_GATES -> Items.OAK_FENCE_GATE;
            };
        }
    }

    enum Special implements MaterialKey {
        /** 火：打火石扣 1 点耐久，没有就用 1 个火焰弹。 */
        FIRE("structure_placer.material.fire", List.of(Items.FLINT_AND_STEEL, Items.FIRE_CHARGE)),
        /** 含水：方块照样放，缺的只是让它含水的那个水桶。 */
        WATERLOGGING("structure_placer.material.waterlogging", List.of(Items.WATER_BUCKET));

        private final String key;
        private final List<Item> items;

        Special(String key, List<Item> items) {
            this.key = key;
            this.items = items;
        }

        /** 能拿来顶这一项的物品，第一个是图标。 */
        List<Item> items() {
            return items;
        }

        @Override
        public Component label() {
            return Component.translatable(key);
        }

        @Override
        public Item icon() {
            return items.getFirst();
        }
    }
}
