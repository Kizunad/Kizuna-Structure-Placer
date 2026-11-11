package dev.kizuna.structureplacer.client;

import dev.kizuna.structureplacer.server.PlacerConfig;
import dev.kizuna.structureplacer.shared.SharedSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tomlj.Toml;
import org.tomlj.TomlParseResult;

/**
 * 配置文件里只在本机生效的 {@code [client]} 部分：虚影透明度和准星多远以内显示虚影。
 * 预览距离再受服务端的 max_distance 限制，见 {@link #reach()}。
 */
public record ClientConfig(double ghostAlpha, int previewReach) {
    private static final Logger LOG = LoggerFactory.getLogger("structure_placer/client_config");
    private static final double MIN_ALPHA = 0.1;
    private static final double DEFAULT_ALPHA = 0.45;
    private static final double MAX_ALPHA = 1.0;
    private static final int MIN_REACH = 4;
    private static final int DEFAULT_REACH = 32;
    private static final int MAX_REACH = 128;
    public static final ClientConfig DEFAULT = new ClientConfig(DEFAULT_ALPHA, DEFAULT_REACH);

    private static volatile ClientConfig current = DEFAULT;

    public static ClientConfig current() {
        return current;
    }

    /** 准星对着的方块在这个距离以内才显示虚影：本机设置和服务端最远距离取小的。 */
    public int reach() {
        return Math.min(previewReach, SharedSettings.current().maxDistance());
    }

    /** 进世界时读一次；文件不存在时不写模板，模板由服务端部分（单机时同一个文件）写出。 */
    public static void reload() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(PlacerConfig.FILE_NAME);
        current = read(path);
    }

    private static ClientConfig read(Path path) {
        if (!Files.exists(path)) {
            return DEFAULT;
        }
        try {
            TomlParseResult toml = Toml.parse(path);
            if (toml.hasErrors()) {
                LOG.error("{} 不是合法的 TOML，客户端部分用默认值：{}", path, toml.errors().get(0).toString());
                return DEFAULT;
            }
            double alpha = clamp(toml.getDouble("client.ghost_alpha"), DEFAULT_ALPHA, MIN_ALPHA, MAX_ALPHA);
            Long reach = toml.getLong("client.preview_reach");
            int previewReach = DEFAULT_REACH;
            if (reach != null) {
                previewReach = (int) Math.max(MIN_REACH, Math.min(MAX_REACH, reach));
            }
            return new ClientConfig(alpha, previewReach);
        } catch (IOException | RuntimeException failure) {
            LOG.error("读不了 {} 的客户端部分，用默认值", path, failure);
            return DEFAULT;
        }
    }

    private static double clamp(Double value, double fallback, double min, double max) {
        if (value == null) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }
}
