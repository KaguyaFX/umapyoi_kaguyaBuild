package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.utils.Position;

/**
 * The original game's fights for position and duels, for everyone running, players too ({@code race_contests}).
 * Once a tick, after everyone is counted, it tells each runner whether she's in one ({@link RaceRunner#contest}).
 * <ul>
 * <li>Fight for position (位置取り争い): from 150 m in until a quarter of the race, front runners close behind or
 * beside the leading front runner (runaways among runaways) fight her for the lead: faster, and dearer in stamina,
 * for a while (more with guts). Once a race each; it's over at three eighths of the race, or when she's dropped
 * away from the others.</li>
 * <li>Duel (追い比べ): on the final straight, a runner side by side with somebody in the front half of the field
 * for a second and a half duels: faster and quicker to accelerate (more with guts) until nobody is beside her any
 * more or she's nearly out of stamina. Not with less than 15% stamina; over below 5%. The original also wants them
 * about as fast as each other; here skills set runners much further apart, and staying together says enough.</li>
 * </ul>
 */
final class RaceContests {
    enum Kind {
        NONE, FIGHT, DUEL
    }

    /** Fights start this far in (metres), and until this share of the race; whatever's left ends here. */
    private static final double FIGHT_FROM_METERS = 150;
    private static final double FIGHT_UNTIL = 0.25;
    private static final double FIGHT_OVER = 0.375;
    /** Close enough to the leading front runner to fight her (blocks along, across), front runners and runaways; and too far to go on. */
    private static final double FIGHT_ALONG = 1.2, FIGHT_ACROSS = 2;
    private static final double RUNAWAY_ALONG = 1.6, RUNAWAY_ACROSS = 4;
    private static final double FIGHT_DROPPED = 1.6, RUNAWAY_DROPPED = 2.5;
    /** Side by side for a duel (how close: {@code race_duel_range}), for this many ticks. */
    private static final int DUEL_AFTER = 30;
    /** Somebody this close along (and not too far across, {@code race_duel_range}) keeps a duel going. */
    private static final double DUEL_KEPT = 2.5;
    private static final double DUEL_FROM_STAMINA = 0.15, DUEL_UNTIL_STAMINA = 0.05;

    private final RaceLayout layout;
    private final double metersPerBlock;
    /** Ticks of fighting left, by runner; who has fought already. */
    private final Map<RaceRunner, Integer> fighting = new HashMap<>();
    private final Set<RaceRunner> fought = new HashSet<>();
    /** Ticks side by side with somebody to duel, by runner; who is dueling. */
    private final Map<RaceRunner, Integer> beside = new HashMap<>();
    private final Set<RaceRunner> dueling = new HashSet<>();

    RaceContests(RaceLayout layout) {
        this.layout = layout;
        this.metersPerBlock = UmapyoiConfig.RACE_METERS_PER_BLOCK.get();
    }

    /** Once a tick, before anyone moves. */
    void update(List<RaceTraffic.Body> all) {
        List<RaceTraffic.Body> running = new ArrayList<>();
        for (RaceTraffic.Body body : all)
            if (body.runner() != null && body.runner().started())
                running.add(body);
        if (!UmapyoiConfig.RACE_CONTESTS.get()) {
            for (RaceTraffic.Body body : running)
                body.runner().contest(Kind.NONE, 0, 0, 1);
            return;
        }
        fights(running);
        duels(running);
        List<? extends Double> fight = UmapyoiConfig.RACE_POSITION_FIGHT.get();
        List<? extends Double> duel = UmapyoiConfig.RACE_DUEL.get();
        for (RaceTraffic.Body body : running) {
            RaceRunner runner = body.runner();
            double guts = runner.stats().guts();
            if (dueling.contains(runner) || RaceDebug.dueling(body.who()))
                runner.contest(Kind.DUEL, at(duel, 0, 0.14) * guts, at(duel, 1, 0.3) * guts, 1);
            else if (fighting.containsKey(runner))
                runner.contest(Kind.FIGHT, at(fight, 0, 0.02) * guts, 0,
                        runner.stats().style() == Position.RUNAWAY ? at(fight, 4, 2.5) : at(fight, 3, 1.4));
            else
                runner.contest(Kind.NONE, 0, 0, 1);
        }
    }

    private static double at(List<? extends Double> values, int index, double otherwise) {
        return UmapyoiConfig.entry(values, index, otherwise);
    }

    private void fights(List<RaceTraffic.Body> running) {
        double distance = layout.distance();
        for (Position group : new Position[] { Position.FRONT_RUNNER, Position.RUNAWAY }) {
            boolean runaways = group == Position.RUNAWAY;
            List<RaceTraffic.Body> members = new ArrayList<>();
            for (RaceTraffic.Body body : running)
                if (body.runner().stats().style() == group)
                    members.add(body);
            RaceTraffic.Body lead = null;
            for (RaceTraffic.Body body : members)
                if (lead == null || body.progress() > lead.progress())
                    lead = body;
            // Who goes on.
            for (RaceTraffic.Body body : members) {
                RaceRunner runner = body.runner();
                Integer left = fighting.get(runner);
                if (left == null)
                    continue;
                boolean near = false;
                for (RaceTraffic.Body other : members)
                    if (other != body && fighting.containsKey(other.runner())
                            && Math.abs(other.progress() - body.progress()) <= (runaways ? RUNAWAY_DROPPED : FIGHT_DROPPED)
                            && Math.abs(other.offset() - body.offset()) <= (runaways ? RUNAWAY_ACROSS : FIGHT_ACROSS) * 1.5)
                        near = true;
                if (left <= 1 || !near || body.progress() >= distance * FIGHT_OVER)
                    fighting.remove(runner);
                else
                    fighting.put(runner, left - 1);
            }
            // Who starts.
            if (lead == null || members.size() < 2)
                continue;
            List<RaceTraffic.Body> joining = new ArrayList<>();
            for (RaceTraffic.Body body : members) {
                if (body == lead)
                    continue;
                double progress = body.progress();
                if (progress * metersPerBlock < FIGHT_FROM_METERS || progress >= distance * FIGHT_UNTIL)
                    continue;
                if (lead.progress() - progress <= (runaways ? RUNAWAY_ALONG : FIGHT_ALONG)
                        && Math.abs(lead.offset() - body.offset()) <= (runaways ? RUNAWAY_ACROSS : FIGHT_ACROSS))
                    joining.add(body);
            }
            if (!joining.isEmpty())
                joining.add(lead);
            for (RaceTraffic.Body body : joining) {
                RaceRunner runner = body.runner();
                if (fought.add(runner)) {
                    List<? extends Double> fight = UmapyoiConfig.RACE_POSITION_FIGHT.get();
                    double seconds = at(fight, 1, 6) + at(fight, 2, 6) * runner.stats().guts();
                    fighting.put(runner, (int) Math.round(seconds * 20));
                }
            }
        }
    }

    private void duels(List<RaceTraffic.Body> running) {
        double straight = layout.finalStraightFrom();
        List<? extends Double> range = UmapyoiConfig.RACE_DUEL_RANGE.get();
        double along = at(range, 0, 2), across = at(range, 1, 2), keptAcross = at(range, 2, 2.5);
        List<RaceTraffic.Body> order = new ArrayList<>(running);
        order.sort((a, b) -> Double.compare(b.progress(), a.progress()));
        int frontHalf = (order.size() + 1) / 2;
        for (RaceTraffic.Body body : running) {
            RaceRunner runner = body.runner();
            double stamina = runner.staminaFraction();
            if (body.progress() < straight || body.progress() >= layout.distance()) {
                beside.remove(runner);
                dueling.remove(runner);
                continue;
            }
            if (dueling.contains(runner)) {
                boolean kept = false;
                for (RaceTraffic.Body other : running)
                    if (other != body && Math.abs(other.progress() - body.progress()) <= DUEL_KEPT
                            && Math.abs(other.offset() - body.offset()) <= keptAcross)
                        kept = true;
                if (!kept || stamina < DUEL_UNTIL_STAMINA)
                    dueling.remove(runner);
                continue;
            }
            boolean rival = false;
            if (stamina >= DUEL_FROM_STAMINA)
                for (int i = 0; i < Math.min(frontHalf, order.size()); i++) {
                    RaceTraffic.Body other = order.get(i);
                    if (other != body && Math.abs(other.progress() - body.progress()) < along
                            && Math.abs(other.offset() - body.offset()) < across)
                        rival = true;
                }
            int ticks = rival ? beside.getOrDefault(runner, 0) + 1 : 0;
            beside.put(runner, ticks);
            if (ticks >= DUEL_AFTER)
                dueling.add(runner);
        }
    }
}
