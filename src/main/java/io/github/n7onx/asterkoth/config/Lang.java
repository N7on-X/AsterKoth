package io.github.n7onx.asterkoth.config;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.io.File;
import java.util.List;

/**
 * Player-facing text in the selected language, using MiniMessage formatting.
 */
public final class Lang {

    private static final List<String> BUNDLED = List.of("en", "es", "de");
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final AsterKothPlugin plugin;
    private YamlFile file;
    private String loadedCode;

    public Lang(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        // Write every bundled language so admins can see and edit them.
        for (String code : BUNDLED) {
            if (!new File(plugin.getDataFolder(), "lang/" + code + ".yml").exists()) {
                new YamlFile(plugin, "lang/" + code + ".yml", "lang/" + code + ".yml").load();
            }
        }
        String code = plugin.settings().yaml().getString("language", "en").toLowerCase();
        if (!code.matches("[a-z0-9_-]+") || (!BUNDLED.contains(code)
                && !new File(plugin.getDataFolder(), "lang/" + code + ".yml").exists())) {
            plugin.getLogger().warning("Language '" + code + "' has no file in the lang folder, using English.");
            code = "en";
        }
        // Keep the same object when reloading, so a syntax error falls back to the old text.
        if (file == null || !code.equals(loadedCode)) {
            String resource = BUNDLED.contains(code) ? code : "en";
            file = new YamlFile(plugin, "lang/" + code + ".yml", "lang/" + resource + ".yml");
            loadedCode = code;
        }
        file.load();
    }

    public String raw(String key) {
        return file.yaml().getString(key, key);
    }

    public Component get(String key, TagResolver... tags) {
        return MM.deserialize(raw(key), tags);
    }

    public List<Component> list(String key, TagResolver... tags) {
        return file.yaml().getStringList(key).stream().map(line -> MM.deserialize(line, tags)).toList();
    }

    /** Text for item names and lore, which Minecraft would otherwise show in italics. */
    public Component item(String key, TagResolver... tags) {
        return noItalic(get(key, tags));
    }

    public List<Component> itemList(String key, TagResolver... tags) {
        return list(key, tags).stream().map(Lang::noItalic).toList();
    }

    public void send(Audience target, String key, TagResolver... tags) {
        target.sendMessage(get("prefix").append(get(key, tags)));
    }

    /** Send without the prefix, for multi-line output. */
    public void sendPlain(Audience target, String key, TagResolver... tags) {
        target.sendMessage(get(key, tags));
    }

    /** A placeholder whose value is shown literally. */
    public static TagResolver tag(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    public static TagResolver tag(String name, Component value) {
        return Placeholder.component(name, value);
    }

    /** A placeholder whose value may contain MiniMessage formatting, such as arena display names. */
    public static TagResolver styled(String name, String value) {
        return Placeholder.component(name, MM.deserialize(value));
    }

    public static String strip(String text) {
        return MM.stripTags(text);
    }

    public static Component noItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
