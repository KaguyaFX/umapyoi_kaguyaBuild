package net.tracen.umapyoi.race;

import java.util.List;

import net.minecraft.util.RandomSource;
import net.tracen.umapyoi.race.track.CoursePlan;
import net.tracen.umapyoi.race.track.Facilities;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.TrackPaddock;

/**
 * A venue's grounds (new track system): its facilities stand where its drawing has them ({@link Facilities}), and the
 * rest is worked out as on the stadium where it can be.
 * <ul>
 * <li>Spectators come in at the far end of one of the stand's tunnels; runners wait on the paddock's ring.</li>
 * <li>The grounds are the venue's own area (its loops and this far round them, its chutes) and its facilities.</li>
 * <li>The course, kept clear of spectators during a race: inside the main loop's outer rail (the infield too, as on the
 * stadium), and the chute this race starts on, if it does.</li>
 * <li>Fireworks go up in the innermost loop's infield beside its home straight.</li>
 * </ul>
 *
 * @param top the line laid out now (a loop or a chute: {@link RacecourseData#top()})
 */
record VenueGrounds(CourseLibrary.Venue venue, Facilities facilities, String top) implements RaceGrounds {
    /** People may be this far round the venue's loops. */
    private static final double GROUNDS = 16;

    @Override
    public Arrival spectatorArrival(RandomSource random) {
        List<Integer> tunnels = Facilities.tunnels(facilities.standLength());
        if (!tunnels.isEmpty())
            return new Arrival(facilities.standTunnel(tunnels.get(random.nextInt(tunnels.size()))), 1);
        return new Arrival(facilities.standEntrance(0), 1);
    }

    @Override
    public Arrival runnerWaiting(RandomSource random) {
        return new Arrival(TrackPaddock.onRing(facilities, random.nextDouble()), 1);
    }

    @Override
    public boolean onGrounds(double x, double z) {
        if (facilities.partAt(x, z) != Facilities.Part.NONE)
            return true;
        double[] area = venue.area(GROUNDS);
        return x >= area[0] && x <= area[1] && z >= area[2] && z <= area[3];
    }

    @Override
    public boolean inPaddock(double x, double z) {
        return TrackPaddock.inRing(facilities, x, z);
    }

    @Override
    public boolean onCourse(double x, double z) {
        TrackGeometry main = venue.main().loop();
        if (main.locate(x, z).offset() < main.outer() + 1)
            return true;
        CourseLibrary.Line line = venue.line(top);
        return line != null && line.chute() != null
                && CoursePlan.chute(line.chute(), (int) Math.floor(x), (int) Math.floor(z)) != CoursePlan.Kind.GROUND;
    }

    @Override
    public TrackGeometry.Point firework(RandomSource random) {
        TrackGeometry inner = venue.loops().getLast().loop();
        return inner.pointAt(inner.homeStraightStart() + random.nextDouble() * inner.homeStraight().length(), inner.inner() - 5 - random.nextDouble() * 6);
    }

    @Override
    public Paddock paddock() {
        int[] at = TrackPaddock.ringBlock(facilities);
        return new Paddock(TrackPaddock.ring(), at[0], at[1], TrackPaddock.seats(), TrackPaddock.groups());
    }

    @Override
    public Arrival passage(double x, double h, double z) {
        Facilities.Door door = facilities.doorAt(x, h, z);
        if (door == null)
            return null;
        Facilities.Door to = door == Facilities.Door.STAND ? Facilities.Door.DECK : Facilities.Door.STAND;
        return new Arrival(facilities.arrival(to), Facilities.arrivalHeight(to));
    }
}
