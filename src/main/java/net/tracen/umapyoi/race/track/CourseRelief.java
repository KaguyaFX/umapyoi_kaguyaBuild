package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.annotation.Nullable;

/**
 * Ground shared by all layouts of a venue. A positive cut lowers the tile in steps of 1/32 block. No Minecraft classes here:
 * the tools that check a drawing lay the same ground.
 */
public final class CourseRelief {
    public static final CourseRelief FLAT = new CourseRelief(0, 0, 0, 0);
    /** Heights in the game are this many times the drawn ones. */
    public static final double HEIGHT_SCALE = 2;
    /** How many steps two neighbouring columns may differ by off the running surface, and where a venue has steep banks: still walked up. */
    private static final int GENTLE = 5, STEEP = 16;
    /** Round the lanes the ground eases to level over this many blocks, or more so that it falls by EASE steps a block. */
    private static final int REACH = 30, EASE = 3;

    /** A running line and its heights. */
    public record Line(CoursePlan.Line plan, HeightProfile heights) {
        public double length() {
            return plan.loop() != null ? plan.loop().lap() : plan.chute().length();
        }

        /** The point this far along it, this far out. */
        public TrackGeometry.Point at(double along, double offset) {
            return plan.loop() != null ? plan.loop().pointAt(along, offset) : plan.chute().pointAt(along, offset);
        }
    }

    /** Where the ground is farthest from a line's own height: blocks from the line's first point, steps of 1/32 block. */
    public record Miss(String line, double along, double steps) {
    }

    private final int x0, z0, width, depth;
    private final int[] cuts;
    private int lowest, highest;
    @Nullable
    private Miss miss;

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

    /** Whether a venue on ground at this height leaves room for the supporting soil below and for poles and lights above. */
    public boolean fits(int ground, int bottom, int top) {
        return ground + layer(lowest) - 1 >= bottom && ground + layer(highest) + 8 < top;
    }

    /** The cut of the lowest ground. */
    public int lowest() {
        return lowest;
    }

    /** The cut of the highest ground. */
    public int highest() {
        return highest;
    }

    /** The worst place where the ground can't have a line's height, or null if every line has its own. */
    @Nullable
    public Miss miss() {
        return miss;
    }

    /**
     * The ground of a venue, worked out from its lines' heights.
     *
     * @param main  its outermost loop, which the stand faces
     * @param lines the lines with heights; none: level ground
     * @param scale metres per block
     * @param steep whether the ground between the lines may be steep, where a high line passes close by a low one
     */
    public static CourseRelief build(TrackGeometry main, List<Line> lines, @Nullable Facilities facilities, double scale, boolean steep) {
        if (lines.isEmpty())
            return FLAT;
        double most = lines.stream().mapToDouble(line -> line.heights().most()).max().orElse(0) * HEIGHT_SCALE / scale;
        int reach = Math.max(REACH, (int) Math.ceil(32 * most / EASE));

        // Two spare rows beyond the reach.
        int beyond = reach + 2;
        int[] area = CoursePlan.bounds(lines.stream().map(Line::plan).toList(), 2);
        int width = area[1] - area[0] + 2 * beyond, depth = area[3] - area[2] + 2 * beyond;
        if ((long) width * depth > 2_000_000)
            throw new IllegalArgumentException("Oversize course height grid");
        CourseRelief ground = new CourseRelief(area[0] - beyond, area[2] - beyond, width, depth);
        Grid grid = ground.new Grid(steep ? STEEP : GENTLE);
        for (Line line : lines) {
            grid.sample(line, scale);
            grid.markSurface(line);
        }
        grid.markLevelGround(main, facilities);
        grid.spread(reach);
        grid.limit();
        ground.miss = grid.worst();
        for (int cut : ground.cuts) {
            ground.lowest = Math.max(ground.lowest, cut);
            ground.highest = Math.min(ground.highest, cut);
        }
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
        private final int bank;
        private int hedge;

        private Grid(int bank) {
            this.bank = bank;
        }

        private int index(int x, int z) {
            return (x - x0) * depth + z - z0;
        }

        /** Each quarter block has the same weight, even where several lines meet. */
        void sample(Line line, double scale) {
            double length = line.length();
            for (double s = 0; s < length; s += 0.25) {
                TrackGeometry.Point point = line.at(s, 0);
                int i = index((int) Math.floor(point.x()), (int) Math.floor(point.z()));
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
            for (int x = (int) Math.floor(box.minX()); x < box.maxX(); x++)
                for (int z = (int) Math.floor(box.minZ()); z < box.maxZ(); z++) {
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
            int goal = (int) Math.floor(finish.x());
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
        void spread(int reach) {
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
                    markAround(near, i, reach);
            n = 0;
            for (int i = 0; i < cuts.length; i++)
                if (near[i] && !surface[i] && !facility[i] && !apron[i])
                    free[n++] = i;
            relax(free, 0, n, false);
            for (int i = 0; i < cuts.length; i++)
                cuts[i] = (int) -Math.round(32 * height[i]);
        }

        /** A disc round a surface edge. */
        private void markAround(boolean[] near, int i, int reach) {
            for (int dx = -reach; dx <= reach; dx++) {
                int dz = (int) Math.sqrt(reach * reach - dx * dx);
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

        /**
         * Keeps neighbouring columns within the step allowed. The columns a line runs through move by one step at most, unless
         * the apron is too near: low ground beside a high line rises as far as it must. Everywhere else the ground only moves
         * towards level.
         */
        void limit() {
            int[] apart = new int[cuts.length];
            for (int i = 0; i < cuts.length; i++)
                apart[i] = apron[i] ? 0 : -(1 << 20);
            carry(apart);
            int[] rise = needed(-1, apart), dip = needed(1, apart);
            for (int i = 0; i < cuts.length; i++) {
                dip[i] = Math.min(dip[i], -rise[i]);
                cuts[i] = Math.min(-rise[i], Math.max(dip[i], cuts[i]));
            }

            boolean changed;
            do {
                changed = false;
                for (int i = 0; i < cuts.length; i++) {
                    if (cuts[i] == 0)
                        continue;
                    int side = Integer.signum(cuts[i]);
                    int most = Math.abs(cuts[i]);
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++) {
                            int j = i + dx * depth + dz;
                            if (j != i && meets(i, j))
                                most = Math.min(most, side * cuts[j] + step(i, j, dx, dz));
                        }
                    most = Math.max(most, Math.max(0, side > 0 ? dip[i] : rise[i]));
                    if (most != Math.abs(cuts[i])) {
                        cuts[i] = side * most;
                        changed = true;
                    }
                }
            } while (changed);
        }

        /**
         * How deep each column must be at least (side 1), or how high (side -1), for the lines' own heights to be reached from
         * it in steps of the size allowed.
         *
         * @param apart how much each column may differ from the apron, below zero
         */
        private int[] needed(int side, int[] apart) {
            int[] least = apart.clone();
            for (Sample sample : samples) {
                int i = sample.column();
                least[i] = Math.max(least[i], Math.min(side * cuts[i] - 1, -apart[i]));
            }
            carry(least);
            return least;
        }

        /** Raises every column until it is no more than the step allowed below any neighbour. */
        private void carry(int[] least) {
            // Over the grid forwards and backwards by turns, so that a height gets across it in a few passes.
            boolean changed, forwards = true;
            do {
                changed = false;
                for (int n = 0; n < cuts.length; n++) {
                    int i = forwards ? n : cuts.length - 1 - n;
                    int x = i / depth, z = i % depth;
                    if (x == 0 || x == width - 1 || z == 0 || z == depth - 1 || facility[i] || apron[i])
                        continue;
                    int most = least[i];
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++) {
                            int j = i + dx * depth + dz;
                            if (j != i && meets(i, j))
                                most = Math.max(most, least[j] - step(i, j, dx, dz));
                        }
                    if (most != least[i]) {
                        least[i] = most;
                        changed = true;
                    }
                }
                forwards = !forwards;
            } while (changed);
        }

        /** Whether the step from a column to its neighbour counts: not onto a building, nor onto the apron across the hedge. */
        private boolean meets(int i, int j) {
            return !facility[j] && !(apron[j] && z0 + i % depth < hedge);
        }

        /** The most two neighbours may differ by. On the running surface a runner must not lose the ground going down. */
        private int step(int i, int j, int dx, int dz) {
            return surface[i] && surface[j] ? (dx == 0 || dz == 0 ? 2 : 3) : bank;
        }

        /** Compares the columns the lines run through with their own heights; a step or two is only rounding. */
        @Nullable
        Miss worst() {
            Miss worst = null;
            for (Sample sample : samples) {
                double steps = -cuts[sample.column()] - 32 * height[sample.column()];
                if (Math.abs(steps) > (worst == null ? 2 : Math.abs(worst.steps())))
                    worst = new Miss(sample.line(), sample.along(), steps);
            }
            return worst;
        }
    }
}
