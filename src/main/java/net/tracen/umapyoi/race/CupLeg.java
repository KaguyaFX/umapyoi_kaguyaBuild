package net.tracen.umapyoi.race;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.utils.RaceRanking;
import net.tracen.umapyoi.utils.Surface;

/** One race as drawn, independent of later changes to the race and racecourse registries. */
record CupLeg(ResourceLocation race, RaceRanking ranking, ResourceLocation field, boolean leftHanded, Surface surface,
        int meters, int loop, int runners, int level, RaceWeather weather, RaceTwists twists,
        List<ResourceLocation> skills, Set<Integer> corrected, List<CupCondition> conditions, double factor) {
    static final Codec<CupLeg> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("race").forGetter(CupLeg::race),
            RaceRanking.CODEC.fieldOf("ranking").forGetter(CupLeg::ranking),
            ResourceLocation.CODEC.fieldOf("field").forGetter(CupLeg::field),
            Codec.BOOL.fieldOf("left_handed").forGetter(CupLeg::leftHanded),
            Surface.CODEC.fieldOf("surface").forGetter(CupLeg::surface),
            Codec.INT.fieldOf("meters").forGetter(CupLeg::meters),
            Codec.INT.fieldOf("loop").forGetter(CupLeg::loop),
            Codec.INT.fieldOf("runners").forGetter(CupLeg::runners),
            Codec.INT.fieldOf("level").forGetter(CupLeg::level),
            Codec.STRING.xmap(RaceWeather::valueOf, RaceWeather::name).fieldOf("weather").forGetter(CupLeg::weather),
            RaceTwists.CODEC.fieldOf("twists").forGetter(CupLeg::twists),
            ResourceLocation.CODEC.listOf().fieldOf("skills").forGetter(CupLeg::skills),
            Codec.INT.listOf().xmap(Set::copyOf, List::copyOf).fieldOf("corrected").forGetter(CupLeg::corrected),
            CupCondition.CODEC.listOf().fieldOf("conditions").forGetter(CupLeg::conditions),
            Codec.DOUBLE.fieldOf("factor").forGetter(CupLeg::factor)
    ).apply(instance, CupLeg::new));

    /** The parts of the race that rules and drawn conditions can change. */
    static final class Draw {
        Surface surface;
        int loop;
        int runners = 12;
        RaceWeather weather = RaceWeather.SUNNY;
        List<Motivations> moods = List.of();
        boolean rareRivals;
        final Set<ResourceLocation> skills = new LinkedHashSet<>();
        final Set<SkillType> locked = EnumSet.noneOf(SkillType.class);
        boolean lockUnique;
        int aptitudeDrop;
        boolean scatteredGates;
        boolean fog;
        int gateWait;
        boolean copy;
        boolean giftedRivals;

        Draw(CupDraw.Candidate entry) {
            surface = entry.race().surface();
            loop = entry.loop();
            skills.addAll(entry.race().rules().skills());
        }

        void synthetic() {
            surface = Surface.SYNTHETIC;
            loop = 0;
        }

        RaceTwists twists() {
            return new RaceTwists(moods, rareRivals, Set.copyOf(locked), lockUnique, aptitudeDrop, scatteredGates, fog, gateWait, copy, giftedRivals);
        }
    }

    CustomRace custom() {
        return new CustomRace(false, runners, level, 0, weather.ordinal() + 1, field, surface, meters, loop);
    }

    /** The meeting uses the race's id and grade for its cards and roster. */
    Race meetingRace() {
        return new Race.RaceBuilder().setRanking(ranking).setField(field).setSurface(surface).setLength(meters).create(race);
    }
}
