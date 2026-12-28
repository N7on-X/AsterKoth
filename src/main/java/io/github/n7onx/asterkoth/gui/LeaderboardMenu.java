package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.manager.StatsManager.Period;
import io.github.n7onx.asterkoth.storage.PlayerStats;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;

/** The best players of the day, week or all time. */
public final class LeaderboardMenu extends Menu {

    private Period period;

    public LeaderboardMenu(AsterKothPlugin plugin, Player viewer, Period period) {
        super(plugin, viewer, 6);
        this.period = period;
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.leaderboard.title");
    }

    @Override
    protected void build() {
        List<PlayerStats> top = plugin.getStatsManager().top(period,
                Math.clamp(plugin.config().getInt("leaderboard.size"), 1, LIST_SIZE));
        for (int i = 0; i < top.size(); i++) {
            PlayerStats stats = top.get(i);
            ItemStack head = icon(Material.PLAYER_HEAD, "gui.leaderboard.entry", Lang.tag("rank", i + 1),
                    Lang.tag("player", stats.playerName()), Lang.tag("wins", stats.totalWins()));
            head.editMeta(SkullMeta.class,
                    meta -> meta.setPlayerProfile(Bukkit.createProfile(stats.uuid(), stats.playerName())));
            set(i, head, null);
        }
        if (top.isEmpty()) {
            set(22, icon(Material.BARRIER, "gui.leaderboard.empty"), null);
        }
        back(BACK, () -> new MainMenu(plugin, viewer).open());
        tab(48, Period.DAILY);
        tab(49, Period.WEEKLY);
        tab(50, Period.TOTAL);
        fill(45, 54);
    }

    private void tab(int slot, Period tab) {
        set(slot, icon(tab == period ? Material.LIME_DYE : Material.GRAY_DYE, "gui.leaderboard." + tab.key()), e -> {
            period = tab;
            refresh();
        });
    }
}
