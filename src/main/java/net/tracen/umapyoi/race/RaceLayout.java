package net.tracen.umapyoi.race;

import java.util.function.DoubleUnaryOperator;

import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.race.track.HeightProfile;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.TrackGeometry.Section;

/**
 * One race laid on the course: it starts at the finish line (course progress 0) and runs
 * {@code distance} blocks, possibly over several laps. It answers "which part of the race is
 * this?" for a distance run, the way the original game names them:
 * <ul>
 * <li>Phases by distance: {@link RacePhase}.</li>
 * <li>Corners are numbered counting back from the finish: the last corner of the race is the
 * course's last one (4 on a stadium), the ones before it 3, 2, 1, then 4 again. Each half of a curve
 * is one corner.</li>
 * <li>The final straight is the last straight of the race, whatever comes after it. If the race
 * ends on a straight, it runs from that straight's start to the finish.</li>
 * </ul>
 * Distances here are race progress: blocks run along the course from the start.
 */
public final class RaceLayout {
    private final TrackGeometry track;
    private final double distance;
    final int lastCorner;
    private final double finalStraightFrom;
    private final double finalStraightTo;
    private final double finalCornerFrom;
    /** Grade at the middle of each block, empty on a course without heights. */
    final double[] grades;

    public RaceLayout(TrackGeometry track, double distance) {
        this.track = track;
        this.distance = distance;
        this.lastCorner = cornersStartedBy(distance);

        // The last straight that starts before the finish (the start itself is on the home straight).
        double lap = track.lap();
        double best = Double.NEGATIVE_INFINITY, bestLength = 0;
        for (Section straight : track.straights()) {
            double start = straight.start();
            for (int laps = -1; start + laps * lap <= distance; laps++)
                if (start + laps * lap > best) {
                    best = start + laps * lap;
                    bestLength = straight.length();
                }
        }
        this.finalStraightFrom = best;
        this.finalStraightTo = Math.min(best + bestLength, distance);
        // The last corner before it: the original game's final corner.
        double corner = Double.NEGATIVE_INFINITY;
        for (Section turn : track.corners()) {
            double start = turn.start();
            for (int laps = -1; start + laps * lap < finalStraightFrom; laps++)
                corner = Math.max(corner, start + laps * lap);
        }
        this.finalCornerFrom = Math.max(0, corner == Double.NEGATIVE_INFINITY ? finalStraightFrom : corner);

        DoubleUnaryOperator heights = CourseLibrary.heights(track);
        if (heights == null) {
            grades = new double[0];
        } else {
            double scale = CourseLibrary.scaleOf(track);
            grades = new double[(int) Math.ceil(distance)];
            for (int i = 0; i < grades.length; i++) {
                double grade = HeightProfile.grade(heights, i + 0.5, scale);
                grades[i] = Math.abs(grade) < HeightProfile.FLAT_LIMIT ? 0 : grade;
            }
        }
    }

    /** Grade in percent, holding the first and last grades beyond the ends. */
    public double grade(double progress) {
        return grades.length == 0 ? 0 : grades[Math.clamp((int) progress, 0, grades.length - 1)];
    }

    /** Where the final straight starts. */
    public double finalStraightFrom() {
        return finalStraightFrom;
    }

    /**
     * How long the final straight is as this race runs it: from where it starts (or the gate, if the race starts on it)
     * to the finish. On a straight course, the whole race.
     */
    public double finalStraightLength() {
        return finalStraightTo - Math.max(0, finalStraightFrom);
    }

    /** Where the race's last corner starts (the original game's final corner); the final straight's start if there is none. */
    public double finalCornerFrom() {
        return finalCornerFrom;
    }

    /** The race's length, in blocks along the course. */
    public double distance() {
        return distance;
    }

    /** Where the final leg starts. */
    public double finalFrom() {
        return Math.max(1, distance * UmapyoiConfig.RACE_PHASE_FINAL_FROM.get());
    }

    public RacePhase phase(double progress) {
        return RacePhase.of(progress, distance);
    }

    /** The part of the course this point of the race is on. */
    Section section(double progress) {
        return track.section(track.wrap(progress));
    }

    boolean onFinalStraight(double progress) {
        return progress >= finalStraightFrom && progress < finalStraightTo;
    }

    /** The translation key naming where on the course this part of the race is. */
    public String sectionKey(double progress) {
        if (onFinalStraight(progress))
            return "umapyoi.race.section.final_straight";
        Section section = section(progress);
        // Corners a lap has: their numbers, not their sections (a chute's way has its chute's bend and, after the
        // finish, the loop's turn of the same number: one corner).
        int perLap = (int) track.corners().stream().mapToInt(Section::corner).distinct().count();
        if (section.straight() || perLap == 0)
            return section.key();
        int number = perLap - Math.floorMod(lastCorner - cornersStartedBy(progress), perLap);
        return "umapyoi.race.section.turn_" + number;
    }

    /** Whether this point is on a corner (the final straight never is). */
    public boolean onCorner(double progress) {
        return !onFinalStraight(progress) && !section(progress).straight();
    }

    /** How many corners the race has entered by this point. */
    private int cornersStartedBy(double progress) {
        double lap = track.lap();
        int count = 0;
        for (Section corner : track.corners()) {
            double start = corner.start();
            if (progress >= start)
                count += (int) Math.floor((progress - start) / lap) + 1;
        }
        return count;
    }
}
