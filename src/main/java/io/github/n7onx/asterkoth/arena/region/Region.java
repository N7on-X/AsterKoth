package io.github.n7onx.asterkoth.arena.region;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Sealed interface representing a KoTH capture region.
 * Implementations must provide efficient O(1) containment checks.
 */
public sealed interface Region permits CuboidRegion, CylinderRegion, PolygonRegion {

    /**
     * Check if a location is inside this region.
     * This must be an efficient O(1) operation.
     */
    boolean contains(Location location);

    /**
     * Get the center point of this region.
     */
    Location getCenter();

    /**
     * Get the world this region belongs to.
     */
    World getWorld();

    /**
     * Get the type identifier for serialization.
     */
    String getType();

    double minY();

    double maxY();

    /**
     * Points along the edge of the zone as [x, z], about {@code spacing} blocks apart.
     */
    List<double[]> outline(double spacing);

    /** Walks a closed shape and returns evenly spaced points along its edges. */
    static List<double[]> traceEdges(List<double[]> corners, double spacing) {
        List<double[]> result = new ArrayList<>();
        for (int i = 0; i < corners.size(); i++) {
            double[] a = corners.get(i);
            double[] b = corners.get((i + 1) % corners.size());
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / spacing));
            for (int s = 0; s < steps; s++) {
                double t = (double) s / steps;
                result.add(new double[] { a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t });
            }
        }
        return result;
    }
}
