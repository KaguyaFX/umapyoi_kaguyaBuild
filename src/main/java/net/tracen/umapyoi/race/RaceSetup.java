package net.tracen.umapyoi.race;

import java.util.Set;

import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;

/**
 * What a race is: how far, on what, which way round, and the weather. The distance category (and
 * with it the distance aptitude) is worked out from the distance.
 *
 * @param leftHanded the course is run the other way round (mirrored)
 * @param corrected  the stats (0 speed, 1 stamina, 2 power, 3 guts, 4 wisdom) this race corrects for every runner
 */
public record RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather, Set<Integer> corrected) {
    public RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather) {
        this(distanceMeters, surface, leftHanded, weather, Set.of());
    }

    public static final RaceSetup DEFAULT = new RaceSetup(2000, Surface.TURF, false, RaceWeather.SUNNY);

    public Distance category() {
        return Distance.match((int) Math.round(distanceMeters));
    }

    public RaceGround ground() {
        return weather.ground();
    }
}
