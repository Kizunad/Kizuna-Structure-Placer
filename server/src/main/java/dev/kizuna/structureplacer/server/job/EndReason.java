package dev.kizuna.structureplacer.server.job;

import java.util.Locale;

/** 放置任务为什么结束；决定结果标题怎么写、蓝图要不要解锁。 */
public enum EndReason {
    COMPLETE,
    CANCELLED,
    TIMEOUT,
    LOGOUT,
    DIED,
    DIMENSION,
    SPECTATOR;

    String translationKey() {
        return "structure_placer.report.title." + name().toLowerCase(Locale.ROOT);
    }
}
