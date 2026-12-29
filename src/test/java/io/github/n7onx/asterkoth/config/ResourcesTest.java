package io.github.n7onx.asterkoth.config;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps the language files complete and in step with the code. */
class ResourcesTest {

    private static final Pattern TAG = Pattern.compile("<([a-z][a-z-]*)>");

    private static YamlConfiguration load(String name) {
        YamlConfiguration yaml = new YamlConfiguration();
        assertDoesNotThrow(() -> yaml.load(new InputStreamReader(
                ResourcesTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)), name);
        return yaml;
    }

    private static Set<String> tags(Object value) {
        return TAG.matcher(String.valueOf(value)).results().map(r -> r.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void translationsHaveTheSameKeysAndPlaceholders() {
        YamlConfiguration english = load("lang/en.yml");
        for (String code : List.of("es", "de")) {
            YamlConfiguration other = load("lang/" + code + ".yml");
            assertEquals(english.getKeys(true), other.getKeys(true), code);
            for (String key : english.getKeys(true)) {
                if (!english.isConfigurationSection(key)) {
                    assertEquals(tags(english.get(key)), tags(other.get(key)), code + ": " + key);
                    assertDoesNotThrow(() -> MiniMessage.miniMessage().deserialize(String.valueOf(other.get(key))));
                }
            }
        }
    }

    @Test
    void everyKeyUsedInTheCodeExists() throws IOException {
        YamlConfiguration english = load("lang/en.yml");
        StringBuilder code = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                code.append(Files.readString(file));
            }
        }
        // Whole literals such as "event.start"; ones built from parts end in a dot and are skipped.
        String sections = String.join("|", english.getKeys(false));
        Matcher literals = Pattern.compile("\"((?:" + sections + ")\\.[a-z.-]*[a-z])\"").matcher(code);
        int found = 0;
        YamlConfiguration config = load("config.yml");
        while (literals.find()) {
            String key = literals.group(1);
            if (key.endsWith(".yml")) {
                continue;
            }
            assertTrue(english.isSet(key) || config.isSet(key), key);
            found++;
        }
        assertTrue(found > 100, "only found " + found);
    }

    @Test
    void configurationFilesAreValid() {
        assertEquals("CAPTURE", load("config.yml").getString("capture-defaults.mode"));
        assertEquals(0, load("config.yml").getInt("capture-defaults.grace-period"));
        assertTrue(load("schedule.yml").getStringList("schedule").isEmpty());
    }
}
