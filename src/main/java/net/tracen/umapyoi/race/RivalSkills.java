package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.CustomSkill.Effect;
import net.tracen.umapyoi.registry.skills.CustomSkill.Limit;
import net.tracen.umapyoi.registry.skills.CustomSkill.Moment;
import net.tracen.umapyoi.registry.skills.CustomSkill.Purchase;
import net.tracen.umapyoi.registry.skills.CustomSkill.Survival;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * Which skills computer runners carry, and how many: all their pools are here. When they use them is {@link RaceAiSkills}.
 * A skill needs its race effects in {@link RaceSkills} first, and a runner only draws what she can use. The order of a pool
 * matters: the same random numbers pick other skills from another order. Only players have Blueshift, Redshift, Name of Sin and
 * Japan's #1 Umamusume.
 */
public final class RivalSkills {
    /**
     * Every race: the white skills. Most have an upper version ({@link UmaSkill#getUpperSkill}), which strong
     * fields often get instead, and some of those evolve from LG- on.
     */
    static final List<ResourceLocation> ORDINARY = pool(
            UmaSkillRegistry.LAST_LEG,
            UmaSkillRegistry.RAPID,
            UmaSkillRegistry.LOW_HEALTH_BUFF,
            UmaSkillRegistry.DEEP_BREATHS,
            UmaSkillRegistry.NUTRITIONAL_SUPPLEMENTS,
            UmaSkillRegistry.LOW_HEALTH_HEAL,
            UmaSkillRegistry.TETHER,
            UmaSkillRegistry.TURF_RUNNER,
            UmaSkillRegistry.DIRT_RUNNER,
            UmaSkillRegistry.SERENE,
            UmaSkillRegistry.STRAIGHTAWAY_ADEPT,
            UmaSkillRegistry.CORNER_ADEPT,
            UmaSkillRegistry.EARLY_LEAD,
            UmaSkillRegistry.PREPARED_TO_PASS,
            UmaSkillRegistry.POSITION_PILFER,
            UmaSkillRegistry.EARLY_START,
            UmaSkillRegistry.STAMINA_EATER,
            UmaSkillRegistry.MOUNTAIN_CLIMBER,
            UmaSkillRegistry.IMPULSE);

    /**
     * The zodiac cups: {@link #ZODIAC_CARRIERS} runners carry one on top of the ordinary ones, the rest may draw one among them.
     * Circuit races with well prepared rivals: every rival carries one on top.
     */
    public static final List<ResourceLocation> RARE = pool(
            UmaSkillRegistry.INQUISITIVE_MIND,
            UmaSkillRegistry.REQUIEM,
            UmaSkillRegistry.TRINITAS,
            UmaSkillRegistry.DETERMINATION,
            UmaSkillRegistry.HAVENT_LOST_YET);
    public static final int ZODIAC_CARRIERS = 2;

    /** The zodiac cups: every runner has the one for the race's length. */
    public static final List<ResourceLocation> ZODIAC = pool(
            UmaSkillRegistry.CONQUEROR_OF_STARS,
            UmaSkillRegistry.GALAXY_DESTROYER);

    /** From this level of the field on, this many ordinary skills each. The first line that fits counts. */
    private record Supply(int from, int fewest, int most) {
    }

    private static final int UG = 19, LG = 39, MAX = UmaSoulUtils.MAX_PROPERTY;
    private static final List<Supply> SUPPLY = List.of(
            new Supply(MAX, 5, 6),
            new Supply(LG, 4, 5),
            new Supply(UG, 3, 4),
            new Supply(12, 2, 3),
            new Supply(10, 2, 2),
            new Supply(5, 1, 1),
            new Supply(0, 0, 1));

    /** Fewest or most at even odds; from UG- to LSS+ the most gets likelier by 5% a level, from never at the start of a line. */
    private static int count(int level, RandomSource random) {
        Supply supply = SUPPLY.stream().filter(entry -> level >= entry.from()).findFirst().orElse(SUPPLY.getLast());
        if (supply.fewest() == supply.most())
            return supply.most();
        if (level >= UG && level < MAX)
            return random.nextDouble() < (level - supply.from()) * 0.05 ? supply.most() : supply.fewest();
        return random.nextIntBetweenInclusive(supply.fewest(), supply.most());
    }

    /** How often an ordinary skill comes as its upper version: from level 7 on, 10% more a level, 80% at most. */
    private static double upperChance(int level) {
        return Mth.clamp((level - 6) / 10.0, 0, 0.8);
    }

    /** How often an upper version that can evolve comes evolved: from LG- on, 2.5% more a level, 50% at MAX. */
    private static double evolvedChance(int level) {
        return Mth.clamp((level - LG) / 40.0, 0, 0.5);
    }

    /** Evolved skills on one runner at most, those she draws. */
    private static final int MOST_EVOLVED = 2;

    /**
     * Unique skills, made of what a player could choose. They are meant for the second half of the final leg, where stamina
     * runs low and the bonus with it: none goes off as the final leg begins. Only the plain one is for the middle of the race.
     */
    private static final CustomSkill LEADING = own("Skedaddle", Moment.FINAL, List.of(Limit.FRONT), new Purchase(Effect.REST, 3), new Purchase(Effect.SPEED, 1)),
            CHASING = own("Yoink", Moment.FINAL_STRAIGHT, List.of(), new Purchase(Effect.SPEED, 3), new Purchase(Effect.REST, 1)),
            SURGING = own("Zoomies", Moment.FINAL, List.of(Limit.STAMINA_LOW), new Purchase(Effect.SPEED, 2), new Purchase(Effect.RELEASE, 2)),
            CLOSING = own("Kaboom", Moment.FINAL_STRAIGHT, List.of(), new Purchase(Effect.RELEASE, 4));
    /** For any running style: the plain one, an ordinary one, a strong one and a hindering one. */
    private static final List<CustomSkill> ANY_STYLE = List.of(
            CustomSkill.PLAIN,
            own("Meh", Moment.FINAL, List.of(), new Purchase(Effect.REST, 2), new Purchase(Effect.SPEED, 1)),
            own("YEET", Moment.FINAL_STRAIGHT, List.of(Limit.STAMINA_LOW), new Purchase(Effect.SPEED, 4), new Purchase(Effect.REST, 1)),
            own("Bonk", Moment.FINAL, List.of(Limit.NEAR), new Purchase(Effect.HINDER, 2), new Purchase(Effect.REST, 2)));

    private RivalSkills() {
    }

    @SafeVarargs
    private static List<ResourceLocation> pool(DeferredHolder<UmaSkill, UmaSkill>... skills) {
        return Stream.of(skills).map(DeferredHolder::getId).toList();
    }

    private static CustomSkill own(String name, Moment moment, List<Limit> limits, Purchase... effects) {
        return new CustomSkill(name, moment, limits, List.of(effects), Survival.SPEED);
    }

    // ---- handing them out

    /**
     * Gives a computer runner ordinary skills.
     *
     * @param level what the field's stats are around
     * @param rare  drawn alongside the ordinary ones, at most one of them
     */
    static void handOut(RaceSkills.Start runner, int level, List<ResourceLocation> rare, RandomSource random) {
        ItemStack soul = runner.soul();
        int count = count(level, random);
        double upper = upperChance(level), evolves = evolvedChance(level);
        int evolved = 0;
        List<ResourceLocation> pool = new ArrayList<>(ORDINARY);
        pool.addAll(rare);
        pool.removeIf(id -> !runner.usable(id));
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            ResourceLocation id = pool.remove(random.nextInt(pool.size()));
            if (rare.contains(id)) {
                pool.removeAll(rare);
                evolved++;
            } else {
                ResourceLocation upgrade = UmaSkillRegistry.REGISTRY.get(id).getUpperSkill();
                if (upgrade != null && random.nextDouble() < upper && runner.usable(upgrade)) {
                    id = upgrade;
                    ResourceLocation evolution = UmaSkillRegistry.REGISTRY.get(id).getEvolution();
                    if (evolution != null && evolved < MOST_EVOLVED && evolves > 0 && random.nextDouble() < evolves && runner.usable(evolution)) {
                        id = evolution;
                        evolved++;
                    }
                }
            }
            if (!UmaSoulUtils.hasSkill(soul, id))
                UmaSoulUtils.addSkill(soul, id);
        }
    }

    /** One of {@code rare} she hasn't got yet, on top of the rest. */
    static void giveRare(RaceSkills.Start runner, List<ResourceLocation> rare, RandomSource random) {
        ItemStack soul = runner.soul();
        List<ResourceLocation> left = rare.stream().filter(runner::usable).filter(id -> !UmaSoulUtils.hasSkill(soul, id)).toList();
        if (!left.isEmpty())
            UmaSoulUtils.addSkill(soul, left.get(random.nextInt(left.size())));
    }

    /** Half the time the unique skill of her running style, otherwise one that any style may have. A skill of her own that came with her stays. */
    static void giveOwn(RaceSkills.Start runner, RandomSource random) {
        if (!UmaSoulUtils.hasSkill(runner.soul(), UmaSkillRegistry.CUSTOM_SKILL.getId()))
            return;
        CustomSkill skill = random.nextBoolean() ? switch (runner.style()) {
            case RUNAWAY, FRONT_RUNNER -> LEADING;
            case PACE_CHASER -> CHASING;
            case LATE_SURGER -> SURGING;
            case END_CLOSER -> CLOSING;
        } : ANY_STYLE.get(random.nextInt(ANY_STYLE.size()));
        // The plain one is what a soul with nothing set has.
        if (skill != CustomSkill.PLAIN)
            runner.soul().set(DataComponentsTypeRegistry.CUSTOM_SKILL, skill);
    }
}
