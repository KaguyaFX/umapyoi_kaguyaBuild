package net.tracen.umapyoi.race;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.events.SkillEvent;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.CustomSkill.Limit;
import net.tracen.umapyoi.registry.skills.CustomSkill.Moment;
import net.tracen.umapyoi.registry.skills.RaceOnlySkill;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.umadata.UmaDataBasicStatus;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Position;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * What the Umamusume skills do in a race. A runner's skills give no Minecraft effects there: each has a
 * race version that changes the race's own numbers ({@link RaceBoosts}, stamina, saving up), and an active
 * one can only be used at certain points of the race. The action points it costs are the skill's own, the
 * same as anywhere. After use a skill rests for as long as it lasts (at least a second). Passive skills
 * work by themselves.
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
public final class RaceSkills {
    /** Blocks around the user that a hindering skill reaches. */
    private static final double REACH = 2.5;
    /** Requiem reaches a little further. */
    private static final double REQUIEM_REACH = 3;
    private static final double CUSTOM_REACH = 4;
    /** Stat levels: C+, B, A and S. */
    private static final int C_PLUS = 10, B = 11, A = 13, S = 15;
    private static final int SPEED = 0, STAMINA = 1, POWER = 2, GUTS = 3, WISDOM = 4;
    /** I Haven't Lost Yet: saved up anywhere at this much of the last runner's rate, and faster in the back half of the final leg. */
    private static final double NEVER_LOST_FLOOR = 0.2, NEVER_LOST_SPEED = 0.4;
    /** Mountaintop: faster in the back 40% of the final leg (from 60% of the field down). */
    private static final double MOUNTAINTOP_SPEED = 0.2;
    private static final int MOUNTAINTOP_FROM = 60;
    /** Highlander and what it grows into: times the speed an uphill takes and times the extra stamina it costs. */
    private static final double CLIMBER_SPEED = 0.5, CLIMBER_DRAIN = 0.75;
    private static final double IMPULSE_SPEED = 0.05, IMPULSE_RELEASE = 0.2, IMPULSE_LASTING = 1.1, IMPULSE_EARLY_DRAIN = 1.10;
    private static final double MALACCLIMATIZATION_SPEED = -1.0;
    private static final double AMAZING_FAVOURITE_SPEED = -0.2;
    private static final double DECOMPENSATION_DRAIN = 1.5, DECOMPENSATION_CRUISE_DRAIN = 0.01;

    private RaceSkills() {
    }

    /**
     * One race effect: what it is, how much, the conditions a passive skill's effect holds under, and other notes.
     * Harmful means bad for the runner using the skill.
     */
    public record Line(@Nullable RaceEffectsPayload.Kind icon, Component label, Component value, List<Component> conditions,
            List<Component> notes, boolean harmful) {
        private Line(@Nullable RaceEffectsPayload.Kind icon, Component label, Component value, List<Component> notes, boolean harmful) {
            this(icon, label, value, List.of(), notes, harmful);
        }

        private Line withNote(Component note) {
            List<Component> all = new ArrayList<>(notes);
            all.add(note);
            return new Line(icon, label, value, conditions, List.copyOf(all), harmful);
        }
    }

    /** The part of the race in which a skill may be used. */
    public enum Span {
        ALL, OPENING, MIDDLE, FINAL, MIDDLE_FINAL, LAST_40
    }

    /** What a skill does in a race. Active: when it may be used, extra condition, rest; passive: span is ALL, rest 0. */
    public record Card(boolean active, Span span, @Nullable Component condition, int restSeconds, boolean once, List<Line> lines) {
    }

    /** A runner using a skill: what the skill needs to know and do. */
    interface User {
        RaceRunner runner();

        ItemStack soul();

        RaceSetup setup();

        /** On a corner (the final straight isn't one). */
        boolean onCorner();

        /** Hinders everyone else within the hindrance's reach; @return how many */
        int hinder(Hindrance hindrance, Component skill);

        /** How many others are within this many blocks. */
        int near(double reach);
    }

    /** Whether a hindering skill makes them lose touch (save nothing up). */
    enum Touch {
        KEPT, IF_CRUISING, LOST
    }

    /**
     * What a hindering skill does to everyone else further than {@code inner} and within {@code reach}: slows
     * them, and it may make them use more stamina for as long, lose touch for as long, and give the user this
     * share of what they saved up.
     */
    record Hindrance(int level, int ticks, double inner, double reach, double drain, Touch touch, double steal) {
        static Hindrance slow(int level, int ticks) {
            return new Hindrance(level, ticks, 0, REACH, 1, Touch.KEPT, 0);
        }

        void on(RaceRunner runner, RaceSkillInfo skill, int gate) {
            RaceBoosts boosts = runner.boosts();
            boosts.cast(skill, gate, () -> {
                boosts.slow(level, ticks);
                if (drain != 1)
                    boosts.drain(drain, ticks);
                if (touch == Touch.LOST || touch == Touch.IF_CRUISING && !runner.sprinting())
                    boosts.loseTouch(ticks);
                return ticks;
            });
        }
    }

    /** When an active skill may be used. */
    enum When {
        ANY, OPENING, MIDDLE, FINAL, FINAL_STRAIGHT, FINAL_LEG_CORNER, FINAL_MIDDLE_RANKS, FINAL_CORNER, FINAL_MIDDLE_DISTANCE,
        MEDIUM_LONG, SPRINT_MILE, GUTS_ABOVE_A, STAMINA_ABOVE_A, FINAL_SPEED_STAMINA_ABOVE_S, CLOSER_LAST_40, FRONT_MIDDLE, STRAIGHT_ABOVE_LOW_LINE;

        private static final int RANK_FROM = 20, RANK_TO = 60;

        private Span span() {
            return switch (this) {
                case ANY, MEDIUM_LONG, SPRINT_MILE, GUTS_ABOVE_A, STRAIGHT_ABOVE_LOW_LINE -> Span.ALL;
                case OPENING -> Span.OPENING;
                case MIDDLE, FRONT_MIDDLE -> Span.MIDDLE;
                case FINAL, FINAL_STRAIGHT, FINAL_LEG_CORNER, FINAL_MIDDLE_RANKS, FINAL_CORNER, FINAL_MIDDLE_DISTANCE, FINAL_SPEED_STAMINA_ABOVE_S -> Span.FINAL;
                case STAMINA_ABOVE_A -> Span.MIDDLE_FINAL;
                case CLOSER_LAST_40 -> Span.LAST_40;
            };
        }

        @Nullable
        private Component condition() {
            String key = "tooltip.umapyoi.skill_book.when." + name().toLowerCase(Locale.ROOT);
            return switch (this) {
                case ANY, MIDDLE, FINAL -> null;
                case OPENING -> label(Moment.OPENING);
                case FINAL_STRAIGHT -> label(Moment.FINAL_STRAIGHT);
                case FINAL_LEG_CORNER -> label(Moment.FINAL_CORNER);
                case FINAL_MIDDLE_RANKS -> Component.translatable(key, RANK_FROM, RANK_TO);
                default -> Component.translatable(key);
            };
        }

        boolean holds(User user) {
            RaceRunner runner = user.runner();
            RacePhase phase = runner.phase();
            boolean last = finalLeg(phase);
            if (!possible(user.soul(), runner.stats().style(), user.setup().category()))
                return false;
            return switch (this) {
                case ANY, MEDIUM_LONG, SPRINT_MILE, GUTS_ABOVE_A -> true;
                case OPENING -> phase == RacePhase.OPENING;
                case FINAL_STRAIGHT -> last && !user.onCorner();
                case MIDDLE, FRONT_MIDDLE -> phase == RacePhase.MIDDLE;
                case FINAL, FINAL_MIDDLE_DISTANCE, FINAL_SPEED_STAMINA_ABOVE_S -> last;
                case FINAL_MIDDLE_RANKS -> last && runner.rank() >= order(runner.field(), RANK_FROM)
                        && runner.rank() <= order(runner.field(), RANK_TO);
                case FINAL_CORNER, FINAL_LEG_CORNER -> last && user.onCorner();
                case STAMINA_ABOVE_A -> phase != RacePhase.OPENING;
                case CLOSER_LAST_40 -> runner.progress() >= runner.layout().distance() * 0.6;
                // on a straight, not below the low line at that moment
                case STRAIGHT_ABOVE_LOW_LINE -> !user.onCorner() && runner.staminaFraction() >= runner.stats().lowLine();
            };
        }

        private boolean possible(ItemStack soul, Position style, Distance category) {
            return fits(category) && switch (this) {
                case GUTS_ABOVE_A -> UmaSoulUtils.getProperty(soul).guts() >= A;
                case STAMINA_ABOVE_A -> UmaSoulUtils.getProperty(soul).stamina() >= A;
                case FINAL_SPEED_STAMINA_ABOVE_S -> {
                    UmaDataBasicStatus stats = UmaSoulUtils.getProperty(soul);
                    yield stats.speed() >= S && stats.stamina() >= S;
                }
                case CLOSER_LAST_40 -> closer(style);
                case FRONT_MIDDLE -> !closer(style);
                default -> true;
            };
        }

        /** Whether a race of this length is one for it at all. */
        boolean fits(Distance category) {
            return switch (this) {
                case FINAL_MIDDLE_DISTANCE -> category == Distance.MEDIUM;
                case MEDIUM_LONG, FINAL_CORNER -> category == Distance.MEDIUM || category == Distance.LONG;
                case SPRINT_MILE -> category == Distance.SPRINT || category == Distance.MILE;
                case FINAL_SPEED_STAMINA_ABOVE_S -> category != Distance.LONG;
                default -> true;
            };
        }

        /** Why it can't be used now. */
        MutableComponent why(Component skill, User user) {
            String key = "umapyoi.race.skill.when." + name().toLowerCase(Locale.ROOT);
            if (this == OPENING || this == FINAL_STRAIGHT || this == FINAL_LEG_CORNER)
                return Component.translatable("umapyoi.race.skill.requires", skill, condition());
            if (this == FINAL_MIDDLE_RANKS) {
                int field = user.runner().field();
                return Component.translatable(key, skill, order(field, RANK_FROM), order(field, RANK_TO));
            }
            return Component.translatable(key, skill);
        }
    }

    /** An active skill's race version. */
    record Active(When when, List<Step> steps, Kind kind, double reach, List<Limit> limits) {
        boolean possible(Start start) {
            return when.possible(start.soul(), start.style(), start.setup().category())
                    && limits.stream().allMatch(limit -> fits(limit, start.setup().category()));
        }

        boolean holds(User user) {
            return when.holds(user) && unmet(user) == null;
        }

        @Nullable
        private Limit unmet(User user) {
            RaceRunner runner = user.runner();
            for (Limit limit : limits) {
                boolean met = switch (limit) {
                    case SPRINT, MILE, MEDIUM, LONG -> fits(limit, user.setup().category());
                    case FRONT -> runner.rank() <= order(runner.field(), 33);
                    case MIDDLE_PACK -> runner.rank() > order(runner.field(), 33) && runner.rank() <= order(runner.field(), 67);
                    case BACK -> runner.rank() > order(runner.field(), 67);
                    case STAMINA_HIGH -> !BELOW_HALF.holds(user);
                    case STAMINA_LOW -> BELOW_HALF.holds(user);
                    case NEAR -> user.near(2) > 0;
                    case TIRING, STUMBLE -> true;
                };
                if (!met)
                    return limit;
            }
            return null;
        }

        @Nullable
        MutableComponent refusal(Component name, User user) {
            if (!when.holds(user))
                return when.why(name, user);
            Limit limit = unmet(user);
            return limit == null ? null : Component.translatable("umapyoi.race.skill.requires", name, label(limit));
        }

        private static boolean fits(Limit limit, Distance category) {
            return limit.kind != CustomSkill.Kind.DISTANCE || Distance.valueOf(limit.name()) == category;
        }

        int apply(User user, ResourceLocation id) {
            user.runner().used(id);
            return user.runner().boosts().cast(RaceSkillInfo.of(user.soul(), id), 0, () -> {
                int lasts = 0;
                for (Step step : steps)
                    lasts = Math.max(lasts, step.apply(user));
                return lasts;
            });
        }
    }

    /** One part of a skill, in the race and in the book. */
    private interface Step {
        /** @return how long it lasts, in ticks (0 = all at once) */
        int apply(User user);

        /** How long it lasts at base values, in ticks (for the book). */
        int lasts();

        void describe(List<Line> out);
    }

    private record Action(int lasts, ToIntFunction<User> run, Consumer<List<Line>> description) implements Step {
        @Override
        public int apply(User user) {
            return run.applyAsInt(user);
        }

        @Override
        public void describe(List<Line> out) {
            description.accept(out);
        }
    }

    private record Scaled(int base, int stat, int[] at, int[] values) {
        static Scaled of(int n) {
            return new Scaled(n, -1, new int[0], new int[0]);
        }

        int value(User user) {
            if (at.length == 0)
                return base;
            int grade = RaceSkills.stat(user, stat);
            for (int i = at.length - 1; i >= 0; i--)
                if (grade >= at[i])
                    return values[i];
            return base;
        }

        /** One note for all its steps: "power B / A or higher: II / III". */
        void describe(List<Component> notes, IntFunction<?> format) {
            if (at.length == 0)
                return;
            Object grades = grade(at[0]), changed = format.apply(values[0]);
            for (int i = 1; i < at.length; i++) {
                grades = Component.translatable("tooltip.umapyoi.skill_book.or", grades, grade(at[i]));
                changed = Component.translatable("tooltip.umapyoi.skill_book.or", changed, format.apply(values[i]));
            }
            notes.add(text("scaled", statName(stat), grades, changed));
        }
    }

    private record Check(Predicate<User> test, String key) {
        boolean holds(User user) {
            return test.test(user);
        }

        Component description() {
            return text("check." + key);
        }
    }

    private static final Check FINAL_LEG = new Check(user -> finalLeg(user.runner().phase()), "final_leg");
    private static final Check BELOW_HALF = new Check(user -> user.runner().staminaFraction() < 0.5, "below_half");
    private static final Check STRAIGHT = new Check(user -> !user.onCorner(), "straight");

    /** How a computer runner picks a good moment for a skill. */
    enum Kind {
        SPEED, REST, HINDER, CHARGE, SURGE
    }

    /** What can be known about a runner before the gates open. */
    record Start(ItemStack soul, RaceSetup setup, Position style, Aptitude[] styles, boolean favourite) {
        static Start of(ItemStack soul, RaceSetup setup, Level level, boolean favourite) {
            return new Start(soul, setup, RaceStyle.of(soul, level), RaceStyle.aptitudes(soul, level), favourite);
        }

        static Start of(RaceRunner runner, ItemStack soul) {
            return new Start(soul, runner.setup(), runner.stats().style(), runner.styles(), runner.favourite);
        }

        /** Whether she can meet the skill's requirements at some point in this race. */
        boolean usable(ResourceLocation id) {
            Active active = active(soul, id);
            Definition definition = DEFINITIONS.get(id);
            if ((active == null && definition == null) || !setup.twists().allows(soul, id))
                return false;
            if (active != null)
                return active.possible(this) && UmaSkillUtils.actionPoints(soul, id) <= UmaSoulUtils.getMaxActionPoint(soul);
            return definition.grants.stream().allMatch(grant -> grant.when().holds(this))
                    && definition.ongoing.stream().allMatch(effect -> effect.when().holds(this));
        }
    }

    /** A passive condition's requirements at the draw and its checks during the race. */
    private record Cond(Predicate<Start> test, Predicate<RaceRunner> during, List<Component> text) {
        Cond(Predicate<Start> test, List<Component> text) {
            this(test, runner -> true, text);
        }

        boolean holds(Start start) {
            return test.test(start);
        }

        Cond and(Cond other) {
            List<Component> joined = new ArrayList<>(text);
            joined.addAll(other.text);
            return new Cond(test.and(other.test), during.and(other.during), List.copyOf(joined));
        }
    }

    private static final Cond ALWAYS = new Cond(start -> true, List.of());

    private record Amount(double base, @Nullable Cond better, double betterValue) {
        static Amount of(double value) {
            return new Amount(value, null, 0);
        }

        double value(Start start) {
            return better != null && better.holds(start) ? betterValue : base;
        }
    }

    /** A bonus for the whole race when its condition holds at the start. */
    private record Grant(Bonus bonus, Cond when, Amount amount) {
        Line describe() {
            return switch (bonus) {
                case SPEED -> line(RaceEffectsPayload.Kind.FLAT, "flat", RaceSkills::bps, amount.base() < 0);
                case CHARGE_FLOOR -> line(RaceEffectsPayload.Kind.CHARGE, "charge_floor", RaceSkills::percent, false);
                case DRAIN -> line(RaceEffectsPayload.Kind.DRAIN, "drain", RaceSkills::times, true);
                case CRUISE_DRAIN -> line(RaceEffectsPayload.Kind.DRAIN, "cruise_drain", RaceSkills::percent, true);
                case RELEASE -> line(RaceEffectsPayload.Kind.RELEASE, "release", RaceSkills::bps, false);
                case LASTING -> line(RaceEffectsPayload.Kind.LASTING, "lasting", RaceSkills::times, false);
                case EARLY_DRAIN -> line(RaceEffectsPayload.Kind.DRAIN, "early_drain", RaceSkills::times, true);
                case UPHILL_SPEED -> line(RaceEffectsPayload.Kind.UPHILL, "uphill_speed", RaceSkills::times, false);
                case UPHILL_DRAIN -> line(RaceEffectsPayload.Kind.DRAIN, "uphill_drain", RaceSkills::times, false);
            };
        }

        private Line line(RaceEffectsPayload.Kind icon, String label, DoubleFunction<Component> format, boolean harmful) {
            Line line = new Line(icon, text(label), format.apply(amount.base()), when.text(), List.of(), harmful);
            if (amount.better() == null)
                return line;
            Component condition = ComponentUtils.formatList(amount.better().text(), ComponentUtils.DEFAULT_SEPARATOR, note -> note);
            return line.withNote(text("better", condition, format.apply(amount.betterValue())));
        }
    }

    /** What changes while a condition holds. */
    private enum Change {
        CHARGE, SPEED
    }

    /** A bonus checked again each tick, including its phase and position conditions. */
    private record Ongoing(Change change, double amount, Cond when) {
        Line describe() {
            return switch (change) {
                case CHARGE -> new Line(RaceEffectsPayload.Kind.CHARGE, text("charge"), times(amount), when.text(), List.of(), false);
                case SPEED -> new Line(RaceEffectsPayload.Kind.FLAT, text("flat"), bps(amount), when.text(), List.of(), amount < 0);
            };
        }
    }

    /** One skill's race effects and whether it is in the ordinary draw. */
    private static final class Definition {
        @Nullable
        private Active active;
        private final List<Grant> grants = new ArrayList<>();
        private final List<Ongoing> ongoing = new ArrayList<>();
        private boolean common;

        Definition common() {
            common = true;
            return this;
        }

        void active(When when, Kind kind, Step... steps) {
            double reach = kind == Kind.HINDER && steps[0] instanceof Hindering(Hindrance h) ? h.reach() : 0;
            active = new Active(when, List.of(steps), kind, reach, List.of());
        }

        Definition passive(Bonus bonus, Cond when, Amount amount) {
            grants.add(new Grant(bonus, when, amount));
            return this;
        }

        Definition passive(Bonus bonus, Cond when, double amount) {
            return passive(bonus, when, Amount.of(amount));
        }

        Definition passive(Bonus bonus, double amount) {
            return passive(bonus, ALWAYS, amount);
        }

        Definition climber() {
            return passive(Bonus.UPHILL_SPEED, CLIMBER_SPEED).passive(Bonus.UPHILL_DRAIN, CLIMBER_DRAIN);
        }

        Definition ongoing(Change change, double amount, Cond when) {
            ongoing.add(new Ongoing(change, amount, when));
            return this;
        }
    }

    private static final Map<ResourceLocation, Definition> DEFINITIONS = new LinkedHashMap<>();

    private static Definition define(ResourceLocation id) {
        Definition definition = new Definition();
        DEFINITIONS.put(id, definition);
        return definition;
    }

    static {
        define(UmaSkillRegistry.BASIC_PACE.getId()).active(When.MIDDLE, Kind.SPEED,
                speed(1, new Scaled(10, WISDOM, new int[] { C_PLUS }, new int[] { 12 })));
        define(UmaSkillRegistry.LAST_LEG.getId()).common().active(When.FINAL, Kind.SPEED, speed(byPower(1), 5));
        define(UmaSkillRegistry.HEART_AND_SOUL.getId()).active(When.FINAL, Kind.SPEED, speed(byPower(2), 5));
        define(UmaSkillRegistry.RAPID.getId()).common().active(When.ANY, Kind.SPEED, when(FINAL_LEG, rest(0.03)), speed(1, 6));
        define(UmaSkillRegistry.DIVINE_SPEED.getId()).active(When.ANY, Kind.SPEED, when(FINAL_LEG, rest(0.03)), speed(2, 8));
        define(UmaSkillRegistry.LOW_HEALTH_BUFF.getId()).common().active(When.FINAL_MIDDLE_RANKS, Kind.SPEED, speed(1, 10));
        define(UmaSkillRegistry.ADV_LOWHEALTH_BUFF.getId()).active(When.FINAL_MIDDLE_RANKS, Kind.SPEED, speed(2, 10));
        define(UmaSkillRegistry.TOP_UMAMUSUME.getId()).active(When.FINAL_CORNER, Kind.SPEED, accel(1.5, 5), speed(5, 5));
        define(UmaSkillRegistry.DEEP_BREATHS.getId()).common().active(When.MIDDLE, Kind.REST, rest(0.05));
        define(UmaSkillRegistry.COOLDOWN.getId()).active(When.MIDDLE, Kind.REST, rest(0.10));
        define(UmaSkillRegistry.NUTRITIONAL_SUPPLEMENTS.getId()).common().active(When.MIDDLE, Kind.REST, rest(0.07), slowSelf(1, 5));
        define(UmaSkillRegistry.BIG_EATER.getId()).active(When.MIDDLE, Kind.REST, rest(0.12), slowSelf(1, 6));
        define(UmaSkillRegistry.LOW_HEALTH_HEAL.getId()).common().active(When.FINAL_MIDDLE_DISTANCE, Kind.SPEED, rest(0.03), speed(1, 5));
        define(UmaSkillRegistry.ADV_LOWHEALTH_HEAL.getId()).active(When.FINAL_MIDDLE_DISTANCE, Kind.SPEED, rest(0.05), speed(1, 6));
        define(UmaSkillRegistry.TETHER.getId()).common().active(When.ANY, Kind.HINDER, hinder(Hindrance.slow(1, 5 * 20)));
        define(UmaSkillRegistry.DOMINATOR.getId()).active(When.ANY, Kind.HINDER, hinder(Hindrance.slow(1, 8 * 20)));
        // The zodiac cups' computer runners. A little more saved up at once; in the final leg what was saved is used
        // faster and goes further. A runner low on stamina gets some back.
        define(UmaSkillRegistry.CONQUEROR_OF_STARS.getId()).active(When.MEDIUM_LONG, Kind.CHARGE,
                when(BELOW_HALF, rest(0.15)), refill(0.10), release(0.35, 15), lasting(1.3, 15));
        // A quarter of the stamina at once, though never below half (where the speed bonus starts to fall), then six
        // seconds faster that cost none (less faster if already below half).
        define(UmaSkillRegistry.GALAXY_DESTROYER.getId()).active(When.SPRINT_MILE, Kind.SURGE,
                either(BELOW_HALF, flat(0.15, 6), flat(0.3, 6)), spendDownTo(0.25, 0.5), free(6));
        // From the Brink evolved: stamina back and speed II, and for as long the speed bonus doesn't fall below half stamina.
        define(UmaSkillRegistry.TRINITAS.getId()).active(When.STAMINA_ABOVE_A, Kind.SPEED,
                rest(0.10), keepBonus(6), speed(2, 6));
        // Prepared to Die evolved: speed V at 1.70 times the stamina, over at once if she runs out.
        define(UmaSkillRegistry.DETERMINATION.getId()).active(When.FINAL_SPEED_STAMINA_ABOVE_S, Kind.SPEED,
                drainUntilSpent(1.70, 7), speedUntilSpent(5, 7));
        // Dominator evolved: further, harder, and it wears them out; anyone just cruising loses touch.
        define(UmaSkillRegistry.REQUIEM.getId()).active(When.GUTS_ABOVE_A, Kind.HINDER,
                hinder(new Hindrance(2, 5 * 20, 0, REQUIEM_REACH, 1.10, Touch.IF_CRUISING, 0)));
        // For late surgers and end closers, from 40% to go: every action point left gone; full speed rises
        // by 0.05 every half second for two minutes, with no top yet, but acceleration is at 0.4 times, so
        // power decides who keeps up; what was saved is used 0.1 faster and goes further.
        define(UmaSkillRegistry.BLUESHIFT.getId()).active(When.CLOSER_LAST_40, Kind.SPEED,
                allActionPoints(), ramp(0.15, 0.05 / 10, 120), accel(0.4, 120), release(0.1, 120), lasting(1.2, 120));
        // Straightaway Adept: speed I on a straight.
        define(UmaSkillRegistry.STRAIGHTAWAY_ADEPT.getId()).active(When.STRAIGHT_ABOVE_LOW_LINE, Kind.SPEED, speed(1, 5));
        // Beeline Burst: speed II on a straight, and speed I for four seconds more if still on one when it ends.
        define(UmaSkillRegistry.BEELINE_BURST.getId()).active(When.STRAIGHT_ABOVE_LOW_LINE, Kind.SPEED,
                speed(2, 5), later(5, STRAIGHT, speed(1, 4)));
        // For runaways, front runners and pace chasers, mid-race: those within 2 blocks slowed and a quarter of what they
        // saved up taken; those 2 to 4.5 blocks away slowed more and out of touch.
        define(UmaSkillRegistry.REDSHIFT.getId()).active(When.FRONT_MIDDLE, Kind.SPEED,
                hinder(new Hindrance(1, 3 * 20, 0, 2, 1, Touch.KEPT, 0.25)),
                hinder(new Hindrance(2, 5 * 20, 2, 4.5, 1, Touch.LOST, 0)));

        define(UmaSkillRegistry.TURF_RUNNER.getId()).common().passive(Bonus.SPEED, surface(Surface.TURF), 0.05);
        define(UmaSkillRegistry.DIRT_RUNNER.getId()).common().passive(Bonus.SPEED, surface(Surface.DIRT), 0.05);
        Cond heldBack = heldBack(70);
        define(UmaSkillRegistry.SERENE.getId()).common().ongoing(Change.CHARGE, 1.05, heldBack);
        define(UmaSkillRegistry.STEEL_WILL.getId()).ongoing(Change.CHARGE, 1.10, heldBack);
        define(UmaSkillRegistry.INQUISITIVE_MIND.getId()).passive(Bonus.SPEED, stat(SPEED, S),
                new Amount(0.2, stat(WISDOM, S), 0.3));
        define(UmaSkillRegistry.MOUNTAIN_CLIMBER.getId()).climber();
        // I Haven't Lost Yet: faster in the back half of the final leg, until she's in the front half.
        define(UmaSkillRegistry.HAVENT_LOST_YET.getId()).climber()
                .passive(Bonus.CHARGE_FLOOR, speedAndGuts(S), NEVER_LOST_FLOOR)
                .ongoing(Change.SPEED, NEVER_LOST_SPEED, finalBack(50).and(speedAndGuts(S)));
        // Mountaintop: a little of that, further back, with speed and guts at A or better.
        define(UmaSkillRegistry.MOUNTAINTOP.getId()).climber().ongoing(Change.SPEED, MOUNTAINTOP_SPEED,
                finalBack(MOUNTAINTOP_FROM).and(speedAndGuts(A)));
        Cond turfCloser = surface(Surface.TURF).and(closer());
        define(UmaSkillRegistry.IMPULSE.getId())
                .passive(Bonus.SPEED, turfCloser, IMPULSE_SPEED)
                .passive(Bonus.RELEASE, turfCloser, IMPULSE_RELEASE)
                .passive(Bonus.LASTING, turfCloser, IMPULSE_LASTING)
                .passive(Bonus.EARLY_DRAIN, turfCloser, IMPULSE_EARLY_DRAIN);
        define(UmaSkillRegistry.MALACCLIMATIZATION.getId()).passive(Bonus.SPEED, MALACCLIMATIZATION_SPEED);
        define(UmaSkillRegistry.DECOMPENSATION.getId())
                .passive(Bonus.DRAIN, DECOMPENSATION_DRAIN)
                .passive(Bonus.CRUISE_DRAIN, DECOMPENSATION_CRUISE_DRAIN);
        define(UmaSkillRegistry.AMAZING_FAVOURITE.getId()).passive(Bonus.SPEED,
                new Cond(Start::favourite, List.of(text("cond.favourite"))), AMAZING_FAVOURITE_SPEED);
    }

    /** The race effects shown in the book, or null for a skill without a race definition. */
    @Nullable
    public static Card card(ResourceLocation skill) {
        return card(ItemStack.EMPTY, skill);
    }

    @Nullable
    public static Card card(ItemStack soul, ResourceLocation skill) {
        List<Line> lines = new ArrayList<>();
        Active active = active(soul, skill);
        if (active != null) {
            int lasts = 0;
            for (Step step : active.steps()) {
                step.describe(lines);
                lasts = Math.max(lasts, step.lasts());
            }
            boolean once = UmaSkillRegistry.REGISTRY.get(skill).isOncePerRace();
            Component condition = skill.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()) ? label(CustomSkill.of(soul).moment()) : active.when().condition();
            for (Limit limit : active.limits())
                if (limit.kind != CustomSkill.Kind.PRICE)
                    condition = Component.translatable("tooltip.umapyoi.skill_book.join", condition, label(limit));
            return new Card(true, active.when().span(), condition, once ? 0 : rest(lasts) / 20, once, List.copyOf(lines));
        }
        Definition definition = DEFINITIONS.get(skill);
        if (definition == null)
            return null;
        for (Grant grant : definition.grants)
            lines.add(grant.describe());
        for (Ongoing effect : definition.ongoing)
            lines.add(effect.describe());
        return new Card(false, Span.ALL, null, 0, false, List.copyOf(lines));
    }

    static int rest(int lasts) {
        return Math.max(20, lasts);
    }

    /** Ordinary skills a computer runner may have, in draw order. */
    static List<ResourceLocation> common() {
        List<ResourceLocation> pool = new ArrayList<>();
        DEFINITIONS.forEach((id, definition) -> {
            if (definition.common)
                pool.add(id);
        });
        return pool;
    }

    /** The race version of an active skill, or null if it has none (it may be passive, or do nothing here). */
    @Nullable
    static Active active(ItemStack soul, ResourceLocation skill) {
        if (skill.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()))
            return custom(CustomSkill.of(soul));
        Definition definition = DEFINITIONS.get(skill);
        return definition == null ? null : definition.active;
    }

    /** What a purchase gives, in short: the first of its lines on the card. */
    public static Component value(CustomSkill.Purchase purchase) {
        List<Line> lines = new ArrayList<>();
        bought(purchase).getFirst().describe(lines);
        return lines.getFirst().value();
    }

    /** What the points put into an effect give. One is worth about a block at the line. */
    private static List<Step> bought(CustomSkill.Purchase purchase) {
        int points = purchase.points();
        return switch (purchase.effect()) {
            case SPEED -> List.of(points < 4 ? speed(1, 3 * points) : speed(2, 6));
            // What was saved up is mostly gone by the line: going faster on it alone would only finish it sooner.
            case RELEASE -> List.of(refill(4 * points / 100.0), release(15 * points / 100.0, 8));
            case REST -> List.of(rest(3 * points / 100.0));
            case HINDER -> List.of(switch (points) {
                case 1 -> slowOthers(1, 4);
                case 2 -> slowOthers(1, 8);
                case 3 -> slowOthers(2, 6);
                default -> slowOthers(2, 8);
            });
        };
    }

    /** No inner exclusion, even when two runners are at the same spot. */
    private static Step slowOthers(int level, int seconds) {
        return hinder(new Hindrance(level, seconds * 20, -1, CUSTOM_REACH, 1, Touch.KEPT, 0));
    }

    private static Component label(Limit limit) {
        return Component.translatable("umapyoi.custom_skill.limit." + limit.name().toLowerCase(Locale.ROOT));
    }

    private static Component label(Moment moment) {
        return Component.translatable("umapyoi.custom_skill.moment." + moment.name().toLowerCase(Locale.ROOT));
    }

    private static Active custom(CustomSkill skill) {
        if (skill == CustomSkill.PLAIN)
            return DEFINITIONS.get(UmaSkillRegistry.BASIC_PACE.getId()).active;
        When when = switch (skill.moment()) {
            case ANY -> When.ANY;
            case OPENING -> When.OPENING;
            case MIDDLE -> When.MIDDLE;
            case FINAL -> When.FINAL;
            case FINAL_STRAIGHT -> When.FINAL_STRAIGHT;
            case FINAL_CORNER -> When.FINAL_LEG_CORNER;
        };
        Kind kind = switch (skill.type()) {
            case HEAL -> Kind.REST;
            case HINDER -> Kind.HINDER;
            default -> Kind.SPEED;
        };
        List<Step> steps = new ArrayList<>();
        if (skill.limits().contains(Limit.TIRING))
            steps.add(fixed(0, user -> user.runner().spend(0.015),
                    new Line(RaceEffectsPayload.Kind.DRAIN, label(Limit.TIRING), Component.empty(), List.of(), true)));
        for (CustomSkill.Purchase purchase : skill.effects())
            steps.addAll(bought(purchase));
        if (skill.limits().contains(Limit.STUMBLE)) {
            int delay = steps.stream().mapToInt(Step::lasts).max().orElseThrow();
            Step slow = slowSelf(1, 3);
            steps.add(fixed(0, user -> {
                if (delay == 0)
                    slow.apply(user);
                else
                    user.runner().boosts().then(delay, () -> slow.apply(user));
            }, new Line(RaceEffectsPayload.Kind.SLOW, label(Limit.STUMBLE), Component.empty(), List.of(), true)));
        }
        return new Active(when, List.copyOf(steps), kind, kind == Kind.HINDER ? CUSTOM_REACH : 0, skill.limits());
    }

    static boolean passive(ResourceLocation skill) {
        Definition definition = DEFINITIONS.get(skill);
        return definition != null && definition.active == null;
    }

    /**
     * A position condition in the original game's way: a percentage of the field, turned into a place
     * (rounded) before comparing. 1 = first.
     */
    static int order(int field, int percent) {
        return (int) Math.round(field * percent / 100.0);
    }

    // ---- what they do

    private static int stat(User user, int stat) {
        return UmaSoulUtils.getProperty(user.soul()).toArray()[stat];
    }

    /** Last-leg skills grow with power: one level from B, two from A. */
    private static Scaled byPower(int n) {
        return new Scaled(n, POWER, new int[] { B, A }, new int[] { n + 1, n + 2 });
    }

    private static Step speed(int level, int seconds) {
        return speed(Scaled.of(level), Scaled.of(seconds));
    }

    private static Step speed(int level, Scaled seconds) {
        return speed(Scaled.of(level), seconds);
    }

    private static Step speed(Scaled level, int seconds) {
        return speed(level, Scaled.of(seconds));
    }

    private static Step speed(Scaled level, Scaled seconds) {
        return new Action(seconds.base() * 20, user -> {
            int strength = level.value(user);
            int ticks = seconds.value(user) * 20;
            user.runner().boosts().speed(strength, ticks);
            return ticks;
        }, out -> {
            List<Component> notes = new ArrayList<>();
            level.describe(notes, RaceSkills::roman);
            seconds.describe(notes, n -> text("seconds", n));
            out.add(new Line(RaceEffectsPayload.Kind.SPEED, text("speed"), levelSeconds(level.base(), seconds.base()),
                    List.copyOf(notes), false));
        });
    }

    private static Step fixed(int ticks, Consumer<User> run, Line line) {
        return new Action(ticks, user -> {
            run.accept(user);
            return ticks;
        }, out -> out.add(line));
    }

    private static Step boost(int seconds, ObjIntConsumer<RaceBoosts> run, RaceEffectsPayload.Kind icon, String label,
            Component value, boolean harmful, Component... notes) {
        int ticks = seconds * 20;
        return fixed(ticks, user -> run.accept(user.runner().boosts(), ticks),
                new Line(icon, text(label), value, List.of(notes), harmful));
    }

    private static Step slowSelf(int level, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.slow(level, ticks), RaceEffectsPayload.Kind.SLOW, "slow_self",
                levelSeconds(level, seconds), true);
    }

    private static Step accel(double times, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.accel(times, ticks), RaceEffectsPayload.Kind.ACCEL, "accel",
                text("times_seconds", number(times), seconds), times < 1);
    }

    private static Step flat(double bps, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.flat(bps, ticks), RaceEffectsPayload.Kind.FLAT, "flat",
                text("bps_seconds", signed(bps), seconds), bps < 0);
    }

    private static Step ramp(double from, double perTick, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.ramp(from, perTick, ticks), RaceEffectsPayload.Kind.FLAT, "flat",
                text("bps_seconds", signed(from), seconds), from < 0, text("ramp", number(perTick * 20)));
    }

    private static Step release(double bps, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.release(bps, ticks), RaceEffectsPayload.Kind.RELEASE, "release",
                text("bps_seconds", signed(bps), seconds), false);
    }

    private static Step lasting(double times, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.lasting(times, ticks), RaceEffectsPayload.Kind.LASTING, "lasting",
                text("times_seconds", number(times), seconds), false);
    }

    private static Step refill(double share) {
        return fixed(0, user -> user.runner().addCharge(share),
                new Line(RaceEffectsPayload.Kind.CHARGE, text("refill"), percent(share), List.of(), false));
    }

    private static Step free(int seconds) {
        return boost(seconds, RaceBoosts::free, RaceEffectsPayload.Kind.FREE, "free", text("seconds", seconds), false);
    }

    private static Step keepBonus(int seconds) {
        return boost(seconds, RaceBoosts::keepBonus, RaceEffectsPayload.Kind.KEEP_BONUS, "keep_bonus", text("seconds", seconds), false);
    }

    private static Step speedUntilSpent(int level, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.speedUntilSpent(level, ticks), RaceEffectsPayload.Kind.SPEED, "speed",
                levelSeconds(level, seconds), false, text("until_spent"));
    }

    private static Step drainUntilSpent(double times, int seconds) {
        return boost(seconds, (boosts, ticks) -> boosts.drainUntilSpent(times, ticks), RaceEffectsPayload.Kind.DRAIN, "drain",
                text("times_seconds", number(times), seconds), true, text("until_spent"));
    }

    private static Step rest(double fraction) {
        return fixed(0, user -> user.runner().restore(fraction),
                new Line(RaceEffectsPayload.Kind.STAMINA_BACK, text("rest"), percent(fraction), List.of(), false));
    }

    private static Step spendDownTo(double max, double floor) {
        return fixed(0, user -> {
            RaceRunner runner = user.runner();
            runner.spend(Math.min(max, Math.max(0, runner.staminaFraction() - floor)));
        }, new Line(RaceEffectsPayload.Kind.DRAIN, text("spend"), percent(max), List.of(text("spend_floor", wholePercent(floor))), true));
    }

    private static Step allActionPoints() {
        return fixed(0, user -> UmaSoulUtils.setActionPoint(user.soul(), 0),
                new Line(null, text("all_ap"), Component.empty(), List.of(), true));
    }

    private static Step hinder(Hindrance h) {
        return new Hindering(h);
    }

    private record Hindering(Hindrance h) implements Step {
        @Override
        public int apply(User user) {
            user.hinder(h, user.runner().boosts().skill().name());
            return h.ticks();
        }

        @Override
        public int lasts() {
            return h.ticks();
        }

        @Override
        public void describe(List<Line> out) {
            List<Component> notes = new ArrayList<>();
            notes.add(h.inner() > 0 ? text("reach_ring", number(h.inner()), number(h.reach())) : text("reach", number(h.reach())));
            if (h.drain() != 1)
                notes.add(text("hinder_drain", number(h.drain())));
            if (h.touch() == Touch.LOST)
                notes.add(text("lose_touch"));
            if (h.touch() == Touch.IF_CRUISING)
                notes.add(text("lose_touch_cruising"));
            if (h.steal() > 0)
                notes.add(text("steal", wholePercent(h.steal())));
            out.add(new Line(RaceEffectsPayload.Kind.SLOW, text("hinder"), levelSeconds(h.level(), h.ticks() / 20.0),
                    List.copyOf(notes), false));
        }
    }

    private static void describe(Step step, List<Line> out, IntFunction<Component> note) {
        int first = out.size();
        step.describe(out);
        for (int i = first; i < out.size(); i++)
            out.set(i, out.get(i).withNote(note.apply(i - first)));
    }

    private static Step when(Check check, Step step) {
        return new Action(step.lasts(), user -> check.holds(user) ? step.apply(user) : 0,
                out -> describe(step, out, i -> check.description()));
    }

    private static Step either(Check check, Step yes, Step no) {
        return new Action(no.lasts(), user -> (check.holds(user) ? yes : no).apply(user), out -> {
            List<Line> alternative = new ArrayList<>();
            yes.describe(alternative);
            describe(no, out, i -> text("either", check.description(), alternative.get(i).value()));
        });
    }

    private static Step later(int seconds, Check check, Step step) {
        return new Action(0, user -> {
            user.runner().boosts().then(seconds * 20, () -> {
                if (check.holds(user))
                    step.apply(user);
            });
            return 0;
        }, out -> describe(step, out, i -> text("later", seconds, check.description())));
    }

    private static boolean closer(Position style) {
        return style == Position.LATE_SURGER || style == Position.END_CLOSER;
    }

    static boolean finalLeg(RacePhase phase) {
        return phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("tooltip.umapyoi.skill_book.race." + key, args);
    }

    private static Component statName(int stat) {
        String name = List.of("speed", "stamina", "strength", "guts", "wisdom").get(stat);
        return Component.translatable("gui.umapyoi.phone.stat." + name);
    }

    private static Component grade(int level) {
        return Component.translatable("umastatus.level." + level);
    }

    private static String number(double n) {
        return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
    }

    private static String signed(double n) {
        return (n > 0 ? "+" : "") + number(n);
    }

    private static String roman(int level) {
        return List.of("I", "II", "III", "IV", "V").get(level - 1);
    }

    private static Component levelSeconds(int level, double seconds) {
        return text("level_seconds", roman(level), number(seconds));
    }

    private static Component bps(double bps) {
        return text("bps", signed(bps));
    }

    private static Component times(double times) {
        return text("times", number(times));
    }

    private static String wholePercent(double fraction) {
        return number(Math.round(fraction * 100));
    }

    private static Component percent(double fraction) {
        return text("percent", BigDecimal.valueOf(fraction).movePointRight(2).stripTrailingZeros().toPlainString());
    }

    // ---- who is within reach

    /** Everyone else running and off already within this many blocks of a runner. */
    static List<RaceTraffic.Body> within(Object self, RaceRunner runner, double offset, List<RaceTraffic.Body> everyone, double reach) {
        return everyone.stream().filter(other -> other.who() != self && other.runner().started()
                && Math.hypot(other.progress() - runner.progress(), other.offset() - offset) <= reach).toList();
    }

    /** Slows everyone within reach; players are told who did it. @return how many */
    static int hinder(Object self, RaceRunner runner, double offset, List<RaceTraffic.Body> everyone, Hindrance hindrance,
            int gate, Component by, Component skill) {
        List<RaceTraffic.Body> caught = within(self, runner, offset, everyone, hindrance.reach()).stream()
                .filter(other -> Math.hypot(other.progress() - runner.progress(), other.offset() - offset) > hindrance.inner()).toList();
        for (RaceTraffic.Body other : caught) {
            hindrance.on(other.runner(), runner.boosts().skill(), gate);
            if (hindrance.steal() > 0)
                runner.addCharge(other.runner().takeCharge(hindrance.steal()));
            if (other.who() instanceof ServerPlayer player)
                RaceSession.notice(player, Component.translatable("umapyoi.race.skill.hit", by, skill, number(hindrance.ticks() / 20.0))
                        .withStyle(ChatFormatting.RED));
        }
        return caught.size();
    }

    // ---- passive skills

    public enum Bonus {
        SPEED, CHARGE_FLOOR, DRAIN, CRUISE_DRAIN, RELEASE, LASTING, EARLY_DRAIN, UPHILL_SPEED, UPHILL_DRAIN
    }

    public record Passive(ResourceLocation skill, Bonus bonus, double amount) {
    }

    /** Allowed skills in soul order, followed by any others the race gives everyone. */
    static List<ResourceLocation> carried(ItemStack soul, RaceSetup setup) {
        Set<ResourceLocation> skills = new LinkedHashSet<>(UmaSoulUtils.getSkills(soul));
        skills.addAll(setup.skills());
        skills.removeIf(id -> {
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            return skill != null && !setup.twists().allows(soul, id);
        });
        return List.copyOf(skills);
    }

    /** At the start: what passive skills give for the whole race. */
    static List<Passive> passives(Start start) {
        return passives(start, carried(start.soul(), start.setup()));
    }

    private static List<Passive> passives(Start start, List<ResourceLocation> skills) {
        List<Passive> result = new ArrayList<>();
        for (ResourceLocation skill : skills) {
            Definition definition = DEFINITIONS.get(skill);
            if (definition == null)
                continue;
            for (Grant grant : definition.grants)
                if (grant.when().holds(start))
                    result.add(new Passive(skill, grant.bonus(), grant.amount().value(start)));
        }
        return result;
    }

    static List<Passive> start(RaceRunner runner, ItemStack soul) {
        Start start = Start.of(runner, soul);
        List<Passive> passives = passives(start, runner.skills());
        for (Passive passive : passives)
            switch (passive.bonus()) {
                case SPEED -> runner.passive(passive.amount(), 1);
                case CHARGE_FLOOR -> runner.chargeFloor(passive.amount());
                case DRAIN -> runner.drain(passive.amount());
                case CRUISE_DRAIN -> runner.cruiseDrain(passive.amount());
                case RELEASE -> runner.releaseSpeed(passive.amount());
                case LASTING -> runner.lasting(passive.amount());
                case EARLY_DRAIN -> runner.earlyDrain(passive.amount());
                case UPHILL_SPEED -> runner.climb(passive.amount(), 1);
                case UPHILL_DRAIN -> runner.climb(1, passive.amount());
            }
        return passives;
    }

    static void charge(RaceRunner runner, ItemStack soul) {
        Start start = Start.of(runner, soul);
        double times = 1;
        double speed = 0;
        for (ResourceLocation skill : runner.skills()) {
            Definition definition = DEFINITIONS.get(skill);
            if (definition == null)
                continue;
            for (Ongoing effect : definition.ongoing) {
                if (!effect.when().holds(start) || !effect.when().during().test(runner))
                    continue;
                switch (effect.change()) {
                    case CHARGE -> times = Math.max(times, effect.amount());
                    case SPEED -> speed = Math.max(speed, effect.amount());
                }
            }
        }
        runner.chargeTimes(times);
        runner.conditionalSpeed(speed);
    }

    private static Cond surface(Surface surface) {
        Component name = Component.translatable("race.umapyoi.surface." + surface.name().toLowerCase(Locale.ROOT));
        return new Cond(start -> start.setup().surface() == surface, List.of(text("cond.surface", name)));
    }

    private static Cond closer() {
        return new Cond(start -> closer(start.style()), List.of(text("cond.closer")));
    }

    private static Cond stat(int stat, int level) {
        ToIntFunction<UmaDataBasicStatus> read = switch (stat) {
            case SPEED -> UmaDataBasicStatus::speed;
            case STAMINA -> UmaDataBasicStatus::stamina;
            case POWER -> UmaDataBasicStatus::strength;
            case GUTS -> UmaDataBasicStatus::guts;
            case WISDOM -> UmaDataBasicStatus::wisdom;
            default -> throw new IllegalArgumentException();
        };
        return new Cond(start -> read.applyAsInt(UmaSoulUtils.getProperty(start.soul())) >= level,
                List.of(text("cond.stat", statName(stat), grade(level))));
    }

    private static Cond speedAndGuts(int level) {
        return stat(SPEED, level).and(stat(GUTS, level));
    }

    /** A runner with end closer aptitude A or better, held up at the back of the field. */
    private static Cond heldBack(int from) {
        return new Cond(start -> start.styles()[Position.END_CLOSER.ordinal()].compareTo(Aptitude.A) >= 0,
                runner -> runner.heldTicks() > 0 && runner.rank() >= order(runner.field(), from),
                List.of(text("cond.held_back", 100 - from)));
    }

    private static Cond finalBack(int from) {
        return new Cond(start -> true, runner -> finalLeg(runner.phase()) && runner.rank() >= order(runner.field(), from),
                List.of(text("cond.final_back", 100 - from)));
    }

    // ---- using one

    /**
     * A runner's skills work the race way. Runs after everything else that may change the price (a
     * blessing halves it), then takes the use over. In the race world skills are for the race only:
     * before it (in the paddock, say) or watching, they do nothing, or their survival effects would
     * carry into it, a better mood for one, for points given back at the stall.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUseSkill(SkillEvent.UseSkillEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player))
            return;
        if (!RaceWorld.isRaceWorld(player.level())) {
            if (UmaSkillRegistry.REGISTRY.get(event.getSkillResourceLocation()) instanceof RaceOnlySkill skill) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("umapyoi.skill.race_only", skill.getDescription())
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return;
        }
        event.setCanceled(true);
        RaceSession session = RaceSession.current();
        if (session == null || !session.running(player)) {
            Component name = UmaSkillUtils.name(UmapyoiAPI.getUmaSoul(player), event.getSkillResourceLocation());
            RaceSession.notice(player, Component.translatable("umapyoi.race.skill.race_only", name).withStyle(ChatFormatting.YELLOW));
            return;
        }
        session.useSkill(player, event.getSkillResourceLocation(), event.getAp());
    }
}
