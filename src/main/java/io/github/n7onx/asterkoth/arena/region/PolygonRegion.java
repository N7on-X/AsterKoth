package io.github.n7onx.asterkoth.arena.region;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.List;

/**
 * Polygon footprint with vertical bounds, used for WorldGuard polygon regions.
 * Points are block coordinates; the blocks they name are inside.
 */
public record PolygonRegion(World world, List<Point> points, double minY, double maxY) implements Region {

    public record Point(int x, int z) {
    }

    public PolygonRegion {
        if (points.size() < 3)
            throw new IllegalArgumentException("A polygon needs at least 3 points");
        points = List.copyOf(points);
        if (minY > maxY) {
            double t = minY;
            minY = maxY;
            maxY = t;
        }
    }

    @Override
    public boolean contains(Location location) {
        return world.equals(location.getWorld())
                && location.getY() >= minY && location.getY() < maxY + 1.0
                && containsBlock(points, location.getBlockX(), location.getBlockZ());
    }

    /** Whether a block column is inside the polygon, counting its edges as inside. */
    static boolean containsBlock(List<Point> points, int x, int z) {
        boolean inside = false;
        Point a = points.getLast();
        for (Point b : points) {
            long cross = (long) (b.x - a.x) * (z - a.z) - (long) (b.z - a.z) * (x - a.x);
            if (cross == 0 && x >= Math.min(a.x, b.x) && x <= Math.max(a.x, b.x)
                    && z >= Math.min(a.z, b.z) && z <= Math.max(a.z, b.z)) {
                return true;
            }
            if ((a.z > z) != (b.z > z)
                    && x < (double) (b.x - a.x) * (z - a.z) / (b.z - a.z) + a.x) {
                inside = !inside;
            }
            a = b;
        }
        return inside;
    }

    @Override
    public Location getCenter() {
        int minX = points.stream().mapToInt(Point::x).min().orElseThrow();
        int maxX = points.stream().mapToInt(Point::x).max().orElseThrow();
        int minZ = points.stream().mapToInt(Point::z).min().orElseThrow();
        int maxZ = points.stream().mapToInt(Point::z).max().orElseThrow();
        return new Location(world, (minX + maxX + 1) / 2.0, (minY + maxY) / 2.0, (minZ + maxZ + 1) / 2.0);
    }

    @Override
    public World getWorld() {
        return world;
    }

    @Override
    public String getType() {
        return "POLYGON";
    }

    @Override
    public List<double[]> outline(double spacing) {
        List<double[]> corners = points.stream().map(p -> new double[] { p.x + 0.5, p.z + 0.5 }).toList();
        return Region.traceEdges(corners, spacing);
    }
}
