package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.RaceSkills.Kind;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.CustomSkill.Effect;
import net.tracen.umapyoi.registry.skills.CustomSkill.Limit;
import net.tracen.umapyoi.registry.skills.CustomSkill.Moment;
import net.tracen.umapyoi.registry.skills.CustomSkill.Purchase;
import net.tracen.umapyoi.registry.skills.CustomSkill.Survival;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.umadata.UmaData;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * A computer runner's skills: the action points she has, when each skill may be used again, and whether
 * now is the time. The rules are the players' (when a skill may be used, what it costs, how long it rests);
 * what is hers is the judgement:
 * <ul>
 * <li>A good moment: a speed skill when nobody holds her up and no speed skill is running yet, one that
 * gives stamina back when she is near her low line (a little above it), a hindering one in the final leg when someone is within reach
 * (earlier the field is bunched up and it would go off at every turn). A speed skill that may be used at
 * any time is kept for the final leg, where races are won (used early it only burns her points).</li>
 * <li>Before the final leg she keeps enough points for the dearest speed skill she can use in it.</li>
 * <li>The zodiac cups' skills: Conqueror of Stars a few seconds before the final leg; Galaxy Destroyer in the last seconds while sprinting, so its
 * stamina-free seconds carry her to the line and what it cost never comes to matter.</li>
 * <li>Wisdom decides how quickly she takes a good moment, from a second and a half or so (G) to about a
 * quarter of a second (S), and how often she wastes a skill at a bad one.</li>
 * </ul>
 */
final class RaceAiSkills {
    private record Usable(ResourceLocation id, RaceSkills.Active active, int cost) {
    }

    /** A skill that gives stamina back is used this far above her low line or below. */
    private static final double REST_ABOVE_LINE = 0.15;
    /** Conqueror of Stars is used once the final leg is this many seconds away. */
    private static final double CHARGE_BEFORE = 8;
    /** Galaxy Destroyer is used once the finish is this many seconds away (it lasts six). */
    private static final double SURGE_BEFORE = 6.5;
    /** Wisdom levels: G and S. */
    private static final int DULLEST = 1, SHARPEST = 15;

    private final List<Usable> skills = new ArrayList<>();
    /** Points kept before the final leg: what the dearest speed skill she can use in it costs. */
    private final int reserve;
    /** 0 for wisdom G, 1 for S and above. */
    private final double sharp;
    private final double max;
    /** Action points back per tick. */
    private final double regen;
    private double points;
    private final Map<ResourceLocation, Integer> readyAt = new HashMap<>();
    private int ticks;

    RaceAiSkills(ItemStack soul, RaceRunner runner, Registry<UmaData> registry) {
        for (ResourceLocation id : UmaSoulUtils.getSkills(soul)) {
            RaceSkills.Active active = RaceSkills.active(soul, id);
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            if (active == null || skill == null || !runner.setup().twists().allows(soul, id))
                continue;
            skills.add(new Usable(id, active, UmaSkillUtils.taken(soul, id, UmaSkillUtils.actionPoints(soul, id), registry)));
        }
        this.reserve = skills.stream().filter(RaceAiSkills::forTheFinish).mapToInt(Usable::cost).max().orElse(0);
        int wisdom = UmaSoulUtils.getProperty(soul).wisdom();
        this.sharp = Mth.clamp((wisdom - DULLEST) / (double) (SHARPEST - DULLEST), 0, 1);
        this.max = UmaSoulUtils.getMaxActionPoint(soul);
        this.points = max;
        this.regen = runner.stats().apRegen();
    }

    /**
     * One tick of the race.
     *
     * @return the skill she used, or null
     */
    @Nullable
    ResourceLocation tick(RaceSkills.User user, RandomSource random) {
        ticks++;
        points = Math.min(max, points + regen);
        if (skills.isEmpty())
            return null;
        double take = 0.03 + 0.17 * sharp;
        double waste = 0.004 * (1 - sharp);
        boolean late = RaceSkills.finalLeg(user.runner().phase());
        for (Usable skill : skills) {
            if (points < skill.cost() || readyAt.getOrDefault(skill.id(), 0) > ticks
                    || user.runner().usedUp(skill.id())
                    || !skill.active().holds(user))
                continue;
            // Before the final leg, nothing that would leave too little for it.
            if (!late && !forTheFinish(skill) && points - skill.cost() < reserve)
                continue;
            if (random.nextDouble() >= (good(skill, user, late) ? take : waste))
                continue;
            points -= skill.cost();
            readyAt.put(skill.id(), ticks + RaceSkills.rest(skill.active().apply(user, skill.id())));
            return skill.id();
        }
        return null;
    }

    private static boolean good(Usable skill, RaceSkills.User user, boolean late) {
        RaceRunner runner = user.runner();
        return switch (skill.active().kind()) {
            case SPEED -> runner.heldTicks() == 0 && runner.boosts().speedLevel() == 0 && !runner.exhausted()
                    && (late || skill.active().when() != RaceSkills.When.ANY);
            case REST -> runner.staminaFraction() < runner.stats().lowLine() + REST_ABOVE_LINE;
            case HINDER -> late && user.near(skill.active().reach()) > 0;
            case CHARGE -> late ? runner.releasing()
                    : runner.phase() == RacePhase.MIDDLE && runner.layout().finalFrom() - runner.progress() <= runner.speed() * CHARGE_BEFORE;
            case SURGE -> late && runner.sprinting() && runner.heldTicks() == 0
                    && runner.layout().distance() - runner.progress() <= runner.speed() * SURGE_BEFORE;
        };
    }

    /** A speed skill she can use in the final leg (any but the opening and mid-race ones). */
    private static boolean forTheFinish(Usable skill) {
        return skill.active().kind() == Kind.SPEED && skill.active().when() != RaceSkills.When.MIDDLE
                && skill.active().when() != RaceSkills.When.OPENING;
    }

    // ---- what they get

    /**
     * Gives a computer runner skills besides her own, by how good the field is: none or one in the easiest
     * races, up to two or three in GI, where more of them are the upper level. Ground skills only for their ground.
     *
     * @param level what the field's stats are around
     * @param rare  drawn alongside the ordinary ones, at most one of them
     */
    static void handOut(RaceSkills.Start runner, int level, List<ResourceLocation> rare, RandomSource random) {
        ItemStack soul = runner.soul();
        int count = level <= 4 ? random.nextInt(2) : level <= 9 ? 1 : level <= 11 ? 2 : 2 + random.nextInt(2);
        double upper = Mth.clamp((level - 6) / 10.0, 0, 0.8);
        List<ResourceLocation> pool = RaceSkills.common();
        pool.addAll(rare);
        pool.removeIf(id -> !runner.usable(id));
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            ResourceLocation id = pool.remove(random.nextInt(pool.size()));
            if (rare.contains(id)) {
                pool.removeAll(rare);
            } else {
                ResourceLocation upgrade = UmaSkillRegistry.REGISTRY.get(id).getUpperSkill();
                if (upgrade != null && random.nextDouble() < upper && runner.usable(upgrade))
                    id = upgrade;
            }
            if (!UmaSoulUtils.hasSkill(soul, id))
                UmaSoulUtils.addSkill(soul, id);
        }
    }

    /**
     * Unique skills for the computer runners, made of what a player could choose. They are meant for the second half of
     * the final leg, where stamina runs low and the bonus with it: none goes off as the final leg begins. Only the plain one is for the
     * middle of the race.
     */
    private static final CustomSkill LEADING = own("Skedaddle", Moment.FINAL, List.of(Limit.FRONT), new Purchase(Effect.REST, 3), new Purchase(Effect.SPEED, 1)),
            CHASING = own("Yoink", Moment.FINAL_STRAIGHT, List.of(), new Purchase(Effect.SPEED, 3), new Purchase(Effect.REST, 1)),
            SURGING = own("Zoomies", Moment.FINAL, List.of(Limit.STAMINA_LOW), new Purchase(Effect.SPEED, 2), new Purchase(Effect.RELEASE, 2)),
            CLOSING = own("Kaboom", Moment.FINAL_STRAIGHT, List.of(), new Purchase(Effect.RELEASE, 4));
    /** For any running style: the plain one, an ordinary one, a strong one and a hindering one. */
    private static final List<CustomSkill> ANY_STYLE = List.of(CustomSkill.PLAIN,
            own("Meh", Moment.FINAL, List.of(), new Purchase(Effect.REST, 2), new Purchase(Effect.SPEED, 1)),
            own("YEET", Moment.FINAL_STRAIGHT, List.of(Limit.STAMINA_LOW), new Purchase(Effect.SPEED, 4), new Purchase(Effect.REST, 1)),
            own("Bonk", Moment.FINAL, List.of(Limit.NEAR), new Purchase(Effect.HINDER, 2), new Purchase(Effect.REST, 2)));

    private static CustomSkill own(String name, Moment moment, List<Limit> limits, Purchase... effects) {
        return new CustomSkill(name, moment, limits, List.of(effects), Survival.SPEED);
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

    /** One of {@code rare} she hasn't got yet, on top of the rest. */
    static void giveRare(RaceSkills.Start runner, List<ResourceLocation> rare, RandomSource random) {
        ItemStack soul = runner.soul();
        List<ResourceLocation> left = rare.stream().filter(runner::usable).filter(id -> !UmaSoulUtils.hasSkill(soul, id)).toList();
        if (!left.isEmpty())
            UmaSoulUtils.addSkill(soul, left.get(random.nextInt(left.size())));
    }
}
