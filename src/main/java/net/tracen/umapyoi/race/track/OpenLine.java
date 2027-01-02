package net.tracen.umapyoi.race.track;

import java.util.List;

import javax.annotation.Nullable;

/**
 * A chute (new track system): an open line from its free end to where it runs into a loop, given as its reference
 * line (one block outside the inner rail, as loops). Its running surface spans offsets {@code -1} to
 * {@code width - 1} from that line, on its outer side, as on a loop. Only what the course plan needs so far: where a
 * block is across and along it.
 */
public final class OpenLine {
    /** Where its sections begin, a straight up to the first; null if its bends say ({@link RouteTrack}). */
    @Nullable
    private final List<PathTrack.Mark> marks;
    /** Where a block is: how far along the line (blocks from its free end) and how far out from it (outer side positive). */
    public record Spot(double along, double offset, boolean beyondEnds) {
    }

    private final String id;
    private final double[] xs, zs, at;
    private final double width;
    /** +1 when the outer side is to the right of the running direction (on screen, z down), -1 to the left. */
    private final int side;
    private final double minX, maxX, minZ, maxZ;

    /** @param outerRight the surface lies to the right of the running direction */
    public OpenLine(String id, double[] xs, double[] zs, double width, boolean outerRight) {
        this(id, xs, zs, width, outerRight, null);
    }

    /** With its sections as its file marks them. */
    public OpenLine(String id, double[] xs, double[] zs, double width, boolean outerRight, @Nullable List<PathTrack.Mark> marks) {
        this.marks = marks;
        this.id = id;
        this.xs = xs.clone();
        this.zs = zs.clone();
        this.width = width;
        this.side = outerRight ? 1 : -1;
        this.at = new double[xs.length];
        double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z0 = Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (int i = 0; i < xs.length; i++) {
            if (i > 0)
                at[i] = at[i - 1] + Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
            x0 = Math.min(x0, xs[i]);
            x1 = Math.max(x1, xs[i]);
            z0 = Math.min(z0, zs[i]);
            z1 = Math.max(z1, zs[i]);
        }
        double reach = width + 4;
        this.minX = x0 - reach;
        this.maxX = x1 + reach;
        this.minZ = z0 - reach;
        this.maxZ = z1 + reach;
    }

    public String id() {
        return id;
    }

    @Nullable
    public List<PathTrack.Mark> marks() {
        return marks;
    }

    public double width() {
        return width;
    }

    public double length() {
        return at[at.length - 1];
    }

    /** The box it and everything by it (rails, a few blocks more) fit in. */
    public TrackGeometry.Bounds bounds() {
        return new TrackGeometry.Bounds(minX, maxX, minZ, maxZ);
    }

    /** Whether a block might be on or by it at all (a quick test before {@link #locate}). */
    public boolean near(double x, double z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /** The nearest place on the line, and how far out from it this point is. */
    public Spot locate(double x, double z) {
        double best = Double.MAX_VALUE, bestAlong = 0, bestOffset = 0;
        boolean beyond = false;
        for (int i = 0; i + 1 < xs.length; i++) {
            double dx = xs[i + 1] - xs[i], dz = zs[i + 1] - zs[i];
            double len2 = dx * dx + dz * dz;
            if (len2 == 0)
                continue;
            double raw = ((x - xs[i]) * dx + (z - zs[i]) * dz) / len2;
            double t = Math.max(0, Math.min(1, raw));
            double px = xs[i] + dx * t, pz = zs[i] + dz * t;
            double d2 = (x - px) * (x - px) + (z - pz) * (z - pz);
            if (d2 < best) {
                best = d2;
                bestAlong = at[i] + t * Math.sqrt(len2);
                // right of travel on screen (z down) is (-dz, dx)
                double cross = ((x - xs[i]) * -dz + (z - zs[i]) * dx) / Math.sqrt(len2);
                bestOffset = cross * side;
                beyond = i == 0 && raw < 0 || i + 2 == xs.length && raw > 1;
            }
        }
        return new Spot(bestAlong, bestOffset, beyond);
    }

    /**
     * How far along the line a block run this far out goes, as a loop's {@link PathTrack#along}: less than one on the
     * outside of a bend, more on the inside, one on a straight. The bend is measured over {@link #BEND_SPAN} blocks either
     * side.
     */
    public double along(double along, double offset) {
        double a = Math.max(0, along - BEND_SPAN), b = Math.min(length(), along + BEND_SPAN);
        if (b - a < 1)
            return 1;
        double[] t1 = tangent(a), t2 = tangent(b), here = tangent(along);
        double nx = -here[1] * side, nz = here[0] * side;
        // turning away from the outer side is a bend the outer lanes go round the long way
        double k = -((t2[0] - t1[0]) * nx + (t2[1] - t1[1]) * nz) / (b - a);
        double denom = 1 + k * offset;
        denom = k > 0 ? Math.max(k, denom) : Math.max(0.05, denom);
        return 1 / denom;
    }

    private static final double BEND_SPAN = 4;

    /** The running direction this far along, as a unit vector (x, z). */
    private double[] tangent(double along) {
        int i = 0;
        while (i + 2 < at.length && at[i + 1] < along)
            i++;
        double dx = xs[i + 1] - xs[i], dz = zs[i + 1] - zs[i], len = Math.hypot(dx, dz);
        return len == 0 ? new double[] { 1, 0 } : new double[] { dx / len, dz / len };
    }

    /** The point this far along, this far out (outer side positive). */
    public TrackGeometry.Point pointAt(double along, double offset) {
        along = Math.max(0, Math.min(length(), along));
        int i = 0;
        while (i + 2 < at.length && at[i + 1] < along)
            i++;
        double seg = at[i + 1] - at[i];
        double t = seg == 0 ? 0 : (along - at[i]) / seg;
        double dx = xs[i + 1] - xs[i], dz = zs[i + 1] - zs[i];
        double len = Math.hypot(dx, dz);
        double nx = -dz / len * side, nz = dx / len * side;
        double x = xs[i] + dx * t + nx * offset, z = zs[i] + dz * t + nz * offset;
        return new TrackGeometry.Point(x, z, (float) Math.toDegrees(Math.atan2(-dx, dz)));
    }
}
