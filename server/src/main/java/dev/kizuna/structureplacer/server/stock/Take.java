package dev.kizuna.structureplacer.server.stock;

/** 分配结果里的一笔：从这份材料扣多少。 */
public record Take(Supply supply, int amount) {}
