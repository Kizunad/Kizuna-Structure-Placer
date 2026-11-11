package dev.kizuna.structureplacer.server.cost;

/** 一格在生存模式下怎么扣料。 */
public enum CostKind {
    /** 扣 count 个方块物品；含水的再试着扣 1 个水桶。 */
    ITEM,
    /** 炼药锅这类：1 个方块物品加 1 个桶，两样都有才放。 */
    ITEM_AND_BUCKET,
    /** 水、熔岩源头和细雪：只扣 1 个桶。 */
    BUCKET,
    /** 火：打火石扣 1 点耐久，没有打火石就用 1 个火焰弹。 */
    FIRE,
    /** 门的上半、床头这类：不扣料，等另一半放好后跟着放。 */
    FREE,
    /** 流动的水、活塞头：不放，也不算进总数。 */
    SKIP,
    /** 没有对应的物品，生存拿不到。 */
    UNOBTAINABLE,
    /** 在 survival_forbidden 标签里，生存模式不放。 */
    FORBIDDEN
}
