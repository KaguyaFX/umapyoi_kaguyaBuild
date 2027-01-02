package net.tracen.umapyoi.race;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Position;

/**
 * One runner in a race: how far they are, how fast they go and what stamina they have left. Players
 * and computer runners follow the same rules; only who decides when to sprint differs, and that a
 * player moves themself (the client gets {@link #state}) while a computer runner goes where its speed
 * takes it.
 */
final class RaceRunner {
    /** Blocks per tick: anything faster isn't running. */
    static final double MAX_STEP = 4;

    private final RaceSetup setup;
    private final RaceStats stats;
    private final RaceLayout layout;
    private RaceSlope slope;
    /** From skills: times the speed an uphill takes, and times the extra stamina it costs. */
    private double climbSpeed = 1;
    private double climbCost = 1;
    @Nullable
    private double[] sprintSums;
    /** The plain player's sprint, in blocks per second: converts accelerations to RaceMotion's unit. */
    private final double plainSprint;
    /** Null until the gates open. */
    @Nullable
    private RaceMotion motion;
    private double progress;
    private double stamina;
    private boolean exhausted;
    private int stillTicks;
    /** How well they run in front, with the pace, from behind and from the very back. */
    private final Aptitude[] styles;
    /** Saved up for the last leg, 0 to 1, and how far that has been counted. */
    private double charge;
    private double chargedTo;
    /** The style they run in right now: where they are in the field. */
    private Position zone = Position.FRONT_RUNNER;
    /** Too far behind the one just in front to save anything up. */
    private boolean lostTouch;
    /** The full speed without what was saved up, as a fraction of the plain sprint. */
    private double baseSprint;
    /** The cruising speed as of the last tick, as a fraction of the plain sprint. */
    private double cruise;
    /** A fight for position or a duel ({@link RaceContests}): what it does to full speed, acceleration and the stamina sprinting costs. */
    private RaceContests.Kind contest = RaceContests.Kind.NONE;
    private double contestSpeed;
    private double contestAccel;
    private double contestCost = 1;
    /** Skill effects running for a few seconds. */
    private final RaceBoosts boosts = new RaceBoosts();
    private List<ResourceLocation> skills = List.of();
    /** Only a runner in the actual race can be the favourite. */
    boolean favourite;
    /** The skills she can use only once and has. */
    private final Set<ResourceLocation> usedUp = new HashSet<>();
    /** From skills held for the whole race: full speed added (a fraction of the plain sprint), acceleration times. */
    private double sprintAdded;
    private double accelTimes = 1;
    /** Extra blocks per second while releasing what was saved up. */
    private double releaseAdded;
    /** From skills held for the whole race: how many times the blocks what was saved up is worth. */
    private double lasting = 1;
    /** From skills held for the whole race: stamina use times this, and at least this share of full stamina per 100 m. */
    private double drain = 1;
    private double earlyDrain = 1;
    private double cruiseDrain;
    /** Where they were in the field when last counted (1 = first), out of how many. */
    private int rank = 1;
    private int field = 1;
    /** Ticks in a row they have been held up by someone in front. */
    private int heldTicks;
    /** Sprinting (rather than cruising) on the last tick. */
    private boolean sprinting;
    /** Saved up anywhere in the field, even in front or out of touch: this much of the last runner's rate. */
    private double chargeFloor;
    /** Full speed added for now, blocks per second, while a skill's condition holds (set every tick). */
    private double conditionalAdded;

    RaceRunner(RaceSetup setup, RaceStats stats, RaceLayout layout, double plainSprint, Aptitude[] styles) {
        this.setup = setup;
        this.stats = stats;
        this.layout = layout;
        this.slope = RaceSlope.of(stats, 1, 1);
        this.plainSprint = plainSprint;
        this.stamina = stats.stamina();
        this.styles = styles;
    }

    Aptitude[] styles() {
        return styles;
    }

    RaceBoosts boosts() {
        return boosts;
    }

    void used(ResourceLocation id) {
        if (UmaSkillRegistry.REGISTRY.get(id).isOncePerRace())
            usedUp.add(id);
    }

    boolean usedUp(ResourceLocation id) {
        return usedUp.contains(id);
    }

    /** One bit for each of {@link #skills()}, in their order. */
    int usedUp() {
        int bits = 0;
        for (int i = 0; i < Math.min(skills.size(), Integer.SIZE); i++)
            if (usedUp.contains(skills.get(i)))
                bits |= 1 << i;
        return bits;
    }

    List<ResourceLocation> skills() {
        return skills;
    }

    /** For the whole race: full speed plus this many blocks per second, acceleration times {@code accel}. */
    void passive(double blocksPerSecond, double accel) {
        sprintAdded += blocksPerSecond / plainSprint;
        accelTimes *= accel;
    }

    void chargeFloor(double share) {
        chargeFloor = share;
    }

    void releaseSpeed(double blocksPerSecond) {
        releaseAdded += blocksPerSecond;
    }

    void lasting(double times) {
        lasting *= times;
    }

    void drain(double times) {
        drain *= times;
    }

    void earlyDrain(double times) {
        earlyDrain *= times;
    }

    /** For the whole race: the speed an uphill takes and the extra stamina it costs, times these. The best skill counts. */
    void climb(double speed, double cost) {
        climbSpeed = Math.min(climbSpeed, speed);
        climbCost = Math.min(climbCost, cost);
        slope = RaceSlope.of(stats, climbSpeed, climbCost);
    }

    void cruiseDrain(double share) {
        cruiseDrain = share;
    }

    /** Passive stamina costs multiply until the final leg, when the early cost ends. */
    double drainFactor(RacePhase phase) {
        return RaceSkills.finalLeg(phase) ? drain : drain * earlyDrain;
    }

    /** Stamina every block costs at least, even cruising (0 without such a skill). */
    double floorPerBlock() {
        return CourseLibrary.METERS_PER_BLOCK / 100 * cruiseDrain * stats.stamina();
    }

    void conditionalSpeed(double blocksPerSecond) {
        conditionalAdded = blocksPerSecond;
    }

    int rank() {
        return rank;
    }

    int field() {
        return field;
    }

    /** Whether they are being held up by someone in front this tick; counts how long that has lasted. */
    void held(boolean held) {
        heldTicks = held ? heldTicks + 1 : 0;
    }

    int heldTicks() {
        return heldTicks;
    }

    /** Takes this fraction of their full stamina at once. */
    void spend(double fraction) {
        stamina = Math.max(0, stamina - fraction * stats.stamina());
        updateExhaustion();
    }

    boolean sprinting() {
        return sprinting;
    }

    /** Somebody else's skill takes this fraction of a full bar from them at once. */
    void lose(double fraction) {
        spend(fraction);
        boosts.staminaBack(-fraction);
    }

    /** Gives back this fraction of their full stamina at once. */
    void restore(double fraction) {
        stamina = Math.min(stats.stamina(), stamina + fraction * stats.stamina());
        updateExhaustion();
        boosts.staminaBack(fraction);
    }

    double charge() {
        return charge;
    }

    /** Gives up this share of what was saved up. @return how much */
    double takeCharge(double share) {
        double taken = charge * share;
        charge -= taken;
        return taken;
    }

    void addCharge(double amount) {
        charge = Math.min(1, charge + amount);
    }

    boolean lostTouch() {
        return lostTouch;
    }

    Position zone() {
        return zone;
    }

    /** The aptitude that counts right now. */
    Aptitude zoneAptitude() {
        return styles[zone.ordinal()];
    }

    /** On to the last leg: what was saved up is used while sprinting. */
    boolean releasing() {
        RacePhase phase = phase();
        return charge > 0 && !exhausted && (phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT);
    }

    /**
     * Until the final leg, whoever isn't in front saves something up for it: the further back in the field the
     * more, all of it for the last one all the way, times their aptitude for running there. There's only so much
     * of it in a field, since somebody has to be in front. Not for someone who has lost touch.
     *
     * @param rank  1 = first
     * @param field how many are running
     * @param gap   blocks to the one just in front
     */
    void chargeUp(int rank, int field, double gap) {
        this.rank = rank;
        this.field = field;
        double done = Math.max(0, progress - chargedTo);
        chargedTo = Math.max(chargedTo, progress);
        zone = RaceStyle.zone(rank, field);
        RacePhase phase = phase();
        boolean over = phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT;
        lostTouch = !over && (gap > UmapyoiConfig.RACE_CHARGE_GAP.get() || boosts.touchLost());
        if (field < 2 || over || UmapyoiConfig.RACE_CHARGE_BLOCKS.get() <= 0)
            return;
        charge = Math.min(1, charge + done / layout.finalFrom() * ((lostTouch ? 0 : saving()) + chargeFloor));
    }

    /** What she saves up from here to the final leg at her place in the field, as a share of all she can if it's all the way. */
    private double saving() {
        return field < 2 ? 0 : (rank - 1) / (double) (field - 1) * zoneAptitude().distanceFactor;
    }

    /** How much more saved up she would still get to use: what comes by itself until the final leg, and how long that is, leave no more room. */
    double roomToSave() {
        double comes = charge + (1 - Mth.clamp(progress / layout.finalFrom(), 0, 1)) * saving();
        double faster = UmapyoiConfig.RACE_CHARGE_SPEED.get();
        double used = (layout.distance() - layout.finalFrom()) * faster / (1 + faster) / (UmapyoiConfig.RACE_CHARGE_BLOCKS.get() * lasting);
        return Math.max(0, Math.min(1, used) - comes);
    }

    /**
     * Until the final leg, whoever runs in front uses less stamina: what saving up is for the others. All of
     * it for the first, half for the one behind (two neck and neck don't swap all or nothing), times their
     * aptitude for running in front. Not alone (a time trial, or a computer runner working out its plan), and
     * not for a runaway: going off in front at once is her way anyway, and she'd only run away with it.
     */
    double frontSave() {
        RacePhase phase = phase();
        if (field < 2 || zone != Position.FRONT_RUNNER || stats.style() == Position.RUNAWAY || phase == RacePhase.FINAL
                || phase == RacePhase.LAST_SPURT)
            return 0;
        double share = rank == 1 ? 1 : 0.5;
        return Math.min(1, UmapyoiConfig.RACE_FRONT_STAMINA_SAVE.get() * share * zoneAptitude().distanceFactor);
    }

    /** The gates open: off from just behind (or on) the line. */
    List<RaceSkills.Passive> start(double progress, ItemStack soul) {
        this.motion = new RaceMotion(UmapyoiConfig.RACE_START_SPEED.get());
        this.progress = progress;
        this.skills = RaceSkills.carried(soul, setup);
        return RaceSkills.start(this, soul);
    }

    boolean started() {
        return motion != null;
    }

    RaceStats stats() {
        return stats;
    }

    RaceSetup setup() {
        return setup;
    }

    RaceLayout layout() {
        return layout;
    }

    /** Race progress: blocks run along the course since the start. */
    double progress() {
        return progress;
    }

    void advance(double along) {
        progress += along;
    }

    RacePhase phase() {
        return layout.phase(progress);
    }

    boolean exhausted() {
        return exhausted;
    }

    double staminaFraction() {
        return stats.stamina() <= 0 ? 0 : stamina / stats.stamina();
    }

    /** Ground speed in blocks per second. */
    double speed() {
        return motion == null ? 0 : motion.speed() * plainSprint;
    }

    boolean accelerating(RaceStatePayload state, boolean sprinting) {
        return motion != null && motion.accelerating(state, sprinting);
    }

    boolean decelerating(RaceStatePayload state, boolean sprinting) {
        return motion != null && motion.decelerating(state, sprinting);
    }

    /** One tick of speeding up or slowing down. */
    void move(RaceStatePayload state, boolean sprinting) {
        this.sprinting = sprinting;
        if (motion != null)
            motion.step(state, sprinting, -1, 0);
    }

    /**
     * One tick of speeding up or slowing down, going no faster than {@code cap} (blocks per second) by choice. She gets
     * down to it as quickly as when somebody holds her up (it isn't counted as being held up: {@link #held} goes by
     * traffic only). Slowing to it gently instead tips the field's balance: front runners get clear far more often and
     * win several times their share (measured, 2026-12-04).
     */
    void move(RaceStatePayload state, boolean sprinting, double cap) {
        move(cap >= RaceTraffic.FREE ? state : state.limitedTo((float) (cap / plainSprint)), sprinting);
    }

    /** In a fight for position or a duel, or neither: set every tick by {@link RaceContests}. */
    void contest(RaceContests.Kind kind, double speed, double accel, double cost) {
        contest = kind;
        contestSpeed = speed;
        contestAccel = accel;
        contestCost = cost;
    }

    RaceContests.Kind contest() {
        return contest;
    }

    /** Sprinting speed in a phase with stamina to spare, in blocks per second, without what skills add for a while. */
    double fullSpeed(RacePhase phase) {
        return (RaceStyle.speed(stats.style(), phase) * (1 + stats.bonusRatio()) + sprintAdded) * plainSprint;
    }

    /** The share of that which is her speed bonus: what speed skills raise and running low on stamina takes away. */
    double bonusShare(RacePhase phase) {
        return RaceStyle.speed(stats.style(), phase) * stats.bonusRatio() * plainSprint / fullSpeed(phase);
    }

    /** Acceleration in a phase, in blocks per second per second, without what skills add for a while. */
    double accel(RacePhase phase) {
        return stats.accel() * RaceStyle.accel(stats.style(), phase) * setup.ground().accel() * accelTimes;
    }

    /** Cruising speed as of the last tick, in blocks per second. */
    double cruise() {
        return cruise * plainSprint;
    }

    /** 0 for the opening, 1 for the middle, 2 for the final leg and the last spurt. */
    private static int column(RacePhase phase) {
        return switch (phase) {
            case OPENING -> 0;
            case MIDDLE -> 1;
            case FINAL, LAST_SPURT -> 2;
        };
    }

    private static double perPhase(java.util.List<? extends Double> values, RacePhase phase) {
        return UmapyoiConfig.entry(values, column(phase), 1);
    }

    /** What sprinting adds over cruising is multiplied by this in a phase. */
    static double phaseGain(RacePhase phase) {
        return perPhase(UmapyoiConfig.RACE_PHASE_SPRINT_GAIN.get(), phase);
    }

    /** What a block of sprinting costs is multiplied by this in a phase. */
    static double phaseCost(RacePhase phase) {
        return perPhase(UmapyoiConfig.RACE_PHASE_SPRINT_COST.get(), phase);
    }

    /** Blocks of sprinting at level cost for this stretch, counting each slope at its own rate. */
    double sprintBlocks(double from, double to) {
        int blocks = layout.grades.length;
        if (blocks == 0)
            return to - from;
        if (sprintSums == null) {
            sprintSums = new double[blocks + 1];
            for (int i = 0; i < blocks; i++)
                sprintSums[i + 1] = sprintSums[i] + slope.cost(layout.grades[i]);
        }
        int start = Math.clamp((int) from, 0, blocks - 1);
        int end = Math.clamp((int) to, 0, blocks - 1);
        return Mth.lerp(to - end, sprintSums[end], sprintSums[end + 1])
                - Mth.lerp(from - start, sprintSums[start], sprintSums[start + 1]);
    }

    /**
     * Full speed = the running style's coefficient for this phase x (1 + the Umamusume bonus left
     * after stamina, times what speed or slowness skills make of it), plus what skills held all race
     * add; cruise is a fraction of it. What sprinting adds over cruising is then scaled by the phase
     * ({@link #phaseGain}). Slopes change both speeds. Uphill also slows acceleration but leaves
     * the start dash alone. Exhausted, both speeds drop to about the same, slower speed.
     *
     * @param limit the most the runner in front allows, in blocks per second ({@link RaceTraffic#limit})
     */
    RaceStatePayload state(double limit) {
        RacePhase phase = phase();
        double left = boosts.bonusKept() ? 1 : RaceStats.bonusLeft(staminaFraction(), stats.emptyFloor(), stats.lowLine());
        double sprint = RaceStyle.speed(stats.style(), phase) * (1 + stats.bonusRatio() * left * boosts.bonusFactor()) + sprintAdded
                + (boosts.flatSpeed() + conditionalAdded) / plainSprint;
        double cruise = sprint * UmapyoiConfig.RACE_CRUISE_RATIO.get();
        sprint = cruise + (sprint - cruise) * phaseGain(phase);
        sprint *= 1 + contestSpeed;
        double accel = stats.accel() * RaceStyle.accel(stats.style(), phase) * setup.ground().accel() * accelTimes * boosts.accelFactor()
                * (1 + contestAccel);
        double grade = layout.grade(progress);
        double speed = slope.speed(grade);
        sprint *= speed;
        cruise *= speed;
        accel *= slope.accel(grade);
        if (exhausted) {
            cruise *= UmapyoiConfig.RACE_EXHAUSTED_SPEED.get();
            sprint = cruise * UmapyoiConfig.RACE_EXHAUSTED_SPRINT.get();
            accel *= UmapyoiConfig.RACE_EXHAUSTED_ACCEL.get();
        }
        baseSprint = sprint;
        this.cruise = cruise;
        if (releasing())
            sprint = sprint * (1 + UmapyoiConfig.RACE_CHARGE_SPEED.get()) + (boosts.releaseSpeed() + releaseAdded) / plainSprint;
        double perTick = 1 / (plainSprint * 20);
        return new RaceStatePayload(true, (float) stamina, (float) stats.stamina(), (float) sprint, (float) cruise,
                (float) (accel * perTick),
                (float) (UmapyoiConfig.RACE_DECEL.get() * perTick),
                (float) (stats.startDash() * perTick),
                UmapyoiConfig.RACE_SPRINT_KICK.get().floatValue(),
                UmapyoiConfig.RACE_START_SPEED.get().floatValue(),
                exhausted,
                (float) (limit / plainSprint),
                (float) (UmapyoiConfig.RACE_BLOCK_DECEL.get() * perTick),
                (float) charge, releasing(), lostTouch, (float) stats.lowLine(), (float) progress());
    }

    /** How fast they would like to go, in blocks per second, if nobody were in the way. */
    double wanted(RaceStatePayload state, boolean sprinting) {
        return (sprinting ? state.sprintSpeed() : state.cruiseSpeed()) * plainSprint;
    }

    /**
     * Speed above cruising costs stamina: one point per block at full speed (times the phase's
     * {@link #phaseCost}), less while still accelerating, and a little while slowing back down. Running
     * wide costs more (more blocks), and so does soft ground. Sprinting costs more uphill and less
     * downhill, with the same minimum per block. Resting brings a little back. What goes beyond
     * full speed comes out of what was saved up instead.
     *
     * @param moved blocks moved on the ground this tick
     */
    void useStamina(RaceStatePayload state, double moved) {
        if (motion == null)
            return;
        double span = baseSprint - state.cruiseSpeed();
        double effort = span <= 0 ? 0 : Math.max(0, Math.min(1, (motion.speed() - state.cruiseSpeed()) / span));
        if (moved <= MAX_STEP) {
            RacePhase phase = phase();
            double cost = boosts.free() ? 0 : moved * effort * setup.ground().drain() * (1 - frontSave()) * boosts.drainFactor()
                    * phaseCost(phase) * contestCost * drainFactor(phase);
            cost *= slope.cost(layout.grade(progress));
            cost = Math.max(cost, moved * floorPerBlock());
            stamina -= cost;
        }
        if (releasing() && motion.speed() > baseSprint)
            charge = Math.max(0, charge - Math.min(moved, (motion.speed() - baseSprint) * plainSprint / 20)
                    / (UmapyoiConfig.RACE_CHARGE_BLOCKS.get() * lasting * boosts.lasting()));
        stillTicks = moved < 0.01 ? stillTicks + 1 : 0;
        if (stillTicks >= UmapyoiConfig.RACE_REST_SECONDS.get() * 20)
            stamina += stats.stamina() * UmapyoiConfig.RACE_STAMINA_REGEN_PERCENT.get() / 100 / 20;
        stamina = Math.max(0, Math.min(stats.stamina(), stamina));
        updateExhaustion();
    }

    void jump() {
        if (motion == null)
            return;
        stamina = Math.max(0, stamina - UmapyoiConfig.RACE_JUMP_STAMINA.get());
        updateExhaustion();
    }

    private void updateExhaustion() {
        boolean before = exhausted;
        if (stamina <= 0)
            exhausted = true;
        else if (stamina >= stats.stamina() * UmapyoiConfig.RACE_EXHAUSTED_UNTIL.get())
            exhausted = false;
        if (exhausted && !before)
            boosts.spent();
    }
}
