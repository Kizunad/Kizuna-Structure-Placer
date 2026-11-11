package dev.kizuna.structureplacer.server.job;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

/** GameTest 读放置结果用；和 JobReport 同包，只读不改。 */
public final class JobProbe {
    private JobProbe() {}

    public static int placed(JobReport report) {
        return report.placedCount();
    }

    public static int alreadyPlaced(JobReport report) {
        return report.alreadyPlacedCount();
    }

    public static int shortCells(JobReport report) {
        return report.shortCells();
    }

    public static String reason(JobReport report) {
        return report.reason().name();
    }

    public static List<BlockPos> blocked(JobReport report) {
        return report.blockedCells();
    }

    /** 缺料清单：物品写物品 ID，石头模式的组写组名，火和含水写它们的名字。 */
    public static Map<String, Integer> missing(JobReport report) {
        Map<String, Integer> missing = new LinkedHashMap<>();
        report.missingMaterials().forEach((key, count) -> missing.put(name(key), count));
        return missing;
    }

    private static String name(MaterialKey key) {
        return switch (key) {
            case MaterialKey.OfItem item -> BuiltInRegistries.ITEM.getKey(item.item()).toString();
            case MaterialKey.OfGroup group -> group.group().getSerializedName();
            case MaterialKey.Special special -> special.name();
        };
    }
}
