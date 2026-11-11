package dev.kizuna.structureplacer.server.stock;

/** 从外层物品往里走的一步：潜影盒的第几格，或收纳袋列表的第几项。 */
public sealed interface Step {
    record ShulkerSlot(int slot) implements Step {}

    record BundleEntry(int index) implements Step {}
}
