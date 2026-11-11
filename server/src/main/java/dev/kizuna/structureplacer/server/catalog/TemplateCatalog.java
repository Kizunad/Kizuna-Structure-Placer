package dev.kizuna.structureplacer.server.catalog;

import dev.kizuna.structureplacer.server.mixin.StructureTemplateAccessor;
import dev.kizuna.structureplacer.server.mixin.StructureTemplateManagerAccessor;
import dev.kizuna.structureplacer.shared.TemplateView;
import dev.kizuna.structureplacer.shared.net.CatalogEntry;
import dev.kizuna.structureplacer.shared.net.CatalogFilter;
import dev.kizuna.structureplacer.shared.net.TemplateOrigin;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;

/**
 * 服务端的结构目录。列表取原版 {@link StructureTemplateManager#listTemplates()}，读结构用原版 get（顺带数据升级），
 * 来源按原版查找顺序判断：存档 generated 优先，其次数据包和模组资源，最后是全局目录。
 */
public final class TemplateCatalog {
    private static final FileToIdConverter RESOURCE_LISTER = new FileToIdConverter("structure", ".nbt");
    private static final String VANILLA_PACK = "vanilla";
    private static final String DATAPACK_PREFIX = "file/";
    private static final int FIRST_PALETTE = 0;

    private TemplateCatalog() {}

    public static List<CatalogEntry> list(MinecraftServer server, CatalogFilter filter) {
        StructureTemplateManager manager = server.getStructureManager();
        List<CatalogEntry> entries = new ArrayList<>();
        for (Map.Entry<Identifier, Label> entry : labels(server).entrySet()) {
            Label label = entry.getValue();
            if (!shown(label.source(), filter)) {
                continue;
            }
            Identifier id = entry.getKey();
            if (label.source() == TemplateOrigin.VANILLA) {
                // 原版自带上千个模板，选中时才去加载。
                entries.add(new CatalogEntry(id, label.source(), label.detail(), Optional.empty(), 0));
                continue;
            }
            Optional<StructureTemplate> template = manager.get(id);
            Optional<Vec3i> size = template.map(StructureTemplate::getSize);
            int blocks = template.map(TemplateCatalog::blockCount).orElse(0);
            entries.add(new CatalogEntry(id, label.source(), label.detail(), size, blocks));
        }
        entries.sort(Comparator.comparing(CatalogEntry::source).thenComparing(entry -> entry.id().toString()));
        return entries;
    }

    public static Optional<LoadedTemplate> load(MinecraftServer server, Identifier id) {
        return server.getStructureManager().get(id).map(template -> loaded(id, template));
    }

    public static Optional<Label> label(MinecraftServer server, Identifier id) {
        return Optional.ofNullable(labels(server).get(id));
    }

    private static LoadedTemplate loaded(Identifier id, StructureTemplate template) {
        // 只取第 0 套调色板；空气格单独列出，结构空位不在任何列表里。
        var accessor = (StructureTemplateAccessor) template;
        List<TemplateView.Cell> blocks = new ArrayList<>();
        List<BlockPos> air = new ArrayList<>();
        List<StructureTemplate.Palette> palettes = accessor.structurePlacer$palettes();
        if (!palettes.isEmpty()) {
            for (StructureTemplate.StructureBlockInfo info : palettes.get(FIRST_PALETTE).blocks()) {
                if (info.state().is(Blocks.STRUCTURE_VOID)) {
                    continue;
                }
                if (info.state().isAir()) {
                    air.add(info.pos());
                } else {
                    blocks.add(new TemplateView.Cell(info.pos(), info.state()));
                }
            }
        }
        var view = new TemplateView(id, template.getSize(), List.copyOf(blocks), List.copyOf(air));
        return new LoadedTemplate(view, accessor.structurePlacer$entities().size());
    }

    private static int blockCount(StructureTemplate template) {
        List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).structurePlacer$palettes();
        if (palettes.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (StructureTemplate.StructureBlockInfo info : palettes.get(FIRST_PALETTE).blocks()) {
            if (!info.state().isAir() && !info.state().is(Blocks.STRUCTURE_VOID)) {
                count++;
            }
        }
        return count;
    }

    private static boolean shown(TemplateOrigin source, CatalogFilter filter) {
        return switch (filter) {
            case DEFAULT -> source != TemplateOrigin.VANILLA;
            case WITH_VANILLA -> true;
            case WORLD_ONLY -> source == TemplateOrigin.WORLD;
        };
    }

    private static Map<Identifier, Label> labels(MinecraftServer server) {
        // 和原版 get 一样按来源顺序找，同一个 ID 以第一个列出它的来源为准。
        var accessor = (StructureTemplateManagerAccessor) server.getStructureManager();
        List<TemplateSource> sources = accessor.structurePlacer$sources();
        var resources = accessor.structurePlacer$resourceManagerSource();
        Map<Identifier, Label> labels = new LinkedHashMap<>();
        for (int index = 0; index < sources.size(); index++) {
            TemplateSource source = sources.get(index);
            boolean world = index == 0;
            boolean global = source instanceof GlobalTemplateSource;
            boolean pack = source == resources;
            source.list().forEach(id -> labels.computeIfAbsent(id, key -> {
                if (world) {
                    return new Label(TemplateOrigin.WORLD, "generated");
                }
                if (global) {
                    return new Label(TemplateOrigin.GLOBAL, "config");
                }
                if (pack) {
                    return packLabel(server, key);
                }
                return new Label(TemplateOrigin.DATAPACK, "test");
            }));
        }
        return labels;
    }

    private static Label packLabel(MinecraftServer server, Identifier id) {
        Optional<Resource> resource = server.getResourceManager().getResource(RESOURCE_LISTER.idToFile(id));
        String pack = resource.map(Resource::sourcePackId).orElse("");
        if (pack.equals(VANILLA_PACK)) {
            return new Label(TemplateOrigin.VANILLA, pack);
        }
        if (pack.startsWith(DATAPACK_PREFIX)) {
            return new Label(TemplateOrigin.DATAPACK, pack);
        }
        return new Label(TemplateOrigin.MOD, pack);
    }

    /** 结构的来源和补充说明（数据包名、模组 ID）。 */
    public record Label(TemplateOrigin source, String detail) {}
}
