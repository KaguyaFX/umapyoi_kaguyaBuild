package net.tracen.umapyoi.race;

import javax.annotation.Nullable;

import net.minecraft.world.level.Level;
import net.tracen.umapyoi.registry.races.Race;

/**
 * Which loop of its surface a race runs on, where a venue has two of one surface (Kyoto's inner and outer turf
 * courses) or three (Longchamp's small, middle and large ones): the outer one is the longest loop of that surface, the
 * inner one the shortest, the middle one between them. A race names its loop, the inner or the outer one, by the
 * race tags {@link Race#INNER_COURSE} and {@link Race#OUTER_COURSE}; one that names none is placed by
 * {@link CourseLibrary.Venue#choose}.
 */
public enum RaceLoop {
    INNER, OUTER, MIDDLE;

    /** The loop a race's data names (its tags), or null if it names none. */
    @Nullable
    public static RaceLoop of(Level level, Race race) {
        return level.registryAccess().registryOrThrow(Race.REGISTRY_KEY).getHolder(race.id())
                .map(holder -> holder.is(Race.INNER_COURSE) ? INNER : holder.is(Race.OUTER_COURSE) ? OUTER : null).orElse(null);
    }

    /** A custom race's choice ({@link CustomRace#loop}): 0 = as the venue decides, 1 = inner, 2 = outer, 3 = middle. */
    @Nullable
    public static RaceLoop of(int code) {
        return code > 0 && code <= values().length ? values()[code - 1] : null;
    }

    /** As {@link CustomRace#loop} stores it. */
    public int code() {
        return ordinal() + 1;
    }

    /** What a race ticket shows of a race's loop: one of them, any (picked at random when the race is held), or a straight course. */
    public enum Shown {
        INNER, OUTER, EITHER, MIDDLE, STRAIGHT;

        static Shown of(RaceLoop loop) {
            return switch (loop) {
                case INNER -> INNER;
                case OUTER -> OUTER;
                case MIDDLE -> MIDDLE;
            };
        }
    }
}
