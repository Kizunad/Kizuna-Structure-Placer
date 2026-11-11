package dev.kizuna.structureplacer.server.stock;

import java.util.ArrayList;
import java.util.List;

/** 一份材料的位置：最外层物品在哪，再从它往里走哪几步。path 为空表示就是最外层物品本身。 */
public record Location(Root root, List<Step> path) {
    public static Location of(Root root) {
        return new Location(root, List.of());
    }

    public Location then(Step step) {
        List<Step> next = new ArrayList<>(path);
        next.add(step);
        return new Location(root, List.copyOf(next));
    }
}
