package io.github.n7onx.asterkoth.discord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscordWebhookTest {

    @Test
    void buildsAnEmbedFromTheConfig() {
        YamlConfiguration message = new YamlConfiguration();
        message.set("title", "%player% won \"%arena%\"");
        message.set("description", "line 1\nline 2");
        message.set("color", "#ffaa00");
        message.set("thumbnail", "https://example.com/%uuid%");
        JsonObject embed = DiscordWebhook.embed(message, Map.of("player", "Al", "arena", "Castle", "uuid", "123"));
        assertEquals("Al won \"Castle\"", embed.get("title").getAsString());
        assertEquals("line 1\nline 2", embed.get("description").getAsString());
        assertEquals(0xffaa00, embed.get("color").getAsInt());
        assertEquals("https://example.com/123", embed.getAsJsonObject("thumbnail").get("url").getAsString());
        assertFalse(embed.has("footer"));
    }

    @Test
    void onlyTheConfiguredRoleCanBePinged() {
        JsonObject none = JsonParser.parseString(DiscordWebhook.payload(new JsonObject(), "", "Bot", ""))
                .getAsJsonObject();
        assertFalse(none.has("content"));
        assertFalse(none.has("avatar_url"));
        assertTrue(none.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").isEmpty());

        JsonObject role = JsonParser.parseString(DiscordWebhook.payload(new JsonObject(), "42", "", ""))
                .getAsJsonObject();
        assertEquals("<@&42>", role.get("content").getAsString());
        assertEquals("42", role.getAsJsonObject("allowed_mentions").getAsJsonArray("roles").get(0).getAsString());
        assertTrue(role.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").isEmpty());
    }

    @Test
    void namesCannotAddFormatting() {
        assertEquals("\\_Steve\\_", DiscordWebhook.escape("_Steve_"));
        assertEquals("Red", DiscordWebhook.escape("§cRed"));
    }
}
