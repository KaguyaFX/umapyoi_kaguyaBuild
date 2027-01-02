package net.tracen.umapyoi.race.track;

import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;

import com.google.gson.JsonArray;

/** Heights in metres along one running line, with a steady change of grade at each bend in the profile. */
public final class HeightProfile {
    /** Grades gentler than this in either direction count as level, in percent. */
    public static final double FLAT_LIMIT = 0.18;
    private static final double GRADE_RADIUS_METERS = 2;

    private final double[] at, heights, grades, radius;
    private final double scale;
    private final boolean loop;

    public HeightProfile(JsonArray knots, double scale, boolean loop) {
        this.scale = scale;
        this.loop = loop;
        int last = knots.size() - 1;
        if (last < 1)
            throw new IllegalArgumentException("A height profile needs both ends");
        at = new double[last + 1];
        heights = new double[last + 1];
        grades = new double[last];
        radius = new double[last + 1];
        for (int i = 0; i <= last; i++) {
            JsonArray pair = knots.get(i).getAsJsonArray();
            at[i] = pair.get(0).getAsDouble();
            heights[i] = pair.get(1).getAsDouble();
            if (!Double.isFinite(at[i]) || !Double.isFinite(heights[i]) || (i == 0 ? at[i] != 0 : at[i] <= at[i - 1]))
                throw new IllegalArgumentException("Invalid height profile at knot " + i);
            if (i > 0)
                grades[i - 1] = (heights[i] - heights[i - 1]) / (at[i] - at[i - 1]);
        }
        for (int i = 1; i < last; i++)
            radius[i] = Math.min(10, Math.min(at[i] - at[i - 1], at[i + 1] - at[i]) / 2);
        if (loop) {
            if (heights[last] != heights[0])
                throw new IllegalArgumentException("Different heights at the finish");
            radius[0] = radius[last] = Math.min(10, Math.min(at[1], at[last] - at[last - 1]) / 2);
        }
    }

    /** The rise over four metres in percent, centred on a progress in blocks. */
    public static double grade(DoubleUnaryOperator heights, double progress, double scale) {
        double radius = GRADE_RADIUS_METERS / scale;
        double rise = heights.applyAsDouble(progress + radius) - heights.applyAsDouble(progress - radius);
        return 100 * rise / (2 * GRADE_RADIUS_METERS);
    }

    /** The most it is above or below the finish anywhere, in metres. */
    public double most() {
        return Arrays.stream(heights).map(Math::abs).max().orElse(0);
    }

    /** Metres above the finish at this many blocks from the first point. */
    public double height(double along) {
        int last = at.length - 1;
        double s = along * scale;
        if (loop) {
            s %= at[last];
            if (s < 0)
                s += at[last];
        } else {
            s = Math.clamp(s, 0, at[last]);
        }
        int i = Arrays.binarySearch(at, s);
        if (i < 0)
            i = -i - 2;
        i = Math.clamp(i, 0, last - 1);
        double h = heights[i] + (s - at[i]) * grades[i];

        // The difference from the straight grade is quadratic, starting at zero with zero slope.
        double left = radius[i] - (s - at[i]);
        if (left > 0) {
            double before = grades[i == 0 ? last - 1 : i - 1];
            return h + (grades[i] - before) * left * left / (4 * radius[i]);
        }
        double right = radius[i + 1] - (at[i + 1] - s);
        if (right > 0) {
            double after = grades[i + 1 == last ? 0 : i + 1];
            return h + (after - grades[i]) * right * right / (4 * radius[i + 1]);
        }
        return h;
    }
}
