package net.tracen.umapyoi.race;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.util.RandomSource;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.TrackPaddock;

/**
 * The racecourse's grounds around its running surface, as race meetings use them: where people come in, where runners
 * wait, where anyone may go, the paddock, the passage to the deck, where fireworks go up. All in the course's own
 * coordinates (blocks from its origin).
 * <p>
 * The stadium works them out from its oval ({@link StadiumGrounds}); a venue has the same facilities where its
 * drawing says ({@link VenueGrounds}).
 */
public interface RaceGrounds {
    /** Where someone steps in, facing the course, and how many blocks above the ground they stand. */
    record Arrival(TrackGeometry.Point at, int height) {
    }

    /**
     * The paddock: its walking ring (a small loop) with the ring's middle at {@code ringX, ringZ} (whole blocks),
     * the benches and the places to stand about, as {@link TrackPaddock} has them round the ring's middle.
     */
    record Paddock(TrackGeometry ring, int ringX, int ringZ, List<TrackPaddock.Spot> seats, List<List<TrackPaddock.Spot>> groups) {
    }

    /** The grounds of what is built now; null if nothing is, or it is a venue whose drawing has no facilities yet. */
    @Nullable
    static RaceGrounds of(RacecourseData data) {
        CourseLibrary.Venue venue = data.venue();
        if (venue != null)
            return venue.facilities() == null ? null : new VenueGrounds(venue, venue.facilities(), data.top());
        return data.track() == null ? null : new StadiumGrounds(data.track());
    }

    /** Someone who comes to watch: into the stand. */
    Arrival spectatorArrival(RandomSource random);

    /** A runner until the call to the stalls: in the paddock. */
    Arrival runnerWaiting(RandomSource random);

    /** Whether people may be here at all (else they are sent back). */
    boolean onGrounds(double x, double z);

    /** Whether this is the paddock's ring, where only runners may be. */
    boolean inPaddock(double x, double z);

    /** Whether this is the course: on the running surface or inside it. Those who watch keep off it during a race. */
    boolean onCourse(double x, double z);

    /** Where a firework goes up. */
    TrackGeometry.Point firework(RandomSource random);

    /** The paddock, for the computer runners' parade. */
    Paddock paddock();

    /** If this place (height above the ground) is a passage's door: where one comes out at the other end. */
    @Nullable
    Arrival passage(double x, double h, double z);
}
