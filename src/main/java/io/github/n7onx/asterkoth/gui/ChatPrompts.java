package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.util.Tasks;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Asks an admin to type something in chat. The answer is not shown to other players.
 */
public final class ChatPrompts implements Listener {

    private static final long TIMEOUT_TICKS = 60 * 20L;

    private record Prompt(Consumer<String> onAnswer, Runnable onCancel) {
    }

    private final AsterKothPlugin plugin;
    private final Map<UUID, Prompt> waiting = new ConcurrentHashMap<>();

    public ChatPrompts(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    /** Both callbacks run on the player's thread. */
    public void ask(Player player, String messageKey, Consumer<String> onAnswer, Runnable onCancel) {
        Prompt prompt = new Prompt(onAnswer, onCancel);
        waiting.put(player.getUniqueId(), prompt);
        player.closeInventory();
        plugin.lang().send(player, messageKey);
        plugin.lang().send(player, "prompt.how-to-cancel");
        player.getScheduler().runDelayed(plugin, t -> {
            if (waiting.remove(player.getUniqueId(), prompt)) {
                plugin.lang().send(player, "prompt.timeout");
            }
        }, null, TIMEOUT_TICKS);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Prompt prompt = waiting.remove(player.getUniqueId());
        if (prompt == null) {
            return;
        }
        event.setCancelled(true);
        String answer = PlainTextComponentSerializer.plainText().serialize(event.originalMessage()).trim();
        Tasks.entity(plugin, player, () -> {
            if (answer.equalsIgnoreCase("cancel")) {
                prompt.onCancel().run();
            } else {
                prompt.onAnswer().accept(answer);
            }
        });
    }

    public void forget(Player player) {
        waiting.remove(player.getUniqueId());
    }
}
