package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * The paddock behind the grandstand, where the runners spend the time before the race and people look
 * at them: a walking ring (a small course of its own, so runners walk it the way they run the big one)
 * round a lawn with a cherry tree and benches, a rail with a gap towards the stand, a flat apron and
 * three steps of standing room all round, and a way from the stand's middle tunnel, which is open at
 * the back.
 * <p>
 * Places are in the course's own coordinates (origin = the infield's middle), like everything else;
 * the spots where runners sit or stand are relative to the ring's middle. It stands behind the stand's middle
 * ({@link Facilities}). Free of Minecraft, as the course preview outside the game draws it too.
 */
public final class TrackPaddock {
    /** The walking ring, as a course: its straights, the radius of its reference line, its width. */
    private static final OvalTrack RING = new OvalTrack(30, 8, 3, 0, false);
    /** Offsets from the ring's reference line: the rail, the apron, and the three steps up to the outer edge. */
    private static final double RAIL = 2, APRON = 3, STEPS = 5, EDGE = 8;
    /** Blocks between the stand's back and the paddock's outer edge. */
    private static final double WAY = 6;
    /** Half the width of the way and of the gap in the rail. */
    private static final double HALF_GAP = 1.5;

    public enum Part {
        NONE, LAWN, PATH, RAIL, APRON, STEP_1, STEP_2, STEP_3, WAY
    }

    /** Where a runner sits or stands, from the ring's middle, and which way she faces (yaw). */
    public record Spot(double x, double z, float yaw, boolean seat) {
    }

    /** Benches, back to back in pairs, each this long: where their west ends are, from the ring's middle. */
    private static final int BENCH = 4;
    private static final int[] BENCH_WEST = { -12, 8 };
    private static final List<Spot> SEATS = new ArrayList<>();
    /** People standing together: two or three facing each other, or one by the rail looking out. */
    private static final List<List<Spot>> GROUPS = new ArrayList<>();

    static {
        for (int west : BENCH_WEST)
            for (int j = 0; j < BENCH; j++) {
                SEATS.add(new Spot(west + j + 0.5, -0.5, 180, true));
                SEATS.add(new Spot(west + j + 0.5, 0.5, 0, true));
            }
        group(-18.5, -2.0, -17.0, -0.6);
        group(16.6, 1.0, 18.2, 2.4, 18.6, 0.2);
        group(5.0, -4.8, 6.4, -5.6);
        group(-6.2, 4.4, -4.8, 5.4);
        GROUPS.add(List.of(new Spot(-10.0, -5.8, 180, false)));
        GROUPS.add(List.of(new Spot(11.0, 5.8, 0, false)));
        GROUPS.add(List.of(new Spot(0.5, 5.6, 0, false)));
    }

    /** A group facing its middle. */
    private static void group(double... xz) {
        double mx = 0, mz = 0;
        int n = xz.length / 2;
        for (int i = 0; i < n; i++) {
            mx += xz[2 * i] / n;
            mz += xz[2 * i + 1] / n;
        }
        List<Spot> spots = new ArrayList<>();
        for (int i = 0; i < n; i++)
            spots.add(new Spot(xz[2 * i], xz[2 * i + 1], yawTowards(mx - xz[2 * i], mz - xz[2 * i + 1]), false));
        GROUPS.add(List.copyOf(spots));
    }

    private static float yawTowards(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private TrackPaddock() {
    }

    /** The walking ring, centred on {@link #centre}. */
    public static OvalTrack ring() {
        return RING;
    }

    public static List<Spot> seats() {
        return SEATS;
    }

    public static List<List<Spot>> groups() {
        return GROUPS;
    }

    /** The ring's middle, in the course's coordinates (x, z), on a block corner. */
    public static TrackGeometry.Point centre(Facilities facilities) {
        double x = facilities.standMinX() + facilities.standLength() / 2;
        double z = Math.floor(facilities.standBack() + WAY + RING.radius() + EDGE);
        return new TrackGeometry.Point(x, z, 0);
    }

    /** The ring's middle as a block (x, z), the origin runners in the paddock are placed from. */
    public static int[] ringBlock(Facilities facilities) {
        TrackGeometry.Point c = centre(facilities);
        return new int[] { (int) c.x(), (int) c.z() };
    }

    /** The middle of the way from the stand's middle tunnel. */
    private static double wayX(Facilities facilities) {
        return facilities.standMinX() + facilities.standLength() / 2 + 0.5;
    }

    /** How far south the paddock reaches. */
    public static double farEdge(Facilities facilities) {
        return centre(facilities).z() + RING.radius() + EDGE;
    }

    /** The area the paddock takes (not the way to it): min X, max X, min Z, max Z (the maxima exclusive). */
    public static int[] area(Facilities facilities) {
        TrackGeometry.Point c = centre(facilities);
        double halfX = RING.halfLengthX(EDGE), halfZ = RING.halfLengthZ(EDGE);
        return new int[] { (int) Math.floor(c.x() - halfX), (int) Math.ceil(c.x() + halfX), (int) Math.floor(c.z() - halfZ),
                (int) Math.ceil(c.z() + halfZ) };
    }

    /** What's at a column. */
    public static Part part(Facilities facilities, double x, double z) {
        TrackGeometry.Point c = centre(facilities);
        double dx = x - c.x(), dz = z - c.z();
        double o = RING.locate(dx, dz).offset();
        boolean gap = Math.abs(x - wayX(facilities)) <= HALF_GAP && dz < 0;
        if (o < RING.inner())
            return Part.LAWN;
        if (o < RAIL)
            return Part.PATH;
        if (o < APRON)
            return gap ? Part.APRON : Part.RAIL;
        if (o < STEPS)
            return Part.APRON;
        if (o < EDGE)
            return gap ? Part.WAY : o < STEPS + 1 ? Part.STEP_1 : o < STEPS + 2 ? Part.STEP_2 : Part.STEP_3;
        if (gap && z >= facilities.standBack())
            return Part.WAY;
        return Part.NONE;
    }

    /** Whether a place is the walking ring or its lawn: for runners only. */
    public static boolean inRing(Facilities facilities, double x, double z) {
        Part part = part(facilities, x, z);
        return part == Part.LAWN || part == Part.PATH;
    }

    /** A bench's seat at this column, or null if there's none. */
    @Nullable
    static Spot bench(Facilities facilities, double x, double z) {
        TrackGeometry.Point c = centre(facilities);
        double dx = x - c.x(), dz = z - c.z();
        for (Spot seat : SEATS)
            if (Math.abs(seat.x() - dx) < 0.5 && Math.abs(seat.z() - dz) < 0.5)
                return seat;
        return null;
    }

    /** Whether flowers may grow here: not on the benches, the tree, or where people stand. */
    static boolean clear(Facilities facilities, double x, double z) {
        TrackGeometry.Point c = centre(facilities);
        double dx = x - c.x(), dz = z - c.z();
        if (Math.abs(dx) < 2 && Math.abs(dz) < 2)
            return false;
        for (Spot seat : SEATS)
            if (Math.abs(seat.x() - dx) < 1.5 && Math.abs(seat.z() - dz) < 2)
                return false;
        for (List<Spot> group : GROUPS)
            for (Spot spot : group)
                if (Math.hypot(spot.x() - dx, spot.z() - dz) < 1.5)
                    return false;
        return true;
    }

    /** Where the cherry tree in the middle of the lawn grows, in the course's coordinates. */
    static TrackGeometry.Point tree(Facilities facilities) {
        return centre(facilities);
    }

    /** A place on the walking ring, {@code share} of the way round, in the course's coordinates. */
    public static TrackGeometry.Point onRing(Facilities facilities, double share) {
        TrackGeometry.Point c = centre(facilities);
        TrackGeometry.Point at = RING.pointAt(RING.lap() * (share - Math.floor(share)), RING.middle());
        return new TrackGeometry.Point(c.x() + at.x(), c.z() + at.z(), at.yaw());
    }
}
