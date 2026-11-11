package dev.kizuna.structureplacer.server;

import dev.kizuna.structureplacer.shared.GroupOverrides;
import dev.kizuna.structureplacer.shared.MatchMode;
import dev.kizuna.structureplacer.shared.SharedSettings;
import dev.kizuna.structureplacer.shared.StoneGroup;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tomlj.Toml;
import org.tomlj.TomlArray;
import org.tomlj.TomlParseResult;
import org.tomlj.TomlTable;

/**
 * {@code config/structure_placer.toml} 的服务端部分。文件里只放注释掉的模板，缺的键一律用这里的默认值，
 * 所以以后改了默认值，老存档也能用上。启动和 /reload 时重读，并在日志里打一遍实际生效的值。
 */
public record PlacerConfig(MatchMode defaultMode, GroupOverrides overrides, int nearbyRadius, int blocksPerTick,
                           int maxDistance, int pauseTimeoutSeconds, int maxTemplateBlocks) {
    public static final String FILE_NAME = "structure_placer.toml";
    private static final String TEMPLATE_RESOURCE = "/structure_placer/structure_placer.toml";
    private static final Logger LOG = LoggerFactory.getLogger("structure_placer/config");
    private static final Range NEARBY_RADIUS = new Range(0, 8, 16);
    private static final Range BLOCKS_PER_TICK = new Range(1, 16, 256);
    private static final Range MAX_DISTANCE = new Range(8, 48, 128);
    private static final Range PAUSE_TIMEOUT = new Range(10, 60, 600);
    private static final Range MAX_TEMPLATE_BLOCKS = new Range(1, 32768, 1 << 20);
    public static final PlacerConfig DEFAULT = new PlacerConfig(MatchMode.STONE, GroupOverrides.NONE,
            NEARBY_RADIUS.fallback(), BLOCKS_PER_TICK.fallback(), MAX_DISTANCE.fallback(),
            PAUSE_TIMEOUT.fallback(), MAX_TEMPLATE_BLOCKS.fallback());

    private static volatile PlacerConfig current = DEFAULT;

    public static PlacerConfig current() {
        return current;
    }

    public SharedSettings shared() {
        return new SharedSettings(maxDistance, defaultMode, overrides);
    }

    /** 读配置文件并设为当前值；文件读不了或写错了就用默认值，日志里说明原因。 */
    public static PlacerConfig reload() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        PlacerConfig loaded = read(path);
        current = loaded;
        SharedSettings.set(loaded.shared());
        LOG.info("结构放置器配置：default_mode={} nearby_radius={} blocks_per_tick={} max_distance={} "
                        + "pause_timeout_seconds={} max_template_blocks={} 分组增加={} 分组去掉={}",
                loaded.defaultMode.getSerializedName(), loaded.nearbyRadius, loaded.blocksPerTick,
                loaded.maxDistance, loaded.pauseTimeoutSeconds, loaded.maxTemplateBlocks,
                loaded.overrides.added(), loaded.overrides.removed());
        return loaded;
    }

    private static PlacerConfig read(Path path) {
        try {
            writeTemplateIfMissing(path);
            TomlParseResult toml = Toml.parse(path);
            if (toml.hasErrors()) {
                LOG.error("{} 不是合法的 TOML，全部用默认值：{}", path, toml.errors().get(0).toString());
                return DEFAULT;
            }
            return parse(toml);
        } catch (IOException failure) {
            LOG.error("读不了 {}，全部用默认值", path, failure);
            return DEFAULT;
        }
    }

    static PlacerConfig parse(TomlTable toml) {
        MatchMode mode = mode(toml.getString("matching.default_mode"));
        var overrides = new GroupOverrides(groups(toml, "matching.stone_groups.add"),
                groups(toml, "matching.stone_groups.remove"));
        return new PlacerConfig(mode, overrides,
                NEARBY_RADIUS.read(toml, "sources.nearby_radius"),
                BLOCKS_PER_TICK.read(toml, "placement.blocks_per_tick"),
                MAX_DISTANCE.read(toml, "placement.max_distance"),
                PAUSE_TIMEOUT.read(toml, "placement.pause_timeout_seconds"),
                MAX_TEMPLATE_BLOCKS.read(toml, "placement.max_template_blocks"));
    }

    private static void writeTemplateIfMissing(Path path) throws IOException {
        if (Files.exists(path)) {
            return;
        }
        Files.createDirectories(path.getParent());
        try (InputStream template = PlacerConfig.class.getResourceAsStream(TEMPLATE_RESOURCE)) {
            if (template == null) {
                throw new IOException("JAR 里缺少配置模板 " + TEMPLATE_RESOURCE);
            }
            Files.copy(template, path);
        }
    }

    private static MatchMode mode(String value) {
        if (value == null) {
            return DEFAULT.defaultMode;
        }
        for (MatchMode mode : MatchMode.values()) {
            if (mode.getSerializedName().equals(value)) {
                return mode;
            }
        }
        LOG.warn("matching.default_mode 只能是 exact 或 stone，收到 {}，用默认值", value);
        return DEFAULT.defaultMode;
    }

    private static Map<StoneGroup, Set<Block>> groups(TomlTable toml, String key) {
        TomlTable table = toml.getTable(key);
        Map<StoneGroup, Set<Block>> result = new EnumMap<>(StoneGroup.class);
        if (table == null) {
            return result;
        }
        for (String name : table.keySet()) {
            Optional<StoneGroup> group = StoneGroup.byName(name);
            TomlArray ids = table.getArray(name);
            if (group.isEmpty() || ids == null) {
                LOG.warn("{} 里的 {} 不是已知的组名或不是数组，跳过", key, name);
                continue;
            }
            result.put(group.get(), blocks(key + "." + name, ids));
        }
        return result;
    }

    private static Set<Block> blocks(String key, TomlArray ids) {
        Set<Block> blocks = new HashSet<>();
        for (int index = 0; index < ids.size(); index++) {
            Object value = ids.get(index);
            Optional<Block> block = Optional.empty();
            if (value instanceof String text) {
                block = Optional.ofNullable(Identifier.tryParse(text)).flatMap(BuiltInRegistries.BLOCK::getOptional);
            }
            if (block.isEmpty()) {
                LOG.warn("{} 里的 {} 不是已知的方块，跳过", key, value);
                continue;
            }
            blocks.add(block.get());
        }
        return blocks;
    }

    /** 一个整数键的取值范围和默认值；超出范围时夹到边上并警告。 */
    private record Range(int min, int fallback, int max) {
        int read(TomlTable toml, String key) {
            Object value = toml.get(key);
            if (value == null) {
                return fallback;
            }
            if (!(value instanceof Long number)) {
                LOG.warn("{} 应该是整数，收到 {}，用默认值 {}", key, value, fallback);
                return fallback;
            }
            if (number < min || number > max) {
                int clamped = (int) Math.max(min, Math.min(max, number));
                LOG.warn("{} 应在 {}..{} 之间，收到 {}，按 {} 处理", key, min, max, number, clamped);
                return clamped;
            }
            return number.intValue();
        }
    }
}
