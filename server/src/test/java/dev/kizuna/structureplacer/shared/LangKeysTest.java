package dev.kizuna.structureplacer.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kizuna.structureplacer.server.stock.Tier;
import dev.kizuna.structureplacer.shared.net.CatalogFilter;
import dev.kizuna.structureplacer.shared.net.TemplateOrigin;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.Test;

/**
 * 代码里写到的翻译键在中英两份语言文件里都有，两份的键一样多。
 * 按枚举拼出来的键（朝向、模式、分组、来源、层）逐个枚举值检查。
 */
final class LangKeysTest {
    private static final Path ROOT = Path.of("..");
    private static final Path LANG = ROOT.resolve("shared/src/main/resources/assets/structure_placer/lang");
    private static final List<Path> SOURCES = List.of(
            ROOT.resolve("shared/src/main/java"),
            ROOT.resolve("server/src/main/java"),
            ROOT.resolve("client/src/main/java"));
    private static final Pattern LITERAL = Pattern.compile("\"((?:key\\.)?structure_placer\\.[a-z0-9_.]+[a-z0-9_])\"");
    /** 这些字面量是文件名或前缀，不是翻译键。 */
    private static final Set<String> NOT_KEYS = Set.of("structure_placer.toml");

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        assertEquals(load("en_us").keySet(), load("zh_cn").keySet());
    }

    @Test
    void literalKeysExist() throws IOException {
        JsonObject zh = load("zh_cn");
        List<String> missing = new ArrayList<>();
        for (String key : literalKeys()) {
            if (!zh.has(key)) {
                missing.add(key);
            }
        }
        assertEquals(List.of(), missing);
    }

    @Test
    void enumKeysExist() throws IOException {
        JsonObject zh = load("zh_cn");
        List<String> keys = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            keys.add(((TranslatableContents) PlacerText.rotation(rotation).getContents()).getKey());
        }
        Stream.of(MatchMode.values()).map(MatchMode::translationKey).forEach(keys::add);
        Stream.of(StoneGroup.values()).map(StoneGroup::translationKey).forEach(keys::add);
        Stream.of(TemplateOrigin.values()).map(TemplateOrigin::translationKey).forEach(keys::add);
        Stream.of(CatalogFilter.values()).map(CatalogFilter::translationKey).forEach(keys::add);
        Stream.of(Tier.values()).map(Tier::translationKey).forEach(keys::add);
        keys.add("key.category.structure_placer.main");
        for (String key : keys) {
            assertTrue(zh.has(key), key);
        }
    }

    private static Set<String> literalKeys() throws IOException {
        Set<String> keys = new TreeSet<>();
        for (Path source : SOURCES) {
            try (Stream<Path> files = Files.walk(source)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    Matcher matcher = LITERAL.matcher(Files.readString(file, StandardCharsets.UTF_8));
                    while (matcher.find()) {
                        keys.add(matcher.group(1));
                    }
                }
            }
        }
        keys.removeAll(NOT_KEYS);
        return keys;
    }

    private static JsonObject load(String language) throws IOException {
        try (Reader reader = Files.newBufferedReader(LANG.resolve(language + ".json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
