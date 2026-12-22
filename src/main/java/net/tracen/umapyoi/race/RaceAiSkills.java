package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.race.RaceSkills.Kind;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.Surface;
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
 * <li>The zodiac cups' skills: Conqueror of Stars a few seconds before the final leg, so it covers the end of
 * saving up and the start of using it; Galaxy Destroyer in the last seconds while sprinting, so its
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

    RaceAiSkills(ItemStack soul, RaceStats stats) {
        for (ResourceLocation id : UmaSoulUtils.getSkills(soul)) {
            RaceSkills.Active active = RaceSkills.active(id);
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            if (active == null || skill == null)
                continue;
            skills.add(new Usable(id, active, skill.getActionPoint()));
        }
        this.reserve = skills.stream().filter(RaceAiSkills::forTheFinish).mapToInt(Usable::cost).max().orElse(0);
        int wisdom = UmaSoulUtils.getProperty(soul).wisdom();
        this.sharp = Mth.clamp((wisdom - DULLEST) / (double) (SHARPEST - DULLEST), 0, 1);
        this.max = UmaSoulUtils.getMaxActionPoint(soul);
        this.points = max;
        this.regen = stats.apRegen();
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
            if (points < skill.cost() || readyAt.getOrDefault(skill.id(), 0) > ticks || !skill.active().when().holds(user))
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

    /** A speed skill she can use in the final leg (any but the mid-race ones). */
    private static boolean forTheFinish(Usable skill) {
        return skill.active().kind() == Kind.SPEED && skill.active().when() != RaceSkills.When.MIDDLE;
    }

    // ---- what they get

    /**
     * Gives a computer runner skills besides her own, by how good the field is: none or one in the easiest
     * races, up to two or three in GI, where more of them are the upper level. Ground skills only for their ground.
     *
     * @param level what the field's stats are around
     * @param rare  drawn alongside the ordinary ones, at most one of them
     */
    static void handOut(ItemStack soul, int level, Surface surface, List<ResourceLocation> rare, RandomSource random) {
        int count = level <= 4 ? random.nextInt(2) : level <= 9 ? 1 : level <= 11 ? 2 : 2 + random.nextInt(2);
        double upper = Mth.clamp((level - 6) / 10.0, 0, 0.8);
        List<ResourceLocation> pool = RaceSkills.common(surface);
        pool.addAll(rare);
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            ResourceLocation id = pool.remove(random.nextInt(pool.size()));
            if (rare.contains(id)) {
                pool.removeAll(rare);
            } else {
                ResourceLocation upgrade = UmaSkillRegistry.REGISTRY.get(id).getUpperSkill();
                if (upgrade != null && random.nextDouble() < upper)
                    id = upgrade;
            }
            if (!UmaSoulUtils.hasSkill(soul, id))
                UmaSoulUtils.addSkill(soul, id);
        }
    }

    /** One of {@code rare} she hasn't got yet, on top of the rest. */
    static void giveRare(ItemStack soul, List<ResourceLocation> rare, RandomSource random) {
        List<ResourceLocation> left = rare.stream().filter(id -> !UmaSoulUtils.hasSkill(soul, id)).toList();
        if (!left.isEmpty())
            UmaSoulUtils.addSkill(soul, left.get(random.nextInt(left.size())));
    }
}
