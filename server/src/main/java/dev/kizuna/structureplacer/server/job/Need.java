package dev.kizuna.structureplacer.server.job;

/** 某种材料要几个，或者缺几个。 */
record Need(MaterialKey key, int count) {}
