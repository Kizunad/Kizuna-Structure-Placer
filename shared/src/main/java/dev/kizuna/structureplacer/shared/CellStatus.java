package dev.kizuna.structureplacer.shared;

/** 一格目标和世界当前方块的关系；服务端据此跳过或放置，客户端据此画虚影。 */
public enum CellStatus {
    /** 已经放好，跳过。 */
    PLACED,
    /** 方块对了，只差含水；有水桶时只补水，不再扣方块。 */
    NEEDS_WATER,
    /** 空气或可替换的方块（草、雪层、流体），可以放。 */
    OPEN,
    /** 有别的方块挡着，不破坏、不扣料。 */
    BLOCKED
}
