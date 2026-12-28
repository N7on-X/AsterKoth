package io.github.n7onx.asterkoth.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.api.event.KothStopEvent;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.scheduler.ScheduleEntry;
import io.github.n7onx.asterkoth.util.TimeText;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Posts KoTH news to a Discord webhook, in order, from a background thread.
 */
public final class DiscordWebhook {

    private static final int MAX_ATTEMPTS = 3;

    private final AsterKothPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "AsterKoth-Discord");
        thread.setDaemon(true);
        return thread;
    });

    public DiscordWebhook(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Messages ──

    public void started(Arena arena) {
        post("start", arenaValues(arena));
    }

    public void winner(Arena arena, Player player, @Nullable String team, int seconds) {
        Map<String, String> values = arenaValues(arena);
        values.put("player", escape(player.getName()));
        values.put("uuid", player.getUniqueId().toString());
        values.put("team", team == null || team.isEmpty() ? "-" : escape(Lang.strip(team)));
        values.put("time", TimeText.clock(seconds));
        post("winner", values);
    }

    public void ended(Arena arena, KothStopEvent.Reason reason) {
        Map<String, String> values = arenaValues(arena);
        values.put("reason", plugin.lang().raw(reason == KothStopEvent.Reason.EXPIRED
                ? "discord.expired" : "discord.stopped"));
        post("end", values);
    }

    public void upcoming(ScheduleEntry entry, Instant at, int minutes) {
        Arena arena = plugin.getArenaManager().getArena(entry.arenaId());
        Map<String, String> values = arena != null ? arenaValues(arena) : new HashMap<>();
        if (arena == null) {
            if (!entry.isRandom()) {
                return; // The arena no longer exists, so nothing will start.
            }
            values.put("arena", plugin.lang().raw("discord.random"));
            values.put("arena_id", entry.arenaId());
            for (String unknown : new String[] { "world", "x", "y", "z" }) {
                values.put(unknown, "?");
            }
        }
        values.put("minutes", String.valueOf(minutes));
        values.put("timestamp", String.valueOf(at.getEpochSecond()));
        post("upcoming", values);
    }

    /** Post a test message, even while the webhook is disabled. Completes with null or an error. */
    public CompletableFuture<@Nullable String> test() {
        JsonObject embed = new JsonObject();
        embed.addProperty("title", "AsterKoth");
        embed.addProperty("description", plugin.lang().raw("discord.test"));
        embed.addProperty("color", 0x55ff55);
        return CompletableFuture.supplyAsync(() -> send(url(), payload(embed, "")), executor);
    }

    private Map<String, String> arenaValues(Arena arena) {
        Location center = arena.region().getCenter();
        Map<String, String> values = new HashMap<>();
        values.put("arena", escape(Lang.strip(arena.displayName())));
        values.put("arena_id", arena.id());
        values.put("world", escape(center.getWorld().getName()));
        values.put("x", String.valueOf(center.getBlockX()));
        values.put("y", String.valueOf(center.getBlockY()));
        values.put("z", String.valueOf(center.getBlockZ()));
        return values;
    }

    private void post(String type, Map<String, String> values) {
        ConfigurationSection message = plugin.config().getConfigurationSection("discord.messages." + type);
        if (!plugin.config().getBoolean("discord.enabled") || message == null || !message.getBoolean("enabled")) {
            return;
        }
        // Read the settings now; the background thread only sends.
        String url = url();
        String body = payload(embed(message, values), message.getString("role-id", ""));
        executor.execute(() -> {
            String error = send(url, body);
            if (error != null) {
                plugin.getLogger().warning("Discord message '" + type + "' was not sent: " + error);
            }
        });
    }

    private String url() {
        return plugin.config().getString("discord.webhook-url", "").trim();
    }

    // ── JSON ──

    static JsonObject embed(ConfigurationSection message, Map<String, String> values) {
        JsonObject embed = new JsonObject();
        embed.addProperty("title", limit(fill(message.getString("title", ""), values), 256));
        embed.addProperty("description", limit(fill(message.getString("description", ""), values), 4096));
        TextColor color = TextColor.fromHexString(message.getString("color", ""));
        if (color != null) {
            embed.addProperty("color", color.value());
        }
        String thumbnail = fill(message.getString("thumbnail", ""), values);
        if (!thumbnail.isBlank()) {
            JsonObject image = new JsonObject();
            image.addProperty("url", thumbnail);
            embed.add("thumbnail", image);
        }
        String footer = fill(message.getString("footer", ""), values);
        if (!footer.isBlank()) {
            JsonObject text = new JsonObject();
            text.addProperty("text", limit(footer, 2048));
            embed.add("footer", text);
        }
        return embed;
    }

    private String payload(JsonObject embed, String roleId) {
        return payload(embed, roleId, plugin.config().getString("discord.username", ""),
                plugin.config().getString("discord.avatar-url", ""));
    }

    static String payload(JsonObject embed, String roleId, String username, String avatarUrl) {
        JsonObject root = new JsonObject();
        if (!username.isBlank()) {
            root.addProperty("username", limit(username, 80));
        }
        if (!avatarUrl.isBlank()) {
            root.addProperty("avatar_url", avatarUrl);
        }
        JsonArray embeds = new JsonArray();
        embeds.add(embed);
        root.add("embeds", embeds);

        // Only the configured role can ever be pinged, whatever a player or team is called.
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new JsonArray());
        if (roleId.matches("\\d+")) {
            root.addProperty("content", "<@&" + roleId + ">");
            JsonArray roles = new JsonArray();
            roles.add(roleId);
            mentions.add("roles", roles);
        }
        root.add("allowed_mentions", mentions);
        return root.toString();
    }

    static String fill(String template, Map<String, String> values) {
        String text = template;
        for (Map.Entry<String, String> value : values.entrySet()) {
            text = text.replace("%" + value.getKey() + "%", value.getValue());
        }
        return text;
    }

    /** Stops names like "_Steve_" from turning into Discord formatting. */
    static String escape(String text) {
        return text.replaceAll("§.", "").replaceAll("([\\\\*_~`|>#\\[\\]])", "\\\\$1");
    }

    private static String limit(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    // ── Sending ──

    /** @return null on success, or what went wrong. Never includes the URL, which is a secret. */
    private @Nullable String send(String url, String body) {
        if (url.isEmpty()) {
            return "discord.webhook-url is empty in config.yml";
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "AsterKoth")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        } catch (IllegalArgumentException e) {
            return "discord.webhook-url is not a valid address";
        }
        String error = null;
        try {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                double waitSeconds = attempt * 2;
                try {
                    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                    int status = response.statusCode();
                    if (status >= 200 && status < 300) {
                        return null;
                    }
                    if (status == 429) {
                        waitSeconds = retryAfter(response.body());
                        error = "Discord is rate limiting this webhook";
                    } else if (status >= 500) {
                        error = "Discord had a problem (HTTP " + status + ")";
                    } else {
                        return status == 401 || status == 404
                                ? "Discord does not know this webhook (HTTP " + status + "); check webhook-url"
                                : "Discord refused the message (HTTP " + status + "): " + limit(response.body(), 200);
                    }
                } catch (java.io.IOException e) {
                    error = "could not reach the webhook server (" + e.getClass().getSimpleName() + ")";
                }
                if (attempt < MAX_ATTEMPTS) {
                    Thread.sleep((long) (Math.clamp(waitSeconds, 0.5, 30) * 1000));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "the server is stopping";
        }
        return error;
    }

    private static double retryAfter(String body) {
        try {
            return JsonParser.parseString(body).getAsJsonObject().get("retry_after").getAsDouble();
        } catch (RuntimeException e) {
            return 5;
        }
    }

    /** Give messages that are already queued a moment to go out. */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
