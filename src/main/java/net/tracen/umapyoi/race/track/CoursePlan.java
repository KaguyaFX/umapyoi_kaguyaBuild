package net.tracen.umapyoi.race.track;

import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

/**
 * What goes in each block column of a course, worked out without Minecraft: the game places blocks from it
 * ({@link TrackBuilder}) and the course preview outside the game draws it, so the two always agree.
 * <p>
 * So far it covers the bare track (running surface, finish line, rails, the hedge behind the outer rail). The stand,
 * paddock, hills, pond, trees and screens still come from the stadium's own builder.
 */
public final class CoursePlan {
    /** What a column is, seen from above. */
    public enum Kind {
        GROUND, SURFACE_A, SURFACE_B, FINISH, RAIL, HEDGE;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** How long each stripe of the running surface is, in blocks of progress. */
    public static final double STRIPE = 4;
    /** How far before a start straight's ends a race may start, in blocks. */
    public static final double START_MARGIN = 3;
    /** A rail this near a loop's surface (blocks), and turned less than this from its way (a sine), doubles its rail. */
    private static final double DOUBLED = 5, ALONG = 0.35;

    private CoursePlan() {
    }

    /**
     * One running line of a field: a loop or a chute, and whether it is dirt. For a chute, how many more times than
     * once its races go round the loop ({@link RouteTrack#extraLaps}): then they run all of it, none is closed off.
     */
    public record Line(String id, boolean dirt, @Nullable TrackGeometry loop, @Nullable OpenLine chute, int extraLaps) {
        public Line(String id, boolean dirt, @Nullable TrackGeometry loop, @Nullable OpenLine chute) {
            this(id, dirt, loop, chute, 0);
        }
    }

    /**
     * A column of a field: what it is, which line it belongs to ({@code -1}: none), and whether another line's running
     * surface wanted it too (a crossing, or where a chute meets its loop).
     */
    public record Cell(Kind kind, int line, boolean shared) {
    }

    /**
     * The area lines cover, loops up to {@code beyond} blocks outside them, chutes with their rails and a little more:
     * min X, max X (exclusive), min Z, max Z (exclusive).
     */
    static int[] bounds(List<Line> lines, double beyond) {
        int[] box = { Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE };
        for (Line line : lines) {
            TrackGeometry.Bounds b = line.loop() != null ? line.loop().bounds(beyond) : line.chute().bounds();
            box[0] = Math.min(box[0], (int) Math.floor(b.minX()));
            box[1] = Math.max(box[1], (int) Math.ceil(b.maxX()));
            box[2] = Math.min(box[2], (int) Math.floor(b.minZ()));
            box[3] = Math.max(box[3], (int) Math.ceil(b.maxZ()));
        }
        return box;
    }

    /**
     * A column of a whole field (several loops and chutes). Running surfaces win over rails, so a chute opens the
     * rails of the loop it runs into, and a chute crossing a loop opens its rails there; a loop's surface wins over a
     * chute's (the loop stays whole where a chute crosses it); among equals the line listed first wins.
     */
    public static Cell field(List<Line> lines, int i, int k) {
        Kind best = Kind.GROUND;
        int owner = -1, rank = 0, surfaces = 0;
        for (int n = 0; n < lines.size(); n++) {
            Line line = lines.get(n);
            Kind kind = line.loop() != null ? bare(line.loop(), i, k) : chute(line.chute(), i, k);
            boolean surface = kind == Kind.SURFACE_A || kind == Kind.SURFACE_B || kind == Kind.FINISH;
            if (surface)
                surfaces++;
            int r = switch (kind) {
                case SURFACE_A, SURFACE_B, FINISH -> line.loop() != null ? 5 : 4;
                case RAIL -> 2;
                case HEDGE -> 1;
                default -> 0;
            };
            if (r > rank) {
                rank = r;
                best = kind;
                owner = n;
            }
        }
        return new Cell(best, owner, surfaces > 1);
    }

    /**
     * A column of a venue whose lines take turns (the new track system's "usual look, and each race laid out in full"):
     * groups of lines in order of priority, and the first group that has a running surface or a rail in this column
     * decides it; a hedge only where none of them has either. Within a group (a chute and the loop it runs into) running
     * surfaces win over rails, as in {@link #field}, so the chute opens its loop's rail where it comes in.
     * <p>
     * In the venue's usual order (each loop a group, the outer loop first) each loop keeps its look and an inner loop
     * stops at the outer one's inner rail; with a race's way put first, its whole running width and its rails win, over
     * the other loops' lanes and rails too (the dirt widening over the turf's inner lanes for a dirt race). Where a
     * chute runs over another loop's surface (or across its rail), that loop's surface stays as it is: a race may start
     * on the turf and run onto the dirt.
     * <p>
     * A chute that always lies on the ground is a group of its own at the very end: it stops at every rail above it.
     * <p>
     * One exception to surfaces winning within a group: a chute's rail on its loop's surface stays where that is the
     * stretch of the loop a race from the chute doesn't run ({@link #closedOff}), so the way is closed off from it.
     *
     * @return the column, its line counted through all the groups in order
     */
    public static Cell layered(List<List<Line>> groups, int i, int k) {
        int hedge = -1, base = 0;
        for (int g = 0; g < groups.size(); g++) {
            List<Line> group = groups.get(g);
            Cell cell = field(group, i, k);
            Cell closed = closedOff(group, cell, i, k);
            if (closed != null)
                return new Cell(closed.kind(), base + closed.line(), closed.shared());
            if (cell.kind() == Kind.HEDGE) {
                if (hedge < 0)
                    hedge = base + cell.line();
            } else if (cell.kind() != Kind.GROUND && !(cell.kind() == Kind.RAIL && g > 0 && doubled(groups, g, i, k))) {
                if (cell.line() >= 0 && group.get(cell.line()).chute() != null && isSurface(cell.kind())) {
                    Cell under = surfaceBelow(groups, g + 1, base + group.size(), i, k);
                    if (under != null)
                        return under;
                }
                return new Cell(cell.kind(), base + cell.line(), cell.shared());
            }
            base += group.size();
        }
        return hedge >= 0 ? new Cell(Kind.HEDGE, hedge, false) : new Cell(Kind.GROUND, -1, false);
    }

    /**
     * Whether a chute's rail, the chute only lying there under the lines of earlier groups, would stand beside the rail
     * of one of their loops and along it, with a strip of ground between the two: that one is enough.
     */
    private static boolean doubled(List<List<Line>> groups, int group, int i, int k) {
        Line own = groups.get(group).getFirst();
        if (groups.get(group).size() > 1 || own.chute() == null)
            return false;
        double x = i + 0.5, z = k + 0.5;
        OpenLine.Spot at = own.chute().locate(x, z);
        TrackGeometry.Point out = own.chute().pointAt(at.along(), at.offset() + (at.offset() < 0 ? -1 : 1));
        for (int g = 0; g < group; g++)
            for (Line line : groups.get(g)) {
                if (line.loop() == null)
                    continue;
                TrackGeometry.Spot spot = line.loop().locate(x, z);
                double beyond = line.loop().beyondSurface(spot.offset());
                if (beyond < DOUBLED && line.loop().beyondSurface(line.loop().locate(out.x(), out.z()).offset()) < beyond
                        && Math.abs(Math.sin(Math.toRadians(line.loop().pointAt(spot.progress(), 0).yaw() - out.yaw()))) < ALONG)
                    return true;
            }
        return false;
    }

    /**
     * A chute's rail where it lies on its loop's running surface on the stretch of the loop that a race from the chute
     * doesn't run (from the finish line on to where the chute comes in), or null. Without it a runner could leave the
     * chute there and cut across that stretch to further round (where the chute runs beside a turn of its loop).
     * Past where the chute comes in the loop's surface wins as before, so the way into the loop stays open. A race that
     * goes round the loop once more runs all of it: nothing is closed off.
     */
    @Nullable
    private static Cell closedOff(List<Line> group, Cell cell, int i, int k) {
        if (cell.line() < 0 || !isSurface(cell.kind()))
            return null;
        TrackGeometry loop = group.get(cell.line()).loop();
        if (loop == null)
            return null;
        for (int n = 0; n < group.size(); n++) {
            OpenLine chute = group.get(n).chute();
            if (chute == null || group.get(n).extraLaps() > 0 || chute(chute, i, k) != Kind.RAIL)
                continue;
            double at = loop.wrap(loop.locate(i + 0.5, k + 0.5).progress());
            if (at > 0 && at < joinOf(loop, chute))
                return new Cell(Kind.RAIL, n, true);
        }
        return null;
    }

    /** Where on its loop (progress) a chute comes in: its end. */
    public static double joinOf(TrackGeometry loop, OpenLine chute) {
        TrackGeometry.Point end = chute.pointAt(chute.length(), 0);
        return loop.wrap(loop.locate(end.x(), end.z()).progress());
    }

    private static boolean isSurface(Kind kind) {
        return kind == Kind.SURFACE_A || kind == Kind.SURFACE_B || kind == Kind.FINISH;
    }

    /** A later group's loop surface in this column (its rail counts as its surface), or null. */
    @Nullable
    private static Cell surfaceBelow(List<List<Line>> groups, int from, int base, int i, int k) {
        for (int g = from; g < groups.size(); g++) {
            List<Line> group = groups.get(g);
            for (int n = 0; n < group.size(); n++) {
                Line line = group.get(n);
                if (line.loop() == null)
                    continue;
                Kind kind = bare(line.loop(), i, k);
                if (isSurface(kind))
                    return new Cell(kind, base + n, true);
                if (kind == Kind.RAIL)
                    return new Cell(Kind.SURFACE_A, base + n, true);
            }
            base += group.size();
        }
        return null;
    }

    /**
     * A chute's column: its running surface (striped along it), a rail along each side, and one across behind its free
     * end (nobody leaves the way out of the back, onto whatever the end was drawn on); nothing past where it comes in.
     */
    public static Kind chute(OpenLine chute, int i, int k) {
        double x = i + 0.5, z = k + 0.5;
        if (!chute.near(x, z))
            return Kind.GROUND;
        OpenLine.Spot spot = chute.locate(x, z);
        double d = spot.offset();
        if (spot.beyondEnds()) {
            if (spot.along() > 0 || d < -MEASURE_INNER - 1.5 || d >= chute.width() - MEASURE_INNER + 1.5)
                return Kind.GROUND;
            TrackGeometry.Point end = chute.pointAt(0, 0);
            double behind = (x - end.x()) * (x - end.x()) + (z - end.z()) * (z - end.z()) - d * d;
            return behind < 1.5 * 1.5 ? Kind.RAIL : Kind.GROUND;
        }
        if (d >= -MEASURE_INNER && d <= chute.width() - MEASURE_INNER)
            return ((int) (spot.along() / STRIPE)) % 2 == 0 ? Kind.SURFACE_A : Kind.SURFACE_B;
        if (d > -MEASURE_INNER - 1.5 && d < -MEASURE_INNER || d > chute.width() - MEASURE_INNER && d < chute.width() - MEASURE_INNER + 1.5)
            return Kind.RAIL;
        return Kind.GROUND;
    }

    private static final double MEASURE_INNER = TrackGeometry.MEASURE_FROM_INNER;

    /**
     * How far up a chute (blocks from its free end) a race of this many blocks starts, finishing at its loop's finish
     * line (progress 0): it runs down the chute, into the loop where the chute meets it, and on round, once more if
     * it needs to ({@link RouteTrack#extraLaps}). Below zero: the chute is too short for it.
     */
    public static double startOnChute(TrackGeometry loop, OpenLine chute, double distance) {
        double toFinish = loop.wrap(-joinOf(loop, chute)) + RouteTrack.extraLaps(chute, loop, distance) * loop.lap();
        return chute.length() - (distance - toFinish);
    }

    /** The bare track's column at block (i, k) of the course. */
    public static Kind bare(TrackGeometry track, int i, int k) {
        TrackGeometry.Spot spot = track.locate(i + 0.5, k + 0.5);
        double d = spot.offset();
        if (track.onSurface(d))
            return surface(track, spot);
        if (isRail(track, i, k, d))
            return Kind.RAIL;
        if (isHedge(track, i, k, d))
            return Kind.HEDGE;
        return Kind.GROUND;
    }

    /** The running surface at a spot on it: the finish line across the last block of the lap, else a stripe. */
    public static Kind surface(TrackGeometry track, TrackGeometry.Spot spot) {
        if (spot.progress() >= track.lap() - 1)
            return Kind.FINISH;
        return ((int) (spot.progress() / STRIPE)) % 2 == 0 ? Kind.SURFACE_A : Kind.SURFACE_B;
    }

    public static boolean onTrack(TrackGeometry track, int i, int k) {
        return track.onSurface(track.locate(i + 0.5, k + 0.5).offset());
    }

    /** Off the surface with surface among its 8 neighbours: using all 8 keeps the rail 4-connected, no diagonal gaps. */
    public static boolean isRail(TrackGeometry track, int i, int k, double d) {
        // Off the surface and within 2 of it. A column exactly on the surface's outer edge (beyond 0, yet not on it) counts
        // too: else a straight lying exactly on the grid gets no rail at all (Hakodate's back straight did).
        if (track.onSurface(d) || track.beyondSurface(d) >= 2)
            return false;
        for (int di = -1; di <= 1; di++)
            for (int dk = -1; dk <= 1; dk++)
                if ((di != 0 || dk != 0) && onTrack(track, i + di, k + dk))
                    return true;
        return false;
    }

    /** The ring just outside the outer rail, built the same way. */
    public static boolean isHedge(TrackGeometry track, int i, int k, double d) {
        if (d < track.outer() || d >= track.outer() + 4)
            return false;
        for (int di = -1; di <= 1; di++)
            for (int dk = -1; dk <= 1; dk++) {
                if (di == 0 && dk == 0)
                    continue;
                double nd = track.locate(i + di + 0.5, k + dk + 0.5).offset();
                if (nd >= track.outer() && isRail(track, i + di, k + dk, nd))
                    return true;
            }
        return false;
    }

    /**
     * Where a race this many blocks long starts, in blocks on from the goal post: always on a straight (never on a
     * curve), and where it finishes as near the goal post as it can.
     *
     * @param course the course as built: progress 0 at the goal post
     */
    public static double startAt(TrackGeometry course, double distance) {
        double lap = course.lap();
        double ideal = signed(course, -distance);
        double best = 0, off = Double.MAX_VALUE;
        for (TrackGeometry.Section section : course.straights()) {
            double from = signed(course, section.start());
            double[] piece = { from, from + section.length() };
            for (int laps = -1; laps <= 1; laps++) {
                double at = clamp(ideal + laps * lap, piece[0] + START_MARGIN, piece[1] - START_MARGIN);
                double miss = Math.abs(signed(course, at - ideal));
                if (miss < off) {
                    off = miss;
                    best = signed(course, at);
                }
            }
        }
        return best;
    }

    /** Where a race this many blocks long finishes, in blocks on from the goal post (below zero: before it). */
    public static double finishAt(TrackGeometry course, double distance) {
        return signed(course, startAt(course, distance) + distance);
    }

    /** As Minecraft's Mth.clamp: when the range is empty (a straight too short to start on), its lower end. */
    private static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }

    /** Progress on the course as -half a lap to half a lap. */
    public static double signed(TrackGeometry course, double progress) {
        double wrapped = course.wrap(progress);
        return wrapped > course.lap() / 2 ? wrapped - course.lap() : wrapped;
    }
}
