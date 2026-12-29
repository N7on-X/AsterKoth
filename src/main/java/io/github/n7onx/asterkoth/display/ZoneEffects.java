package io.github.n7onx.asterkoth.display;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.region.Region;
import io.github.n7onx.asterkoth.capture.CaptureSession;
import io.github.n7onx.asterkoth.util.Tasks;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Capture effects: potion effects and glowing for the capturer, and the coloured zone border.
 */
public final class ZoneEffects {

    /** Re-applied every second, so effects fade on their own soon after a capture ends. */
    private static final int EFFECT_TICKS = 50;

    private final AsterKothPlugin plugin;
    private volatile List<PotionEffect> effects = List.of();

    public ZoneEffects(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        List<PotionEffect> loaded = new ArrayList<>();
        for (String line : plugin.config().getStringList("capture-effects.potion-effects")) {
            String[] parts = line.trim().toLowerCase(Locale.ROOT).split(":");
            NamespacedKey key = NamespacedKey.fromString(parts[0]);
            PotionEffectType type = key == null ? null : Registry.EFFECT.get(key);
            int level = 1;
            try {
                level = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1;
            } catch (NumberFormatException e) {
                type = null;
            }
            if (type == null || level < 1 || level > 255) {
                plugin.getLogger().warning("Unknown potion effect in config.yml: '" + line + "' (use e.g. SPEED:1)");
            } else {
                loaded.add(new PotionEffect(type, EFFECT_TICKS, level - 1, true, false, true));
            }
        }
        if (plugin.config().getBoolean("capture-effects.glowing")) {
            loaded.add(new PotionEffect(PotionEffectType.GLOWING, EFFECT_TICKS, 0, true, false, false));
        }
        effects = List.copyOf(loaded);
    }

    public void applyToCapturer(Player player) {
        if (!effects.isEmpty()) {
            Tasks.entity(plugin, player, () -> player.addPotionEffects(effects));
        }
    }

    public void drawBorder(Arena arena, CaptureSession session) {
        ConfigurationSection config = plugin.config().getConfigurationSection("capture-effects.zone-border");
        if (!config.getBoolean("enabled")) {
            return;
        }
        String state = session.isContested() ? "contested" : session.capturer() != null ? "capturing" : "idle";
        TextColor color = TextColor.fromHexString(config.getString(state + "-color", "#ffffff"));
        Particle.DustOptions dust = new Particle.DustOptions(
                color == null ? Color.WHITE : Color.fromRGB(color.value()), 1.2f);

        Region region = arena.region();
        List<double[]> outline = region.outline(Math.max(0.25, config.getDouble("spacing")));
        double viewDistance = config.getDouble("view-distance");
        double maxParticles = Math.max(10, config.getInt("max-particles"));

        for (Player player : region.getWorld().getPlayers()) {
            Location at = player.getLocation();
            List<double[]> visible = outline.stream()
                    .filter(p -> square(p[0] - at.getX()) + square(p[1] - at.getZ()) <= square(viewDistance)).toList();
            double y = Math.clamp(at.getY() + 0.2, region.minY() + 0.2, region.maxY() + 1);
            // Thin out big zones evenly rather than cutting the outline off.
            double step = Math.max(1, visible.size() / maxParticles);
            for (double i = 0; i < visible.size(); i += step) {
                double[] point = visible.get((int) i);
                player.spawnParticle(Particle.DUST, point[0], y, point[1], 1, 0, 0, 0, 0, dust);
            }
        }
    }

    private static double square(double value) {
        return value * value;
    }
}
