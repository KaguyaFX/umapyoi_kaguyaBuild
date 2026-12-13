package net.tracen.umapyoi.race.track;

import net.minecraft.core.BlockPos;

/**
 * Where everything around the running surface goes, in the same local block coordinates as
 * {@link OvalTrack} (origin = the infield's middle). Offsets are from the course's reference
 * line. The grandstand faces the home straight from the south; the pond sits in the middle of
 * the infield.
 */
record CourseLayout(OvalTrack track, BlockPos origin) {
    /** Where the stand, paddock, deck and screen stand on this stadium. */
    Facilities facilities() {
        return Facilities.of(track);
    }

    /** The stand's front wall, as an offset from the reference line. */
    double standStart() {
        return track.outer() + Facilities.STAND_FROM_EDGE;
    }

    int standMinX() {
        return facilities().standMinX();
    }

    /** Exclusive. */
    int standMaxX() {
        return facilities().standMaxX();
    }

    int standLength() {
        return facilities().standLength();
    }

    /** South of the home straight, within the stand's length: the apron and the stand itself. */
    boolean besideStand(int i, double z) {
        return z > 0 && i >= standMinX() && i < standMaxX();
    }

    /** Below 1 inside the pond (an ellipse in the middle of the infield); infinite when there's no room for one. */
    double pondNorm(double x, double z) {
        double a = track.straight() / 2 * 0.55;
        double b = (track.radius() + track.inner()) * 0.42;
        if (a < 4 || b < 3)
            return Double.POSITIVE_INFINITY;
        return (x / a) * (x / a) + (z / b) * (z / b);
    }

    BlockPos world(int i, int h, int k) {
        return new BlockPos(origin.getX() + i, origin.getY() + h, origin.getZ() + k);
    }
}
