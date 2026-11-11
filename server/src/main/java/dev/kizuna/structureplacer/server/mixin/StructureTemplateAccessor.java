package dev.kizuna.structureplacer.server.mixin;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读结构的调色板和实体列表；只读，不改结构。 */
@Mixin(StructureTemplate.class)
public interface StructureTemplateAccessor {
    @Accessor("palettes")
    List<StructureTemplate.Palette> structurePlacer$palettes();

    @Accessor("entityInfoList")
    List<StructureTemplate.StructureEntityInfo> structurePlacer$entities();
}
