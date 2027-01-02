package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.race.RaceSkills.Kind;
import net.tracen.umapyoi.race.RaceSkills.Span;
import net.tracen.umapyoi.race.RaceSkills.When;
import net.tracen.umapyoi.utils.Position;

/**
 * What a computer runner means to do with her action points; {@link RaceAiSkills} does it. She plans back from the
 * finish: what an unbroken string of her best speed skills through the final leg takes is kept for it, though no more
 * than a share of all her points that depends on her running style. The rest is small change for the middle of the race:
 * front runners spread it out to get away, the others spend it when they have to catch up. What the
 * final leg couldn't use up anyway is spent before it by everybody.
 * <p>
 * How good a skill is comes from the skill itself ({@link RaceSkills.Worth}). Wisdom decides how often she gets one of
 * the few things that matter right; what she gets wrong is what a person would. She never looks at anybody's stamina
 * or action points but her own.
 */
final class RaceAiPlan {
    /** A skill she carries, what one use takes, and whether it's her own unique one. */
    record Option(ResourceLocation id, RaceSkills.Active active, int cost, boolean own) {
    }

    /**
     * The same, weighed for her stats.
     *
     * @param level    of the speed effect; 0 for a skill without one
     * @param seconds  it lasts
     * @param strength seconds saved by a second of it, in a string of them through the final leg
     * @param running  the same without what she gets out of it at once
     * @param rest     stamina one use gives back, a fraction of the full bar
     * @param loses    seconds one use loses by slowing herself
     * @param blocks   one use brings with full speed added
     * @param legs     one use saves up at once, a share of all she can save
     * @param early    whether what it does to others is worth more before the final leg
     */
    private record Skill(Option option, int level, double seconds, double strength, double running, double rest, double loses, double blocks, double legs, boolean early) {
        static Skill of(Option option, RaceSkills.User user, double points) {
            RaceSkills.Worth worth = option.active.worth(user);
            RaceRunner runner = user.runner();
            double seconds = worth.ticks() / 20.0, perLevel = runner.bonusShare(RacePhase.FINAL) * UmapyoiConfig.RACE_SKILL_SPEED_PER_LEVEL.get();
            double faster = worth.level() * perLevel, loses = worth.slowed() * perLevel, arrives = RaceAi.arrivesWith(runner);
            if (seconds == 0)
                return new Skill(option, worth.level(), 0, 0, 0, worth.rest(), loses, worth.blocks(), worth.legs(), worth.early());
            // Getting up to speed takes its time, once in the string.
            faster -= faster * faster * runner.fullSpeed(RacePhase.FINAL) / (2 * runner.accel(RacePhase.FINAL) * finalLeg(runner, option.active.when()));
            // What wears her out does so for as long as she can pay for it, or for the whole final leg.
            if (worth.drain() != 1) {
                double uses = Math.floor(points / Math.max(1, option.cost));
                double lasts = Math.min(finalLeg(runner, option.active.when()), Math.max(1, uses) * seconds);
                faster -= (RaceAi.lostForStamina(runner, arrives - (worth.drain() - 1) * lasts / RaceAi.sprintsFor(runner)) - RaceAi.lostForStamina(runner, arrives)) / lasts;
            }
            double besides = RaceAi.lostForStamina(runner, arrives) - RaceAi.lostForStamina(runner, arrives + worth.rest()) - loses;
            return new Skill(option, worth.level(), seconds, faster + besides / seconds, faster, worth.rest(), loses, worth.blocks(), worth.legs(), worth.early());
        }

        int cost() {
            return option.cost;
        }

        /** Seconds saved for the points. */
        double yield() {
            return strength * seconds / option.cost;
        }

        /** Without a break to the finish: from the final leg's start, or all through the last straight. */
        boolean lastsToTheFinish() {
            When when = option.active.when();
            return repeats() && (when.allFinalLeg() || when == When.LAST_STRAIGHT) && option.active.limits().isEmpty();
        }

        private boolean repeats() {
            return strength > 0 && option.cost > 0 && !option.own;
        }

        /** For a moment of the final leg, or on top of the speed skills; one more speed skill only takes the place of another. */
        boolean onceInTheFinalLeg() {
            if (level > 0 && (!option.own || strength <= 0))
                return false;
            if (option.active.gamble())
                return true;
            Kind kind = option.active.kind();
            return kind == Kind.CHARGE || kind == Kind.SURGE || option.active.when().span() == Span.FINAL && kind != Kind.REST && !lastsToTheFinish();
        }

        /** Not to be had in the final leg any more. */
        boolean onlyBeforeTheFinalLeg() {
            Span span = option.active.when().span();
            return span == Span.OPENING || span == Span.MIDDLE;
        }
    }

    /** At most this much of all her points is kept for the final leg: runaways and front runners, pace chasers, the others. */
    private static final double KEEP_FRONT = 0.5, KEEP_PACE = 0.6, KEEP_BACK = 0.8;
    /** How often she gets something right: at wisdom 12 and below, and from US+ (36) on. The steps between are biggest halfway. */
    private static final double RIGHT_LOW = 0.40, RIGHT_HIGH = 0.98;
    private static final int LOW = 12, HIGH = 36;
    /** Of those who misjudge the finish this many spare their points until the last spurt; the others keep this much of what it takes. */
    private static final double TOO_LATE = 0.3, TOO_LITTLE = 0.5;
    /** Ticks from seeing what to do to doing it: the quickest, and what the slowest take on top. */
    private static final int QUICKEST = 3, SLOWER = 20;
    /** Conqueror of Stars is used once the final leg is this many seconds away. */
    private static final double CHARGE_BEFORE = 8;
    /** Galaxy Destroyer is used once the finish is this many seconds away (it lasts six). */
    private static final double SURGE_BEFORE = 6.5;
    /** She would come to the finish this far short of stamina, a fraction of the full bar: running slower without using any pays from here. */
    private static final double FAR_SHORT = -0.15;
    /** No final leg takes this many seconds. */
    private static final int LONGEST = 200;
    /** This many seconds before the final leg the last ones see that they lack stamina. */
    private static final double LAST_CHANCE = 8;
    /** She has to make up ground. */
    private static final Set<RaceAi.Doing> CATCHING_UP = EnumSet.of(RaceAi.Doing.CHASE, RaceAi.Doing.PURSUE, RaceAi.Doing.MOVE_UP, RaceAi.Doing.RETAKE);

    /** What she carries, weighed at the start and again when the final leg begins. */
    private List<Skill> skills;
    /** Speed skills that can follow one another to the finish; those that sometimes can if she has no other. */
    private List<Skill> string;
    /** Whether those always can. */
    private boolean lasting;
    /** The fewest points that many seconds of speed take, one after another out of {@link #string}. */
    private final int[] cheapest = new int[LONGEST];
    private double shortest;
    /** How many times faster the final leg goes with the best of them. */
    private double quicker;
    /** The cheapest speed skill for the middle of the race. */
    private int cheapestInMiddle;
    /** Skills she means to use once in the final leg besides those, until she has. */
    @Nullable
    private List<Skill> promised;
    private final List<Option> options;
    private boolean weighedForTheFinish;
    private final double max;
    /** Points back per second. */
    private final double regen;
    private final double right;
    private final double share;
    private final boolean front;
    /** What she gets wrong all race: keeping too little for the finish, or sparing it until the last spurt; and spending her change at once. */
    private final boolean keepsTooLittle, startsTooLate, spendsAtOnce;
    /** Seeing only just before the final leg that she lacks stamina for it; and hindering whoever is near. */
    private final boolean restsTooLate, hindersAnybody;
    /** Her next use in the middle of the race isn't before this tick. */
    private int nextInMiddle;
    /** Whether she picks the second best skill this time; null until she has a choice. */
    @Nullable
    private Boolean slip;
    /** The second best one she is about to use; once used she waits for it to end before she looks for a better one. */
    @Nullable
    private Option mistaken;
    private int settledUntil;
    /** What a second of the speed skill she used last still brings, and when it ends. */
    private double using;
    private int usingUntil;
    private int tick;
    /** What the whole string for the final leg takes, however much she has; worked out once a second. */
    private double full;
    private int fullUntil;
    /** Points kept for the final leg, and what is left for before it. */
    private double kept, change;

    /** @param rival false for a stand-in for a player: the odds don't take her for a dull one because of her wisdom */
    RaceAiPlan(List<Option> options, RaceSkills.User user, boolean rival, int wisdom, double max, double regenPerTick, RandomSource random) {
        RaceRunner runner = user.runner();
        this.options = options;
        this.max = max;
        weigh(user, max);
        this.regen = regenPerTick * 20;
        double along = Mth.clamp((wisdom - LOW) / (double) (HIGH - LOW), 0, 1);
        this.right = rival ? Mth.lerp(along * along * (3 - 2 * along), RIGHT_LOW, RIGHT_HIGH) : 1;
        Position style = runner.stats().style();
        this.front = style == Position.RUNAWAY || style == Position.FRONT_RUNNER;
        this.share = front ? KEEP_FRONT : style == Position.PACE_CHASER ? KEEP_PACE : KEEP_BACK;
        boolean misjudges = random.nextDouble() >= right;
        this.startsTooLate = misjudges && random.nextDouble() < TOO_LATE;
        this.keepsTooLittle = misjudges && !startsTooLate;
        this.spendsAtOnce = random.nextDouble() >= right;
        this.restsTooLate = has(Kind.REST) && random.nextDouble() >= right;
        this.hindersAnybody = has(Kind.HINDER) && random.nextDouble() >= right;
    }

    /** What every skill is worth to her as things stand, and what the final leg can be paid for with. */
    private void weigh(RaceSkills.User user, double points) {
        this.skills = options.stream().map(option -> Skill.of(option, user, points)).toList();
        this.lasting = skills.stream().anyMatch(Skill::lastsToTheFinish);
        this.string = lasting ? skills.stream().filter(Skill::lastsToTheFinish).toList() : skills.stream().filter(skill -> skill.repeats() && !skill.onlyBeforeTheFinalLeg()).toList();
        for (int seconds = 1; seconds < LONGEST; seconds++) {
            cheapest[seconds] = Integer.MAX_VALUE / 2;
            for (Skill skill : string)
                cheapest[seconds] = Math.min(cheapest[seconds], skill.cost() + cheapest[Math.max(0, seconds - (int) skill.seconds)]);
        }
        this.quicker = !lasting ? 1 : 1 + string.stream().filter(skill -> skill.cost() <= points).mapToDouble(Skill::running).max().orElse(0);
        this.shortest = string.stream().mapToDouble(Skill::seconds).min().orElse(0);
        List<Skill> before = promised;
        this.promised = new ArrayList<>(skills.stream().filter(skill -> skill.onceInTheFinalLeg() && !string.contains(skill)
                && (before == null || before.stream().anyMatch(other -> other.option == skill.option))).toList());
        this.cheapestInMiddle = skills.stream().filter(skill -> skill.repeats() && skill.option.active.when().span() != Span.FINAL).mapToInt(Skill::cost).min().orElse(0);
    }

    private boolean has(Kind kind) {
        return skills.stream().anyMatch(skill -> skill.option.active.kind() == kind);
    }

    double kept() {
        return kept;
    }

    double change() {
        return change;
    }

    boolean keepsTooLittle() {
        return keepsTooLittle;
    }

    boolean startsTooLate() {
        return startsTooLate;
    }

    boolean spendsAtOnce() {
        return spendsAtOnce;
    }

    boolean restsTooLate() {
        return restsTooLate;
    }

    boolean hindersAnybody() {
        return hindersAnybody;
    }

    /** Ticks she takes to act on what she has just decided. */
    int reaction(RandomSource random) {
        return QUICKEST + (int) Math.round(SLOWER * (1 - right) * (0.5 + random.nextDouble()));
    }

    /**
     * The skill to use now, or null to wait.
     *
     * @param ready whether a skill has rested long enough and may be used here and now
     */
    @Nullable
    Option choose(RaceSkills.User user, RaceAi.Doing doing, int tick, double points, Predicate<Option> ready, RandomSource random) {
        this.tick = tick;
        boolean finish = RaceSkills.finalLeg(user.runner().phase());
        if (finish && !weighedForTheFinish) {
            weighedForTheFinish = true;
            weigh(user, points);
        }
        List<Skill> usable = skills.stream().filter(skill -> points >= skill.cost() && ready.test(skill.option) && hasItsMoment(user, skill.option.active)).toList();
        // One that takes every point there is (Blueshift) lasts to the finish, and a gamble (Name of Sin) has its moment: as soon as she may.
        Skill chosen = null;
        for (Skill skill : usable)
            if (skill.option.active.takesAll() || skill.option.active.gamble())
                chosen = skill;
        if (chosen == null)
            chosen = finish ? inFinalLeg(user, points, usable, random)
                    : before(user, doing, points, usable, random);
        return chosen == null ? null : chosen.option;
    }

    /**
     * Whether now is the time for a gamble: in the final leg, if what it leaves her keeps her speed up or what she gets for it takes
     * her to the line; where it costs nothing and only saves stamina, if what she has won't nearly take her there.
     */
    private static boolean hasItsMoment(RaceSkills.User user, RaceSkills.Active active) {
        if (!active.gamble())
            return true;
        RaceRunner runner = user.runner();
        if (!RaceSkills.finalLeg(runner.phase()))
            return false;
        double price = active.price(user), left = runner.staminaFraction() - price;
        if (price == 0)
            return RaceAi.arrivesWith(runner) < FAR_SHORT;
        return left > 0 && (left >= runner.stats().lowLine()
                || runner.layout().distance() - runner.progress() <= runner.fullSpeed(RacePhase.FINAL) * active.seconds(user));
    }

    /** She has used one: what comes next is decided anew. @param points she has left */
    void used(RaceRunner runner, Option option, double points, int lasts) {
        fullUntil = 0;
        promised.removeIf(skill -> skill.option == option);
        change = RaceSkills.finalLeg(runner.phase()) ? 0 : change - option.cost;
        kept = Math.min(kept, points);
        if (option.active.kind() != Kind.SPEED)
            return;
        if (option == mistaken)
            settledUntil = tick + lasts;
        for (Skill skill : skills)
            if (skill.option == option) {
                using = skill.running;
                usingUntil = tick + (int) (skill.seconds * 20);
            }
        mistaken = null;
        slip = null;
        // The change goes round evenly: as many uses as it still pays for, over what is left of the middle.
        double uses = cheapestInMiddle == 0 ? 0 : Math.max(0, Math.floor(change / cheapestInMiddle));
        nextInMiddle = tick + Math.max(lasts, (int) (toFinal(runner) * 20 / (uses + 1)));
    }

    // ---- the final leg

    @Nullable
    private Skill inFinalLeg(RaceSkills.User user, double points, List<Skill> usable, RandomSource random) {
        RaceRunner runner = user.runner();
        kept = points;
        change = 0;
        if (usable.isEmpty() || startsTooLate && runner.phase() != RacePhase.LAST_SPURT)
            return null;
        double seconds = Math.min((runner.layout().distance() - runner.progress()) / runner.fullSpeed(RacePhase.FINAL) / quicker, stringTakes(runner));
        double all = points + backInTime(seconds), running = runner.boosts().speedTicks() / 20.0;
        // Her own skill first, if the rest of the way is still paid for.
        for (Skill skill : usable)
            if (skill.option.own && skill.option.active.kind() != Kind.HINDER && worthIt(user, skill) && covers(seconds - Math.max(running, skill.seconds), all - skill.cost()))
                return skill;
        Skill best = pick(faster(runner, usable), skill -> covers(seconds - Math.max(running, skill.seconds), all - skill.cost()), running == 0, random);
        if (best != null)
            return best;
        List<Skill> others = usable.stream().filter(skill -> skill.level == 0 && worthIt(user, skill)).toList();
        if (others.isEmpty())
            return null;
        // Only with points she has no better use for: speed to the finish, or the next time it can be had, and what is still to come.
        double speed = lasting ? bill(seconds - running, all) : running >= seconds ? 0 : string.stream().mapToInt(Skill::cost).min().orElse(0);
        for (Skill skill : others) {
            // Galaxy Destroyer is for the very end: nothing comes after it.
            double toCome = skill.option.active.kind() == Kind.SURGE ? 0 : promised.stream().filter(other -> other.option != skill.option && (other.option.own || other.option.active.kind() == Kind.SURGE))
                    .mapToInt(Skill::cost).sum();
            if (all - speed - toCome >= skill.cost())
                return skill;
        }
        return null;
    }

    /** Whether a skill does anything for her right now in the final leg. */
    private boolean worthIt(RaceSkills.User user, Skill skill) {
        RaceRunner runner = user.runner();
        return switch (skill.option.active.kind()) {
            case SPEED -> skill.level > 0 ? !faster(runner, List.of(skill)).isEmpty() : skill.blocks > 0 || skill.legs > 0 || runner.releasing();
            case REST -> saves(runner, skill) > 0;
            case HINDER -> threatened(user, skill);
            case CHARGE -> runner.releasing();
            case SURGE -> runner.sprinting() && runner.heldTicks() == 0
                    && runner.layout().distance() - runner.progress() <= runner.speed() * SURGE_BEFORE;
        };
    }

    // ---- before it

    @Nullable
    private Skill before(RaceSkills.User user, RaceAi.Doing doing, double points, List<Skill> usable, RandomSource random) {
        RaceRunner runner = user.runner();
        double toFinal = toFinal(runner);
        double then = points + regen * toFinal;
        if (tick >= fullUntil) {
            double seconds = stringTakes(runner);
            full = Math.max(0, bill(seconds, Double.MAX_VALUE) - backInTime(seconds))
                    + promised.stream().mapToInt(Skill::cost).sum();
            fullUntil = tick + 20;
        }
        kept = Math.min(full, share * max) * (keepsTooLittle ? TOO_LITTLE : 1);
        change = then - kept;
        for (Skill skill : usable)
            if (skill.option.active.kind() == Kind.CHARGE && runner.phase() == RacePhase.MIDDLE
                    && runner.layout().finalFrom() - runner.progress() <= runner.speed() * CHARGE_BEFORE)
                return skill;
        for (Skill skill : usable)
            if (skill.option.active.kind() == Kind.REST && (!restsTooLate || toFinal <= LAST_CHANCE) && pays(runner, skill, toFinal, points))
                return skill;
        List<Skill> paid = usable.stream().filter(skill -> change >= skill.cost()).toList();
        if (paid.isEmpty())
            return null;
        for (Skill skill : paid)
            if (switch (skill.option.active.kind()) {
                case HINDER -> (skill.early || skill.onlyBeforeTheFinalLeg()) && runner.phase() == RacePhase.MIDDLE && threatened(user, skill)
                        && pays(runner, skill, toFinal, points);
                // On top of a speed skill.
                case SPEED -> skill.level == 0 && (skill.blocks > 0 ? pays(runner, skill, toFinal, points) : skill.onlyBeforeTheFinalLeg());
                default -> false;
            })
                return skill;
        List<Skill> faster = faster(runner, paid);
        // Her own skill has its moment, now or never; so does one for the opening.
        for (Skill skill : faster)
            if (skill.option.own || skill.option.active.when() == When.OPENING)
                return skill;
        if (faster.isEmpty())
            return null;
        if (!spendsAtOnce && (front || !CATCHING_UP.contains(doing))) {
            if (tick < nextInMiddle || doing == RaceAi.Doing.EASE)
                return null;
            // The others leave alone what the final leg can use.
            double spare = then - Math.min(full, max);
            if (!front)
                faster = faster.stream().filter(skill -> spare >= skill.cost()).toList();
        }
        return pick(faster, skill -> Math.ceil(toFinal / skill.seconds) * skill.cost() <= change, runner.boosts().speedLevel() == 0, random);
    }

    /**
     * Whether to use a skill for stamina or full speed out of her change now, or to hinder somebody: not what skills that bring her more for
     * their points still need until the final leg. With all her points there she may as well: she'd get none back.
     */
    private boolean pays(RaceRunner runner, Skill use, double toFinal, double points) {
        Kind kind = use.option.active.kind();
        double saves = kind == Kind.HINDER ? 0 : saves(runner, use);
        if (change < use.cost() || saves <= 0 && kind != Kind.HINDER)
            return false;
        if (points >= max)
            return true;
        double better = skills.stream()
                .filter(skill -> skill.level > 0 && skill.option.active.when().span() != Span.FINAL && !runner.usedUp(skill.option.id)
                        && skill.yield() > saves / use.cost())
                .mapToDouble(skill -> Math.ceil(toFinal / skill.seconds) * skill.cost()).max().orElse(0);
        // Nor what she'll need to get stamina back with.
        if (kind != Kind.REST && RaceAi.arrivesWith(runner) < runner.stats().lowLine())
            better += skills.stream().filter(skill -> skill.option.active.kind() == Kind.REST && skill.onlyBeforeTheFinalLeg()).mapToInt(Skill::cost).sum();
        return change - better >= use.cost();
    }

    // ---- weighing

    /**
     * The strongest one that leaves points enough; if none does, the one that gives most for its points.
     *
     * @param anyway whether to use one even though the points won't last: not while something is running that she'd cut short
     */
    @Nullable
    private Skill pick(List<Skill> from, Predicate<Skill> leavesEnough, boolean anyway, RandomSource random) {
        mistaken = null;
        List<Skill> best = from.stream().filter(leavesEnough)
                .sorted(Comparator.comparingDouble((Skill skill) -> -skill.strength).thenComparingInt(Skill::cost)).toList();
        if (best.isEmpty() && anyway)
            best = from.stream().sorted(Comparator.comparingDouble(skill -> -skill.yield())).toList();
        if (best.size() < 2)
            return best.isEmpty() ? null : best.getFirst();
        if (slip == null)
            slip = random.nextDouble() >= right;
        mistaken = slip ? best.get(1).option : null;
        return best.get(slip ? 1 : 0);
    }

    /** What the best string of speed skills these points pay for takes, for this many seconds of the final leg. */
    private double bill(double seconds, double points) {
        double spent = 0;
        while (seconds > 0) {
            Skill next = null;
            boolean lasting = false;
            for (Skill skill : string) {
                double left = points - spent - skill.cost();
                if (left < 0)
                    continue;
                boolean lasts = covers(seconds - skill.seconds, left);
                if (next == null || lasts && !lasting || lasts == lasting && (lasts
                        ? skill.strength > next.strength || skill.strength == next.strength && total(skill, seconds) < total(next, seconds) : skill.yield() > next.yield())) {
                    next = skill;
                    lasting = lasts;
                }
            }
            if (next == null)
                break;
            spent += next.cost();
            seconds -= next.seconds;
        }
        return spent;
    }

    /** Points that come back within these seconds soon enough to be used: the last use is a while before the end. */
    private double backInTime(double seconds) {
        return regen * Math.max(0, seconds - shortest);
    }

    /** What this many seconds of speed take, beginning with a skill, the cheapest way. */
    private int total(Skill skill, double seconds) {
        return skill.cost() + cheapest[Mth.clamp((int) Math.ceil(seconds - skill.seconds), 0, LONGEST - 1)];
    }

    /** Whether these points last for this many seconds of speed without a break. */
    private boolean covers(double seconds, double points) {
        return seconds <= 0 ? points >= 0 : lasting && points >= cheapest[Math.min((int) Math.ceil(seconds), LONGEST - 1)];
    }

    /** Those that would do more for her than what is running now, with nobody in her way. */
    private List<Skill> faster(RaceRunner runner, List<Skill> usable) {
        int now = runner.boosts().speedLevel();
        double least = tick < usingUntil ? using : 0;
        if (runner.heldTicks() > 0 || runner.exhausted() || tick < settledUntil)
            return List.of();
        return usable.stream().filter(skill -> skill.level > now && skill.strength > least).toList();
    }

    /** Seconds a skill for stamina or full speed saves her with all it brings; 0 if the stamina doesn't fit in. That counts if at least half of it would be of use before the finish. */
    private static double saves(RaceRunner runner, Skill skill) {
        if (runner.staminaFraction() + skill.rest > 1)
            return 0;
        double arrives = RaceAi.arrivesWith(runner);
        double rested = arrives + skill.rest / 2 > runner.stats().lowLine() ? 0
                : RaceAi.lostForStamina(runner, arrives) - RaceAi.lostForStamina(runner, arrives + skill.rest);
        double legs = Math.min(skill.legs, runner.roomToSave()) * UmapyoiConfig.RACE_CHARGE_BLOCKS.get();
        return rested + (skill.blocks + legs) / runner.fullSpeed(RacePhase.FINAL) - skill.loses;
    }

    private boolean threatened(RaceSkills.User user, Skill skill) {
        double reach = skill.option.active.reach();
        return (hindersAnybody ? user.near(reach) : user.rivals(reach)) > 0;
    }

    /** Seconds of the final leg her string of speed skills is for. */
    private double stringTakes(RaceRunner runner) {
        return string.stream().mapToDouble(skill -> finalLeg(runner, skill.option.active.when())).max().orElse(0) / quicker;
    }

    /** Seconds the final leg takes, about; for a skill kept to the last straight, only that. */
    private static double finalLeg(RaceRunner runner, When when) {
        RaceLayout layout = runner.layout();
        double from = when == When.LAST_STRAIGHT ? Math.max(layout.finalFrom(), layout.finalStraightFrom()) : layout.finalFrom();
        return (layout.distance() - from) / runner.fullSpeed(RacePhase.FINAL);
    }

    /** Seconds until the final leg, about. */
    private static double toFinal(RaceRunner runner) {
        return Math.max(0, runner.layout().finalFrom() - runner.progress()) / (runner.fullSpeed(RacePhase.MIDDLE) * UmapyoiConfig.RACE_CRUISE_RATIO.get());
    }
}
