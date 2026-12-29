package io.github.n7onx.asterkoth.hook;

import io.github.n7onx.asterkoth.arena.region.CuboidRegion;
import io.github.n7onx.asterkoth.arena.region.PolygonRegion;
import io.github.n7onx.asterkoth.arena.region.Region;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Copies the shape of WorldGuard regions. Uses reflection so WorldGuard stays optional.
 */
public final class WorldGuardHook {

    private WorldGuardHook() {
    }

    public static boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
    }

    public static List<String> regionNames(World world) {
        try {
            Object manager = isAvailable() ? regionManager(world) : null;
            return manager == null ? List.of()
                    : ((Map<?, ?>) call(manager, "getRegions")).keySet().stream().map(String::valueOf)
                            .filter(id -> !id.equals("__global__")).toList();
        } catch (ReflectiveOperationException e) {
            return List.of();
        }
    }

    /**
     * @return the region's shape, or null if there is no usable region with that name
     * @throws ReflectiveOperationException if this WorldGuard version is not supported
     */
    public static @Nullable Region copyRegion(World world, String name) throws ReflectiveOperationException {
        Object manager = regionManager(world);
        if (manager == null) {
            return null;
        }
        Object region = manager.getClass().getMethod("getRegion", String.class).invoke(manager, name);
        if (region == null) {
            return null;
        }
        Object min = call(region, "getMinimumPoint");
        Object max = call(region, "getMaximumPoint");
        return switch (String.valueOf(((Enum<?>) call(region, "getType")).name())) {
            case "CUBOID" -> new CuboidRegion(world, coord(min, 'x'), coord(min, 'y'), coord(min, 'z'),
                    coord(max, 'x'), coord(max, 'y'), coord(max, 'z'));
            case "POLYGON" -> {
                List<PolygonRegion.Point> points = new ArrayList<>();
                for (Object point : (List<?>) call(region, "getPoints")) {
                    points.add(new PolygonRegion.Point(coord(point, 'x'), coord(point, 'z')));
                }
                yield new PolygonRegion(world, points, coord(min, 'y'), coord(max, 'y'));
            }
            default -> null; // __global__ has no shape
        };
    }

    private static @Nullable Object regionManager(World world) throws ReflectiveOperationException {
        Object worldGuard = Class.forName("com.sk89q.worldguard.WorldGuard").getMethod("getInstance").invoke(null);
        Object container = call(call(worldGuard, "getPlatform"), "getRegionContainer");
        Object weWorld = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter")
                .getMethod("adapt", World.class).invoke(null, world);
        return container.getClass().getMethod("get", Class.forName("com.sk89q.worldedit.world.World"))
                .invoke(container, weWorld);
    }

    /** WorldEdit renamed getX() to x() in 7.3; support both. */
    private static int coord(Object vector, char axis) throws ReflectiveOperationException {
        try {
            return ((Number) call(vector, String.valueOf(axis))).intValue();
        } catch (NoSuchMethodException e) {
            return ((Number) call(vector, "get" + Character.toUpperCase(axis))).intValue();
        }
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (InvocationTargetException e) {
            throw new ReflectiveOperationException(e.getCause());
        }
    }
}
