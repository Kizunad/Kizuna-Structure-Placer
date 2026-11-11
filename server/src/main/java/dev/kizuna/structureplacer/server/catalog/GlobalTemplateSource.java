package dev.kizuna.structureplacer.server.catalog;

import com.mojang.datafixers.DataFixer;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.DirectoryTemplateSource;

/**
 * 全局结构目录 {@code config/structure_placer/structures/}，布局和存档的 {@code generated/} 一样：
 * {@code <命名空间>/structure/<路径>.nbt}。用户把存档里的命名空间文件夹整个拷过来就能在所有存档里用。
 */
public final class GlobalTemplateSource extends DirectoryTemplateSource {
    private static final String DIRECTORY = "structure_placer/structures";

    private GlobalTemplateSource(DataFixer fixerUpper, HolderGetter<Block> blockLookup, Path directory) {
        super(fixerUpper, blockLookup, directory, StructureTemplateManager.WORLD_STRUCTURE_LISTER,
                /* loadAsText */ false);
    }

    public static GlobalTemplateSource create(DataFixer fixerUpper, HolderGetter<Block> blockLookup) {
        return new GlobalTemplateSource(fixerUpper, blockLookup, directory());
    }

    public static Path directory() {
        return FabricLoader.getInstance().getConfigDir().resolve(DIRECTORY);
    }
}
