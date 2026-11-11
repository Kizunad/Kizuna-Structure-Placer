package dev.kizuna.structureplacer.server.mixin;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.ResourceManagerTemplateSource;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 选择页要给每个结构标来源：按原版查找顺序看它出自哪一个来源。 */
@Mixin(StructureTemplateManager.class)
public interface StructureTemplateManagerAccessor {
    @Accessor("sources")
    List<TemplateSource> structurePlacer$sources();

    @Accessor("resourceManagerSource")
    ResourceManagerTemplateSource structurePlacer$resourceManagerSource();
}
