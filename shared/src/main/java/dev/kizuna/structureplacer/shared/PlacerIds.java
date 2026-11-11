package dev.kizuna.structureplacer.shared;

import net.minecraft.resources.Identifier;

/** 本模组的命名空间；物品、组件、网络消息和标签都挂在这里。 */
public final class PlacerIds {
    public static final String MOD_ID = "structure_placer";

    private PlacerIds() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
