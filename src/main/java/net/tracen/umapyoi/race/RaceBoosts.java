package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntSupplier;

import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.race.RaceEffectsPayload.Effect;
import net.tracen.umapyoi.race.RaceEffectsPayload.Kind;
import net.tracen.umapyoi.race.RaceEffectsPayload.Row;

/**
 * Skill effects running on one runner, player or computer, for a few seconds each. They change the
 * race's own numbers, never the soul's stats:
 * <ul>
 * <li>Speed and slowness come in levels. Each level of speed multiplies the Umamusume bonus by 1 +
 * {@code race_skill_speed_per_level}, each level of slowness by 1 minus it. They don't add up: of each
 * only the highest level running counts, as with Minecraft's effects.</li>
 * <li>Acceleration is multiplied by every boost to it that is running.</li>
 * <li>Full speed plus so many blocks a second, and the same on top while what was saved up is being used:
 * of each, the highest running. What was saved up lasting longer (more blocks for the same share of it): the
 * highest running too.</li>
 * <li>Stamina use is multiplied by every boost to it that is running; it can also stop altogether.</li>
 * <li>A runner can be made to lose touch (save nothing up) for a while, however close she is, or keep her whole
 * speed bonus below half stamina for a while.</li>
 * <li>Some effects end at once when she runs out of stamina.</li>
 * </ul>
 */
final class RaceBoosts {
    private static final int SHOW_TICKS = 40;

    private record Source(RaceSkillInfo skill, int gate, int cast, int start) {
    }

    /**
     * @param untilSpent it ends when stamina runs out
     * @param grow       added to the amount every tick
     */
    private record Boost(Kind kind, double amount, int ticks, boolean untilSpent, double grow, int total, Source source) {
    }

    private final List<Boost> running = new ArrayList<>();
    /** Instant effects and short-lived casts. Never used in the race calculations. */
    private final List<Boost> reminders = new ArrayList<>();
    private final List<Row> permanent = new ArrayList<>();
    /** The casts whose speed is still whole because she hasn't swerved. */
    private final Set<Integer> steady = new HashSet<>();
    private Source current;
    private int casts;
    private int time;
    private boolean changed;
    private int shownFlat;

    /** The player's race-wide effects stay on the panel from the opening of the gates. */
    void showPassives(RaceSetup setup, List<RaceSkills.Passive> passives) {
        for (RaceSkills.Passive passive : passives) {
            if (!setup.skills().contains(passive.skill()))
                continue;
            Kind kind;
            switch (passive.bonus()) {
                case SPEED -> kind = Kind.FLAT;
                case DRAIN -> kind = Kind.DRAIN;
                default -> {
                    continue;
                }
            }
            Effect effect = new Effect(kind, passive.amount(), 0, 0, false, false);
            permanent.add(new Row(++casts, RaceSkillInfo.of(ItemStack.EMPTY, passive.skill()), 0, -1, 0, List.of(effect)));
            changed = true;
        }
    }

    int cast(RaceSkillInfo skill, int gate, IntSupplier effect) {
        return withSource(new Source(skill, gate, ++casts, time), effect);
    }

    private int withSource(Source source, IntSupplier effect) {
        Source before = current;
        current = source;
        try {
            return effect.getAsInt();
        } finally {
            current = before;
        }
    }

    RaceSkillInfo skill() {
        return current.skill();
    }

    /** Something to do once, this many ticks on (a skill's second part, say). */
    private record Later(int ticks, Runnable then) {
    }

    private final List<Later> later = new ArrayList<>();

    void speed(int level, int ticks) {
        add(Kind.SPEED, level, ticks);
    }

    /** Speed that drops by a level once she swerves ({@link #swerved}). */
    void steadySpeed(int level, int ticks) {
        speed(level, ticks);
        steady.add(current.cast());
    }

    /** She moves across the course in a hurry: what was for steady running is a level less from now on. */
    void swerved() {
        for (int i = 0; i < running.size() && !steady.isEmpty(); i++) {
            Boost boost = running.get(i);
            if (boost.kind() == Kind.SPEED && steady.contains(boost.source().cast())) {
                running.set(i, new Boost(boost.kind(), boost.amount() - 1, boost.ticks(), boost.untilSpent(), boost.grow(), boost.total(), boost.source()));
                changed = true;
            }
        }
        steady.clear();
    }

    void slow(int level, int ticks) {
        add(Kind.SLOW, level, ticks);
    }

    /** Acceleration times {@code by}. */
    void accel(double by, int ticks) {
        add(Kind.ACCEL, by, ticks);
    }

    /** Full speed plus this many blocks a second. */
    void flat(double blocksPerSecond, int ticks) {
        add(Kind.FLAT, blocksPerSecond, ticks);
    }

    /** Full speed plus {@code from} blocks a second, and {@code perTick} more every tick. */
    void ramp(double from, double perTick, int ticks) {
        add(Kind.FLAT, from, ticks, false, perTick);
    }

    /** While using what was saved up, this many blocks a second faster still. */
    void release(double blocksPerSecond, int ticks) {
        add(Kind.RELEASE, blocksPerSecond, ticks);
    }

    /** What was saved up is spent as if it were worth {@code times} the blocks: no faster, but for longer. */
    void lasting(double times, int ticks) {
        add(Kind.LASTING, times, ticks);
    }

    /** Stamina is used {@code times} as fast. */
    void drain(double times, int ticks) {
        add(Kind.DRAIN, times, ticks);
    }

    /** No stamina is used at all. */
    void free(int ticks) {
        add(Kind.FREE, 1, ticks);
    }

    /** Lost touch, however close: nothing is saved up. */
    void loseTouch(int ticks) {
        add(Kind.NO_TOUCH, 1, ticks);
    }

    /** The whole speed bonus, even below half stamina. */
    void keepBonus(int ticks) {
        add(Kind.KEEP_BONUS, 1, ticks);
    }

    /** Speed that ends when stamina runs out. */
    void speedUntilSpent(int level, int ticks) {
        add(Kind.SPEED, level, ticks, true, 0);
    }

    /** More stamina used, until it runs out. */
    void drainUntilSpent(double times, int ticks) {
        add(Kind.DRAIN, times, ticks, true, 0);
    }

    /** @param fraction below zero if it was taken from her */
    void staminaBack(double fraction) {
        reminders.add(new Boost(Kind.STAMINA_BACK, fraction, 0, false, 0, 0, current));
        changed = true;
    }

    /** Runs {@code then} once, {@code ticks} ticks from now. */
    void then(int ticks, Runnable then) {
        Source source = current;
        later.add(new Later(Math.max(1, ticks), () -> withSource(source, () -> {
            then.run();
            return 0;
        })));
    }

    /** Stamina has run out: what lasts only until then ends. */
    void spent() {
        for (int i = running.size() - 1; i >= 0; i--)
            if (running.get(i).untilSpent())
                end(i);
    }

    private void end(int index) {
        Boost boost = running.remove(index);
        if (time - boost.source().start() < SHOW_TICKS)
            reminders.add(new Boost(boost.kind(), boost.amount(), 0, boost.untilSpent(), 0, 0, boost.source()));
        changed = true;
    }

    private void add(Kind kind, double amount, int ticks) {
        add(kind, amount, ticks, false, 0);
    }

    private void add(Kind kind, double amount, int ticks, boolean untilSpent, double grow) {
        if (ticks > 0) {
            running.add(new Boost(kind, amount, ticks, untilSpent, grow, ticks, current));
            changed = true;
        }
    }

    /** One tick passes. */
    void tick() {
        time++;
        if (!reminders.isEmpty() && reminders.removeIf(boost -> time - boost.source().start() >= SHOW_TICKS))
            changed = true;
        for (int i = running.size() - 1; i >= 0; i--) {
            Boost boost = running.get(i);
            if (boost.ticks() <= 1)
                end(i);
            else
                running.set(i, new Boost(boost.kind(), boost.amount() + boost.grow(), boost.ticks() - 1, boost.untilSpent(),
                        boost.grow(), boost.total(), boost.source()));
        }
        if (!later.isEmpty()) { // after the countdown: a boost added now starts whole
            List<Runnable> due = new ArrayList<>();
            for (int i = later.size() - 1; i >= 0; i--) {
                Later next = later.get(i);
                if (next.ticks() <= 1) {
                    later.remove(i);
                    due.add(next.then());
                } else
                    later.set(i, new Later(next.ticks() - 1, next.then()));
            }
            due.forEach(Runnable::run);
        }
    }

    /** Only a growing flat bonus can overtake another effect between additions and removals. */
    boolean changed() {
        return changed || shownFlat != flatWinner();
    }

    private int flatWinner() {
        Boost best = winner(Kind.FLAT);
        return best == null ? 0 : best.source().cast();
    }

    private Boost winner(Kind kind) {
        Boost best = null;
        for (Boost boost : running) {
            if (boost.kind() != kind)
                continue;
            if (best == null || boost.amount() > best.amount() || boost.amount() == best.amount()
                    && (boost.ticks() > best.ticks() || boost.ticks() == best.ticks() && boost.source().cast() < best.source().cast()))
                best = boost;
        }
        return best;
    }

    RaceEffectsPayload snapshot(long gameTime) {
        changed = false;
        shownFlat = flatWinner();
        Map<Source, List<Boost>> groups = new TreeMap<>(Comparator.comparingInt(Source::cast));
        for (Boost boost : running)
            groups.computeIfAbsent(boost.source(), key -> new ArrayList<>()).add(boost);
        for (Boost boost : reminders)
            groups.computeIfAbsent(boost.source(), key -> new ArrayList<>()).add(boost);
        List<Row> rows = new ArrayList<>(permanent);
        groups.forEach((source, boosts) -> {
            int left = 0, total = 0;
            List<Effect> effects = new ArrayList<>();
            // Put the stamina cost after the effect it pays for.
            boosts.sort(Comparator.comparing(boost -> boost.kind() == Kind.DRAIN));
            for (Boost boost : boosts) {
                boolean overshadowed = boost.ticks() > 0 && switch (boost.kind()) {
                    case SPEED, SLOW, RELEASE, LASTING -> winner(boost.kind()) != boost;
                    case FLAT -> boost.amount() < 0 ? boost.amount() != lowestFlat() : winner(Kind.FLAT) != boost;
                    case ACCEL -> boost.amount() != (boost.amount() < 1 ? lowestAccel() : highest(Kind.ACCEL));
                    default -> false;
                };
                effects.add(new Effect(boost.kind(), boost.amount(), boost.grow(), boost.ticks(), boost.untilSpent(), overshadowed));
                left = Math.max(left, boost.ticks());
                total = Math.max(total, boost.total());
            }
            rows.add(new Row(source.cast(), source.skill(), source.gate(), left, total, effects));
        });
        return new RaceEffectsPayload(gameTime, bonusFactor(), rows);
    }

    int speedLevel() {
        return (int) highest(Kind.SPEED);
    }

    int slowLevel() {
        return (int) highest(Kind.SLOW);
    }

    /** What the Umamusume bonus is multiplied by. */
    double bonusFactor() {
        double step = UmapyoiConfig.RACE_SKILL_SPEED_PER_LEVEL.get();
        return (1 + step * speedLevel()) * Math.max(0, 1 - step * slowLevel());
    }

    double accelFactor() {
        return Math.max(1, highest(Kind.ACCEL)) * lowestAccel();
    }

    /** Blocks a second added to full speed: the most any skill adds, less the most any takes. */
    double flatSpeed() {
        return highest(Kind.FLAT) + lowestFlat();
    }

    private double lowestFlat() {
        double least = 0;
        for (Boost boost : running)
            if (boost.kind() == Kind.FLAT)
                least = Math.min(least, boost.amount());
        return least;
    }

    /** Blocks a second added while using what was saved up. */
    double releaseSpeed() {
        return highest(Kind.RELEASE);
    }

    /** How many times the blocks what is spent now of what was saved up is worth. */
    double lasting() {
        return Math.max(1, highest(Kind.LASTING));
    }

    double drainFactor() {
        return product(Kind.DRAIN);
    }

    boolean free() {
        return highest(Kind.FREE) > 0;
    }

    boolean touchLost() {
        return highest(Kind.NO_TOUCH) > 0;
    }

    boolean bonusKept() {
        return highest(Kind.KEEP_BONUS) > 0;
    }

    private double product(Kind kind) {
        double factor = 1;
        for (Boost boost : running)
            if (boost.kind() == kind)
                factor *= boost.amount();
        return factor;
    }

    /** Ticks left of the longest speed boost at the highest level; 0 if none. */
    int speedTicks() {
        int level = speedLevel();
        int ticks = 0;
        for (Boost boost : running)
            if (boost.kind() == Kind.SPEED && boost.amount() == level)
                ticks = Math.max(ticks, boost.ticks());
        return ticks;
    }

    /** What slows acceleration doesn't add up either. */
    private double lowestAccel() {
        return running.stream().filter(boost -> boost.kind() == Kind.ACCEL).mapToDouble(Boost::amount).reduce(1, Math::min);
    }

    private double highest(Kind kind) {
        double best = 0;
        for (Boost boost : running)
            if (boost.kind() == kind)
                best = Math.max(best, boost.amount());
        return best;
    }
}
