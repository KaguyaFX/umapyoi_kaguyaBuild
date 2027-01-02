package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.umadata.UmaData;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * A computer runner's skills: the action points she has, when each skill may be used again, and using them by the
 * players' rules. Which skills she has: {@link RivalSkills}. Which one to use when: {@link RaceAiPlan}.
 */
final class RaceAiSkills {
    private final List<RaceAiPlan.Option> skills = new ArrayList<>();
    private final ItemStack soul;
    private final boolean rival;
    private final double max;
    /** Action points back per tick. */
    private final double regen;
    private double points;
    private final Map<ResourceLocation, Integer> readyAt = new HashMap<>();
    private int ticks;
    /** Made on the first tick, so that making a field takes no more random draws. */
    @Nullable
    private RaceAiPlan plan;
    /** What she is about to use, and when she gets round to it. */
    @Nullable
    private RaceAiPlan.Option next;
    private int nextAt;

    /** @param rival false for a stand-in for a player */
    RaceAiSkills(ItemStack soul, RaceRunner runner, Registry<UmaData> registry, boolean rival) {
        this.soul = soul;
        this.rival = rival;
        this.max = UmaSoulUtils.getMaxActionPoint(soul);
        ResourceLocation own = UmaSoulUtils.ownSkill(soul, registry);
        RaceSkills.Start start = RaceSkills.Start.of(runner, soul);
        for (ResourceLocation id : UmaSoulUtils.getSkills(soul)) {
            RaceSkills.Active active = RaceSkills.active(soul, id);
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            if (active == null || skill == null || !runner.setup().twists().allows(soul, id) || !active.possible(start))
                continue;
            int cost = UmaSkillUtils.taken(soul, id, UmaSkillUtils.actionPoints(soul, id), registry);
            if (cost <= max)
                skills.add(new RaceAiPlan.Option(id, active, cost, id.equals(own)));
        }
        this.points = max;
        this.regen = runner.stats().apRegen();
    }

    /**
     * One tick of the race.
     *
     * @param doing what her pacing is about
     * @return the skill she used, or null
     */
    @Nullable
    ResourceLocation tick(RaceSkills.User user, RaceAi.Doing doing, RandomSource random) {
        ticks++;
        points = Math.min(max, points + regen);
        if (skills.isEmpty())
            return null;
        RaceRunner runner = user.runner();
        if (plan == null)
            plan = new RaceAiPlan(skills, user, rival, UmaSoulUtils.getProperty(soul).wisdom(), max, regen, random);
        RaceAiPlan.Option wanted = plan.choose(user, doing, ticks, points,
                option -> readyAt.getOrDefault(option.id(), 0) <= ticks && !runner.usedUp(option.id()) && option.active().holds(user), random);
        if (wanted == null) {
            next = null;
            return null;
        }
        if (wanted != next)
            nextAt = ticks + plan.reaction(random);
        next = wanted;
        if (ticks < nextAt)
            return null;
        next = null;
        points = wanted.active().takesAll() ? 0 : points - wanted.cost();
        int lasts = wanted.active().apply(user, wanted.id());
        readyAt.put(wanted.id(), ticks + wanted.active().rest(lasts));
        plan.used(runner, wanted, points, lasts);
        return wanted.id();
    }

    /** Her plan, for the debug overlay; null before the start or without skills. */
    @Nullable
    RaceAiPlan plan() {
        return plan;
    }

    double points() {
        return points;
    }
}
