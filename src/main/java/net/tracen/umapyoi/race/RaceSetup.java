package net.tracen.umapyoi.race;

import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;

/**
 * What a race is: how far, on what, which way round, and the weather. The distance category (and
 * with it the distance aptitude) is worked out from the distance.
 *
 * @param leftHanded the course is run the other way round (mirrored)
 * @param corrected  the stats (0 speed, 1 stamina, 2 power, 3 guts, 4 wisdom) this race corrects for every runner
 * @param loop       which loop of its surface it runs on, where the venue has two (decided once, as the meeting is
 *                   set up: {@link CourseLibrary.Venue#choose}); null where there is nothing to choose
 */
public record RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather, Set<Integer> corrected,
        @Nullable RaceLoop loop, List<ResourceLocation> skills, RaceTwists twists) {
    public RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather, Set<Integer> corrected,
            @Nullable RaceLoop loop, List<ResourceLocation> skills) {
        this(distanceMeters, surface, leftHanded, weather, corrected, loop, skills, RaceTwists.NONE);
    }

    /** A race with no skills shared by the field. */
    public RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather, Set<Integer> corrected, @Nullable RaceLoop loop) {
        this(distanceMeters, surface, leftHanded, weather, corrected, loop, List.of());
    }

    public RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather, Set<Integer> corrected) {
        this(distanceMeters, surface, leftHanded, weather, corrected, null);
    }

    public RaceSetup(double distanceMeters, Surface surface, boolean leftHanded, RaceWeather weather) {
        this(distanceMeters, surface, leftHanded, weather, Set.of(), null);
    }

    public RaceSetup withLoop(@Nullable RaceLoop loop) {
        return new RaceSetup(distanceMeters, surface, leftHanded, weather, corrected, loop, skills, twists);
    }

    public static final RaceSetup DEFAULT = new RaceSetup(2000, Surface.TURF, false, RaceWeather.SUNNY);

    public Distance category() {
        return Distance.match((int) Math.round(distanceMeters));
    }

    /** Grades on top of a runner's own surface and distance aptitudes. */
    int aptitudeShift(boolean rival) {
        return twists.aptitudeShift(rival) + RaceSkills.aptitudeShift(this);
    }

    public RaceGround ground() {
        return weather.ground();
    }
}
