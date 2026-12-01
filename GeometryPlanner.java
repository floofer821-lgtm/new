package dev.magicmod.magic.core.physics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reusable arrangement geometry (spec §13). Computes target positions from the NUMBER of objects, the shape,
 * the orientation of the caster and the destination — never adds or removes matter.
 *
 * Two outputs:
 * <ul>
 *   <li>{@link #cells} — block-grid cells for building (line, wall, platform, pillar, ring, cube) — used by ARRANGE/BIND</li>
 *   <li>{@link #formation} — free-floating local offsets for groups that are held or follow (line, cluster, ring, arc)</li>
 * </ul>
 */
public final class GeometryPlanner {
    public static final Set<String> GRID_SHAPES = Set.of("line", "wall", "platform", "pillar", "ring", "cube");

    private GeometryPlanner() {}

    public record Plan(List<int[]> cells, String error) {
        public boolean ok() {
            return error == null;
        }
    }

    /**
     * @param anchor      centre point of the arrangement (world)
     * @param frame       caster frame, used to orient walls and lines across the caster's view
     */
    public static Plan cells(String shape, int n, Vec anchor, CasterFrame frame, CollisionWorld world) {
        return cells(shape, n, anchor, frame, world, c -> false);
    }

    /** @param avoid cells that must not be used even though they are empty (e.g. where the caster stands) */
    public static Plan cells(String shape, int n, Vec anchor, CasterFrame frame, CollisionWorld world,
                             java.util.function.Predicate<int[]> avoid) {
        if (n <= 0) return new Plan(List.of(), "Nothing to arrange.");
        if (!GRID_SHAPES.contains(shape))
            return new Plan(List.of(), "Arranging into a " + shape + " isn't available yet.");
        Vec right = frame.cardinalRight();
        Vec fwd = frame.cardinalForward();
        int[] base = MagicBody.cellOf(anchor);
        List<int[]> rel = switch (shape) {
            case "line" -> row(n, 0, 0);
            case "wall" -> wall(n);
            case "platform" -> platform(n);
            case "pillar" -> pillar(n);
            case "cube" -> cube(n);
            default -> ring(n);
        };
        // rel = (r, u, f) in caster-cardinal axes → world cells; try to lift the plan out of obstacles
        for (int lift = 0; lift <= 3; lift++) {
            List<int[]> out = new ArrayList<>();
            boolean clear = true;
            for (int[] r : rel) {
                int[] c = {
                        base[0] + (int) Math.round(right.x() * r[0] + fwd.x() * r[2]),
                        base[1] + r[1] + lift,
                        base[2] + (int) Math.round(right.z() * r[0] + fwd.z() * r[2])};
                if (world.solid(c[0], c[1], c[2]) || avoid.test(c)) clear = false;
                out.add(c);
            }
            if (clear) return new Plan(dedupe(out), null);
        }
        return new Plan(List.of(), "Target obstructed — there isn't room for a " + shape + " there.");
    }

    /** Centred row along the right axis: offsets −(n−1)/2 … */
    private static List<int[]> row(int n, int up, int f) {
        List<int[]> out = new ArrayList<>();
        int start = -(n - 1) / 2;
        for (int i = 0; i < n; i++) out.add(new int[]{start + i, up, f});
        return out;
    }

    /** A wall uses exactly n stones: 3 → a short row, 6 → 3×2, 12 → 6×2. Partial top row stays centred. */
    static List<int[]> wall(int n) {
        int h = n <= 3 ? 1 : Math.max(2, (int) Math.round(Math.sqrt(n / 2.0)));
        int w = (int) Math.ceil(n / (double) h);
        List<int[]> out = new ArrayList<>();
        int left = n;
        for (int y = 0; left > 0; y++) {
            int k = Math.min(w, left);
            out.addAll(row(k, y, 0));
            left -= k;
        }
        return out;
    }

    static List<int[]> platform(int n) {
        int w = (int) Math.ceil(Math.sqrt(n));
        List<int[]> out = new ArrayList<>();
        int left = n;
        for (int f = 0; left > 0; f++) {
            int k = Math.min(w, left);
            out.addAll(row(k, 0, f));
            left -= k;
        }
        return out;
    }

    static List<int[]> pillar(int n) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new int[]{0, i, 0});
        return out;
    }

    static List<int[]> cube(int n) {
        int k = (int) Math.ceil(Math.cbrt(n));
        List<int[]> out = new ArrayList<>();
        int start = -(k - 1) / 2;
        for (int y = 0; y < k && out.size() < n; y++)
            for (int f = 0; f < k && out.size() < n; f++)
                for (int r = 0; r < k && out.size() < n; r++) out.add(new int[]{start + r, y, f + start});
        return out;
    }

    static List<int[]> ring(int n) {
        for (double radius = Math.max(2, n / (2 * Math.PI) * 1.2); radius < 40; radius += 0.5) {
            LinkedHashSet<String> seen = new LinkedHashSet<>();
            List<int[]> out = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                int r = (int) Math.round(Math.cos(a) * radius), f = (int) Math.round(Math.sin(a) * radius);
                if (seen.add(r + "," + f)) out.add(new int[]{r, 0, f});
            }
            if (out.size() == n) return out;
        }
        return row(n, 0, 0);
    }

    private static List<int[]> dedupe(List<int[]> cells) {
        Set<String> seen = new HashSet<>();
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) if (seen.add(c[0] + "," + c[1] + "," + c[2])) out.add(c);
        return out;
    }

    // ------------------------------------------------------------------ free formations

    /**
     * Local (right, up, forward) offsets for n objects around a point. Spacing keeps objects from overlapping.
     * shape: "line" (across the view), "cluster" (compact grid facing the caster), "ring" (horizontal circle), "arc" (behind).
     */
    public static List<Vec> formation(String shape, int n, double spacing) {
        List<Vec> out = new ArrayList<>();
        if (n <= 0) return out;
        switch (shape) {
            case "ring" -> {
                double r = Math.max(1.8, n * spacing / (2 * Math.PI));
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    out.add(new Vec(Math.cos(a) * r, 0, Math.sin(a) * r));
                }
            }
            case "line" -> {
                for (int i = 0; i < n; i++) out.add(new Vec((i - (n - 1) / 2.0) * spacing, 0, 0));
            }
            case "arc" -> { // gentle curve, used for following behind the caster
                for (int i = 0; i < n; i++) {
                    double x = (i - (n - 1) / 2.0) * spacing;
                    out.add(new Vec(x, 0.15 * Math.abs(x), -0.12 * x * x));
                }
            }
            default -> { // cluster: rows in the right/up plane
                int cols = (int) Math.ceil(Math.sqrt(n));
                int rows = (int) Math.ceil(n / (double) cols);
                for (int i = 0; i < n; i++) {
                    int c = i % cols, r = i / cols;
                    out.add(new Vec((c - (cols - 1) / 2.0) * spacing, (r - (rows - 1) / 2.0) * spacing, 0));
                }
            }
        }
        return out;
    }

    /**
     * Pairs objects with targets so paths cross as little as possible: both lists are ordered along the same axis
     * (across the caster's view, then height), or by angle for rings. Returns target index for each object.
     */
    public static int[] assign(List<Vec> objects, List<Vec> targets, CasterFrame frame, boolean ring) {
        int n = Math.min(objects.size(), targets.size());
        Vec right = frame.cardinalRight();
        Vec centre = centroid(targets);
        Comparator<Integer> byObj, byTgt;
        if (ring) {
            byObj = Comparator.comparingDouble(i -> angle(objects.get(i), centre));
            byTgt = Comparator.comparingDouble(i -> angle(targets.get(i), centre));
        } else {
            byObj = Comparator.<Integer>comparingDouble(i -> objects.get(i).dot(right)).thenComparingDouble(i -> objects.get(i).y());
            byTgt = Comparator.<Integer>comparingDouble(i -> targets.get(i).dot(right)).thenComparingDouble(i -> targets.get(i).y());
        }
        List<Integer> oi = new ArrayList<>(), ti = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) oi.add(i);
        for (int i = 0; i < targets.size(); i++) ti.add(i);
        oi.sort(byObj);
        ti.sort(byTgt);
        int[] result = new int[objects.size()];
        java.util.Arrays.fill(result, -1);
        for (int k = 0; k < n; k++) result[oi.get(k)] = ti.get(k);
        return result;
    }

    private static double angle(Vec p, Vec c) {
        return Math.atan2(p.z() - c.z(), p.x() - c.x());
    }

    public static Vec centroid(List<Vec> ps) {
        double x = 0, y = 0, z = 0;
        for (Vec p : ps) {
            x += p.x();
            y += p.y();
            z += p.z();
        }
        int n = Math.max(1, ps.size());
        return new Vec(x / n, y / n, z / n);
    }
}
