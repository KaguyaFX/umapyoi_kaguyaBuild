package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * A {@link TrackGeometry} defined by a closed polyline representing the reference line
 * (one block outside the inner edge of the running surface). First written by Gemini (Antigravity, neon) from a
 * spec, reviewed and fitted into the game here; checked against {@link OvalTrack} by
 * {@code reference/dev-checks/PathTrackCheck.java.txt}.
 */
public final class PathTrack implements TrackGeometry {
    private static final double TARGET_STEP = 0.5;
    private static final int MIN_SAMPLES = 8;
    private static final double CELL_SIZE = 8.0;
    private static final double GRID_EXTRA_MARGIN = 16.0;
    private static final double CORNER_CURVATURE = 1.0 / 600.0;
    private static final double MIN_RUN_BLOCKS = 4.0;
    /**
     * A straight shorter than this many blocks between two corners is part of them (one corner): Nakayama's outer course
     * has a few short ones in its own turns, which would otherwise number six corners where the course has four.
     */
    private static final double MIN_STRAIGHT_BLOCKS = 12.0;
    private static final double SPLIT_ANGLE_RAD = Math.toRadians(135.0);

    private final Geometry data;
    private final double zero;
    private final boolean mirrored;
    private final List<Section> sections;

    private PathTrack(Geometry data, double zero, boolean mirrored) {
        this.data = data;
        this.zero = zero;
        this.mirrored = mirrored;
        if (zero == 0.0) {
            this.sections = data.baseSections;
        } else {
            List<Section> shifted = new ArrayList<>(data.baseSections.size());
            for (Section s : data.baseSections) {
                shifted.add(s.at(wrap(s.start() - zero, data.lap)));
            }
            this.sections = List.copyOf(shifted);
        }
    }

    /**
     * A closed course: points of the reference line in running order (the first point is not repeated at the end),
     * the running surface's width, and where the finish line is as a distance along the given points from point 0.
     */
    public static PathTrack loop(double[] xs, double[] zs, double width, double finishProgress) {
        return loop(xs, zs, width, finishProgress, null, null);
    }

    /** A course from a course file: as {@link #loop}, remembering its id so it can be sent as one. */
    public static PathTrack course(String id, double[] xs, double[] zs, double width) {
        return course(id, xs, zs, width, null);
    }

    /** As {@link #course(String, double[], double[], double)}, its sections as the file marks them (null: found from its bends). */
    public static PathTrack course(String id, double[] xs, double[] zs, double width, @Nullable List<Mark> marks) {
        return loop(xs, zs, width, 0, id, marks);
    }

    private static PathTrack loop(double[] xs, double[] zs, double width, double finishProgress, @Nullable String course,
            @Nullable List<Mark> marks) {
        if (xs == null || zs == null) {
            throw new IllegalArgumentException("xs and zs must not be null");
        }
        if (xs.length != zs.length) {
            throw new IllegalArgumentException("xs and zs must have the same length");
        }
        if (xs.length < 3) {
            throw new IllegalArgumentException("a closed loop requires at least 3 points");
        }
        if (!Double.isFinite(width) || width <= 0.0) {
            throw new IllegalArgumentException("width must be positive and finite");
        }
        if (!Double.isFinite(finishProgress)) {
            throw new IllegalArgumentException("finishProgress must be finite");
        }

        int m = xs.length;
        double[] cum = new double[m + 1];
        for (int i = 0; i < m; i++) {
            int j = (i + 1 == m) ? 0 : i + 1;
            double dx = xs[j] - xs[i];
            double dz = zs[j] - zs[i];
            cum[i + 1] = cum[i] + Math.hypot(dx, dz);
        }
        double totalLen = cum[m];
        if (!Double.isFinite(totalLen) || totalLen <= 0.0) {
            throw new IllegalArgumentException("polyline length must be positive and finite");
        }

        long rawN = Math.max(MIN_SAMPLES, Math.round(totalLen / TARGET_STEP));
        if (rawN > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("course is too long to resample");
        }
        int n = (int) rawN;
        double h = totalLen / n;
        double lap = n * h;
        double startDist = wrap(finishProgress, totalLen);

        double[] rx = new double[n];
        double[] rz = new double[n];
        for (int i = 0; i < n; i++) {
            double target = wrap(startDist + i * h, totalLen);
            int lo = 0;
            int hi = m;
            while (lo + 1 < hi) {
                int mid = (lo + hi) >>> 1;
                if (cum[mid] <= target) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            double segLen = cum[lo + 1] - cum[lo];
            double frac = segLen > 0.0 ? (target - cum[lo]) / segLen : 0.0;
            int next = (lo + 1 == m) ? 0 : lo + 1;
            rx[i] = xs[lo] + (xs[next] - xs[lo]) * frac;
            rz[i] = zs[lo] + (zs[next] - zs[lo]) * frac;
        }

        Geometry geometry = new Geometry(rx, rz, h, lap, width, course, marks);
        return new PathTrack(geometry, 0.0, false);
    }

    @Override
    public double lap() {
        return data.lap;
    }

    /** The course file these points came from, if they did. */
    @Nullable
    public String course() {
        return data.course;
    }

    /** How far on progress 0 is from where the points start ({@link #shifted}). */
    public double zero() {
        return zero;
    }

    /** Run the other way round: drawn mirrored left to right. */
    public boolean mirrored() {
        return mirrored;
    }

    @Override
    public String toString() {
        return "PathTrack[" + data.n + " points, lap " + data.lap + ", zero " + zero + (mirrored ? ", mirrored" : "") + "]";
    }

    @Override
    public double width() {
        return data.width;
    }

    @Override
    public double outer() {
        return data.width - MEASURE_FROM_INNER;
    }

    @Override
    public PathTrack shifted(double by) {
        double nextZero = wrap(zero + by, data.lap);
        return nextZero == zero ? this : new PathTrack(data, nextZero, mirrored);
    }

    @Override
    public PathTrack withMirrored(boolean left) {
        return mirrored == left ? this : new PathTrack(data, zero, left);
    }

    @Override
    public List<Section> sections() {
        return sections;
    }

    @Override
    public Bounds bounds(double beyond) {
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        double lo = inner() - beyond;
        double hi = outer() + beyond;
        for (int i = 0; i < data.n; i++) {
            double px = data.rx[i];
            double pz = data.rz[i];
            double nx = data.vnx[i];
            double nz = data.vnz[i];
            double x1 = px + nx * lo;
            double z1 = pz + nz * lo;
            double x2 = px + nx * hi;
            double z2 = pz + nz * hi;
            if (mirrored) {
                x1 = -x1;
                x2 = -x2;
            }
            minX = Math.min(minX, Math.min(x1, x2));
            maxX = Math.max(maxX, Math.max(x1, x2));
            minZ = Math.min(minZ, Math.min(z1, z2));
            maxZ = Math.max(maxZ, Math.max(z1, z2));
        }
        return new Bounds(minX, maxX, minZ, maxZ);
    }

    @Override
    public double along(double progress, double offset) {
        double base = wrap(progress + zero, data.lap);
        double scaled = base / data.h;
        int i = (int) scaled;
        if (i >= data.n) {
            i = data.n - 1;
        }
        double t = clamp01(scaled - i);
        int j = (i + 1 == data.n) ? 0 : i + 1;
        double k = data.smoothCurv[i] + (data.smoothCurv[j] - data.smoothCurv[i]) * t;
        double denom = 1.0 + k * offset;
        denom = k > 0.0 ? Math.max(k, denom) : Math.max(0.05, denom);
        return 1.0 / denom;
    }

    @Override
    public Point pointAt(double progress, double offset) {
        double base = wrap(progress + zero, data.lap);
        double scaled = base / data.h;
        int i = (int) scaled;
        if (i >= data.n) {
            i = data.n - 1;
        }
        double t = clamp01(scaled - i);
        int j = (i + 1 == data.n) ? 0 : i + 1;

        double px = data.rx[i] + (data.rx[j] - data.rx[i]) * t;
        double pz = data.rz[i] + (data.rz[j] - data.rz[i]) * t;

        double nx = data.vnx[i] + (data.vnx[j] - data.vnx[i]) * t;
        double nz = data.vnz[i] + (data.vnz[j] - data.vnz[i]) * t;
        double nlen = Math.hypot(nx, nz);
        if (nlen > 1e-12) {
            nx /= nlen;
            nz /= nlen;
        } else {
            nx = data.snx[i];
            nz = data.snz[i];
        }

        double x = px + nx * offset;
        double z = pz + nz * offset;
        float yaw = data.segYaw[i];
        return mirrored ? new Point(-x, z, -yaw) : new Point(x, z, yaw);
    }

    @Override
    public Spot locate(double x, double z) {
        double qx = mirrored ? -x : x;
        double qz = z;

        int[] candidates = data.cellCandidates(qx, qz);
        int bestSeg = 0;
        double bestT = 0.0;
        double bestD2 = Double.POSITIVE_INFINITY;

        if (candidates != null) {
            for (int k = 0; k < candidates.length; k++) {
                int i = candidates[k];
                double ax = data.rx[i];
                double az = data.rz[i];
                double dx = data.segDx[i];
                double dz = data.segDz[i];
                double t = clamp01(((qx - ax) * dx + (qz - az) * dz) * data.segInvLenSq[i]);
                double ex = ax + dx * t - qx;
                double ez = az + dz * t - qz;
                double d2 = ex * ex + ez * ez;
                if (d2 < bestD2) {
                    bestD2 = d2;
                    bestSeg = i;
                    bestT = t;
                }
            }
        }

        if (candidates == null || bestD2 > data.padSq) {
            for (int i = 0; i < data.n; i++) {
                double ax = data.rx[i];
                double az = data.rz[i];
                double dx = data.segDx[i];
                double dz = data.segDz[i];
                double t = clamp01(((qx - ax) * dx + (qz - az) * dz) * data.segInvLenSq[i]);
                double ex = ax + dx * t - qx;
                double ez = az + dz * t - qz;
                double d2 = ex * ex + ez * ez;
                if (d2 < bestD2) {
                    bestD2 = d2;
                    bestSeg = i;
                    bestT = t;
                }
            }
        }

        double base = wrap((bestSeg + bestT) * data.h, data.lap);
        double curBase = base;
        double bestResidual = Double.POSITIVE_INFINITY;
        double bestOffset = 0.0;

        // Refine base so (q - V(base)) aligns with the lerped outward normal N(base),
        // inverting pointAt's normal fan on curved segments.
        for (int iter = 0; iter < 4; iter++) {
            double scaled = curBase / data.h;
            int i = (int) scaled;
            if (i >= data.n) {
                i = data.n - 1;
            }
            double t = clamp01(scaled - i);
            int j = (i + 1 == data.n) ? 0 : i + 1;

            double vx = data.rx[i] + (data.rx[j] - data.rx[i]) * t;
            double vz = data.rz[i] + (data.rz[j] - data.rz[i]) * t;

            double nx = data.vnx[i] + (data.vnx[j] - data.vnx[i]) * t;
            double nz = data.vnz[i] + (data.vnz[j] - data.vnz[i]) * t;
            double nlen = Math.hypot(nx, nz);
            if (nlen > 1e-12) {
                nx /= nlen;
                nz /= nlen;
            } else {
                nx = data.snx[i];
                nz = data.snz[i];
            }

            double ux = -data.sign * nz;
            double uz = data.sign * nx;

            double dx = qx - vx;
            double dz = qz - vz;
            double residual = dx * ux + dz * uz;
            double absRes = Math.abs(residual);
            if (absRes >= bestResidual) {
                break;
            }

            bestResidual = absRes;
            base = curBase;
            bestOffset = dx * nx + dz * nz;
            if (absRes < 1e-6) {
                break;
            }

            double k = data.curv[i] + (data.curv[j] - data.curv[i]) * t;
            double denom = 1.0 + k * bestOffset;
            if (denom <= 0.1) {
                break;
            }
            double step = residual / denom;
            if (step > data.h) {
                step = data.h;
            } else if (step < -data.h) {
                step = -data.h;
            }
            curBase = wrap(curBase + step, data.lap);
        }

        return new Spot(wrap(base - zero, data.lap), bestOffset);
    }

    @Override
    public double wrap(double progress) {
        return wrap(progress, data.lap);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PathTrack other)) {
            return false;
        }
        return this.data == other.data
                && Double.compare(this.zero, other.zero) == 0
                && this.mirrored == other.mirrored;
    }

    @Override
    public int hashCode() {
        int result = System.identityHashCode(data);
        result = 31 * result + Double.hashCode(zero);
        result = 31 * result + Boolean.hashCode(mirrored);
        return result;
    }

    private static double wrap(double value, double lap) {
        double p = value % lap;
        if (p < 0.0) {
            p += lap;
        }
        if (p >= lap || p == 0.0) {
            return 0.0;
        }
        return p;
    }

    private static double clamp01(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        return t;
    }

    /** Where a section begins, in blocks on from the finish line (a chute's: from its free end), for a course whose bends don't say (Longchamp). */
    public record Mark(double from, Kind kind) {
        public enum Kind {
            TURN, STRAIGHT, FALSE_STRAIGHT
        }
    }

    private record Run(int startIdx, int count, boolean corner) {
    }

    private record RawSection(double start, double length, boolean corner) {
    }

    /** Immutable resampled geometry shared by shifted and mirrored copies. */
    private static final class Geometry {
        final int n;
        final double h;
        final double lap;
        final double width;
        final double sign; // +1 for clockwise on screen (x right, z down), -1 for anticlockwise

        final double[] rx;
        final double[] rz;
        final double[] segDx;
        final double[] segDz;
        final double[] segInvLenSq;
        final double[] snx;
        final double[] snz;
        final double[] vnx;
        final double[] vnz;
        final double[] curv;
        /**
         * The curvature averaged over a block either side, for {@link #along}: where the points are not dense, a
         * corner's turning gathers on some of them, and lanes away from the line would speed up and slow down from
         * point to point. Sections still use {@link #curv}.
         */
        final double[] smoothCurv;
        final float[] segYaw;

        final double padSq;
        final double gridMinX;
        final double gridMinZ;
        final int gridCols;
        final int gridRows;
        final int[][] cells;

        final List<Section> baseSections;
        @Nullable
        final String course;

        Geometry(double[] rx, double[] rz, double h, double lap, double width, @Nullable String course, @Nullable List<Mark> marks) {
            this.course = course;
            this.n = rx.length;
            this.h = h;
            this.lap = lap;
            this.width = width;
            this.rx = rx;
            this.rz = rz;

            // Signed area via shoelace formula (shifted by vertex 0 for numerical stability).
            double x0 = rx[0];
            double z0 = rz[0];
            double area2 = 0.0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1 == n) ? 0 : i + 1;
                area2 += (rx[i] - x0) * (rz[j] - z0) - (rx[j] - x0) * (rz[i] - z0);
            }
            this.sign = area2 >= 0.0 ? 1.0 : -1.0;

            this.segDx = new double[n];
            this.segDz = new double[n];
            this.segInvLenSq = new double[n];
            this.snx = new double[n];
            this.snz = new double[n];
            this.segYaw = new float[n];

            double[] tx = new double[n];
            double[] tz = new double[n];
            double minX = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;

            for (int i = 0; i < n; i++) {
                double px = rx[i];
                double pz = rz[i];
                if (px < minX) minX = px;
                if (px > maxX) maxX = px;
                if (pz < minZ) minZ = pz;
                if (pz > maxZ) maxZ = pz;

                int j = (i + 1 == n) ? 0 : i + 1;
                double dx = rx[j] - px;
                double dz = rz[j] - pz;
                segDx[i] = dx;
                segDz[i] = dz;
                double lenSq = dx * dx + dz * dz;
                if (lenSq > 0.0) {
                    segInvLenSq[i] = 1.0 / lenSq;
                    double len = Math.sqrt(lenSq);
                    tx[i] = dx / len;
                    tz[i] = dz / len;
                } else {
                    segInvLenSq[i] = 0.0;
                    tx[i] = i > 0 ? tx[i - 1] : 1.0;
                    tz[i] = i > 0 ? tz[i - 1] : 0.0;
                }
                snx[i] = sign * tz[i];
                snz[i] = -sign * tx[i];
                segYaw[i] = (float) Math.toDegrees(Math.atan2(-tx[i], tz[i]));
            }

            this.vnx = new double[n];
            this.vnz = new double[n];
            this.curv = new double[n];
            for (int i = 0; i < n; i++) {
                int prev = (i == 0) ? n - 1 : i - 1;
                double nx = snx[prev] + snx[i];
                double nz = snz[prev] + snz[i];
                double nlen = Math.hypot(nx, nz);
                if (nlen > 1e-12) {
                    vnx[i] = nx / nlen;
                    vnz[i] = nz / nlen;
                } else {
                    vnx[i] = snx[i];
                    vnz[i] = snz[i];
                }

                double cross = tx[prev] * tz[i] - tz[prev] * tx[i];
                double dot = tx[prev] * tx[i] + tz[prev] * tz[i];
                double turn = Math.atan2(sign * cross, dot);
                if (turn <= -Math.PI) {
                    turn += 2.0 * Math.PI;
                }
                curv[i] = turn / h;
            }

            int reach = Math.max(1, (int) Math.round(1.0 / h));
            this.smoothCurv = new double[n];
            for (int i = 0; i < n; i++) {
                double sum = 0.0;
                for (int k = -reach; k <= reach; k++) {
                    sum += curv[Math.floorMod(i + k, n)];
                }
                smoothCurv[i] = sum / (2 * reach + 1);
            }

            // Build uniform spatial grid for locate().
            double pad = width + GRID_EXTRA_MARGIN;
            this.padSq = pad * pad;
            this.gridMinX = minX - pad;
            this.gridMinZ = minZ - pad;
            double gridMaxX = maxX + pad;
            double gridMaxZ = maxZ + pad;
            this.gridCols = (int) Math.floor((gridMaxX - gridMinX) / CELL_SIZE) + 1;
            this.gridRows = (int) Math.floor((gridMaxZ - gridMinZ) / CELL_SIZE) + 1;
            int totalCells = gridCols * gridRows;

            int[] counts = new int[totalCells];
            for (int i = 0; i < n; i++) {
                int j = (i + 1 == n) ? 0 : i + 1;
                double sMinX = Math.min(rx[i], rx[j]) - pad;
                double sMaxX = Math.max(rx[i], rx[j]) + pad;
                double sMinZ = Math.min(rz[i], rz[j]) - pad;
                double sMaxZ = Math.max(rz[i], rz[j]) + pad;

                int c0 = Math.max(0, (int) Math.floor((sMinX - gridMinX) / CELL_SIZE));
                int c1 = Math.min(gridCols - 1, (int) Math.floor((sMaxX - gridMinX) / CELL_SIZE));
                int r0 = Math.max(0, (int) Math.floor((sMinZ - gridMinZ) / CELL_SIZE));
                int r1 = Math.min(gridRows - 1, (int) Math.floor((sMaxZ - gridMinZ) / CELL_SIZE));
                for (int r = r0; r <= r1; r++) {
                    int rowOff = r * gridCols;
                    for (int c = c0; c <= c1; c++) {
                        counts[rowOff + c]++;
                    }
                }
            }

            this.cells = new int[totalCells][];
            for (int idx = 0; idx < totalCells; idx++) {
                if (counts[idx] > 0) {
                    cells[idx] = new int[counts[idx]];
                }
            }

            int[] pos = new int[totalCells];
            for (int i = 0; i < n; i++) {
                int j = (i + 1 == n) ? 0 : i + 1;
                double sMinX = Math.min(rx[i], rx[j]) - pad;
                double sMaxX = Math.max(rx[i], rx[j]) + pad;
                double sMinZ = Math.min(rz[i], rz[j]) - pad;
                double sMaxZ = Math.max(rz[i], rz[j]) + pad;

                int c0 = Math.max(0, (int) Math.floor((sMinX - gridMinX) / CELL_SIZE));
                int c1 = Math.min(gridCols - 1, (int) Math.floor((sMaxX - gridMinX) / CELL_SIZE));
                int r0 = Math.max(0, (int) Math.floor((sMinZ - gridMinZ) / CELL_SIZE));
                int r1 = Math.min(gridRows - 1, (int) Math.floor((sMaxZ - gridMinZ) / CELL_SIZE));
                for (int r = r0; r <= r1; r++) {
                    int rowOff = r * gridCols;
                    for (int c = c0; c <= c1; c++) {
                        int cellIdx = rowOff + c;
                        cells[cellIdx][pos[cellIdx]++] = i;
                    }
                }
            }

            this.baseSections = marks == null ? buildSections() : marked(marks);
        }

        /** The sections as marked, in running order from the finish line: the last one runs on over it, the home straight. */
        private List<Section> marked(List<Mark> marks) {
            if (marks.getLast().kind() != Mark.Kind.STRAIGHT) {
                throw new IllegalArgumentException("the finish line must be on a straight");
            }
            List<Section> out = new ArrayList<>(marks.size());
            int corner = 0;
            for (int i = 0; i < marks.size(); i++) {
                Mark mark = marks.get(i);
                boolean home = i + 1 == marks.size();
                double to = home ? lap + marks.getFirst().from() : marks.get(i + 1).from();
                out.add(new Section(mark.from(), to - mark.from(), mark.kind() == Mark.Kind.TURN ? ++corner : 0, home,
                        mark.kind() == Mark.Kind.FALSE_STRAIGHT));
            }
            return List.copyOf(out);
        }

        int[] cellCandidates(double x, double z) {
            int c = (int) Math.floor((x - gridMinX) / CELL_SIZE);
            if (c < 0 || c >= gridCols) {
                return null;
            }
            int r = (int) Math.floor((z - gridMinZ) / CELL_SIZE);
            if (r < 0 || r >= gridRows) {
                return null;
            }
            return cells[r * gridCols + c];
        }

        private List<Section> buildSections() {
            boolean[] isCorner = new boolean[n];
            for (int i = 0; i < n; i++) {
                isCorner[i] = curv[i] > CORNER_CURVATURE;
            }

            int boundary = -1;
            for (int i = 0; i < n; i++) {
                int prev = (i == 0) ? n - 1 : i - 1;
                if (isCorner[i] != isCorner[prev]) {
                    boundary = i;
                    break;
                }
            }

            List<Run> runs = new ArrayList<>();
            if (boundary < 0) {
                runs.add(new Run(0, n, isCorner[0]));
            } else {
                int walked = 0;
                while (walked < n) {
                    int start = (boundary + walked) % n;
                    boolean flag = isCorner[start];
                    int count = 1;
                    while (walked + count < n && isCorner[(boundary + walked + count) % n] == flag) {
                        count++;
                    }
                    runs.add(new Run(start, count, flag));
                    walked += count;
                }
            }

            // Merge runs shorter than 4 blocks (straights: MIN_STRAIGHT_BLOCKS) into their neighbours (shortest first).
            while (runs.size() > 1) {
                int shortest = -1;
                int minCount = Integer.MAX_VALUE;
                for (int i = 0; i < runs.size(); i++) {
                    int c = runs.get(i).count();
                    if (c * h < (runs.get(i).corner() ? MIN_RUN_BLOCKS : MIN_STRAIGHT_BLOCKS) && c < minCount) {
                        minCount = c;
                        shortest = i;
                    }
                }
                if (shortest < 0) {
                    break;
                }
                if (runs.size() == 2) {
                    Run other = runs.get(1 - shortest);
                    runs.clear();
                    runs.add(new Run(other.startIdx(), n, other.corner()));
                    break;
                }

                int size = runs.size();
                int prevIdx = (shortest - 1 + size) % size;
                int nextIdx = (shortest + 1) % size;
                Run prev = runs.get(prevIdx);
                Run curr = runs.get(shortest);
                Run next = runs.get(nextIdx);
                Run merged = new Run(prev.startIdx(), prev.count() + curr.count() + next.count(), prev.corner());

                List<Run> rebuilt = new ArrayList<>(size - 2);
                if (prevIdx < shortest && shortest < nextIdx) {
                    for (int i = 0; i < prevIdx; i++) {
                        rebuilt.add(runs.get(i));
                    }
                    rebuilt.add(merged);
                    for (int i = nextIdx + 1; i < size; i++) {
                        rebuilt.add(runs.get(i));
                    }
                } else if (shortest == 0) {
                    rebuilt.add(merged);
                    for (int i = 2; i < size - 1; i++) {
                        rebuilt.add(runs.get(i));
                    }
                } else {
                    rebuilt.add(merged);
                    for (int i = 1; i < size - 2; i++) {
                        rebuilt.add(runs.get(i));
                    }
                }
                runs = rebuilt;
            }

            // Split corner runs turning more than 135 degrees at half their total turn.
            List<RawSection> raw = new ArrayList<>(runs.size() + 2);
            for (Run run : runs) {
                double runStart = wrap((run.startIdx() - 0.5) * h, lap);
                double runLen = run.count() * h;
                if (run.corner() && run.count() >= 2) {
                    double totalTurn = 0.0;
                    for (int k = 0; k < run.count(); k++) {
                        totalTurn += curv[(run.startIdx() + k) % n] * h;
                    }
                    if (totalTurn > SPLIT_ANGLE_RAD) {
                        double halfTurn = totalTurn * 0.5;
                        double acc = 0.0;
                        double splitOffset = runLen * 0.5;
                        for (int k = 0; k < run.count(); k++) {
                            double dt = curv[(run.startIdx() + k) % n] * h;
                            if (acc + dt >= halfTurn) {
                                double frac = dt > 0.0 ? clamp01((halfTurn - acc) / dt) : 0.0;
                                splitOffset = (k + frac) * h;
                                break;
                            }
                            acc += dt;
                        }
                        splitOffset = Math.max(1e-6, Math.min(runLen - 1e-6, splitOffset));
                        raw.add(new RawSection(runStart, splitOffset, true));
                        raw.add(new RawSection(wrap(runStart + splitOffset, lap), runLen - splitOffset, true));
                        continue;
                    }
                }
                raw.add(new RawSection(runStart, runLen, run.corner()));
            }

            // Find the section containing base progress 0 (the finish line).
            int finishIdx = -1;
            for (int i = 0; i < raw.size(); i++) {
                RawSection s = raw.get(i);
                double into = wrap(-s.start(), lap);
                if (into < s.length()) {
                    finishIdx = i;
                    break;
                }
            }
            if (finishIdx < 0) {
                finishIdx = raw.size() - 1;
            }

            int homeIdx = -1;
            if (!raw.get(finishIdx).corner()) {
                homeIdx = finishIdx;
            } else {
                for (int step = 1; step < raw.size(); step++) {
                    int idx = (finishIdx - step + raw.size()) % raw.size();
                    if (!raw.get(idx).corner()) {
                        homeIdx = idx;
                        break;
                    }
                }
            }

            // Turn 1 is the first turn after the home straight (as on a stadium, and as courses name their turns), even
            // when the finish line lies in a turn; the list starts there.
            int firstIdx = homeIdx >= 0 ? (homeIdx + 1) % raw.size()
                    : (raw.get(finishIdx).start() == 0.0) ? finishIdx : (finishIdx + 1) % raw.size();

            List<Section> result = new ArrayList<>(raw.size());
            int cornerNum = 0;
            for (int k = 0; k < raw.size(); k++) {
                int idx = (firstIdx + k) % raw.size();
                RawSection r = raw.get(idx);
                int corner = r.corner() ? ++cornerNum : 0;
                boolean home = idx == homeIdx;
                result.add(new Section(r.start(), r.length(), corner, home));
            }
            return List.copyOf(result);
        }
    }
}
