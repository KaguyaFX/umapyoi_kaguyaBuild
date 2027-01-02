package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;

/**
 * A racecourse, as races see it: one reference line, and everything else (progress, placing, finishing, where a section
 * is) worked out from it. Courses come in more than one shape; today there is {@link OvalTrack}, the stadium.
 * <p>
 * The reference line is where race distance is measured, as on real courses: one block outside the inner edge of the
 * running surface. A runner hugging the inner rail runs about the race's distance; one running wide runs more. Offsets
 * are measured from this line, positive outward; the surface spans {@link #inner()} to {@link #outer()}. Progress runs
 * from 0 (the finish line, or a race's start once {@link #shifted}) to {@link #lap()}. Units are blocks.
 */
public interface TrackGeometry {
    /** The reference line is this far outside the surface's inner edge. */
    double MEASURE_FROM_INNER = 1;

    /**
     * One part of the course, a straight or a corner. Courses have as many as their shape has: a stadium has turns 1 to
     * 4 and two straights; another course may have three corners or five. Corners are numbered from the finish line,
     * as real courses number theirs; half a circle is two corners.
     *
     * @param start  progress where it begins (0 to lap)
     * @param length its length along the reference line
     * @param corner its number (1, 2, ...), or 0 for a straight
     * @param home   whether it is the home straight, the one the finish line is on
     * @param falseStraight whether it is a false straight: after the last corner, a straight that isn't the home one yet
     *               (Longchamp's)
     */
    record Section(double start, double length, int corner, boolean home, boolean falseStraight) {
        public Section(double start, double length, int corner, boolean home) {
            this(start, length, corner, home, false);
        }

        /** The same section, beginning at this progress. */
        public Section at(double from) {
            return new Section(from, length, corner, home, falseStraight);
        }

        public boolean straight() {
            return corner == 0;
        }

        public String key() {
            if (corner > 0)
                return "umapyoi.race.section.turn_" + corner;
            if (falseStraight)
                return "umapyoi.race.section.false_straight";
            return home ? "umapyoi.race.section.home_straight" : "umapyoi.race.section.back_straight";
        }
    }

    /** Where a spot is: how far along the reference line (0 to lap) and how far off it (positive is outside). */
    record Spot(double progress, double offset) {
    }

    /** A point on the course and the running direction there, as a Minecraft yaw. */
    record Point(double x, double z, float yaw) {
    }

    /** The box a course fits in, in its own coordinates. */
    record Bounds(double minX, double maxX, double minZ, double maxZ) {
        public double centerX() {
            return (minX + maxX) / 2;
        }

        public double centerZ() {
            return (minZ + maxZ) / 2;
        }

        public double halfX() {
            return (maxX - minX) / 2;
        }

        public double halfZ() {
            return (maxZ - minZ) / 2;
        }
    }

    /** Length of the reference line, once round. */
    double lap();

    /** Width of the running surface. */
    double width();

    /** The same course with progress 0 this far further on (a race's start, or its finish). */
    TrackGeometry shifted(double by);

    /**
     * How far back from progress 0 the course goes: without end round a loop; a chute's way only back to the chute's
     * free end ({@link RouteTrack}). Runners walking up to their stalls start no further back.
     */
    default double behindStart() {
        return Double.POSITIVE_INFINITY;
    }

    /** The same course, right- or left-handed. */
    TrackGeometry withMirrored(boolean left);

    /** The surface's inner edge, as an offset from the reference line. */
    default double inner() {
        return -MEASURE_FROM_INNER;
    }

    /** The surface's outer edge, as an offset from the reference line. */
    double outer();

    /** The middle of the surface, as an offset from the reference line. */
    default double middle() {
        return (inner() + outer()) / 2;
    }

    default boolean onSurface(double offset) {
        return offset >= inner() && offset < outer();
    }

    /** How far outside the surface an offset is (0 on it). */
    default double beyondSurface(double offset) {
        return offset < inner() ? inner() - offset : offset >= outer() ? offset - outer() : 0;
    }

    /** All the sections, in running order. */
    List<Section> sections();

    /** The section a progress (0 to lap) falls in. */
    default Section section(double progress) {
        double p = wrap(progress), lap = lap();
        List<Section> all = sections();
        for (Section s : all) {
            double into = (p - s.start()) % lap;
            if ((into < 0 ? into + lap : into) < s.length())
                return s;
        }
        return all.get(all.size() - 1);
    }

    /** The straights, the home straight first and then the others in running order. */
    default List<Section> straights() {
        List<Section> out = new ArrayList<>();
        for (Section s : sections())
            if (s.straight())
                out.add(s.home() ? 0 : out.size(), s);
        return out;
    }

    /** The corners in running order. */
    default List<Section> corners() {
        return sections().stream().filter(s -> !s.straight()).toList();
    }

    /** The home straight, the one the finish line is on. */
    default Section homeStraight() {
        for (Section s : sections())
            if (s.home())
                return s;
        throw new IllegalStateException("a course without a home straight");
    }

    /** Progress where the home straight begins (the end of the last curve). */
    default double homeStraightStart() {
        return homeStraight().start();
    }

    /** The box everything up to {@code beyond} blocks outside the surface fits in (found by walking the outer edge). */
    default Bounds bounds(double beyond) {
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        double lap = lap();
        for (int k = 0; k < 1440; k++)
            for (double offset : new double[] { inner() - beyond, outer() + beyond }) {
                Point p = pointAt(lap * k / 1440, offset);
                minX = Math.min(minX, p.x());
                maxX = Math.max(maxX, p.x());
                minZ = Math.min(minZ, p.z());
                maxZ = Math.max(maxZ, p.z());
            }
        return new Bounds(minX, maxX, minZ, maxZ);
    }

    /** How much progress a block run at this offset makes: 1 on a straight, less on the outside of a curve. */
    double along(double progress, double offset);

    Spot locate(double x, double z);

    /**
     * As {@link #locate}, for a runner last at this progress: where two parts of the course lie on each other (a
     * chute's way going round its loop again over the chute), the one that carries on from there.
     */
    default Spot locate(double x, double z, double near) {
        return locate(x, z);
    }

    Point pointAt(double progress, double offset);

    default double wrap(double progress) {
        double lap = lap();
        double p = progress % lap;
        return p < 0 ? p + lap : p;
    }

    /**
     * How far it is from one progress to another the short way round (below zero: backwards), as a runner's move from
     * one spot to the next, or how far apart two runners are. A route that goes round its loop more than once reads a
     * spot on the loop as on its first time round, so it also takes a whole loop off ({@link RouteTrack}).
     */
    default double step(double from, double to) {
        double lap = lap(), d = to - from;
        if (d > lap / 2)
            d -= lap;
        else if (d < -lap / 2)
            d += lap;
        return d;
    }

    /** A stadium whose reference line is {@code lapMeters} round; the curves take what the straights leave. */
    static OvalTrack fromMeters(double lapMeters, double straightMeters, double widthBlocks, double finishMeters,
            double metersPerBlock) {
        return OvalTrack.fromMeters(lapMeters, straightMeters, widthBlocks, finishMeters, metersPerBlock);
    }
}
