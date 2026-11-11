package dev.kizuna.structureplacer.server.stock;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 扫描时看到的一份可用材料。stack 是副本，只用来比对和退还；remaining 是这一 tick 还能扣的数，
 * 分配时先在这里减掉。打火石这类有耐久的物品按剩余耐久算，扣 1 就是磨损 1 点。
 */
public final class Supply {
    private final Tier tier;
    private final Location location;
    private final ItemStack stack;
    private final Component where;
    private int remaining;

    Supply(Tier tier, Location location, ItemStack stack, Component where) {
        this.tier = tier;
        this.location = location;
        this.stack = stack;
        this.where = where;
        this.remaining = units(stack);
    }

    public static int units(ItemStack stack) {
        if (stack.isDamageableItem()) {
            return stack.getMaxDamage() - stack.getDamageValue();
        }
        return stack.getCount();
    }

    public Tier tier() {
        return tier;
    }

    public Location location() {
        return location;
    }

    public ItemStack stack() {
        return stack;
    }

    public Component where() {
        return where;
    }

    public int remaining() {
        return remaining;
    }

    public void take(int amount) {
        if (amount > remaining) {
            throw new IllegalArgumentException("扣的数量超过这份材料剩下的");
        }
        remaining -= amount;
    }
}
