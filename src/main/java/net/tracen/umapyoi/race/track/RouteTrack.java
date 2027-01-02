package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A race's way that starts up a chute (new track system): down the chute from its free end, into its loop where the
 * chute ends, and on round the loop past the finish line. As races see it, it is still a lap: progress 0 is the loop's
 * finish line (or a race's start, once {@link #shifted}), and going back from the start leads up the chute. Past the
 * whole loop it would come round to the chute's free end again, which no race runs far enough to reach.
 * <p>
 * A race may be longer than the way from the chute's free end to the finish line: Sapporo's 2000 m leaves a pocket at
 * the end of the last turn, passes the finish line once and goes once more round. Then the way goes round the loop as
 * many more times as the longest race up the chute needs ({@link #extraLaps}), and the finish line is the last time it
 * is reached. A spot on the loop is read as on the first time round; {@link #step} takes the whole loops off.
 * <p>
 * Along the way ({@code u}, blocks from the chute's free end): the chute up to its length, then the loop from where the
 * chute ends. Where the chute runs over the loop before it ends, the chute is taken. The surface is the narrower of the
 * two, so that no runner goes through the chute's outer rail. On the chute a block run is a block of progress, even
 * where it bends (chutes are short and nearly straight).
 */
public final class RouteTrack implements TrackGeometry {
    /** Blocks off its surface a spot may be and still count as on the chute (rather than on the loop). */
    private static final double CHUTE_REACH = 3;
    /** A spot on the loop this many blocks before where the chute ends is at the chute's end. */
    private static final double JOIN_REACH = 30;
    /** A chute bends (a corner) where it turns more than this, per block, over this many blocks either side. */
    private static final double BEND = 1.0 / 300.0;
    private static final int BEND_WINDOW = 8;
    /** A chute's straight or bend shorter than this many blocks is part of the one before it. */
    private static final int MIN_RUN = 10;
    /** A false straight, where the chute's stretches are told apart by the number of their corner. */
    private static final int FALSE = -1;

    private final String course;
    private final OpenLine chute;
    private final TrackGeometry loop;
    /** Loop progress where the chute ends. */
    private final double join;
    private final double chuteLength;
    /** How many more times than once the way goes round the loop. */
    private final int extraLaps;
    private final double lap;
    /** Where the loop's finish line is along the way. */
    private final double finishAt;
    private final double width;
    /** How far on from the finish line progress 0 is ({@link #shifted}). */
    private final double zero;
    /** The sections with progress 0 at the finish line. */
    private final List<Section> atFinish;
    private final List<Section> sections;

    /** A way round the loop once: no race up the chute longer than from its free end to the finish line. */
    public RouteTrack(String course, OpenLine chute, TrackGeometry loop) {
        this(course, chute, loop, 0);
    }

    /**
     * @param course      its name, as both sides know it
     * @param loop        the loop the chute runs into, progress 0 at its finish line
     * @param longestRace the longest race up the chute, in blocks: the way goes round the loop as many more times as
     *                    it needs to start on the way ({@link CoursePlan#START_MARGIN} or more from the chute's free end)
     */
    public RouteTrack(String course, OpenLine chute, TrackGeometry loop, double longestRace) {
        this.course = course;
        this.chute = chute;
        this.loop = loop;
        this.chuteLength = chute.length();
        Point end = chute.pointAt(chuteLength, 0);
        this.join = loop.locate(end.x(), end.z()).progress();
        double once = chuteLength + loop.wrap(-join);
        this.extraLaps = extraLaps(chute, loop, longestRace);
        this.lap = chuteLength + (1 + extraLaps) * loop.lap();
        this.finishAt = once + extraLaps * loop.lap();
        this.width = Math.min(chute.width(), loop.width());
        this.zero = 0;
        this.atFinish = sectionsAtFinish();
        this.sections = atFinish;
    }

    private RouteTrack(RouteTrack base, double zero) {
        this.course = base.course;
        this.chute = base.chute;
        this.loop = base.loop;
        this.join = base.join;
        this.chuteLength = base.chuteLength;
        this.extraLaps = base.extraLaps;
        this.lap = base.lap;
        this.finishAt = base.finishAt;
        this.width = base.width;
        this.zero = zero;
        this.atFinish = base.atFinish;
        List<Section> moved = new ArrayList<>();
        for (Section s : atFinish)
            moved.add(s.at(wrap(s.start() - zero)));
        moved.sort(Comparator.comparingDouble(Section::start));
        this.sections = List.copyOf(moved);
    }

    /**
     * The loop's sections along the way, with the chute's before the one it runs into. The chute's own bends are its
     * corners (numbered as the loop's turn beside them; a chute that only crosses the loop's lanes on a turn runs
     * straight), the rest of it is straight; its last stretch and the loop's section it runs into are one if they are
     * the same kind (the chute and the straight it joins are run as one). Going round more than once, the loop's
     * sections come again each time, the one the chute runs into whole. A chute may also say itself where it bends and
     * where it is a false straight ({@link OpenLine#marks}).
     */
    private List<Section> sectionsAtFinish() {
        Section atJoin = loop.section(join);
        double into = loop.wrap(join - atJoin.start());
        double after = Math.max(0, atJoin.length() - into);
        List<Section> out = new ArrayList<>();
        for (int round = 0; round <= extraLaps; round++)
            for (Section s : loop.sections())
                if (s != atJoin)
                    out.add(s.at(progressAt(chuteLength + round * loop.lap() + loop.wrap(s.start() - join))));
        for (int round = 1; round <= extraLaps; round++)
            out.add(atJoin.at(progressAt(chuteLength + round * loop.lap() - into)));
        // The chute a block at a time: 0 where it runs straight, FALSE on a false straight, else the loop's turn it bends beside.
        int blocks = Math.max(1, (int) Math.ceil(chuteLength));
        int[] kind = new int[blocks];
        for (int u = 0; u < blocks; u++) {
            double a = Math.max(0, u - BEND_WINDOW), b = Math.min(chuteLength, u + 1 + BEND_WINDOW);
            double turn = Math.abs(Math.toRadians(wrapDegrees(chute.pointAt(b, 0).yaw() - chute.pointAt(a, 0).yaw())));
            kind[u] = chute.marks() != null ? marked(u + 0.5) : b > a && turn / (b - a) > BEND ? turnBeside(chute.pointAt(u + 0.5, 0)) : 0;
        }
        int joined = atJoin.falseStraight() ? FALSE : atJoin.corner();
        // Stretches too short to be one take the kind before them.
        List<int[]> runs = new ArrayList<>(); // {from, to, kind}
        for (int u = 0; u < blocks; u++) {
            if (!runs.isEmpty() && runs.getLast()[2] == kind[u])
                runs.getLast()[1] = u + 1;
            else
                runs.add(new int[] { u, u + 1, kind[u] });
        }
        for (int r = 1; r < runs.size(); r++)
            if (runs.get(r)[1] - runs.get(r)[0] < MIN_RUN && (r + 1 < runs.size() || runs.get(r)[2] != joined)) {
                runs.get(r - 1)[1] = runs.get(r)[1];
                runs.remove(r--);
                if (r + 1 < runs.size() && runs.get(r)[2] == runs.get(r + 1)[2]) {
                    runs.get(r)[1] = runs.get(r + 1)[1];
                    runs.remove(r + 1);
                }
            }
        for (int r = 0; r < runs.size(); r++) {
            double from = runs.get(r)[0], to = r + 1 < runs.size() ? runs.get(r)[1] : chuteLength;
            int here = runs.get(r)[2];
            boolean last = r + 1 == runs.size();
            if (last && here == joined)
                out.add(new Section(progressAt(from), to - from + after, atJoin.corner(), atJoin.home(), atJoin.falseStraight()));
            else {
                out.add(new Section(progressAt(from), to - from, Math.max(0, here), false, here == FALSE));
                if (last && after > 0)
                    out.add(new Section(progressAt(chuteLength), after, atJoin.corner(), atJoin.home(), atJoin.falseStraight()));
            }
        }
        if (into > 0) // the rest of it before the join: at the very end of the way, never run
            out.add(new Section(progressAt(lap - into), into, atJoin.corner(), atJoin.home(), atJoin.falseStraight()));
        out.sort(Comparator.comparingDouble(Section::start));
        return List.copyOf(out);
    }

    /** What the chute says it is this far down it, as {@link #sectionsAtFinish} counts it. */
    private int marked(double u) {
        int here = 0;
        for (PathTrack.Mark mark : chute.marks())
            if (mark.from() <= u)
                here = switch (mark.kind()) {
                    case STRAIGHT -> 0;
                    case FALSE_STRAIGHT -> FALSE;
                    case TURN -> turnBeside(chute.pointAt(mark.from(), 0));
                };
        return here;
    }

    /** The loop's turn beside a point of the chute: the one it is on, or else the last one before it. */
    private int turnBeside(Point p) {
        double at = loop.locate(p.x(), p.z()).progress();
        Section here = loop.section(at);
        if (here.corner() > 0)
            return here.corner();
        int best = 0;
        double behind = Double.MAX_VALUE;
        for (Section s : loop.sections())
            if (s.corner() > 0 && loop.wrap(at - s.start()) < behind) {
                behind = loop.wrap(at - s.start());
                best = s.corner();
            }
        return best;
    }

    private static double wrapDegrees(double degrees) {
        double d = degrees % 360;
        return d >= 180 ? d - 360 : d < -180 ? d + 360 : d;
    }

    /** Progress (with progress 0 at the finish line) at this far along the way. */
    private double progressAt(double u) {
        return wrap(u - finishAt);
    }

    /** Blocks from the chute's free end, including any extra laps. */
    public double wayAt(double progress) {
        double u = (finishAt + zero + progress) % lap;
        return u < 0 ? u + lap : u;
    }

    /** Loop progress for a distance along the way past the chute. */
    public double loopAt(double u) {
        return loop.wrap(join + u - chuteLength);
    }

    /** Its name: the venue's id, '#', the chute's. */
    public String course() {
        return course;
    }

    /** How far on from the finish line progress 0 is ({@link #shifted}). */
    public double zero() {
        return zero;
    }

    /** Blocks from the chute's free end to the finish line (the last time round): no race may be longer. */
    public double longest() {
        return finishAt;
    }

    /** Back to the chute's free end. */
    @Override
    public double behindStart() {
        return wayAt(0);
    }

    public OpenLine chute() {
        return chute;
    }

    public TrackGeometry loop() {
        return loop;
    }

    @Override
    public double lap() {
        return lap;
    }

    @Override
    public double width() {
        return width;
    }

    @Override
    public double outer() {
        return width - MEASURE_FROM_INNER;
    }

    @Override
    public RouteTrack shifted(double by) {
        double next = wrap(zero + by);
        return next == zero ? this : new RouteTrack(this, next);
    }

    /** Routes are drawn the way they run: never mirrored. */
    @Override
    public RouteTrack withMirrored(boolean left) {
        if (left)
            throw new UnsupportedOperationException("a route can't be run the other way round");
        return this;
    }

    @Override
    public List<Section> sections() {
        return sections;
    }

    @Override
    public double along(double progress, double offset) {
        double u = wayAt(progress);
        return u < chuteLength ? chute.along(u, offset) : loop.along(loopAt(u), offset);
    }

    @Override
    public Spot locate(double x, double z) {
        if (chute.near(x, z)) {
            OpenLine.Spot spot = chute.locate(x, z);
            if (!spot.beyondEnds() && spot.offset() > inner() - CHUTE_REACH && spot.offset() < chute.width() + CHUTE_REACH)
                return new Spot(wrap(spot.along() - finishAt - zero), spot.offset());
        }
        return onLoop(x, z);
    }

    /**
     * Going round the loop again, the loop's turn may lie over the chute (the turn is far wider than the real one): a
     * spot there is on the chute for a runner coming down it and on the loop for one coming round it. Once well past
     * where the chute comes in she is on the loop until she is past there again: the two run at a slight angle, so
     * reading now one and now the other would make her jump across lanes. And until she is there the first time she is on
     * the chute, however far she cuts in: its inside is open where the loop's own way comes in beside it, and read as on
     * the loop she would be a whole time round further on.
     */
    @Override
    public Spot locate(double x, double z, double near) {
        if (extraLaps == 0)
            return locate(x, z);
        if (wayAt(near) <= chuteLength + JOIN_REACH) {
            OpenLine.Spot spot = chute.locate(x, z);
            return !spot.beyondEnds() && spot.offset() < 0 && spot.offset() > -loop.width() ? new Spot(wrap(spot.along() - finishAt - zero), spot.offset())
                    : locate(x, z);
        }
        Spot spot = loop.locate(x, z);
        return new Spot(wrap(chuteLength + loop.wrap(spot.progress() - join) - finishAt - zero), spot.offset());
    }

    /** Where a spot is as on the loop (the first time round), whether or not it is on the chute too. */
    private Spot onLoop(double x, double z) {
        Spot spot = loop.locate(x, z);
        // Just before the join the chute runs on the loop's line: a spot there (past the chute's last point where the
        // two meet at a slight angle) is at the chute's end, not at the far end of the way.
        double before = loop.wrap(join - spot.progress());
        double u = before > 0 && before < Math.min(JOIN_REACH, chuteLength) ? chuteLength - before
                : chuteLength + loop.wrap(spot.progress() - join);
        return new Spot(wrap(u - finishAt - zero), spot.offset());
    }

    /**
     * How many more times than once round its loop a race this many blocks long goes when it starts up this chute (so
     * that it starts {@link CoursePlan#START_MARGIN} or more from the chute's free end).
     */
    public static int extraLaps(OpenLine chute, TrackGeometry loop, double race) {
        double once = chute.length() + loop.wrap(-CoursePlan.joinOf(loop, chute));
        return Math.max(0, (int) Math.ceil((race + CoursePlan.START_MARGIN - once) / loop.lap()));
    }

    /** How many more times than once the way goes round the loop. */
    public int extraLaps() {
        return extraLaps;
    }

    /** As for any course; besides, two spots on the loop (or where the chute meets it) may be whole loops apart. */
    @Override
    public double step(double from, double to) {
        double a = wayAt(from), b = wayAt(to);
        if (extraLaps == 0 || Math.min(a, b) <= chuteLength - JOIN_REACH)
            return TrackGeometry.super.step(from, to);
        double round = loop.lap();
        return b - a - round * Math.round((b - a) / round);
    }

    @Override
    public Point pointAt(double progress, double offset) {
        double u = wayAt(progress);
        if (u < chuteLength)
            return chute.pointAt(u, offset);
        return loop.pointAt(loopAt(u), offset);
    }

    @Override
    public String toString() {
        return "RouteTrack[" + course + ", chute " + Math.round(chuteLength) + " into the loop at " + Math.round(join) + ", extra laps " + extraLaps + ", lap " + lap
                + ", zero " + zero + "]";
    }
}
