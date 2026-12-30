package io.github.n7onx.asterkoth.team;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

/**
 * AsterTeams, through its public API. Uses reflection because AsterTeams isn't in a Maven repository.
 */
public class AsterTeamsHook implements TeamHook {

    private final Class<?> apiClass;
    private final Method getTeam;
    private final Method sameTeam;

    public AsterTeamsHook() throws ReflectiveOperationException {
        ClassLoader loader = Bukkit.getPluginManager().getPlugin("AsterTeams").getClass().getClassLoader();
        apiClass = Class.forName("io.github.n7onx.asterteams.api.AsterTeamsAPI", true, loader);
        getTeam = apiClass.getMethod("getTeam", UUID.class);
        sameTeam = apiClass.getMethod("sameTeam", UUID.class, UUID.class);
    }

    @Override
    public boolean isSameTeam(Player p1, Player p2) {
        try {
            Object api = Bukkit.getServicesManager().load(apiClass);
            return api != null && (boolean) sameTeam.invoke(api, p1.getUniqueId(), p2.getUniqueId());
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    @Override
    public @Nullable String getTeamName(Player player) {
        try {
            Object api = Bukkit.getServicesManager().load(apiClass);
            if (api == null) return null;
            Object team = ((Optional<?>) getTeam.invoke(api, player.getUniqueId())).orElse(null);
            return team == null ? null : (String) team.getClass().getMethod("name").invoke(team);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
