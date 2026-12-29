package io.github.n7onx.asterkoth.arena.region;

import io.github.n7onx.asterkoth.arena.region.PolygonRegion.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegionTest {

    @Test
    void polygonIncludesItsEdgesAndExcludesItsNotch() {
        // An L shape: a 10x10 square without its top right quarter.
        List<Point> shape = List.of(new Point(0, 0), new Point(10, 0), new Point(10, 5),
                new Point(5, 5), new Point(5, 10), new Point(0, 10));
        assertTrue(PolygonRegion.containsBlock(shape, 2, 2));
        assertTrue(PolygonRegion.containsBlock(shape, 2, 8));
        assertTrue(PolygonRegion.containsBlock(shape, 8, 2));
        assertTrue(PolygonRegion.containsBlock(shape, 0, 0));
        assertTrue(PolygonRegion.containsBlock(shape, 10, 5));
        assertTrue(PolygonRegion.containsBlock(shape, 5, 8));
        assertFalse(PolygonRegion.containsBlock(shape, 8, 8));
        assertFalse(PolygonRegion.containsBlock(shape, 11, 2));
        assertFalse(PolygonRegion.containsBlock(shape, -1, 5));
    }

    @Test
    void outlineFollowsTheOuterBlockEdges() {
        List<double[]> outline = new CuboidRegion(null, 0, 60, 0, 9, 65, 9).outline(1);
        assertEquals(40, outline.size());
        assertTrue(outline.stream().allMatch(p -> p[0] == 0 || p[0] == 10 || p[1] == 0 || p[1] == 10));
    }
}
