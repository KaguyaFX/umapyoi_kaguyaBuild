package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.util.RandomSource;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.utils.Position;

/**
 * Whom the computer runners pace themselves on until their last sprint (the original game's pacemaker for
 * position keeping):
 * <ul>
 * <li>At the gates, one of the computer runners: a runaway if there is one, else a front runner, else a pace
 * chaser, else anyone.</li>
 * <li>After that, whoever leads the whole field for {@link #TAKE_OVER} ticks takes over, players too.</li>
 * <li>A pacemaker more than {@code race_pacemaker_drop} blocks clear of the rest gets chased: the front runners and
 * the best of the rest go after her, and the field paces on the best of the rest. Every two seconds they look
 * whether the gap is closing; once it isn't, she's let go (nobody chases her) until the gap is back to half the
 * distance, when she's the pacemaker again.</li>
 * </ul>
 */
final class RacePacemaker {
    /** Three seconds in front of everyone makes one the pacemaker. */
    private static final int TAKE_OVER = 60;
    /** How often those chasing a runaway look whether they're getting any closer. */
    private static final int LOOK_EVERY = 40;

    /** Distances in blocks are given for 2400 m; other races scale them like the original game's distance coefficient. */
    private final double scale;
    @Nullable
    private Object who;
    @Nullable
    private Object leading;
    private int leadingFor;
    /** The pacemaker is clear of the rest. */
    private boolean away;
    /** ...and they're going after her. */
    private boolean chasing;
    private double lastGap;
    private int lookIn;
    @Nullable
    private RaceTraffic.Body current;

    private RacePacemaker(@Nullable Object who, double meters) {
        this.who = who;
        this.scale = scale(meters);
    }

    /** How the block distances given for 2400 m scale to a race of this length. */
    static double scale(double meters) {
        return (1 + 0.0008 * (meters - 1000)) / (1 + 0.0008 * 1400);
    }

    static RacePacemaker pick(List<RaceOpponent> opponents, double meters, RandomSource random) {
        for (Position style : new Position[] { Position.RUNAWAY, Position.FRONT_RUNNER, Position.PACE_CHASER }) {
            List<RaceOpponent> these = new ArrayList<>();
            for (RaceOpponent opponent : opponents)
                if (opponent.style() == style)
                    these.add(opponent);
            if (!these.isEmpty())
                return new RacePacemaker(these.get(random.nextInt(these.size())), meters);
        }
        return new RacePacemaker(opponents.isEmpty() ? null : opponents.get(random.nextInt(opponents.size())), meters);
    }

    double scale() {
        return scale;
    }

    /** Once a tick, before anyone moves. */
    void update(List<RaceTraffic.Body> all) {
        current = null;
        RaceTraffic.Body first = null;
        for (RaceTraffic.Body body : all)
            if (first == null || body.progress() > first.progress())
                first = body;
        if (first == null)
            return;
        if (first.who() == leading) {
            leadingFor++;
        } else {
            leading = first.who();
            leadingFor = 1;
        }
        if (leadingFor >= TAKE_OVER && who != leading) {
            who = leading;
            away = false;
            chasing = false;
        }
        RaceTraffic.Body pace = find(all, who);
        if (pace == null) {
            // Finished or gone: whoever leads takes over at once.
            who = first.who();
            away = false;
            chasing = false;
            pace = first;
        }
        RaceTraffic.Body rest = null;
        for (RaceTraffic.Body body : all)
            if (body.who() != pace.who() && (rest == null || body.progress() > rest.progress()))
                rest = body;
        if (rest != null) {
            double clear = pace.progress() - rest.progress();
            double drop = UmapyoiConfig.RACE_PACEMAKER_DROP.get() * scale;
            if (!away && clear > drop) {
                away = true;
                chasing = true;
                lastGap = clear;
                lookIn = LOOK_EVERY;
            } else if (away && clear < drop / 2) {
                away = false;
                chasing = false;
            } else if (away && chasing && --lookIn <= 0) {
                // Not getting any closer: let her go.
                chasing = clear < lastGap - 0.1;
                lastGap = clear;
                lookIn = LOOK_EVERY;
            }
        } else {
            away = false;
            chasing = false;
        }
        current = away ? rest : pace;
    }

    /** Whom to pace on this tick; null if nobody. */
    @Nullable
    RaceTraffic.Body current() {
        return current;
    }

    /** The pacemaker who got clear of the rest, if any: the field paces on the best of the rest instead. */
    @Nullable
    Object away() {
        return away ? who : null;
    }

    /** Somebody got clear and the front runners and the best of the rest are going after her. */
    boolean chasing() {
        return away && chasing;
    }

    @Nullable
    private static RaceTraffic.Body find(List<RaceTraffic.Body> all, @Nullable Object who) {
        if (who == null)
            return null;
        for (RaceTraffic.Body body : all)
            if (body.who() == who)
                return body;
        return null;
    }
}
