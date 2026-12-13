package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;

/**
 * A racecourse shaped like a running track: two straights joined by two half circles. Everything
 * else (progress, placing, finishing, where to put a pole) is worked out from one reference line.
 * <p>
 * The reference line is where race distance is measured, as on real courses: one block outside
 * the inner edge of the running surface. A runner hugging the inner rail runs about the race's
 * distance; one running wide runs more. Offsets are measured from this line, positive outward;
 * the surface spans {@link #inner()} to {@link #outer()}.
 * <p>
 * Units are blocks. The origin is the middle of the infield and the straights run along X.
 * Runners go clockwise seen from above (north up): east along the north straight, west along the
 * south one. The south straight is the home straight. Progress 0 is the finish line, {@code finish}
 * blocks before the home straight runs into the curve.
 *
 * @param straight length of each straight
 * @param radius   radius of the reference line in the curves
 * @param width    width of the running surface
 * @param finish   how far before the end of the home straight the finish line is (0 to straight)
 * @param mirrored true for a left-handed course: the same course turned left to right, run
 *                 anticlockwise (the home straight is still in front of the stand)
 */
public record OvalTrack(double straight, double radius, double width, double finish, boolean mirrored) implements TrackGeometry {
    /** The curves never get tighter than this, whatever lap length is asked for. */
    private static final double MIN_RADIUS = 15;

    /** The same course with progress 0 this far further on (a race's start, or its finish). */
    @Override
    public OvalTrack shifted(double by) {
        return new OvalTrack(straight, radius, width, wrap(finish - by), mirrored);
    }

    /** The same course, right- or left-handed. */
    @Override
    public OvalTrack withMirrored(boolean left) {
        return mirrored == left ? this : new OvalTrack(straight, radius, width, finish, left);
    }

    /** A right-handed course whose reference line is {@code lapMeters} round; the curves take what the straights leave. */
    public static OvalTrack fromMeters(double lapMeters, double straightMeters, double widthBlocks,
            double finishMeters, double metersPerBlock) {
        double straight = straightMeters / metersPerBlock;
        double radius = Math.max((lapMeters / metersPerBlock - 2 * straight) / (2 * Math.PI), MIN_RADIUS);
        double finish = Math.min(Math.max(finishMeters / metersPerBlock, 0), straight);
        return new OvalTrack(straight, radius, widthBlocks, finish, false);
    }

    @Override
    public double lap() {
        return 2 * straight + 2 * Math.PI * radius;
    }

    private double curve() {
        return Math.PI * radius;
    }

    /** The surface's outer edge, as an offset from the reference line. */
    @Override
    public double outer() {
        return width - MEASURE_FROM_INNER;
    }

    /**
     * The six parts in running order from the end of the home straight: turns 1 and 2 (the first curve, split in half),
     * the back straight, turns 3 and 4, the home straight in front of the stand.
     */
    @Override
    public List<Section> sections() {
        List<Section> list = new ArrayList<>(6);
        for (int i = 0; i < 6; i++)
            list.add(part(i));
        return list;
    }

    /** The section a progress (0 to lap) falls in: worked out directly, as races ask every tick. */
    @Override
    public Section section(double progress) {
        double p = wrap(progress - finish);
        double c = curve();
        if (p < c / 2)
            return part(0);
        if (p < c)
            return part(1);
        if (p < c + straight)
            return part(2);
        if (p < c + straight + c / 2)
            return part(3);
        if (p < 2 * c + straight)
            return part(4);
        return part(5);
    }

    /** Part i of {@link #sections()}. "Raw" progress 0 is where the home straight meets the first curve. */
    private Section part(int i) {
        double c = curve();
        double raw = switch (i) {
            case 0 -> 0;
            case 1 -> c / 2;
            case 2 -> c;
            case 3 -> c + straight;
            case 4 -> c + straight + c / 2;
            default -> 2 * c + straight;
        };
        boolean straightPart = i == 2 || i == 5;
        int corner = straightPart ? 0 : i < 2 ? i + 1 : i;
        return new Section(wrap(raw + finish), straightPart ? straight : c / 2, corner, i == 5);
    }

    /** Half the extent along X and Z of everything up to {@code beyond} blocks outside the surface. */
    public double halfLengthX(double beyond) {
        return straight / 2 + radius + outer() + beyond;
    }

    public double halfLengthZ(double beyond) {
        return radius + outer() + beyond;
    }

    @Override
    public Bounds bounds(double beyond) {
        return new Bounds(-halfLengthX(beyond), halfLengthX(beyond), -halfLengthZ(beyond), halfLengthZ(beyond));
    }

    /** How much progress a block run at this offset makes: 1 on a straight, less on the outside of a curve. */
    @Override
    public double along(double progress, double offset) {
        return section(wrap(progress)).straight() ? 1 : radius / Math.max(1, radius + offset);
    }

    @Override
    public Spot locate(double x, double z) {
        if (mirrored)
            x = -x;
        double half = straight / 2;
        double raw;
        double offset;
        if (x < -half) {
            // West curve, right after the home straight. Angle runs from pi/2 (south) to 3pi/2 (north).
            double dx = x + half;
            double angle = Math.atan2(z, dx);
            if (angle < 0)
                angle += 2 * Math.PI;
            offset = Math.hypot(dx, z) - radius;
            raw = (angle - Math.PI / 2) * radius;
        } else if (x > half) {
            // East curve. Angle runs from -pi/2 (north) to pi/2 (south).
            double dx = x - half;
            offset = Math.hypot(dx, z) - radius;
            raw = curve() + straight + (Math.atan2(z, dx) + Math.PI / 2) * radius;
        } else if (z < 0) {
            offset = -z - radius;
            raw = curve() + (x + half);
        } else {
            offset = z - radius;
            raw = 2 * curve() + straight + (half - x);
        }
        // "raw" starts where the home straight meets the west curve; the finish is a little before that.
        return new Spot(wrap(raw + finish), offset);
    }

    @Override
    public Point pointAt(double progress, double offset) {
        Point point = rightHandedPoint(progress, offset);
        return mirrored ? new Point(-point.x(), point.z(), -point.yaw()) : point;
    }

    private Point rightHandedPoint(double progress, double offset) {
        double p = wrap(progress - finish);
        double half = straight / 2;
        double r = radius + offset;
        double c = curve();
        if (p < c) {
            double angle = Math.PI / 2 + p / radius;
            return onCurve(-half, angle, r);
        }
        if (p < c + straight)
            return new Point(-half + (p - c), -r, yaw(1, 0));
        if (p < 2 * c + straight) {
            double angle = -Math.PI / 2 + (p - c - straight) / radius;
            return onCurve(half, angle, r);
        }
        return new Point(half - (p - 2 * c - straight), r, yaw(-1, 0));
    }

    private static Point onCurve(double centerX, double angle, double r) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        // Clockwise on screen means the angle grows; the running direction is (-sin, cos).
        return new Point(centerX + r * cos, r * sin, yaw(-sin, cos));
    }

    private static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /**
     * The stadium behind a course that is one, for what still needs its straights and curves by number: building the
     * world, and sending the course to clients until it goes by its racecourse id.
     */
    public static OvalTrack of(TrackGeometry track) {
        if (track instanceof OvalTrack oval)
            return oval;
        throw new IllegalStateException("not a stadium-shaped course: " + track);
    }
}
