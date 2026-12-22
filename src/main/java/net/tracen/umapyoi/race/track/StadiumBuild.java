package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.race.track.TrackBuilder.Result;
import net.tracen.umapyoi.utils.Surface;

import static net.tracen.umapyoi.race.track.TrackBlocks.*;
import static net.tracen.umapyoi.race.track.TrackSkirt.SKIRT;
import static net.tracen.umapyoi.race.track.TrackSkirt.skirtColumn;

/**
 * Builds the stadium (the built-in oval course) with vanilla blocks, a slice of columns per tick: striped turf, rails on
 * both sides, a hedge behind the outer rail (flowers by the finish), the apron and the two-tier {@link Grandstand} along
 * the home straight, the paddock behind it, a pond in the infield and low hills round the turns ({@link TrackHills});
 * round its area the race world's hills are blended down to it ({@link TrackSkirt}). Then {@link TrackScenery} adds
 * poles, lamps and lights and the screens go up, the trees grow a few at a time, the deck goes up, and a last pass joins
 * fences and panes. It overwrites whatever is there, so it only runs in the race world.
 */
final class StadiumBuild implements TrackBuilder.Work {
    /** Under a hill's grass, where its steps show: green on every side, and it stays so. */
    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    /** Bushes on the hills, one column in this many. */
    private static final int BUSH_EVERY = 6;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState SAND = Blocks.SAND.defaultBlockState();
    /** The pond's sandy rim, as far out as this (the pond's own measure, 1 at its edge). */
    private static final double POND_RIM = 1.15;

    private final ServerLevel level;
    private final CourseLayout layout;
    private final OvalTrack track;
    /** Where its stand, paddock, deck and screen stand. */
    private final Facilities facilities;
    @Nullable
    private final OvalTrack previous;
    private final double poleSpacing;
    private final Consumer<Result> onDone;
    /** The new course's area, for the result. */
    private final int[] own;
    /** Over its area and its skirt, and the course's before (with its skirt). */
    private final ColumnSweep sweep;
    private final long startNanos = System.nanoTime();
    /** Fences, panes and walls: they join their neighbours only once those exist. */
    private final List<BlockPos> connect = new ArrayList<>();
    private final TrackHills hills;
    private List<TrackScenery.Tree> trees = List.of();
    /** Trees to grow on the skirt's slope. */
    private final List<TrackScenery.Tree> skirtTrees = new ArrayList<>();
    private int grown;
    private int phase;
    private final boolean replacingVenue;

    /**
     * @param previous the stadium that stood here before (its area is cleared too), or null
     * @param oldVenue the area of a venue that stood here before (its skirt included), or null: all of it goes back to
     *                 the race world's own ground
     */
    StadiumBuild(ServerLevel level, CourseLayout layout, @Nullable OvalTrack previous, @Nullable int[] oldVenue, double poleSpacing,
            IntConsumer onProgress, Consumer<Result> onDone) {
        this.level = level;
        this.layout = layout;
        this.track = layout.track();
        this.facilities = layout.facilities();
        this.previous = previous;
        this.replacingVenue = oldVenue != null;
        this.poleSpacing = poleSpacing;
        this.onDone = onDone;
        this.hills = new TrackHills(layout);
        this.own = bounds(track, TrackHills.TO);
        int[] span = grown(own, SKIRT);
        if (previous != null)
            grow(span, grown(bounds(previous, TrackHills.TO), SKIRT));
        if (oldVenue != null)
            grow(span, oldVenue);
        this.sweep = new ColumnSweep(span, onProgress);
    }

    @Override
    public boolean step(int budget) {
        long until = System.nanoTime() + TICK_NANOS;
        switch (phase) {
            case 0 -> {
                if (sweep.step(budget, until, this::column))
                    phase = 1;
                return false;
            }
            case 1 -> {
                trees = new ArrayList<>(TrackScenery.decorate(level, layout, hills, poleSpacing, connect));
                trees.addAll(skirtTrees);
                TrackScreens.build(level, layout);
                phase = 2;
                return false;
            }
            case 2 -> {
                grown = TrackScenery.growSome(level, trees, grown, until);
                if (grown >= trees.size())
                    phase = 3;
                return false;
            }
            default -> {
                TrackDeck.build(level, layout, connect);
                joinUp(level, connect);
                onDone.accept(Result.of(own, track, startNanos));
                return true;
            }
        }
    }

    private void column(int i, int k) {
        if (replacingVenue)
            restoreColumn(level, layout.origin(), i, k);
        double outside = beyond(own, i, k);
        if (outside > 0 && skirtColumn(level, layout.origin(), i, k, outside, CLEAR_TOP, skirtTrees))
            return;
        double x = i + 0.5;
        double z = k + 0.5;
        TrackGeometry.Spot spot = track.locate(x, z);
        double d = spot.offset();
        boolean byStand = layout.besideStand(i, z);

        if (byStand) {
            int row = Mth.floor(d - layout.standStart());
            if (row >= 0 && row < Grandstand.DEPTH) {
                standColumn(level, layout.origin(), facilities, i, k, row, connect);
                return;
            }
        }

        TrackPaddock.Part paddock = TrackPaddock.part(facilities, x, z);
        if (paddock != TrackPaddock.Part.NONE) {
            paddockColumn(level, layout.origin(), facilities, i, k, paddock, connect);
            return;
        }
        BlockState surface = GROUND;
        BlockState above = null;
        int hill = hills.height(i, k);
        if (hill > 0) {
            hill(i, k, hill);
            return;
        }
        if (track.onSurface(d)) {
            surface = surfaceBlock(track, spot, Surface.TURF);
        } else if (CoursePlan.isRail(track, i, k, d)) {
            above = RAIL;
        } else if (CoursePlan.isHedge(track, i, k, d)) {
            above = hedgeBlock(track, spot, i, k);
        } else if (byStand && d >= track.outer()) {
            surface = APRON;
        } else if (d < track.inner() - 3) {
            double norm = layout.pondNorm(x, z);
            if (norm < 1) {
                pond(i, k);
                return;
            }
            if (norm < POND_RIM)
                surface = SAND;
        }

        place(level, layout.world(i, -1, k), SUBSOIL);
        place(level, layout.world(i, 0, k), surface);
        for (int h = 1; h <= clearTo(x, z, d); h++)
            place(level, layout.world(i, h, k), h == 1 && above != null ? above : AIR);
        if (above == RAIL)
            connect.add(layout.world(i, 1, k));
    }

    /** How high to clear: higher beyond the rows of trees, this course's or the one before. */
    private int clearTo(double x, double z, double d) {
        boolean near = d < track.outer() + MARGIN
                && (previous == null || previous.locate(x, z).offset() < previous.outer() + MARGIN);
        return near ? CLEAR_STAND : CLEAR_TOP;
    }

    /** A hill's column: earth up to its height, moss where the steps show, grass on top, now and then a bush. */
    private void hill(int i, int k, int height) {
        int lowest = height;
        for (int[] n : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } })
            lowest = Math.min(lowest, hills.height(i + n[0], k + n[1]));
        int bush = roll(i, k, BUSH_EVERY * 4);
        int bushTop = bush < 4 ? height + (bush == 0 ? 2 : 1) : height;
        place(level, layout.world(i, -1, k), SUBSOIL);
        for (int h = 0; h <= CLEAR_TOP; h++) {
            BlockState state = h < lowest ? SUBSOIL : h < height ? MOSS : h == height ? GROUND : h <= bushTop ? HEDGE : AIR;
            place(level, layout.world(i, h, k), state);
        }
    }

    private void pond(int i, int k) {
        place(level, layout.world(i, -2, k), SAND);
        place(level, layout.world(i, -1, k), WATER);
        place(level, layout.world(i, 0, k), WATER);
        for (int h = 1; h <= CLEAR_STAND; h++)
            place(level, layout.world(i, h, k), AIR);
    }

    /** The running surface: two alternating stripes of the race's surface, and the finish line across it. */
    static BlockState surfaceBlock(OvalTrack track, TrackGeometry.Spot spot, Surface surface) {
        CoursePlan.Kind kind = CoursePlan.surface(track, spot);
        if (kind == CoursePlan.Kind.FINISH)
            return FINISH;
        return stripes(surface)[kind == CoursePlan.Kind.SURFACE_A ? 0 : 1];
    }

    /** The hedge behind the outer rail, with flowers by the finish. */
    static BlockState hedgeBlock(OvalTrack track, TrackGeometry.Spot spot, int i, int k) {
        return hedgeOrFlowers(spot.progress(), track.lap(), i, k);
    }
}
