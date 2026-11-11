package dev.kizuna.structureplacer.server.mixin;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.DataFixer;
import dev.kizuna.structureplacer.server.catalog.GlobalTemplateSource;
import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在原版来源列表最后加上全局结构目录，所有存档共用一份。
 * 排在最后，同名结构以存档和数据包里的为准；原版 /place template 也能用到这里的结构。
 */
@Mixin(StructureTemplateManager.class)
public abstract class StructureTemplateManagerMixin {
    @Shadow
    @Final
    @Mutable
    private List<TemplateSource> sources;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void structurePlacer$addGlobalSource(ResourceManager resourceManager,
                                                LevelStorageSource.LevelStorageAccess storage,
                                                DataFixer fixerUpper, HolderGetter<Block> blockLookup,
                                                CallbackInfo callback) {
        ImmutableList.Builder<TemplateSource> next = ImmutableList.builder();
        next.addAll(sources);
        next.add(GlobalTemplateSource.create(fixerUpper, blockLookup));
        sources = next.build();
    }
}
