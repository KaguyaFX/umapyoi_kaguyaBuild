package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.utils.Position;

/**
 * When a computer runner sprints. Two ways, by {@code race_ai_pacing}:
 * <ul>
 * <li>On a pacemaker ({@link #move}), after the original game's position keeping:
 * <ul>
 * <li>Until the bands end ({@code race_ai_bands_until}) front runners and runaways go for the lead: the pacemaker keeps
 * a lead (more when she's the only one), the others try to get past early on, and any of them takes her place back
 * from a runner of a later style. Pace chasers, late surgers and end closers keep a band of distance behind the
 * pacemaker.</li>
 * <li>From there to the final leg whoever has stamina to spare moves up, or keeps the lead, a couple of seconds at a
 * time. Late surgers and end closers who are far behind the head of the field don't wait for the final leg to make up
 * for it: they go as long as what's left takes them through it.</li>
 * <li>Whoever has stamina to sprint from here to the finish and arrive with {@code race_ai_end_target} left goes,
 * and doesn't ease off; below that is for emergencies: a timing error, or (if she's one to answer, about half of them)
 * somebody going past her in the last spurt.</li>
 * <li>Until the final leg nobody spends below what a sprint through it takes, times her margin
 * ({@code race_ai_keep_margin}).</li>
 * <li>Somebody clear of the field is chased while the gap closes ({@link RacePacemaker}).</li>
 * </ul>
 * Everything is worked out again every tick, so stamina a skill gives back counts at once.</li>
 * <li>The old way ({@link #sprint}): front runners sprint out of the gates for a while; everyone cruises through
 * the middle; then comes a last sprint, timed so that the stamina lasts exactly to the finish. Where it has to
 * start is found by running the race in advance, alone.</li>
 * </ul>
 * Either way a personal error shifts the last sprint's start, so some go too early and some too late.
 */
final class RaceAi {
    /** They stop sprinting with this much stamina left rather than run dry (with pacing, plus what slowing down costs)... */
    private static final double HOLD = 0.02;
    /** ...unless the finish is this close (the old way; with pacing, unless what's left reaches the line). */
    private static final double HOLD_UNTIL = 12;
    private static final int SEARCH_STEPS = 9;
    /** However far they like to sprint right away, it's not more than this much of their stamina. */
    private static final double EARLY_STAMINA = 0.4;
    /** A pacemaker sprints once anyone is within this share of the lead she keeps. */
    private static final double LEAD_CLOSE = 2 / 3.0;
    /** Until this share of the race, a front runner who isn't the pacemaker tries to get past her... */
    private static final double FIGHT_UNTIL = 0.25;
    /** ...if she's no further behind than this (blocks at 2400 m). */
    private static final double FIGHT_REACH = 8;
    /** Closer to the pacemaker than her band, she goes at this much of her cruise. */
    private static final double PACE_DOWN = 0.95;
    /** Between the bands and the final leg: a runner of a later style this close behind (blocks at 2400 m) makes a front runner go. */
    private static final double KEEP_LEAD = 4;
    /** Moving up or keeping the lead: this many ticks of sprinting, then at least this many until the next time. */
    private static final int PULSE = 40;
    private static final int PULSE_AGAIN = 60;
    /** ...and only with this much more than she keeps for the final leg (the original's 1.035 to 1.04). */
    private static final double SPARE_FREE = 1.04;
    /**
     * Late surgers and end closers further behind than this (blocks at 2400 m) close in to a little less, counted from
     * this runner: one who dashes off alone draws nobody along.
     */
    private static final double FAR_BEHIND = 10, NOT_SO_FAR = 8;
    private static final int HEAD_OF_THE_FIELD = 3;
    /** In the last spurt, somebody who was close behind her (this many blocks) going past her (to this many ahead)... */
    private static final double BEHIND_WATCH = 5;
    private static final double PASSED_BY = 3;
    /** ...makes her go too, if she's one to answer: this share of them. */
    private static final double ANSWERS = 0.5;
    /** Her margin differs from her style's by up to this share either way. */
    private static final double KEEP_SPREAD = 0.05;
    /** A late start error fades out over this last share of the race, so she does go in the end. */
    private static final double ERROR_FADE = 0.25;

    private final double distance;
    private final Position style;
    /** Until the final leg she keeps what a sprint through it takes, times this. */
    private final double keep;
    /** Sprinting to get back into her band, as far as this many blocks behind the pacemaker. */
    private boolean chasing;
    private double chaseTo;
    /** The pacemaker sprinting to open her lead up again. */
    private boolean opening;
    /** Ticks she has been deciding; a short sprint to move up runs until the first, the next may start at the second. */
    private int ticks;
    private int pulseUntil;
    private int pulseAgain;
    /** She is closing in from far behind; and she has: her last sprint follows on that, down to the last of her stamina. */
    private boolean closingIn, closedIn;
    /** Her last sprint has started: she doesn't ease off... */
    private boolean going;
    /** ...unless her stamina is all but gone ({@link #HOLD}): then she cruises in rather than run dry. */
    private boolean holding;
    /** Pacing on a pacemaker or the old way ({@code race_ai_pacing}), as it was when she was made: the same all race. */
    private final boolean pacing;
    /** Whether somebody going past her in the last spurt makes her go, and who ran close behind her last tick. */
    private final boolean answers;
    private final List<Object> closeBehind = new ArrayList<>();
    /** What she's doing, for the debug overlay ({@code /umapyoi race debug}); and what she keeps for the final leg, a fraction of her stamina. */
    private Doing doing = Doing.CRUISE;
    private double keeping;
    /** Sprinting from the start until here. */
    private double earlyUntil;
    /** How far the last sprint's start is from the best place, in blocks (below zero = early). */
    private final double error;
    /** Sprinting from here to the finish. */
    private double sprintFrom;
    private boolean planned;

    RaceAi(Position style, double distance, RandomSource random) {
        this(style, distance, distance * Mth.clamp(random.nextGaussian(), -2.5, 2.5) * UmapyoiConfig.RACE_AI_ERROR.get(),
                keep(style) * (1 + (random.nextDouble() * 2 - 1) * KEEP_SPREAD), random.nextDouble() < ANSWERS);
    }

    private RaceAi(Position style, double distance, double error, double keep, boolean answers) {
        this.distance = distance;
        this.style = style;
        this.keep = keep;
        this.answers = answers;
        this.earlyUntil = distance * early(style);
        this.error = error;
        this.sprintFrom = distance * 0.6;
        this.pacing = UmapyoiConfig.RACE_AI_PACING.get();
    }

    /** One that times her last sprint just right. */
    static RaceAi exact(Position style, double distance) {
        return new RaceAi(style, distance, 0, keep(style), false);
    }

    Position style() {
        return style;
    }

    private static double fromList(List<? extends Double> values, int index, double otherwise) {
        return UmapyoiConfig.entry(values, index, otherwise);
    }

    /** A style's margin on what the final leg takes ({@code race_ai_keep_margin}). */
    private static double keep(Position style) {
        return fromList(UmapyoiConfig.RACE_AI_KEEP.get(), order(style), 1.1);
    }

    private static boolean front(Position style) {
        return style == Position.RUNAWAY || style == Position.FRONT_RUNNER;
    }

    @Nullable
    private static Position styleOf(RaceTraffic.Body body) {
        return body.runner() == null ? null : body.runner().stats().style();
    }

    /** Runaways, front runners, pace chasers, late surgers, end closers: the order of the config lists. */
    private static int order(Position style) {
        return switch (style) {
            case RUNAWAY -> 0;
            case FRONT_RUNNER -> 1;
            case PACE_CHASER -> 2;
            case LATE_SURGER -> 3;
            case END_CLOSER -> 4;
        };
    }

    /** The part of the race sprinted right away. */
    private static double early(Position style) {
        return switch (style) {
            case RUNAWAY -> 0.30;
            case FRONT_RUNNER -> 0.12;
            case PACE_CHASER -> 0.06;
            case LATE_SURGER -> 0.03;
            case END_CLOSER -> 0;
        };
    }

    boolean planned() {
        return planned;
    }

    /** Whether she paces on a pacemaker ({@link #move}) rather than the old way ({@link #sprint}); fixed for the race. */
    boolean pacing() {
        return pacing;
    }

    /**
     * Finds where the last sprint has to start.
     *
     * @param fresh  a new runner with the same stats each time, not started
     * @param offset how far off the reference line they mean to run
     */
    void plan(Supplier<RaceRunner> fresh, ItemStack soul, TrackGeometry track, double offset) {
        planned = true;
        earlyUntil = Math.min(earlyUntil, fresh.get().stats().stamina() * EARLY_STAMINA);
        double low = earlyUntil;
        double high = distance;
        if (lasts(fresh.get(), soul, track, offset, low)) {
            high = low; // strong enough to sprint all the way
        } else {
            for (int i = 0; i < SEARCH_STEPS; i++) {
                double middle = (low + high) / 2;
                if (lasts(fresh.get(), soul, track, offset, middle))
                    high = middle;
                else
                    low = middle;
            }
        }
        sprintFrom = high + error;
    }

    /** Whether stamina lasts to the finish when the last sprint starts at {@code from}. */
    private boolean lasts(RaceRunner runner, ItemStack soul, TrackGeometry track, double offset, double from) {
        runner.start(0, soul);
        for (int tick = 0; tick < 20 * 600 && runner.progress() < distance; tick++) {
            RaceSkills.ongoing(runner, soul);
            step(runner, track, offset, runner.progress() < earlyUntil || runner.progress() >= from, RaceTraffic.FREE);
            if (runner.exhausted())
                return false;
        }
        return true;
    }

    /**
     * One tick of a computer runner.
     *
     * @param limit the most the runner in front allows, in blocks per second
     */
    static RaceStatePayload step(RaceRunner runner, TrackGeometry track, double offset, boolean sprint, double limit) {
        return step(runner, track, offset, sprint, limit, RaceTraffic.FREE);
    }

    /** @param cap the most she lets herself go, in blocks per second, by choice ({@link RaceRunner#move(RaceStatePayload, boolean, double)}) */
    static RaceStatePayload step(RaceRunner runner, TrackGeometry track, double offset, boolean sprint, double limit, double cap) {
        RaceStatePayload state = runner.state(limit);
        runner.move(state, sprint, cap);
        double moved = runner.speed() / 20;
        runner.useStamina(state, moved);
        runner.advance(moved * track.along(runner.progress(), offset));
        return state;
    }

    boolean sprint(RaceRunner runner) {
        double progress = runner.progress();
        if (progress >= distance)
            return false; // past the post
        if (progress >= earlyUntil && progress < sprintFrom)
            return false;
        return runner.staminaFraction() > HOLD || distance - progress < HOLD_UNTIL;
    }

    // ---- on a pacemaker

    /** What a computer runner is doing, as the debug overlay shows it. */
    enum Doing {
        /** Old pacing ({@code race_ai_pacing} off). */
        OLD,
        /** Nobody to pace on. */
        ALONE,
        /** In her band behind the pacemaker. */
        BAND,
        /** Sprinting back into her band. */
        CHASE,
        /** Too close to the pacemaker: holding back. */
        EASE,
        /** The pacemaker, her lead big enough. */
        LEAD,
        /** The pacemaker sprinting to open her lead up again. */
        OPEN,
        /** A front runner going for the lead early on. */
        FIGHT,
        /** A front runner taking her place back from a later style. */
        RETAKE,
        /** Just cruising. */
        CRUISE,
        /** Going after somebody who got clear. */
        PURSUE,
        /** Between the bands and the final leg: moving up. */
        MOVE_UP,
        /** Between the bands and the final leg: keeping her lead. */
        KEEP_LEAD,
        /** Nothing to spare: keeping it for the final leg. */
        SAVING,
        /** Waiting for her last sprint. */
        WAIT,
        /** Her last sprint. */
        GO,
        /** Past the post. */
        DONE
    }

    Doing doing() {
        return pacing ? doing : Doing.OLD;
    }

    /** What she keeps for the final leg, as a fraction of her stamina. */
    double keeping() {
        return keeping;
    }

    private Move doing(Doing what, Move move) {
        doing = what;
        return move;
    }

    /** What a computer runner does this tick: sprint or not, and the most she lets herself go, in blocks per second. */
    record Move(boolean sprint, double cap) {
        static final Move CRUISE = new Move(false, RaceTraffic.FREE);
        static final Move SPRINT = new Move(true, RaceTraffic.FREE);
    }

    /**
     * One tick's decision.
     *
     * @param me   her own body this tick
     * @param all  everyone still running, herself included
     * @param pace whom the field paces on, or null for nobody (she runs alone)
     */
    Move move(RaceRunner runner, RaceTraffic.Body me, List<RaceTraffic.Body> all, @Nullable RacePacemaker pace, RandomSource random) {
        ticks++;
        double progress = runner.progress();
        boolean passed = passed(runner, me, all);
        if (progress >= distance)
            return doing(Doing.DONE, Move.CRUISE);
        // While running costs her nothing there is nothing to save.
        if (runner.boosts().free())
            return doing(Doing.GO, Move.SPRINT);
        double full = runner.stats().stamina();
        double stamina = runner.staminaFraction() * full;
        if (going) {
            keeping = closedIn ? 0 : UmapyoiConfig.RACE_AI_END_TARGET.get();
            // Never to the last drop: run dry, she'd go the rest of the way exhausted. Held back, she goes again once
            // what's left takes her to the line, or a skill gave some back.
            double floor = full * HOLD + toSlow(runner);
            if (holding && stamina > floor + full * HOLD)
                holding = false;
            else if (!holding && stamina <= floor)
                holding = true;
            if (holding && stamina < toFinish(runner, progress))
                return doing(Doing.SAVING, Move.CRUISE);
            return doing(Doing.GO, Move.SPRINT);
        }
        double finalFrom = distance * UmapyoiConfig.RACE_PHASE_FINAL_FROM.get();
        double bandsUntil = distance * UmapyoiConfig.RACE_AI_BAND_UNTIL.get();
        double endKeep = UmapyoiConfig.RACE_AI_END_TARGET.get() * full;
        // The last sprint, once the bands are over: as soon as it reaches the line with her end target left.
        keeping = UmapyoiConfig.RACE_AI_END_TARGET.get();
        if (progress >= bandsUntil) {
            double late = error > 0 ? error * Mth.clamp((distance - progress) / (distance * ERROR_FADE), 0, 1) : error;
            double from = Mth.clamp(progress - late, 0, distance);
            boolean reaches = closedIn ? stamina >= toFinish(runner, Math.min(from, progress)) : stamina - endKeep >= toFinish(runner, from);
            if (reaches || answers && passed && stamina >= toFinish(runner, progress)) {
                going = true;
                return doing(Doing.GO, Move.SPRINT);
            }
        }
        if (progress >= finalFrom)
            return doing(Doing.WAIT, Move.CRUISE);
        double through = toFinish(runner, finalFrom), until = toCruise(runner, progress, finalFrom);
        double reserve = through * keep + endKeep + until;
        keeping = full <= 0 ? 0 : reserve / full;
        boolean spare = stamina > reserve;
        RaceTraffic.Body leader = pace == null ? null : pace.current();
        boolean isLeader = leader != null && leader.who() == me.who();
        boolean front = front(style);
        double scale = pace == null ? 1 : pace.scale();
        // Somebody got clear: front runners and the best of the rest go after her while the gap closes.
        boolean clear = pace != null && me.who() == pace.away();
        if (pace != null && pace.chasing() && !clear && spare && (front || isLeader))
            return doing(Doing.PURSUE, Move.SPRINT);
        closingIn = progress >= bandsUntil && RaceSkills.closer(style) && stamina > through + until
                && head(all) - progress > (closingIn ? NOT_SO_FAR : FAR_BEHIND) * scale;
        if (closingIn) {
            closedIn = true;
            pulseUntil = 0;
            return doing(Doing.MOVE_UP, Move.SPRINT);
        }
        if (progress >= bandsUntil)
            return free(runner, me, all, pace, spare && stamina > reserve * SPARE_FREE, scale);
        if (leader == null)
            return doing(Doing.ALONE, Move.CRUISE);
        if (front)
            return lead(runner, me, all, pace, leader, isLeader, spare, scale);
        // A pacemaker of a later style (no front runner in the field, or she took over): no band to keep behind herself.
        if (isLeader)
            return doing(Doing.LEAD, Move.CRUISE);
        return band(runner, leader, spare, scale, random);
    }

    /** Where the head of the field is. */
    private static double head(List<RaceTraffic.Body> all) {
        return all.stream().mapToDouble(RaceTraffic.Body::progress).sorted().skip(Math.max(0, all.size() - HEAD_OF_THE_FIELD)).findFirst().orElse(0);
    }

    /** Until the bands end, a front runner or runaway: in front, or getting there. */
    private Move lead(RaceRunner runner, RaceTraffic.Body me, List<RaceTraffic.Body> all, RacePacemaker pace, RaceTraffic.Body leader,
            boolean isLeader, boolean spare, double scale) {
        double progress = runner.progress();
        if (!spare)
            return doing(isLeader ? Doing.LEAD : Doing.SAVING, Move.CRUISE);
        // A runner of a later style in front of her: she takes her place back.
        for (RaceTraffic.Body other : all) {
            Position theirs = styleOf(other);
            if (other.who() != me.who() && other.who() != pace.away() && theirs != null && order(theirs) > order(style)
                    && other.progress() > progress + 0.5)
                return doing(Doing.RETAKE, Move.SPRINT);
        }
        if (isLeader) {
            int fronts = 0;
            boolean first = true;
            double second = Double.NEGATIVE_INFINITY;
            for (RaceTraffic.Body other : all) {
                Position theirs = styleOf(other);
                if (theirs != null && front(theirs))
                    fronts++;
                if (other.who() == me.who() || other.who() == pace.away())
                    continue;
                if (other.progress() > progress)
                    first = false;
                else
                    second = Math.max(second, other.progress());
            }
            List<? extends Double> leads = UmapyoiConfig.RACE_AI_LEAD.get();
            double target = (style == Position.RUNAWAY ? fromList(leads, 1, 6.5) : fronts <= 1 ? fromList(leads, 0, 4) : fromList(leads, 2, 2)) * scale;
            double ahead = progress - second;
            if (!first || ahead < target * LEAD_CLOSE)
                opening = true;
            else if (ahead >= target)
                opening = false;
            if (opening)
                return doing(Doing.OPEN, Move.SPRINT);
            double tempo = UmapyoiConfig.RACE_AI_PACEMAKER_TEMPO.get();
            return doing(Doing.LEAD, tempo > 1 ? new Move(true, runner.cruise() * tempo) : Move.CRUISE);
        }
        // Another front runner: early on she tries to get past the one in front.
        Position theirs = styleOf(leader);
        double behind = leader.progress() - progress;
        if (progress < distance * FIGHT_UNTIL && theirs != null && front(theirs) && behind > 0 && behind < FIGHT_REACH * scale)
            return doing(Doing.FIGHT, Move.SPRINT);
        return doing(Doing.CRUISE, Move.CRUISE);
    }

    /** Until the bands end, a pace chaser, late surger or end closer: her distance behind the pacemaker. */
    private Move band(RaceRunner runner, RaceTraffic.Body leader, boolean spare, double scale, RandomSource random) {
        List<? extends Double> bands = UmapyoiConfig.RACE_AI_BANDS.get();
        int at = 2 * (order(style) - 2);
        double low = fromList(bands, at, 3) * scale;
        double high = Math.max(low, fromList(bands, at + 1, 6) * scale);
        double behind = leader.progress() - runner.progress();
        if (chasing && (behind <= chaseTo || !spare)) {
            chasing = false;
        } else if (!chasing && spare && behind > high) {
            chasing = true;
            chaseTo = low + random.nextDouble() * (high - low);
        }
        if (chasing)
            return doing(Doing.CHASE, Move.SPRINT);
        // Nobody holds back for a pacemaker of a later style than hers.
        Position theirs = styleOf(leader);
        if (behind < low && (theirs == null || order(theirs) <= order(style)))
            return doing(Doing.EASE, new Move(false, runner.cruise() * PACE_DOWN));
        return doing(spare ? Doing.BAND : Doing.SAVING, Move.CRUISE);
    }

    /**
     * Between the bands and the final leg, with stamina to spare: a front runner keeps the lead over the later styles;
     * the others move up while there's anyone in front. A couple of seconds at a time.
     */
    private Move free(RaceRunner runner, RaceTraffic.Body me, List<RaceTraffic.Body> all, @Nullable RacePacemaker pace, boolean spare,
            double scale) {
        if (ticks < pulseUntil)
            return doing(doing, Move.SPRINT);
        if (!spare)
            return doing(Doing.SAVING, Move.CRUISE);
        if (ticks < pulseAgain)
            return doing(Doing.CRUISE, Move.CRUISE);
        double progress = runner.progress();
        Object away = pace == null ? null : pace.away();
        boolean go = false;
        if (front(style)) {
            for (RaceTraffic.Body other : all) {
                Position theirs = styleOf(other);
                double behind = progress - other.progress();
                if (other.who() != me.who() && theirs != null && order(theirs) > order(style) && behind > -0.5 && behind < KEEP_LEAD * scale)
                    go = true;
            }
        } else {
            for (RaceTraffic.Body other : all)
                if (other.who() != me.who() && other.who() != away && other.progress() > progress + 1)
                    go = true;
        }
        if (!go)
            return doing(Doing.CRUISE, Move.CRUISE);
        pulseUntil = ticks + PULSE;
        pulseAgain = ticks + PULSE_AGAIN;
        return doing(front(style) ? Doing.KEEP_LEAD : Doing.MOVE_UP, Move.SPRINT);
    }

    /** Stamina it takes to sprint from {@code from} to the finish, counting each phase and slope. */
    static double toFinish(RaceRunner runner, double from) {
        double distance = runner.layout().distance();
        double[] edges = { 0, distance * UmapyoiConfig.RACE_PHASE_MIDDLE_FROM.get(), distance * UmapyoiConfig.RACE_PHASE_FINAL_FROM.get(),
                distance * UmapyoiConfig.RACE_PHASE_SPURT_FROM.get(), distance };
        RacePhase[] phases = { RacePhase.OPENING, RacePhase.MIDDLE, RacePhase.FINAL, RacePhase.LAST_SPURT };
        double need = 0;
        for (int i = 0; i < phases.length; i++) {
            double start = Math.max(from, edges[i]);
            double end = Math.min(distance, edges[i + 1]);
            if (end <= start)
                continue;
            double cost = RaceRunner.phaseCost(phases[i]) * runner.setup().ground().drain() * runner.drainFactor(phases[i]);
            need += Math.max(runner.sprintBlocks(start, end) * cost, (end - start) * runner.floorPerBlock());
        }
        return need;
    }

    /**
     * Stamina she would have left at the finish, a fraction of the full bar, if she sprinted there from here, or from
     * where she may at the earliest; below zero if it doesn't reach that far.
     */
    static double arrivesWith(RaceRunner runner) {
        double from = Math.max(runner.progress(), runner.layout().distance() * UmapyoiConfig.RACE_AI_BAND_UNTIL.get());
        return runner.staminaFraction() - (toFinish(runner, from) + toCruise(runner, runner.progress(), from)) / runner.stats().stamina();
    }

    /** Seconds of sprinting in the final leg a full bar of stamina pays for. */
    static double sprintsFor(RaceRunner runner) {
        return runner.stats().stamina() / (runner.fullSpeed(RacePhase.FINAL) * RaceRunner.phaseCost(RacePhase.FINAL)
                * runner.setup().ground().drain() * runner.drainFactor(RacePhase.FINAL));
    }

    /**
     * Seconds she loses for want of stamina if she would come to the finish with this much of the bar left: she can't
     * sprint all the way, and her speed bonus falls once she's low.
     */
    static double lostForStamina(RaceRunner runner, double arrives) {
        double target = UmapyoiConfig.RACE_AI_END_TARGET.get(), cruise = UmapyoiConfig.RACE_CRUISE_RATIO.get();
        double sprinting = (1 - cruise) * RaceRunner.phaseGain(RacePhase.FINAL) / cruise;
        return sprintsFor(runner) * (Math.max(0, target - arrives) * sprinting + runner.bonusShare(RacePhase.FINAL)
                * RaceStats.bonusLost(Math.max(arrives, target), runner.stats().emptyFloor(), runner.stats().lowLine()));
    }

    /** Stamina that only cruising from {@code from} to {@code to} still costs (a skill held all race can make cruising cost). */
    private static double toCruise(RaceRunner runner, double from, double to) {
        return Math.max(0, to - from) * runner.floorPerBlock();
    }

    /**
     * Roughly what slowing from her speed now down to her cruise costs: what's above the cruise is still paid for on
     * the way down, about half of it on average.
     */
    private static double toSlow(RaceRunner runner) {
        double over = runner.speed() - runner.cruise();
        if (over <= 0)
            return 0;
        double blocks = (runner.speed() + runner.cruise()) / 2 * over / UmapyoiConfig.RACE_DECEL.get();
        RacePhase phase = runner.phase();
        return blocks / 2 * RaceRunner.phaseCost(phase) * runner.setup().ground().drain() * runner.drainFactor(phase);
    }

    /** In the last spurt, somebody who was close behind her a tick ago is now just ahead. Keeps count of who's behind every tick. */
    private boolean passed(RaceRunner runner, RaceTraffic.Body me, List<RaceTraffic.Body> all) {
        boolean spurt = runner.phase() == RacePhase.LAST_SPURT;
        boolean passed = false;
        List<Object> behind = new ArrayList<>();
        for (RaceTraffic.Body other : all) {
            if (other.who() == me.who())
                continue;
            double gap = other.progress() - me.progress();
            if (gap < 0 && gap > -BEHIND_WATCH)
                behind.add(other.who());
            else if (spurt && gap >= 0 && gap <= PASSED_BY && closeBehind.contains(other.who()))
                passed = true;
        }
        closeBehind.clear();
        closeBehind.addAll(behind);
        return passed;
    }
}
