package net.tracen.umapyoi.client.race;

import java.util.Arrays;
import java.util.function.DoubleFunction;

import net.tracen.umapyoi.race.track.RouteTrack;
import net.tracen.umapyoi.race.track.TrackGeometry;

/** The course on the infield screen. All dimensions except the picture detail are in LED pixels. */
final class RaceScreenTrack {
    static final int TOP = 24, HEIGHT = 94;
    // Keep a little foreshortening, without stretching the bends as much as the whole course.
    private static final double STRETCH = 1.45, HALF = 5.5, RAIL = HALF + 0.75;
    private static final int IVORY = 0xFFDCDDC2;
    private static final int STRIPES = 40, SEGMENTS_PER_STRIPE = 8;

    record Pixel(double x, double y) {
    }

    private final TrackGeometry track;
    private final int width;
    private final double sx, sy, cx, cy;
    /** The screen pixels the course lies on, a row after another from {@link #TOP} down. */
    private final boolean[] covered;

    RaceScreenTrack(TrackGeometry track, int width) {
        this.track = track;
        this.width = width;
        covered = new boolean[width * HEIGHT];
        // Bring both edges in to the middle. Fit that line first, then give it a width on the screen.
        TrackGeometry.Bounds box = track.bounds(-track.width() / 2);
        sx = (width - 24 - 2 * RAIL * STRETCH) / (2 * box.halfX());
        sy = Math.min(sx, (84 - 2 * RAIL) / (2 * box.halfZ()));
        cx = width / 2.0 - box.centerX() * sx;
        cy = TOP + HEIGHT / 2.0 - box.centerZ() * sy;
    }

    private Pixel project(TrackGeometry.Point point) {
        return new Pixel(cx + point.x() * sx, cy + point.z() * sy);
    }

    /** Lane offsets use the same width as the painted strip, including on a bend. */
    Pixel runner(double progress, double offset) {
        double at = track.wrap(progress);
        TrackGeometry.Point mid = track.pointAt(at, track.middle());
        TrackGeometry.Point outer = track.pointAt(at, track.outer());
        Pixel p = project(mid);
        // The normal of the projected centre line, before stretching the picture horizontally.
        double nx = (outer.x() - mid.x()) * STRETCH / sx, ny = (outer.z() - mid.z()) / sy;
        double across = (offset - track.middle()) * (2 * HALF / track.width()) / Math.hypot(nx, ny);
        return new Pixel(p.x() + nx * across * STRETCH, p.y() + ny * across);
    }

    /** ARGB, with the black infield left clear. Only built when the race or surface changes. */
    int[] picture(int detail, int dark, int light) {
        int[] pixels = new int[width * HEIGHT * detail * detail];
        float[] nearest = new float[pixels.length];
        Arrays.fill(nearest, Float.POSITIVE_INFINITY);
        // A route may repeat its loop and then wrap abruptly to the open end of its chute.
        // Draw the two separately, taking their union so there is no rail or gap at the join.
        TrackGeometry loop = track instanceof RouteTrack route ? route.loop() : track;
        strip(pixels, nearest, detail, dark, light, STRIPES, t -> loop.pointAt(loop.lap() * t, track.middle()));
        if (track instanceof RouteTrack route) {
            // Keep the mowing stripes on the loop whole. Only its rail can be covered by the chute.
            for (int i = 0; i < nearest.length; i++)
                if (nearest[i] <= HALF * HALF)
                    nearest[i] = 0;
            double length = route.chute().length();
            int stripes = Math.max(1, (int) Math.round(STRIPES * length / loop.lap()));
            strip(pixels, nearest, detail, dark, light, stripes, t -> route.chute().pointAt(length * t, track.middle()));
        }
        for (int i = 0; i < pixels.length; i++)
            if (pixels[i] != 0)
                covered[i / (width * detail) / detail * width + i % (width * detail) / detail] = true;
        return pixels;
    }

    /** Whether the course, as its picture was made, leaves this much of the screen free. */
    boolean free(int x, int y, int w, int h) {
        for (int row = y; row < y + h; row++)
            for (int column = x; column < x + w; column++)
                if (covered[(row - TOP) * width + column])
                    return false;
        return true;
    }

    /** The nearest segment supplies the colour. Work only in the small box around each segment. */
    private void strip(int[] pixels, float[] nearest, int detail, int dark, int light, int stripes,
            DoubleFunction<TrackGeometry.Point> line) {
        int count = stripes * SEGMENTS_PER_STRIPE;
        int stride = width * detail;
        double stepX = 1 / (detail * STRETCH);
        Pixel a = project(line.apply(0));
        for (int k = 1; k <= count; k++) {
            Pixel b = project(line.apply((double) k / count));
            double dx = (b.x() - a.x()) / STRETCH, dy = b.y() - a.y();
            double length2 = dx * dx + dy * dy;
            if (length2 == 0)
                continue;
            // The previous segment covers the join. Include one extra texel at an open start.
            double start = k == 1 ? -Math.sqrt(length2) / detail : 0;
            double inverseLength2 = 1 / length2;
            int x0 = Math.max(0, (int) ((Math.min(a.x(), b.x()) - RAIL * STRETCH) * detail));
            int x1 = Math.min(stride, (int) Math.ceil((Math.max(a.x(), b.x()) + RAIL * STRETCH) * detail));
            int y0 = Math.max(0, (int) ((Math.min(a.y(), b.y()) - TOP - RAIL) * detail));
            int y1 = Math.min(HEIGHT * detail, (int) Math.ceil((Math.max(a.y(), b.y()) - TOP + RAIL) * detail));
            int grass = (k - 1) / SEGMENTS_PER_STRIPE % 2 == 0 ? dark : light;
            for (int y = y0; y < y1; y++) {
                double py = TOP + (y + 0.5) / detail - a.y();
                for (int x = x0; x < x1; x++) {
                    double px = (x + 0.5) * stepX - a.x() / STRETCH;
                    double along = px * dx + py * dy;
                    if (along < start)
                        continue;
                    double t = Math.clamp(along * inverseLength2, 0, 1);
                    double ex = px - dx * t, ey = py - dy * t;
                    double d2 = ex * ex + ey * ey;
                    int i = y * stride + x;
                    if (d2 <= RAIL * RAIL && d2 < nearest[i]) {
                        nearest[i] = (float) d2;
                        pixels[i] = d2 > HALF * HALF ? IVORY : grass;
                    }
                }
            }
            a = b;
        }
    }
}
