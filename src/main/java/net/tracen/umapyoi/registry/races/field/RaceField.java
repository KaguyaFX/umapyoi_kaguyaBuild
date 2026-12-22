package net.tracen.umapyoi.registry.races.field;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.race.CourseLibrary;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * @param leftHanded    races there are run counter-clockwise
 * @param hostsAdaptive adaptive races (URA Finals) may be held here
 */
public record RaceField(ResourceLocation id, Set<Distance> turfs, Set<Distance> dirts, Set<Distance> synthetics,
                        boolean leftHanded, String country, boolean hostsAdaptive) implements Comparable<RaceField> {
    public static final String DEFAULT_COUNTRY = "jp";
    private static final Codec<Set<Distance>> DISTANCES = Distance.CODEC.listOf().xmap(Set::copyOf, ArrayList::new);
    public static final Codec<RaceField> CODEC = RecordCodecBuilder.create(instance -> instance
            .group(
                    ResourceLocation.CODEC.fieldOf("id").forGetter(RaceField::id),
                    DISTANCES.optionalFieldOf("turfs", Set.of()).forGetter(RaceField::turfs),
                    DISTANCES.optionalFieldOf("dirts", Set.of()).forGetter(RaceField::dirts),
                    DISTANCES.optionalFieldOf("synthetics", Set.of()).forGetter(RaceField::synthetics),
                    Codec.BOOL.optionalFieldOf("left_handed", false).forGetter(RaceField::leftHanded),
                    Codec.STRING.optionalFieldOf("country", DEFAULT_COUNTRY).forGetter(RaceField::country),
                    Codec.BOOL.optionalFieldOf("hosts_adaptive", false).forGetter(RaceField::hostsAdaptive)
            ).apply(instance, RaceField::new));

    public static final ResourceKey<Registry<RaceField>> REGISTRY_KEY = ResourceKey
            .createRegistryKey(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_field"));

    /** The closest distance class, with one point added for another surface, or -1 where adaptive races aren't held. */
    public int compareToAbs(Distance distance, Surface surface) {
        if (!hostsAdaptive)
            return -1;
        CourseLibrary.Venue venue = CourseLibrary.venue(id, UmapyoiConfig.RACE_METERS_PER_BLOCK.get());
        Map<Surface, Set<Distance>> classes = new EnumMap<>(Surface.class);
        if (venue == null) {
            classes.put(Surface.TURF, turfs);
            classes.put(Surface.DIRT, dirts);
            classes.put(Surface.SYNTHETIC, synthetics);
        } else {
            for (CourseLibrary.Start start : venue.starts()) {
                Surface ground = venue.line(start.line()).surface();
                classes.computeIfAbsent(ground, key -> EnumSet.noneOf(Distance.class)).add(Distance.match((int) start.meters()));
            }
        }

        int best = Integer.MAX_VALUE;
        for (var entry : classes.entrySet()) {
            int penalty = entry.getKey() == surface ? 0 : 1;
            for (Distance available : entry.getValue())
                best = Math.min(best, Math.abs(available.compareTo(distance)) + penalty);
        }
        return best == Integer.MAX_VALUE ? -1 : best;
    }

    @Override
    public int compareTo(@Nonnull RaceField o) {
        return this.id().compareTo(o.id());
    }
}
