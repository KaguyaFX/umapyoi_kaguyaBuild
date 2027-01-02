package net.tracen.umapyoi.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSoulUtils;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * What a custom race ticket (EX) holds. Such a race has no rewards, and anyone may run it.
 *
 * @param trial   a time trial: it may have a single runner, and players can always join
 * @param runners how many run, players included
 * @param level   what the computer runners' stats are around (1 to {@link #MAX_LEVEL})
 * @param mood    0 = as usual, otherwise everyone's mood ({@link Motivations}, from 1)
 * @param weather 0 = as usual, otherwise {@link RaceWeather}, from 1
 * @param field   the racecourse: which way round it is run
 * @param loop    where the racecourse has two loops of the surface (Kyoto's turf) or three (Longchamp's): 0 = as the
 *                venue decides ({@link CourseLibrary.Venue#choose}), 1 = inner, 2 = outer, 3 = middle
 *                ({@link RaceLoop#of(int)})
 */
public record CustomRace(boolean trial, int runners, int level, int mood, int weather, ResourceLocation field,
        Surface surface, int meters, int loop) {
    public CustomRace(boolean trial, int runners, int level, int mood, int weather, ResourceLocation field, Surface surface, int meters) {
        this(trial, runners, level, mood, weather, field, surface, meters, 0);
    }

    public static final int MIN_METERS = 1000, MAX_METERS = 4600, METERS_STEP = 100;
    /** Past this, the slider says Hyper; the race is still long. */
    public static final int HYPER_FROM = 3700;
    public static final int MAX_RUNNERS = 18, MAX_LEVEL = UmaSoulUtils.MAX_PROPERTY;
    public static final Surface[] SURFACES = {Surface.TURF, Surface.DIRT, Surface.SYNTHETIC};
    public static final CustomRace DEFAULT = new CustomRace(false, 12, 15, 0, 0,
            RaceWorld.NULLUM, Surface.TURF, 2400);

    public static final Codec<CustomRace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("trial", false).forGetter(CustomRace::trial),
            Codec.INT.fieldOf("runners").forGetter(CustomRace::runners),
            Codec.INT.fieldOf("level").forGetter(CustomRace::level),
            Codec.INT.optionalFieldOf("mood", 0).forGetter(CustomRace::mood),
            Codec.INT.optionalFieldOf("weather", 0).forGetter(CustomRace::weather),
            ResourceLocation.CODEC.fieldOf("field").forGetter(CustomRace::field),
            Surface.CODEC.fieldOf("surface").forGetter(CustomRace::surface),
            Codec.INT.fieldOf("meters").forGetter(CustomRace::meters),
            Codec.INT.optionalFieldOf("loop", 0).forGetter(CustomRace::loop)
    ).apply(instance, CustomRace::new));

    public static final StreamCodec<ByteBuf, CustomRace> STREAM_CODEC = StreamCodec.of(
            (buf, race) -> {
                buf.writeBoolean(race.trial);
                ByteBufCodecs.VAR_INT.encode(buf, race.runners);
                ByteBufCodecs.VAR_INT.encode(buf, race.level);
                ByteBufCodecs.VAR_INT.encode(buf, race.mood);
                ByteBufCodecs.VAR_INT.encode(buf, race.weather);
                ResourceLocation.STREAM_CODEC.encode(buf, race.field);
                ByteBufCodecs.VAR_INT.encode(buf, race.surface.ordinal());
                ByteBufCodecs.VAR_INT.encode(buf, race.meters);
                ByteBufCodecs.VAR_INT.encode(buf, race.loop);
            },
            buf -> new CustomRace(buf.readBoolean(), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ResourceLocation.STREAM_CODEC.decode(buf),
                    Surface.values()[Mth.clamp(ByteBufCodecs.VAR_INT.decode(buf), 0, Surface.values().length - 1)],
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));

    public static int minRunners(boolean trial) {
        return trial ? 1 : 2;
    }

    /** The same, with every value in range: the distance in whole hundreds, or that of an official start of the racecourse. */
    public CustomRace clamped() {
        Surface ground = surface == Surface.ADAPTIVE ? Surface.TURF : surface;
        int m = official(field, ground, null).contains(meters) ? meters : hundreds(meters);
        return new CustomRace(trial, Mth.clamp(runners, minRunners(trial), MAX_RUNNERS), Mth.clamp(level, 1, MAX_LEVEL),
                Mth.clamp(mood, 0, Motivations.values().length), Mth.clamp(weather, 0, RaceWeather.values().length), field, ground,
                m, Mth.clamp(loop, 0, RaceLoop.values().length));
    }

    /** In whole hundreds, no shorter and no longer than a race may be. */
    public static int hundreds(int meters) {
        return Mth.clamp(Math.round(meters / (float) METERS_STEP) * METERS_STEP, MIN_METERS, MAX_METERS);
    }

    /** The racecourse's official starts on this surface and loop (null: any), in metres to the finish; none where it has no course of its own. */
    public static List<Integer> official(ResourceLocation field, Surface surface, @Nullable RaceLoop loop) {
        CourseLibrary.Venue venue = CourseLibrary.venue(field, CourseLibrary.METERS_PER_BLOCK);
        return venue == null ? List.of() : venue.officialMeters(surface, loop);
    }

    /** Everyone's mood, or null for as usual. */
    @Nullable
    public Motivations fixedMood() {
        return mood <= 0 || mood > Motivations.values().length ? null : Motivations.values()[mood - 1];
    }

    /** The weather, or null for as usual. */
    @Nullable
    public RaceWeather fixedWeather() {
        return weather <= 0 || weather > RaceWeather.values().length ? null : RaceWeather.values()[weather - 1];
    }

    public Distance category() {
        return Distance.match(meters);
    }

    // ---- names

    public static Component typeName(boolean trial) {
        return Component.translatable(trial ? "gui.umapyoi.custom_race.trial" : "gui.umapyoi.custom_race.race");
    }

    public static Component moodName(int mood) {
        return mood <= 0 || mood > Motivations.values().length ? Component.translatable("gui.umapyoi.custom_race.random")
                : Component.translatable("umapyoi.motivation." + Motivations.values()[mood - 1].name().toLowerCase(Locale.ROOT));
    }

    public static Component weatherName(int weather) {
        return weather <= 0 || weather > RaceWeather.values().length ? Component.translatable("gui.umapyoi.custom_race.random")
                : Component.translatable(RaceWeather.values()[weather - 1].key());
    }

    /** The racecourse, and which way round it is run when that's known. */
    public static MutableComponent fieldName(ResourceLocation field, @Nullable HolderLookup.Provider registries) {
        return fieldName(field, registries, false);
    }

    /** @param brief "Tokyo·L" rather than "Tokyo · left-handed", for narrow places */
    public static MutableComponent fieldName(ResourceLocation field, @Nullable HolderLookup.Provider registries, boolean brief) {
        MutableComponent name = Component.translatable("race." + field.getNamespace() + ".field." + field.getPath());
        Boolean left = registries == null ? null : registries.lookup(RaceField.REGISTRY_KEY)
                .flatMap(lookup -> lookup.get(ResourceKey.create(RaceField.REGISTRY_KEY, field)))
                .map(holder -> holder.value().leftHanded()).orElse(null);
        if (left != null)
            name.append(brief ? "·" : " · ").append(Component.translatable((left ? "umapyoi.race.direction.left" : "umapyoi.race.direction.right") + (brief ? ".short" : "")));
        return name;
    }

    public CustomRace withTrial(boolean trial) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withRunners(int runners) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withLevel(int level) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withMood(int mood) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withWeather(int weather) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withField(ResourceLocation field) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withSurface(Surface surface) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    /** 0 = as the venue decides, 1 = inner, 2 = outer, 3 = middle ({@link RaceLoop#of(int)}). */
    public CustomRace withLoop(int loop) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }

    public CustomRace withMeters(int meters) {
        return new CustomRace(trial, runners, level, mood, weather, field, surface, meters, loop).clamped();
    }
}
