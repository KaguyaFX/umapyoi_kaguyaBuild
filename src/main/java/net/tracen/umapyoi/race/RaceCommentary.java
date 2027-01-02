package net.tracen.umapyoi.race;

import static net.tracen.umapyoi.race.CourseLibrary.METERS_PER_BLOCK;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import org.jetbrains.annotations.Nullable;

import net.tracen.umapyoi.race.RaceSession.Place;
import net.tracen.umapyoi.utils.Position;

/**
 * What a race's commentator says, and when: who it is about and the numbers, not the words. Nothing waits in a queue: each tick
 * he looks at what is true now and begins what weighs most, if he is free, so he never says what is no longer so.
 */
final class RaceCommentary {
    enum Kind {
        START(60), FORMATION(50), LEAD(85), SIDE_BY_SIDE(86), BURST(84), CLOSING(80), CHASED(45), FADING(40), FAVOURITE(35), CLEAR(20),
        CORNER(55), FINAL_STRAIGHT(82), SECTION(25), SLOPE(35), TO_GO(30), ORDER(10), SPREAD(5), FINISH(100), RESULT(95), PLACES(15);

        final int weight;

        Kind(int weight) {
            this.weight = weight;
        }
    }

    /**
     * @param how     which situation of its kind this is, as the words are filed
     * @param turn    how many times this situation has been told before in this race (0 the first time)
     * @param gates   who it is about
     * @param numbers hundredths of a second, tenths of a block a second, metres to go, gaps in lengths, places from one, a place in the crowd's favour (0: not known), the winning margin in thousandths of a second
     */
    record Line(Kind kind, String how, int turn, List<Integer> gates, List<Integer> numbers) {
        boolean loud() {
            return kind.weight >= CUT_WEIGHT;
        }
    }

    /** A part of the course the first comes to, {@code from} blocks after the start. */
    private record Landmark(double from, Kind kind, String how) {
    }

    private static final int GATE_SLOTS = RaceSession.STALLS + 1;
    private static final int FORMATION_METERS = 200, SPRINT_METERS = 200, METERS_PER_LENGTH = 4;
    /** To the finish; told of in races at least half as long again. */
    private static final int[] MARKS_METERS = { 3000, 2000, 1000, 400, 200 };
    private static final int FAR_MARK_METERS = 1000;
    /** Of a course that is one straight, as much as this is the final one. */
    private static final int STRAIGHT_COURSE_METERS = 400;
    private static final int LINE_TICKS = 50, SPRINT_LINE_TICKS = 30, LIST_TICKS = 62, BREATH_TICKS = 8, CUT_AFTER_TICKS = 20;
    private static final int CUT_WEIGHT = 80, QUIET_TICKS = 160, ORDER_SIZE = 3, START_TICKS = 20, TURNED_TICKS = 60;
    private static final int LEAD_TICKS = 20, SPRINT_LEAD_TICKS = 8, BESIDE_TICKS = 12, BESIDE_EVERY_TICKS = 100;
    private static final int CLEAR_TICKS = 60, ENTRY_WINDOW_TICKS = 60, MARK_WINDOW_TICKS = 20, LANDMARK_WINDOW_TICKS = 40;
    private static final double BESIDE_METERS = 1.5, ABREAST_METERS = 2.5, CLEAR_METERS = 15, CLEAR_AGAIN = 1.5, FADED_METERS = 12;
    private static final int ALONE_METERS = 12, TIGHT_METERS = 3, PAIR_METERS = 4, PACKED_METERS = 40, LONG_METERS = 100;
    private static final int HUGE_METERS = 40, GROUP_METERS = 6, WIDE_BLOCKS = 3, LAST_METERS = 16, FRONT_TIGHT_METERS = 8;
    private static final int CLOSE_METERS = 2, AHEAD_METERS = 20, HELD_METERS = 8, RUN_IN_METERS = 40, EASY_THOUSANDTHS = 800;
    /** Less than this the result card gives in words: a nose, a head, a neck. */
    private static final int NECK_THOUSANDTHS = 67;
    private static final double QUICK_SECONDS = 0.1, LATE_SECONDS = 0.5, LATE_BLOCKS = 0.3, SLOPE_PERCENT = 1, SLOPE_METERS = 100, SECTION_METERS = 200;
    /** Fewer are no crowd, whatever the distances; and whoever is this far behind the others is left out of it. */
    private static final int CROWD = 5, LOST_METERS = 100;
    private static final int FADED_PLACE = 4, LEAD_FAR_METERS = 25, CLOSING_FAR_METERS = 28, CLOSING_NEAR_METERS = 8, SIDE_BLOCKS = 2;
    private static final int GAIN_SECONDS = 2, GAIN_TICKS = GAIN_SECONDS * 20, CLIMB_TICKS = 80, MEMORY_TICKS = 160, CLOSING_EVERY_TICKS = 120;
    private static final double GAIN_METERS_PER_SECOND = 2.5, CATCH_SECONDS = 8, NEAR_METERS = 4, FAR_METERS = 100;
    /** So fast for a second that nobody can miss it: blocks a second, and against the middle of the field. */
    private static final double BURST_SPEED = 13, BURST_AHEAD = 1.3;
    private static final int SECOND_TICKS = 20;
    /** Whoever climbs this many places is storming up even if the first is out of reach, once she is this far to the front. */
    private static final int CLIMBED_PLACES = 3, CLIMBED_TO = 4;

    private final RaceLayout layout;
    private final Position[] styles;
    private final List<Integer> popularity;
    private final int favourite;
    private final double closingFrom, halfway, straightFrom;
    private final List<Landmark> landmarks = new ArrayList<>();
    private final Map<Kind, Map<String, Integer>> told = new EnumMap<>(Kind.class);
    /** By tick, going round: each gate's place (0: not there) and metres behind the first. */
    private final int[][] ranks = new int[MEMORY_TICKS + 1][GATE_SLOTS];
    private final double[][] gaps = new double[MEMORY_TICKS + 1][GATE_SLOTS];
    /** By tick, going round: the first's progress. */
    private final double[] firsts = new double[MEMORY_TICKS + 1];
    private final Place[] runners = new Place[GATE_SLOTS];
    private int[] rank;
    private double[] gap;
    private final int[] closingAgain = new int[GATE_SLOTS];
    private final double[] lastClosing = new double[GATE_SLOTS], lastClear = new double[GATE_SLOTS], widest = new double[GATE_SLOTS];
    /** Named as first at some time; and told since that she has dropped back. */
    private final BitSet led = new BitSet(GATE_SLOTS);
    private final boolean[] faded = new boolean[GATE_SLOTS];
    private int size, leading, overtaken, second, leadingFor, besideFor, clearFor;
    private int named, besideAgain, straightUntil = -1, markUntil = -1, mark;
    private int cornerUntil = -1, landmarkUntil = -1, passed;
    private List<Integer> beside = List.of();
    private double furthest, margin;
    private boolean straight, sprint;
    /** The lead has changed hands since the field settled, told or not. */
    private boolean taken;
    /** With nothing better to say he goes down the field, a few at a time: how many he has been through. */
    private int through;
    /** The winner is home; too close to say who until the result is announced. */
    private boolean finished, close;
    /** How many places have been read out. */
    private int read;
    private int started, free, cutIn, weight;
    @Nullable
    private Line best;

    /**
     * @param styles     by gate, null where nobody runs
     * @param popularity the gates from the favourite on, empty if that isn't known
     */
    RaceCommentary(RaceLayout layout, Position[] styles, List<Integer> popularity) {
        this.layout = layout;
        this.styles = styles;
        this.popularity = popularity;
        favourite = popularity.isEmpty() ? 0 : popularity.getFirst();
        double corner = layout.finalCornerFrom(), late = layout.distance() * 0.6;
        closingFrom = corner > 0 ? Math.min(corner, late) : late;
        straightFrom = layout.finalStraightFrom() > 0 ? layout.finalStraightFrom() : layout.distance() - STRAIGHT_COURSE_METERS / METERS_PER_BLOCK;
        halfway = layout.distance() / 2;
        for (Kind kind : Kind.values())
            told.put(kind, new HashMap<>());
        landmarks.add(new Landmark(halfway, Kind.SECTION, "half"));
        stretches(SECTION_METERS, i -> {
            var section = layout.section(i);
            return layout.onFinalStraight(i) || !section.straight() ? "" : section.falseStraight() ? "false" : section.home() ? "home" : "back";
        }, Kind.SECTION);
        stretches(SLOPE_METERS, i -> layout.grade(i) >= SLOPE_PERCENT ? i >= straightFrom ? "up_straight" : "up" : layout.grade(i) <= -SLOPE_PERCENT ? "down" : "",
                Kind.SLOPE);
        landmarks.removeIf(landmark -> landmark.from() * METERS_PER_BLOCK < FORMATION_METERS);
        landmarks.sort(Comparator.comparingDouble(Landmark::from));
    }

    /** Every stretch at least so long that is the same thing all the way ("" for nothing) is a landmark. */
    private void stretches(double meters, IntFunction<String> what, Kind kind) {
        int blocks = (int) layout.distance();
        for (int from = 0, to; from < blocks; from = to) {
            String how = what.apply(from);
            for (to = from + 1; to < blocks && what.apply(to).equals(how);)
                to++;
            if (!how.isEmpty() && (to - from) * METERS_PER_BLOCK >= meters)
                landmarks.add(new Landmark(from, kind, how));
        }
    }

    /**
     * Once a tick from the opening of the gates, and on while they walk on after it.
     *
     * @param over      nobody else comes home
     * @param announced the result is
     * @return a line the commentator begins now, or null
     */
    @Nullable
    Line update(int tick, List<Place> places, boolean over, boolean announced) {
        if (finished && (tick < free || close && !announced))
            return null;
        List<Place> field = new ArrayList<>();
        for (Place place : places)
            if (place.time() >= 0 || place.progress() >= 0 || tick == START_TICKS && place.progress() > -1)
                field.add(place);
        field.sort(Place.ORDER);
        if (field.isEmpty())
            return null;

        Place first = field.getFirst();
        double progress = first.progress(), left = (layout.distance() - progress) * METERS_PER_BLOCK;
        sprint = left <= SPRINT_METERS || first.time() >= 0;
        straight = progress >= straightFrom;
        List<Integer> order = new ArrayList<>();
        rank = ranks[tick % ranks.length];
        gap = gaps[tick % gaps.length];
        firsts[tick % firsts.length] = progress;
        Arrays.fill(rank, 0);
        Arrays.fill(gap, 0);
        for (Place place : field) {
            int gate = place.lane() + 1;
            runners[gate] = place;
            order.add(gate);
            rank[gate] = order.size();
            gap[gate] = (progress - place.progress()) * METERS_PER_BLOCK;
        }
        // Somebody left: places and distances to the first are no longer what they were, though nobody ran any faster.
        if (order.size() < size)
            for (int i = 0; i < ranks.length; i++)
                if (ranks[i] != rank) {
                    Arrays.fill(ranks[i], 0);
                    Arrays.fill(gaps[i], 0);
                }
        size = order.size();
        best = null;
        weight = tick < free ? CUT_WEIGHT : 0;
        List<Integer> pair = order.subList(0, Math.min(2, order.size()));
        int leader = order.getFirst();
        second = pair.size() == 2 ? pair.getLast() : 0;
        margin = gap[second];
        if (first.time() < 0)
            follow(tick, leader, progress);
        if (named == 0) {
            if (tick == START_TICKS)
                start(order);
            if (progress * METERS_PER_BLOCK >= FORMATION_METERS)
                offer(Kind.FORMATION, from(order, 0), List.of(), size == 1 ? "solo" : null, size == 2 ? "duel" : null,
                        size > 2 && margin >= ALONE_METERS ? "alone" : null, runaway(leader), size > 2 && tight(TIGHT_METERS) ? "pair" : null, size > 2 ? "plain" : null);
        } else if (finished) {
            // The first three, then the rest: each lot once it is home, or as many of it as will be.
            int home = (int) field.stream().filter(place -> place.time() >= 0).count();
            List<Integer> lot = from(order.subList(0, home), Math.min(read, home));
            if (lot.isEmpty() || lot.size() < ORDER_SIZE && home < size && !over)
                return null;
            if (read == 0 && (lot.size() == ORDER_SIZE || size == 2 && home == 2)) {
                int time = round((field.get(1).time() - first.time()) * 1000);
                offer(Kind.RESULT, lot, List.of(time), size == 2 ? "duel" : null, time < NECK_THOUSANDTHS ? "close" : null,
                        time >= EASY_THOUSANDTHS ? "easy" : null, "plain");
            } else if (size > 2) {
                offer(Kind.PLACES, lot, List.of(read + 1, read + lot.size()), lot.size() == 1 ? "one" : "some");
            }
        } else if (first.time() >= 0) {
            int fancied = popularity.indexOf(leader) + 1;
            String how = least(Kind.FINISH, tight(CLOSE_METERS) ? "close" : null,
                    popularity.size() >= CROWD && fancied > (popularity.size() + 1) / 2 ? "upset" : null,
                    leader != leading || leadingFor < TURNED_TICKS ? "turned" : null,
                    margin < AHEAD_METERS && mostBehind(second) >= margin + HELD_METERS ? "held" : null, margin >= AHEAD_METERS ? "easy" : null,
                    !taken ? "all_the_way" : null, closer(leader) ? "closer" : null,
                    runaway(leader), favourite(leader), "plain");
            // Whom she took it from needn't be the second.
            select(Kind.FINISH, how, how.equals("turned") ? List.of(leader, leader == leading ? overtaken : leading) : pair, List.of(fancied));
        } else if (tick >= cutIn) {
            running(tick, order, pair, progress, left);
        }
        if (best != null)
            begin(tick, best);
        return best;
    }

    private void start(List<Integer> order) {
        int late = 0, slow = GATE_SLOTS, quick = 0;
        for (int gate : order) {
            double took = runners[gate].start();
            if (took >= 0 && took <= QUICK_SECONDS && (quick == 0 || took < runners[quick].start()))
                quick = gate;
            if (took >= LATE_SECONDS || took < 0 && runners[gate].progress() < LATE_BLOCKS) {
                late++;
                slow = Math.min(slow, gate);
            }
        }
        if (quick != 0)
            offer(Kind.START, List.of(quick), List.of(round(runners[quick].start() * 100)), "quick");
        else if (late <= 2)
            offer(Kind.START, List.of(late == 0 ? leading : slow), List.of(), late == 0 ? "even" : "late");
    }

    private void begin(int tick, Line line) {
        started = tick;
        boolean list = line.kind() == Kind.RESULT || line.kind() == Kind.PLACES;
        free = tick + (list ? LIST_TICKS : sprint ? SPRINT_LINE_TICKS : LINE_TICKS) + BREATH_TICKS;
        cutIn = line.loud() ? free : tick + CUT_AFTER_TICKS;
        told.get(line.kind()).put(line.how(), line.turn() + 1);
        int who = line.gates().getFirst();
        switch (line.kind()) {
            case LEAD, FINAL_STRAIGHT, CLEAR, CORNER, SECTION -> name(who);
            case FORMATION, ORDER -> {
                if (through == 0)
                    name(who);
                through = Math.min(through + ORDER_SIZE, size);
            }
        }
        switch (line.kind()) {
            case SIDE_BY_SIDE -> {
                besideAgain = tick + BESIDE_EVERY_TICKS;
                beside = line.gates();
            }
            case CLOSING -> {
                closingAgain[who] = tick + CLOSING_EVERY_TICKS;
                lastClosing[who] = gap[who];
            }
            case FADING -> faded[who] = true;
            case CLEAR -> widest[who] = lastClear[who] = margin;
            case CHASED -> widest[who] = 0;
            case SPREAD -> through = 0;
            case FINAL_STRAIGHT -> straightUntil = -1;
            case TO_GO -> markUntil = -1;
            case CORNER -> cornerUntil = -1;
            case SECTION, SLOPE -> landmarkUntil = -1;
            case FINISH -> {
                finished = true;
                close = line.how().equals("close");
            }
            case RESULT, PLACES -> read += line.gates().size();
        }
    }

    private void name(int gate) {
        named = gate;
        led.set(gate);
    }

    private static List<Integer> from(List<Integer> order, int start) {
        return order.subList(start, Math.min(start + ORDER_SIZE, order.size()));
    }

    private void follow(int tick, int first, double progress) {
        leadingFor = first == leading ? leadingFor + 1 : 1;
        clearFor = margin >= CLEAR_METERS ? (first == leading ? clearFor + 1 : 1) : 0;
        besideFor = straight && tight(BESIDE_METERS) ? besideFor + 1 : 0;
        if (besideFor == 0)
            beside = List.of();
        if (first != leading) {
            taken |= named != 0;
            overtaken = leading;
            widest[leading] = 0;
        }
        leading = first;
        if (widest[first] > 0)
            widest[first] = Math.max(widest[first], margin);
        if (progress <= furthest)
            return;
        if (layout.finalStraightFrom() > 0 && furthest < straightFrom && straight)
            straightUntil = tick + ENTRY_WINDOW_TICKS;
        double corner = layout.finalCornerFrom();
        if (corner * METERS_PER_BLOCK >= FORMATION_METERS && corner < layout.finalStraightFrom() && furthest < corner && progress >= corner)
            cornerUntil = tick + ENTRY_WINDOW_TICKS;
        for (int meters : MARKS_METERS) {
            double from = layout.distance() - meters / METERS_PER_BLOCK;
            if (layout.distance() * METERS_PER_BLOCK >= meters * 1.5 && furthest < from && progress >= from) {
                mark = meters;
                markUntil = tick + MARK_WINDOW_TICKS;
            }
        }
        for (; passed < landmarks.size() && progress >= landmarks.get(passed).from(); passed++)
            landmarkUntil = tick + LANDMARK_WINDOW_TICKS;
        furthest = progress;
    }

    private void running(int tick, List<Integer> order, List<Integer> pair, double progress, double left) {
        // What happens now is told with the finish, which would cut any other line short.
        if (left <= RUN_IN_METERS)
            return;
        List<Integer> remaining = List.of(round(left));
        if (leading != named && leadingFor >= (sprint ? SPRINT_LEAD_TICKS : LEAD_TICKS))
            if (rank[named] == 0)
                offer(Kind.LEAD, List.of(leading, named), remaining, "gone");
            else
                offer(Kind.LEAD, List.of(leading, named), remaining, led.get(leading) ? "back" : null, mostBehind(leading) >= LEAD_FAR_METERS ? "far" : null,
                    sprint ? "sprint" : null, favourite(leading), straight && !sprint ? "straight" : null, progress < halfway ? "early" : null, "plain");
        if (besideFor >= BESIDE_TICKS && tick >= besideAgain) {
            int abreast = 2;
            while (abreast < order.size() && gap[order.get(abreast)] <= ABREAST_METERS)
                abreast++;
            boolean two = abreast == 2;
            offer(Kind.SIDE_BY_SIDE, order.subList(0, abreast), remaining, two && sprint ? "sprint" : null,
                    two && beside.size() == 2 && beside.containsAll(pair) ? "long" : null, two ? "two" : abreast == 3 ? "three" : "many");
        }
        if (told.get(Kind.BURST).isEmpty())
            burst(tick, order);
        if (progress >= closingFrom)
            closing(tick, order);
        for (int gate : order)
            if (led.get(gate) && !faded[gate] && rank[gate] >= FADED_PLACE && gap[gate] >= FADED_METERS)
                offer(Kind.FADING, List.of(gate), List.of(rank[gate]), runners[gate].exhausted() ? "spent" : null, runaway(gate), favourite(gate), "plain");
        if (clearFor >= CLEAR_TICKS && margin >= lastClear[leading] * CLEAR_AGAIN) {
            boolean first = lastClear[leading] == 0;
            offer(Kind.CLEAR, pair, List.of(lengths(margin)), margin >= HUGE_METERS ? "huge" : null, straight ? "straight" : null,
                    first ? "first" : null, runaway(leading), first ? null : "more");
        }
        if (!sprint && second != 0 && widest[leading] > 0 && margin <= widest[leading] / 2)
            offer(Kind.CHASED, pair, List.of(lengths(margin)), runaway(leading), "plain");
        if (!sprint && size >= CROWD && backHalf(favourite))
            offer(Kind.FAVOURITE, List.of(favourite), List.of(rank[favourite]), straight ? untold(Kind.FAVOURITE, "straight")
                    : layout.finalCornerFrom() > 0 && progress >= layout.finalCornerFrom() ? untold(Kind.FAVOURITE, "corner") : null);
        List<Integer> close = inTouch(order);
        landmarks(tick, pair, remaining, close.getLast(), progress, left);
        if (!sprint && tick - started >= QUIET_TICKS)
            downField(close);
    }

    private void landmarks(int tick, List<Integer> pair, List<Integer> remaining, int last, double progress, double left) {
        if (tick <= straightUntil && straight)
            offer(Kind.FINAL_STRAIGHT, pair, remaining, spacing(TIGHT_METERS), favourite(leading), "plain");
        if (tick <= markUntil && left <= mark) {
            boolean far = mark >= FAR_MARK_METERS;
            offer(Kind.TO_GO, pair, List.of(mark), far ? "far" : spacing(TIGHT_METERS), far ? null : "plain");
        }
        if (second != 0 && tick <= cornerUntil && progress >= layout.finalCornerFrom())
            offer(Kind.CORNER, pair, remaining, spacing(PAIR_METERS), packed(last) ? "packed" : null, "plain");
        if (tick <= landmarkUntil) {
            Landmark landmark = landmarks.get(passed - 1);
            if (progress >= landmark.from() && (landmark.kind() == Kind.SECTION || !sprint))
                offer(landmark.kind(), List.of(leading), remaining, landmark.how());
        }
    }

    /** All but those who have been left far behind. */
    private List<Integer> inTouch(List<Integer> order) {
        for (int i = Math.max(2, size / 2); i < size; i++)
            if (gap[order.get(i)] - gap[order.get(i - 1)] >= LOST_METERS)
                return order.subList(0, i);
        return order;
    }

    private void downField(List<Integer> order) {
        int last = order.getLast();
        if (size <= 2) {
            offer(Kind.ORDER, order, List.of(1, size, lengths(margin)), size == 2 ? "duel" : untold(Kind.ORDER, "solo"));
            return;
        }
        if (through >= order.size()) {
            offer(Kind.SPREAD, List.of(leading, last), List.of(lengths(gap[last])),
                    packed(last) ? "tight" : null, size >= CROWD && gap[last] >= LONG_METERS ? "long" : null, "plain");
            return;
        }
        List<Integer> group = from(order, through);
        int first = group.getFirst(), end = group.getLast();
        if (through == 0) {
            String how = least(Kind.ORDER, margin >= ALONE_METERS ? "front_alone" : null,
                    tight(PAIR_METERS) && gap[end] - margin >= ALONE_METERS ? "front_pair" : null,
                    group.size() == ORDER_SIZE && gap[end] <= FRONT_TIGHT_METERS ? "front_tight" : null, "front");
            select(Kind.ORDER, how, group, List.of(1, rank[end], lengths("front_alone".equals(how) ? margin : gap[first])));
            return;
        }
        int saving = 0;
        for (int gate : group)
            if (closer(gate) && backHalf(gate) && runners[gate].progress() < layout.finalFrom()) {
                saving = gate;
                break;
            }
        boolean back = end == last, tight = gap[end] - gap[first] <= GROUP_METERS;
        double before = gap[first] - gap[order.get(through - 1)], behind = gap[last] - gap[order.get(rank[last] - 2)];
        List<Integer> sides = new ArrayList<>(group);
        sides.sort(Comparator.comparingDouble(gate -> runners[gate].offset()));
        boolean wide = runners[sides.getLast()].offset() - runners[sides.getFirst()].offset() >= WIDE_BLOCKS;
        String how = least(Kind.ORDER, group.contains(favourite) ? "favourite" : null, saving != 0 ? "saving" : null,
                back && rank[last] == size && behind >= LAST_METERS ? "last" : null, group.size() == ORDER_SIZE && tight && wide ? "sides" : null,
                before >= ALONE_METERS ? back ? "back_gap" : "middle_gap" : null, !back && tight ? "middle_tight" : null, back ? "back" : "middle");
        double distance = gap[first];
        switch (how) {
            case "favourite", "saving" -> {
                first = how.equals("saving") ? saving : favourite;
                group = new ArrayList<>(group);
                group.remove(Integer.valueOf(first));
                group.addFirst(first);
                distance = gap[first];
            }
            case "last" -> {
                first = last;
                group = List.of(last);
                distance = behind;
            }
            case "sides" -> group = sides;
            case "back_gap", "middle_gap" -> distance = before;
        }
        select(Kind.ORDER, how, group, List.of(rank[first], rank[end], lengths(distance)));
    }

    /** The fastest over the last second, if that is out of the ordinary. */
    private void burst(int tick, List<Integer> order) {
        int[] there = ago(ranks, tick, SECOND_TICKS);
        double[] was = ago(gaps, tick, SECOND_TICKS), speeds = new double[size];
        double first = firsts[Math.floorMod(tick - SECOND_TICKS, firsts.length)], most = 0;
        int fastest = 0;
        for (int i = 0; i < size; i++) {
            int gate = order.get(i);
            if (there[gate] == 0)
                return;
            speeds[i] = runners[gate].progress() - first + was[gate] / METERS_PER_BLOCK;
            if (speeds[i] > most) {
                most = speeds[i];
                fastest = gate;
            }
        }
        Arrays.sort(speeds);
        if (most >= BURST_SPEED && most >= speeds[size / 2] * BURST_AHEAD)
            offer(Kind.BURST, fastest == leading ? List.of(fastest) : List.of(fastest, leading), List.of(round(most * 10), rank[fastest]),
                    fastest == leading ? "first" : "behind");
    }

    /** Somebody storming up: about to reach the first, or past several others in a few seconds. Of those, who gets there soonest. */
    private void closing(int tick, List<Integer> order) {
        int[] longAgo = ago(ranks, tick, MEMORY_TICKS), before = ago(ranks, tick, CLIMB_TICKS);
        double[] was = ago(gaps, tick, GAIN_TICKS);
        double soonest = Double.POSITIVE_INFINITY;
        for (int gate : order) {
            double behind = gap[gate], gain = (was[gate] - behind) / GAIN_SECONDS, seconds = behind / gain;
            if (longAgo[gate] == 0 || behind < NEAR_METERS || gain < GAIN_METERS_PER_SECOND || seconds >= soonest || tick < closingAgain[gate]
                    || lastClosing[gate] > 0 && behind > lastClosing[gate] / 2)
                continue;
            boolean reaches = seconds <= CATCH_SECONDS && behind <= FAR_METERS;
            boolean climbs = before[gate] - rank[gate] >= CLIMBED_PLACES && rank[gate] <= CLIMBED_TO;
            if (reaches || climbs) {
                soonest = seconds;
                double far = mostBehind(gate), outside = runners[gate].offset() - runners[leading].offset();
                offer(Kind.CLOSING, List.of(gate, leading), List.of(lengths(far), rank[gate], lengths(behind)),
                        reaches && lastClosing[gate] > 0 ? "again" : null, !reaches ? "chase" : null, sprint ? "sprint" : null,
                        far >= CLOSING_FAR_METERS && behind <= far / 2 ? "far" : null, behind <= CLOSING_NEAR_METERS ? "near" : null,
                        climbs ? "climb" : null, favourite(gate), closer(gate) ? "closer" : null,
                        outside >= SIDE_BLOCKS ? "outside" : outside <= -SIDE_BLOCKS ? "inside" : null, "plain");
            }
        }
    }

    private double mostBehind(int gate) {
        double most = 0;
        for (double[] then : gaps)
            most = Math.max(most, then[gate]);
        return most;
    }

    private static <T> T ago(T[] ring, int tick, int ticks) {
        return ring[Math.floorMod(tick - ticks, ring.length)];
    }

    private boolean tight(double meters) {
        return second != 0 && margin <= meters;
    }

    private String spacing(double meters) {
        return margin >= AHEAD_METERS ? "clear" : tight(meters) ? "tight" : null;
    }

    private boolean packed(int last) {
        return rank[last] >= CROWD && gap[last] <= PACKED_METERS;
    }

    private boolean backHalf(int gate) {
        return rank[gate] > (size + 1) / 2;
    }

    private boolean closer(int gate) {
        return styles[gate] == Position.END_CLOSER;
    }

    private String runaway(int gate) {
        return styles[gate] == Position.RUNAWAY ? "runaway" : null;
    }

    private String favourite(int gate) {
        return gate == favourite ? "favourite" : null;
    }

    private String untold(Kind kind, String how) {
        return told.get(kind).containsKey(how) ? null : how;
    }

    private String least(Kind kind, String... ways) {
        Map<String, Integer> counts = told.get(kind);
        String choice = null;
        for (String way : ways)
            if (way != null && (choice == null || counts.getOrDefault(way, 0) < counts.getOrDefault(choice, 0)))
                choice = way;
        return choice;
    }

    private void offer(Kind kind, List<Integer> gates, List<Integer> numbers, String... ways) {
        select(kind, least(kind, ways), gates, numbers);
    }

    private void select(Kind kind, @Nullable String how, List<Integer> gates, List<Integer> numbers) {
        if (how != null && kind.weight >= weight) {
            weight = kind.weight;
            best = new Line(kind, how, told.get(kind).getOrDefault(how, 0), List.copyOf(gates), numbers);
        }
    }

    private static int lengths(double meters) {
        return Math.max(1, round(meters / METERS_PER_LENGTH));
    }

    private static int round(double value) {
        return (int) Math.round(value);
    }
}