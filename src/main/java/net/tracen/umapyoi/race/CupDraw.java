package net.tracen.umapyoi.race;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.RaceRanking;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * A circuit's settings, draw and scoring. Only the seed supplies randomness.
 *
 * @param distances the distance classes to draw from, more of them for a higher multiplier; none: {@code from} to {@code to} metres
 */
public record CupDraw(List<Surface> surfaces, List<Distance> distances, int from, int to, int level, boolean hidden, List<CupCondition> rules) {
    public static final int COUNT = 5;
    public static final CupDraw DEFAULT = new CupDraw(List.of(Surface.TURF), List.of(Distance.MEDIUM), 1900, 2499, 16, false, List.of());
    public static final Codec<CupDraw> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Surface.CODEC.listOf().fieldOf("surfaces").forGetter(CupDraw::surfaces),
            Distance.CODEC.listOf().optionalFieldOf("distances", List.of()).forGetter(CupDraw::distances),
            Codec.INT.fieldOf("from").forGetter(CupDraw::from),
            Codec.INT.fieldOf("to").forGetter(CupDraw::to),
            Codec.INT.fieldOf("level").forGetter(CupDraw::level),
            Codec.BOOL.fieldOf("hidden").forGetter(CupDraw::hidden),
            CupCondition.CODEC.listOf().fieldOf("rules").forGetter(CupDraw::rules)
    ).apply(instance, CupDraw::new));
    public static final StreamCodec<FriendlyByteBuf, CupDraw> STREAM_CODEC = NeoForgeStreamCodecs.composite(
            NeoForgeStreamCodecs.enumCodec(Surface.class).apply(ByteBufCodecs.list(2)), CupDraw::surfaces,
            NeoForgeStreamCodecs.enumCodec(Distance.class).apply(ByteBufCodecs.list(4)), CupDraw::distances,
            ByteBufCodecs.VAR_INT, CupDraw::from,
            ByteBufCodecs.VAR_INT, CupDraw::to,
            ByteBufCodecs.VAR_INT, CupDraw::level,
            ByteBufCodecs.BOOL, CupDraw::hidden,
            NeoForgeStreamCodecs.enumCodec(CupCondition.class).apply(ByteBufCodecs.list(CupCondition.RULES.size())), CupDraw::rules,
            CupDraw::new);

    private static final int[] POINTS = { 0, 300, 200, 150, 120, 100, 80, 60, 40, 20, 10 };
    private static final double[] RANGE = { 1, 1.1, 1.25, 1.45 };
    private static final double LEVEL_SCALE = 160.0, BOTH = 1.1, HIDDEN = 1.1;
    private static final double FIRST = 0.8, SECOND = 0.3;

    /** Rules that are worth something else chosen together: {@code rule} counts {@code factor} beside {@code with}. A line each. */
    private record Together(CupCondition rule, CupCondition with, double factor) {
    }

    private static final List<Together> TOGETHER = List.of(
            // Moods only fall for good on a soul kept as it was.
            new Together(CupCondition.UNWILLING, CupCondition.UNCHANGING, 1.15),
            // Synthetic ground is a B for everyone, better than what these run on.
            new Together(CupCondition.SYNTHETIC_FAN, CupCondition.NAMELESS, 0.95));

    public CupDraw {
        surfaces = List.copyOf(surfaces);
        distances = List.copyOf(distances);
        rules = List.copyOf(rules);
    }

    public CupDraw withSurfaces(List<Surface> surfaces) {
        return new CupDraw(surfaces, distances, from, to, level, hidden, rules);
    }

    public CupDraw withDistances(List<Distance> distances) {
        return new CupDraw(surfaces, distances, from, to, level, hidden, rules);
    }

    public CupDraw withRange(int from, int to) {
        return new CupDraw(surfaces, List.of(), from, to, level, hidden, rules);
    }

    public CupDraw withLevel(int level) {
        return new CupDraw(surfaces, distances, from, to, level, hidden, rules);
    }

    public CupDraw withHidden(boolean hidden) {
        return new CupDraw(surfaces, distances, from, to, level, hidden, rules);
    }

    public CupDraw withRules(List<CupCondition> rules) {
        return new CupDraw(surfaces, distances, from, to, level, hidden, rules);
    }

    public boolean valid() {
        return problem(rule -> true) == null;
    }

    /** The server also checks whether each rule admits the entered soul. */
    @Nullable
    Component problem(Predicate<CupCondition> admits) {
        if (from > to)
            return Component.translatable("umapyoi.cup.range");
        if (surfaces.isEmpty() || surfaces.stream().distinct().count() != surfaces.size()
                || surfaces.stream().anyMatch(surface -> surface != Surface.TURF && surface != Surface.DIRT)
                || distances.contains(Distance.ADAPTIVE) || distances.stream().distinct().count() != distances.size()
                || from < CustomRace.MIN_METERS || to > CustomRace.MAX_METERS || level < 1 || level > CustomRace.MAX_LEVEL)
            return Component.translatable("umapyoi.cup.invalid_settings");
        for (int i = 0; i < rules.size(); i++) {
            CupCondition rule = rules.get(i);
            if (!CupCondition.RULES.contains(rule))
                return Component.translatable("umapyoi.cup.invalid_settings");
            if (!rule.available(rules.subList(0, i)))
                return Component.translatable("umapyoi.cup.conflict", rule.title());
            if (!admits.test(rule))
                return rule.description();
        }
        return null;
    }

    static int points(int place, double legFactor, double runFactor) {
        int base = POINTS[Math.min(place, POINTS.length - 1)];
        return (int) Math.round(product(base, legFactor, runFactor));
    }

    public int perfect() {
        return COUNT * points(1, 1, runFactor());
    }

    /** Both surfaces are nothing extra if every race is moved to synthetic ground. */
    public double rangeFactor() {
        boolean both = surfaces.size() == 2 && !rules.contains(CupCondition.SYNTHETIC_FAN);
        return product(distances.isEmpty() ? 1 : RANGE[distances.size() - 1], both ? BOTH : 1);
    }

    /** Grows fast enough that rivals of her own strength are worth more than weak ones, even though they win some races. */
    public double levelFactor() {
        return level * level / LEVEL_SCALE;
    }

    /** What a rule is worth, or would be, beside the others chosen. */
    public double factor(CupCondition rule) {
        return TOGETHER.stream().filter(pair -> pair.rule == rule && rules.contains(pair.with)).findFirst().map(Together::factor).orElse(rule.factor);
    }

    public double rulesFactor() {
        return product(rules.stream().mapToDouble(this::factor).toArray());
    }

    public double runFactor() {
        return product(rangeFactor(), levelFactor(), rulesFactor(), hidden ? HIDDEN : 1);
    }

    private static double factor(List<CupCondition> conditions) {
        return product(conditions.stream().mapToDouble(condition -> condition.factor).toArray());
    }

    /** Keep decimal factors exact through multiplication so half points round up. */
    private static double product(double... values) {
        BigDecimal result = BigDecimal.ONE;
        for (double value : values)
            result = result.multiply(BigDecimal.valueOf(value));
        return result.doubleValue();
    }

    /** What the race's tags and field say at the time of the draw. */
    public record Candidate(Race race, int loop, boolean leftHanded) {
    }

    private boolean draws(int meters) {
        return distances.isEmpty() ? from <= meters && meters <= to : distances.contains(Distance.match(meters));
    }

    public List<Candidate> pool(Level world) {
        var fields = UmapyoiAPI.getRaceFieldRegistry(world);
        return UmapyoiAPI.getRaceRegistry(world).stream()
                .filter(race -> race.ranking().compareTo(RaceRanking.PREOP) >= 0 && race.ranking().compareTo(RaceRanking.GI) <= 0)
                .filter(race -> !race.custom() && !RaceMeeting.adaptive(race) && !race.difficulty().isMajor())
                .filter(race -> surfaces.contains(race.surface()) && draws(race.length()))
                .filter(race -> RaceWorld.venueFor(race.field()) != null)
                .sorted(Comparator.comparing(Race::id))
                .map(race -> {
                    RaceLoop loop = RaceLoop.of(world, race);
                    RaceField field = fields.get(race.field());
                    return new Candidate(race, loop == null ? 0 : loop.code(), field != null && field.leftHanded());
                }).toList();
    }

    /** Draws the five races and marks the entered soul. */
    CupRun draw(List<Candidate> pool, ItemStack soul, long seed) {
        Random random = new Random(seed);
        List<Candidate> finals = pool.stream().filter(entry -> entry.race().ranking() == RaceRanking.GI).toList();
        if (finals.isEmpty())
            finals = pool;
        Candidate last = finals.get(random.nextInt(finals.size()));
        List<Candidate> races = new ArrayList<>(pool);
        races.remove(last);
        Collections.shuffle(races, random);
        int step = level <= 13 ? 1 : level <= 23 ? 2 : level <= 38 ? 3 : 5;
        List<Integer> offsets = new ArrayList<>(List.of(-step, 0, 0, step));
        Collections.shuffle(offsets, random);
        List<CupLeg> legs = new ArrayList<>();
        for (int i = 0; i < offsets.size(); i++)
            legs.add(leg(races.get(i), offsets.get(i), random));
        legs.add(leg(last, step, random));
        int id = random.nextInt();
        soul.set(DataComponentsTypeRegistry.CUP_RUN, id);
        return new CupRun(id, seed, UmaSoulUtils.getName(soul), snapshot(soul), this,
                runFactor(), List.copyOf(legs), List.of(), false);
    }

    /** The soul at entry, without a career of its own. */
    private Optional<ItemStack> snapshot(ItemStack soul) {
        return rules.contains(CupCondition.UNCHANGING) ? Optional.of(copy(soul)) : Optional.empty();
    }

    static ItemStack copy(ItemStack soul) {
        ItemStack copy = soul.copy();
        copy.remove(DataComponentsTypeRegistry.CAREER_STATE);
        copy.remove(DataComponentsTypeRegistry.CAREER_DATA);
        copy.remove(DataComponentsTypeRegistry.CAREER_EVENTS);
        return copy;
    }

    private CupLeg leg(Candidate entry, int offset, Random random) {
        Race race = entry.race();
        List<CupCondition> conditions = conditions(random);
        CupLeg.Draw leg = new CupLeg.Draw(entry);
        rules.forEach(rule -> rule.apply.accept(leg));
        conditions.forEach(condition -> condition.apply.accept(leg));
        return new CupLeg(race.id(), race.ranking(), race.field(), entry.leftHanded(), leg.surface,
                race.rules().meters(leg.weather.thundering(), race.length()), leg.loop, leg.runners, Math.clamp(level + offset, 1, CustomRace.MAX_LEVEL),
                leg.weather, leg.twists(), List.copyOf(leg.skills), Set.copyOf(race.attrCorr), conditions, factor(conditions));
    }

    private List<CupCondition> conditions(Random random) {
        if (random.nextDouble() >= FIRST)
            return List.of();
        CupCondition first = pick(random, rules);
        if (random.nextDouble() >= SECOND)
            return List.of(first);
        List<CupCondition> taken = new ArrayList<>(rules);
        taken.add(first);
        return List.of(first, pick(random, taken));
    }

    private static CupCondition pick(Random random, List<CupCondition> taken) {
        List<CupCondition> choices = Arrays.stream(CupCondition.values())
                .filter(condition -> condition.weight > 0 && condition.available(taken)).toList();
        int roll = random.nextInt(choices.stream().mapToInt(condition -> condition.weight).sum());
        for (CupCondition condition : choices)
            if ((roll -= condition.weight) < 0)
                return condition;
        throw new AssertionError();
    }
}
