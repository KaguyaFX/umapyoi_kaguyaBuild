package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.annotation.Nullable;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;

/** Ground shared by all layouts of a venue. A positive cut lowers the tile in steps of 1/32 block. */
public final class CourseRelief {
    public static final CourseRelief FLAT = new CourseRelief(0, 0, 0, 0);
    private static final double HEIGHT_SCALE = 2;
    private static final int REACH = 30;

    /** A running line and its heights. */
    public record Line(CoursePlan.Line plan, HeightProfile heights) {
    }

    private final int x0, z0, width, depth;
    private final int[] cuts;
    private int bottom, top;

    private CourseRelief(int x0, int z0, int width, int depth) {
        this.x0 = x0;
        this.z0 = z0;
        this.width = width;
        this.depth = depth;
        cuts = new int[width * depth];
    }

    public int cut(int x, int z) {
        int dx = x - x0, dz = z - z0;
        return dx < 0 || dx >= width || dz < 0 || dz >= depth ? 0 : cuts[dx * depth + dz];
    }

    /** The tile's layer in blocks above normal ground. A partial rise starts the next layer. */
    public static int layer(int cut) {
        return -(cut >> 5);
    }

    /** Leave room for the supporting soil below and for poles and lights above. */
    public void checkWorldBounds(ServerLevel level, BlockPos origin) {
        if (origin.getY() + bottom - 1 < level.getMinBuildHeight() || origin.getY() + top + 8 >= level.getMaxBuildHeight())
            throw new IllegalArgumentException("Course heights outside the buildable range of this world");
    }

    /**
     * The ground of a venue, worked out from its lines' heights.
     *
     * @param main  its outermost loop, which the stand faces
     * @param lines the lines with heights; none: level ground
     * @param scale metres per block
     */
    public static CourseRelief build(ResourceLocation id, TrackGeometry main, List<Line> lines, @Nullable Facilities facilities, double scale) {
        if (lines.isEmpty())
            return FLAT;
        long start = System.nanoTime();

        int[] area = TrackBlocks.grown(TrackBlocks.bounds(lines.stream().map(Line::plan).toList(), 2), 32);
        int width = area[1] - area[0], depth = area[3] - area[2];
        if ((long) width * depth > 2_000_000)
            throw new IllegalArgumentException("Oversize course height grid");
        CourseRelief ground = new CourseRelief(area[0], area[2], width, depth);
        Grid grid = ground.new Grid();
        for (Line line : lines) {
            grid.sample(line, scale);
            grid.markSurface(line);
        }
        grid.markLevelGround(main, facilities);
        grid.spread();
        grid.limit();
        grid.checkLines(id, scale);

        int low = 0, high = 0;
        for (int cut : ground.cuts) {
            low = Math.min(low, cut);
            high = Math.max(high, cut);
        }
        ground.bottom = layer(high);
        ground.top = layer(low);
        LogUtils.getLogger().info("Built course relief {} in {} ms, cuts [{}, {}]/32", id, (System.nanoTime() - start) / 1_000_000, low, high);
        return ground;
    }

    private record Sample(String line, double along, int column) {
    }

    /** Working heights in blocks. Only the finished cuts are kept by the venue. */
    private final class Grid {
        private final double[] height = new double[cuts.length];
        private final int[] count = new int[cuts.length];
        private final boolean[] surface = new boolean[cuts.length];
        private final boolean[] facility = new boolean[cuts.length];
        private final boolean[] apron = new boolean[cuts.length];
        private final List<Sample> samples = new ArrayList<>();
        private final int[] sides = { -depth, -1, 1, depth };
        private int hedge;

        private int index(int x, int z) {
            return (x - x0) * depth + z - z0;
        }

        /** Each quarter block has the same weight, even where several lines meet. */
        void sample(Line line, double scale) {
            TrackGeometry loop = line.plan().loop();
            OpenLine chute = line.plan().chute();
            double length = loop != null ? loop.lap() : chute.length();
            for (double s = 0; s < length; s += 0.25) {
                TrackGeometry.Point point = loop != null ? loop.pointAt(s, 0) : chute.pointAt(s, 0);
                int i = index(Mth.floor(point.x()), Mth.floor(point.z()));
                if (count[i] == 0)
                    samples.add(new Sample(line.plan().id(), s, i));
                height[i] += line.heights().height(s) * HEIGHT_SCALE / scale;
                count[i]++;
                surface[i] = true;
            }
        }

        /** All lanes and rails that can be laid here, including a chute's end rail. */
        void markSurface(Line line) {
            TrackGeometry loop = line.plan().loop();
            OpenLine chute = line.plan().chute();
            TrackGeometry.Bounds box = loop != null ? loop.bounds(2) : chute.bounds();
            for (int x = Mth.floor(box.minX()); x < box.maxX(); x++)
                for (int z = Mth.floor(box.minZ()); z < box.maxZ(); z++) {
                    int i = index(x, z);
                    if (surface[i])
                        continue;
                    surface[i] = loop != null ? loop.beyondSurface(loop.locate(x + 0.5, z + 0.5).offset()) <= 1.5
                            : CoursePlan.chute(chute, x, z) != CoursePlan.Kind.GROUND;
                }
        }

        /** The apron begins at the hedge opposite the finish. Its front edge can hide a step. */
        void markLevelGround(TrackGeometry main, @Nullable Facilities facilities) {
            if (facilities == null)
                return;
            TrackGeometry.Point finish = main.pointAt(0, 0);
            int goal = Mth.floor(finish.x());
            hedge = (int) facilities.standFront() - 1;
            while (hedge > finish.z() && CoursePlan.bare(main, goal, hedge) != CoursePlan.Kind.HEDGE)
                hedge--;
            if (CoursePlan.bare(main, goal, hedge) != CoursePlan.Kind.HEDGE)
                hedge = (int) facilities.standFront();
            for (int x = x0; x < x0 + width; x++)
                for (int z = z0; z < z0 + depth; z++) {
                    int i = index(x, z);
                    facility[i] = facilities.partAt(x + 0.5, z + 0.5) != Facilities.Part.NONE;
                    apron[i] = z >= hedge && x >= facilities.standMinX() && x < facilities.standMaxX();
                    if (facility[i] || apron[i]) {
                        height[i] = 0;
                        surface[i] = false;
                    }
                }
        }

        /** First spread heights across the lanes, then hold the lanes fixed and fill the surrounding ground. */
        void spread() {
            int[] free = new int[cuts.length];
            int n = 0;
            for (int i = 0; i < cuts.length; i++) {
                if (surface[i] && count[i] > 0) {
                    height[i] /= count[i];
                    free[n++] = i;
                }
            }
            // Start each lane at the nearest line's height. Isolated patches never enter the queue.
            int fixed = n;
            for (int j = 0; j < n; j++) {
                int i = free[j];
                for (int step : sides) {
                    int next = i + step;
                    if (surface[next] && count[next] == 0) {
                        height[next] = height[i];
                        count[next] = -1;
                        free[n++] = next;
                    }
                }
            }
            relax(free, fixed, n, true);

            boolean[] near = new boolean[cuts.length];
            for (int i = 0; i < cuts.length; i++)
                if (surface[i] && !(surface[i - 1] && surface[i + 1] && surface[i - depth] && surface[i + depth]))
                    markAround(near, i);
            n = 0;
            for (int i = 0; i < cuts.length; i++)
                if (near[i] && !surface[i] && !facility[i] && !apron[i])
                    free[n++] = i;
            relax(free, 0, n, false);
            for (int i = 0; i < cuts.length; i++)
                cuts[i] = (int) -Math.round(32 * height[i]);
        }

        /** A disc round a surface edge. The grid has two spare rows beyond its reach. */
        private void markAround(boolean[] near, int i) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                int dz = (int) Math.sqrt(REACH * REACH - dx * dx);
                int centre = i + dx * depth;
                Arrays.fill(near, centre - dz, centre + dz + 1, true);
            }
        }

        /** Successive over-relaxation with no flow across the edge of the running surface. */
        private void relax(int[] free, int start, int n, boolean lanes) {
            double change;
            do {
                change = 0;
                for (int j = start; j < n; j++) {
                    int i = free[j];
                    double sum = 0;
                    int neighbours = 0;
                    for (int step : sides) {
                        if (lanes && !surface[i + step])
                            continue;
                        sum += height[i + step];
                        neighbours++;
                    }
                    double move = 1.85 * (sum / neighbours - height[i]);
                    height[i] += move;
                    change = Math.max(change, Math.abs(move));
                }
            } while (change > 0.0003);
        }

        /** Reduce steps only towards level ground, until no neighbour needs to move. */
        void limit() {
            boolean changed;
            do {
                changed = false;
                for (int i = 0; i < cuts.length; i++) {
                    int v = cuts[i];
                    if (v == 0)
                        continue;
                    int z = z0 + i % depth;
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++) {
                            int j = i + dx * depth + dz;
                            if (j == i || facility[j] || apron[j] && z < hedge)
                                continue;
                            int step = surface[i] && surface[j] ? (dx == 0 || dz == 0 ? 2 : 3) : 5;
                            if (v > 0)
                                v = Math.min(v, Math.max(0, cuts[j] + step));
                            else
                                v = Math.max(v, Math.min(0, cuts[j] - step));
                        }
                    if (v != cuts[i]) {
                        cuts[i] = v;
                        changed = true;
                    }
                }
            } while (changed);
        }

        /** Compare each line column with its original mean and report only the largest departure. */
        void checkLines(ResourceLocation id, double scale) {
            double worst = 2;
            Sample where = null;
            for (Sample sample : samples) {
                int i = sample.column();
                double difference = Math.abs(cuts[i] + 32 * height[i]);
                if (difference > worst) {
                    worst = difference;
                    where = sample;
                }
            }
            if (where != null)
                LogUtils.getLogger().warn("Course relief {} differs from {} at {} m by {}/32 block", id, where.line(),
                        Math.round(where.along() * scale), Math.round(worst * 100) / 100.0);
        }
    }
}
