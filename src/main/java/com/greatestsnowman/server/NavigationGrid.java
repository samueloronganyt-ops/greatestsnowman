package com.greatestsnowman.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.ThreadLocalRandom;

/** Static A* navigation grid derived from the same collision boxes used by the server. */
public final class NavigationGrid {
    private static final double CELL = 1.8;
    private final ArenaMap arena;
    private final int columns, rows;
    private final double minX, minZ;
    private final boolean[] blocked;

    public NavigationGrid(ArenaMap arena, CollisionSystem collisions) {
        this.arena = arena;
        columns = Math.max(1, (int) Math.floor(arena.getWorldWidth() / CELL));
        rows = Math.max(1, (int) Math.floor(arena.getWorldDepth() / CELL));
        minX = -arena.getWorldWidth() / 2 + CELL / 2;
        minZ = -arena.getWorldDepth() / 2 + CELL / 2;
        blocked = new boolean[columns * rows];
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++)
            blocked[index(x, z)] = collisions.playerBlocked(arena, worldX(x), worldZ(z), 0.82);
    }

    public List<Point> findPath(double startX, double startZ, double goalX, double goalZ) {
        int start = nearestOpen(cellX(startX), cellZ(startZ));
        int goal = nearestOpen(cellX(goalX), cellZ(goalZ));
        if (start < 0 || goal < 0) return List.of();
        if (start == goal) return List.of(point(goal));
        double[] cost = new double[blocked.length];
        java.util.Arrays.fill(cost, Double.POSITIVE_INFINITY);
        int[] parent = new int[blocked.length];
        java.util.Arrays.fill(parent, -1);
        boolean[] closed = new boolean[blocked.length];
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::score));
        cost[start] = 0;
        open.add(new Node(start, heuristic(start, goal)));
        while (!open.isEmpty()) {
            int current = open.remove().index();
            if (closed[current]) continue;
            if (current == goal) break;
            closed[current] = true;
            int cx = current % columns, cz = current / columns;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                int nx = cx + dx, nz = cz + dz;
                if (!inside(nx, nz)) continue;
                int next = index(nx, nz);
                if (blocked[next] || (dx != 0 && dz != 0
                        && (blocked[index(cx + dx, cz)] || blocked[index(cx, cz + dz)]))) continue;
                double nextCost = cost[current] + (dx == 0 || dz == 0 ? 1 : Math.sqrt(2));
                if (nextCost >= cost[next]) continue;
                cost[next] = nextCost; parent[next] = current;
                open.add(new Node(next, nextCost + heuristic(next, goal)));
            }
        }
        if (parent[goal] < 0) return List.of();
        List<Point> reverse = new ArrayList<>();
        for (int at = goal; at != start; at = parent[at]) reverse.add(point(at));
        Collections.reverse(reverse);
        return smooth(point(start), reverse);
    }

    public boolean hasLineOfSight(double ax, double az, double bx, double bz) {
        for (var wall : arena.getWalls()) {
            double cx = number(wall, "x"), cz = number(wall, "z");
            double hw = number(wall, "width") * 0.5, hd = number(wall, "depth") * 0.5;
            if (segmentHitsBox(ax, az, bx, bz, cx - hw, cz - hd, cx + hw, cz + hd)) return false;
        }
        return true;
    }

    public Point randomOpenPoint() {
        for (int tryCount = 0; tryCount < 40; tryCount++) {
            int index = ThreadLocalRandom.current().nextInt(blocked.length);
            if (!blocked[index]) return point(index);
        }
        return point(nearestOpen(columns / 2, rows / 2));
    }

    private List<Point> smooth(Point start, List<Point> path) {
        if (path.size() < 2) return path;
        List<Point> result = new ArrayList<>();
        Point anchor = start;
        int i = 0;
        while (i < path.size()) {
            int farthest = i;
            for (int candidate = i + 1; candidate < path.size(); candidate++) {
                if (!hasLineOfSight(anchor.x(), anchor.z(), path.get(candidate).x(), path.get(candidate).z())) break;
                farthest = candidate;
            }
            anchor = path.get(farthest);
            result.add(anchor);
            i = farthest + 1;
        }
        return result;
    }

    private int nearestOpen(int x, int z) {
        x = Math.max(0, Math.min(columns - 1, x)); z = Math.max(0, Math.min(rows - 1, z));
        if (!blocked[index(x, z)]) return index(x, z);
        for (int radius = 1; radius < Math.max(columns, rows); radius++) {
            for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
                if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                int nx = x + dx, nz = z + dz;
                if (inside(nx, nz) && !blocked[index(nx, nz)]) return index(nx, nz);
            }
        }
        return -1;
    }

    private double heuristic(int a, int b) {
        int dx = Math.abs(a % columns - b % columns), dz = Math.abs(a / columns - b / columns);
        return Math.max(dx, dz) + (Math.sqrt(2) - 1) * Math.min(dx, dz);
    }
    private Point point(int i) { return new Point(worldX(i % columns), worldZ(i / columns)); }
    private int cellX(double x) { return (int) Math.round((x - minX) / CELL); }
    private int cellZ(double z) { return (int) Math.round((z - minZ) / CELL); }
    private double worldX(int x) { return minX + x * CELL; }
    private double worldZ(int z) { return minZ + z * CELL; }
    private boolean inside(int x, int z) { return x >= 0 && z >= 0 && x < columns && z < rows; }
    private int index(int x, int z) { return z * columns + x; }
    private static double number(java.util.Map<String, Object> row, String key) { return ((Number) row.get(key)).doubleValue(); }
    private static boolean segmentHitsBox(double ax, double az, double bx, double bz,
                                          double minX, double minZ, double maxX, double maxZ) {
        double dx = bx - ax, dz = bz - az, t0 = 0, t1 = 1;
        double[] p = {-dx, dx, -dz, dz};
        double[] q = {ax - minX, maxX - ax, az - minZ, maxZ - az};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1e-9) { if (q[i] < 0) return false; continue; }
            double t = q[i] / p[i];
            if (p[i] < 0) t0 = Math.max(t0, t); else t1 = Math.min(t1, t);
            if (t0 > t1) return false;
        }
        return t1 > 0.02 && t0 < 0.98;
    }

    public record Point(double x, double z) { }
    private record Node(int index, double score) { }
}
