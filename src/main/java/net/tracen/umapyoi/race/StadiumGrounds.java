package net.tracen.umapyoi.race;

import net.minecraft.util.RandomSource;
import net.tracen.umapyoi.race.track.Facilities;
import net.tracen.umapyoi.race.track.OvalTrack;
import net.tracen.umapyoi.race.track.TrackBuilder;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.TrackPaddock;

/** The stadium's grounds: all worked out from its oval, as built ({@link TrackBuilder}, {@link Facilities}). */
record StadiumGrounds(OvalTrack track) implements RaceGrounds {
    @Override
    public Arrival spectatorArrival(RandomSource random) {
        // At the far end of one of the tunnels under the stand, to walk out to the front.
        TrackGeometry.Point tunnel = TrackBuilder.standTunnel(track, random);
        if (tunnel != null)
            return new Arrival(tunnel, 1);
        return new Arrival(TrackBuilder.standEntrance(track, random.nextInt(9) - 4), TrackBuilder.STAND_ENTRANCE_HEIGHT);
    }

    @Override
    public Arrival runnerWaiting(RandomSource random) {
        return new Arrival(TrackPaddock.onRing(Facilities.of(track), random.nextDouble()), 1);
    }

    @Override
    public boolean onGrounds(double x, double z) {
        return TrackBuilder.onGrounds(track, x, z);
    }

    @Override
    public boolean inPaddock(double x, double z) {
        return TrackPaddock.inRing(Facilities.of(track), x, z);
    }

    @Override
    public boolean onCourse(double x, double z) {
        return track.locate(x, z).offset() < track.outer() + 1;
    }

    @Override
    public TrackGeometry.Point firework(RandomSource random) {
        return track.pointAt(track.homeStraightStart() + random.nextDouble() * track.homeStraight().length(), track.inner() - 5 - random.nextDouble() * 6);
    }

    @Override
    public Paddock paddock() {
        int[] at = TrackPaddock.ringBlock(Facilities.of(track));
        return new Paddock(TrackPaddock.ring(), at[0], at[1], TrackPaddock.seats(), TrackPaddock.groups());
    }

    @Override
    public Arrival passage(double x, double h, double z) {
        Facilities facilities = Facilities.of(track);
        Facilities.Door door = facilities.doorAt(x, h, z);
        if (door == null)
            return null;
        Facilities.Door to = door == Facilities.Door.STAND ? Facilities.Door.DECK : Facilities.Door.STAND;
        return new Arrival(facilities.arrival(to), Facilities.arrivalHeight(to));
    }
}
