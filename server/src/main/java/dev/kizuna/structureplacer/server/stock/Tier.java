package dev.kizuna.structureplacer.server.stock;

/** 找料的五层，前一层没有才去下一层（规格 §4.1）。 */
public enum Tier {
    /** 玩家原版槽：主背包、快捷栏、副手。 */
    INVENTORY,
    /** BS3D 随身容器，以及它们里面嵌套的子容器。 */
    BACKPACK,
    /** 前两层里的潜影盒和收纳袋，以及里面再套着的收纳袋。 */
    CARRIED_BOXES,
    /** 附近容器格子里直接放着的东西。 */
    NEARBY,
    /** 附近容器里的潜影盒和收纳袋。 */
    NEARBY_BOXES;

    public String translationKey() {
        return "structure_placer.tier." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
