package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.race.track.TrackBuilder.Result;
import net.tracen.umapyoi.utils.Surface;

import static net.tracen.umapyoi.race.track.TrackBlocks.*;
import static net.tracen.umapyoi.race.track.TrackSkirt.SKIRT;
import static net.tracen.umapyoi.race.track.TrackSkirt.skirtColumn;

/**
 * Builds a venue (new track system), column by column: what {@link CoursePlan#layered} says for every column in its
 * usual look (running surfaces, finish lines, rails, hedge, flowers by each finish) and plain ground round them, the
 * stand and paddock where its drawing puts them, the apron in front of the stand; round its area the race world's hills
 * blended down to it ({@link TrackSkirt}), and the stadium or venue that stood here before cleared. Then its poles,
 * lights, lamps and trees ({@link VenueScenery}), the trees grown a few at a time, the deck and screen, and the rails
 * joined up.
 */
final class VenueBuild implements TrackBuilder.Work {
    private static final CoursePlan.Cell PLAIN = new CoursePlan.Cell(CoursePlan.Kind.GROUND, -1, false);

    private final ServerLevel level;
    private final BlockPos origin;
    private final List<List<CoursePlan.Line>> order;
    /** The order's lines one after another, as the plan's cells count them. */
    private final List<CoursePlan.Line> lines;
    /** Every line of the venue, loops first (the outer first), then chutes. */
    private final List<CoursePlan.Line> all;
    private final List<Surface> surfaces;
    @Nullable
    private final VenueSite site;
    private final double poleSpacing;
    private final Consumer<Result> onDone;
    private final long startNanos = System.nanoTime();
    /** The venue's own area: its plan inside, the hills blended down to it outside. */
    private final int[] own;
    private final boolean replacingVenue;
    /** Over its area and its skirt, and what stood here before (with its skirt). */
    private final ColumnSweep sweep;
    /** Columns of the own area where a line has something in any layout, or a facility stands. */
    private final boolean[] taken;
    /** Fences, panes and walls: they join their neighbours only once those exist. */
    private final List<BlockPos> connect = new ArrayList<>();
    /** Trees to grow on the skirt's slope. */
    private final List<TrackScenery.Tree> skirtTrees = new ArrayList<>();
    private List<TrackScenery.Tree> trees = List.of();
    private int grown, phase;

    VenueBuild(ServerLevel level, BlockPos origin, List<List<CoursePlan.Line>> order, List<Surface> surfaces, List<CoursePlan.Line> allLines,
            @Nullable VenueSite site, double poleSpacing, @Nullable OvalTrack previous, @Nullable int[] oldArea, IntConsumer onProgress,
            Consumer<Result> onDone) {
        this.level = level;
        this.origin = origin;
        this.order = List.copyOf(order);
        this.lines = this.order.stream().flatMap(List::stream).toList();
        this.all = List.copyOf(allLines);
        this.surfaces = List.copyOf(surfaces);
        this.site = site;
        this.poleSpacing = poleSpacing;
        this.onDone = onDone;
        this.own = TrackBuilder.venueArea(allLines, site);
        this.replacingVenue = oldArea != null;
        this.taken = new boolean[(own[1] - own[0]) * (own[3] - own[2])];
        int[] span = grown(own, SKIRT);
        if (previous != null) // the stadium that stood here, with its skirt
            grow(span, grown(bounds(previous, TrackHills.TO), SKIRT));
        if (oldArea != null) // the venue that stood here (its skirt included)
            grow(span, oldArea);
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
                if (site != null && site.scenery() != null)
                    site.scenery().build(level, origin, site.relief(), this::take);
                trees = new ArrayList<>(VenueScenery.decorate(level, origin, all, site, poleSpacing, this::isFree, connect));
                trees.addAll(skirtTrees);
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
                if (site != null) {
                    TrackScreens.build(level, origin, site.facilities().screen());
                    if (site.facilities().deck())
                        TrackDeck.build(level, origin, site.facilities(), connect);
                }
                joinUp(level, connect);
                onDone.accept(Result.of(own, order.getFirst().getLast().loop(), startNanos));
                return true;
            }
        }
    }

    /** One column: the stand's or paddock's, the plan's, the skirt's, or plain ground where something stood before. */
    private void column(int i, int k) {
        if (replacingVenue)
            restoreColumn(level, origin, i, k);
        boolean inside = inside(i, k);
        if (inside && buildFacility(i, k)) {
            take(i, k);
            return;
        }
        if (!inside && skirtColumn(level, origin, i, k, beyond(own, i, k), CLEAR_TOP, skirtTrees,
                site == null ? 0 : site.relief().cut(i, k)))
            return;
        CoursePlan.Cell cell = inside ? CoursePlan.layered(order, i, k) : PLAIN;
        venueColumn(level, origin, i, k, cell, lines, surfaces, site, true, CLEAR_TOP, connect::add);
        if (inside && (cell.kind() != CoursePlan.Kind.GROUND || chuteAt(i, k)))
            take(i, k);
    }

    private boolean inside(int i, int k) {
        return i >= own[0] && i < own[1] && k >= own[2] && k < own[3];
    }

    private int index(int i, int k) {
        return (i - own[0]) * (own[3] - own[2]) + (k - own[2]);
    }

    private void take(int i, int k) {
        taken[index(i, k)] = true;
    }

    /** Whether a chute (laid out or not) has anything in this column. */
    private boolean chuteAt(int i, int k) {
        for (CoursePlan.Line line : all)
            if (line.chute() != null && CoursePlan.chute(line.chute(), i, k) != CoursePlan.Kind.GROUND)
                return true;
        return false;
    }

    /** Whether nothing is in this column: no line in any layout, no facility; false outside the own area. */
    private boolean isFree(int i, int k) {
        return inside(i, k) && !taken[index(i, k)];
    }

    /**
     * Builds the stand's or the paddock's column if one is here (cleared as high as the rest).
     *
     * @return whether there was one
     */
    private boolean buildFacility(int i, int k) {
        if (site == null)
            return false;
        Facilities facilities = site.facilities();
        double x = i + 0.5, z = k + 0.5;
        if (facilities.onStand(x, z))
            standColumn(level, origin, facilities, i, k, Mth.floor(z - facilities.standFront()), connect);
        else {
            TrackPaddock.Part part = TrackPaddock.part(facilities, x, z);
            if (part == TrackPaddock.Part.NONE)
                return false;
            paddockColumn(level, origin, facilities, i, k, part, connect);
        }
        for (int h = CLEAR_STAND + 1; h <= CLEAR_TOP; h++)
            place(level, origin.offset(i, h, k), AIR);
        return true;
    }

    /**
     * Places one column of a venue's plan: the surface (by the line that owns it), the rail or hedge on it, air above
     * up to {@code clearTo}.
     *
     * @param lines the lines in the order the cell counts them (all the groups in order)
     * @param site the facilities and ground shared by all layouts, or null for level ground without facilities
     * @param rails told of every rail the plan has here, put up or kept (to join them up afterwards)
     */
    static void venueColumn(ServerLevel level, BlockPos origin, int i, int k, CoursePlan.Cell cell, List<CoursePlan.Line> lines,
            List<Surface> surfaces, @Nullable VenueSite site, boolean subsoil, int clearTo, Consumer<BlockPos> rails) {
        CoursePlan.Kind kind = cell.kind();
        BlockState surface = switch (kind) {
            case SURFACE_A -> stripes(surfaces.get(cell.line()))[0];
            case SURFACE_B -> stripes(surfaces.get(cell.line()))[1];
            case FINISH -> FINISH;
            default -> site != null && site.apron(i, k) ? APRON : GROUND;
        };
        BlockState above = switch (kind) {
            case RAIL -> RAIL;
            case HEDGE -> hedge(lines, cell, i, k);
            default -> null;
        };

        int cut = site == null ? 0 : site.relief().cut(i, k);
        int courseLayer = CourseRelief.layer(cut);
        boolean hedge = kind == CoursePlan.Kind.HEDGE;
        boolean retainingWall = hedge && surface == APRON && cut != 0;

        // Hedges and flowers need a whole block. In front of the stand the wall keeps them level with the apron.
        int groundLayer = courseLayer;
        if (hedge)
            groundLayer = retainingWall ? 0 : (int) Math.round(-cut / 32.0);

        // Support raised ground down to the usual soil layer. A new build also lays soil under a cut.
        if (subsoil || cut != 0 || hedge)
            for (int h = -1; h < groundLayer; h++)
                place(level, origin.offset(i, h, k), retainingWall ? APRON : SUBSOIL);
        if (subsoil && groundLayer < 0)
            place(level, origin.offset(i, groundLayer - 1, k), SUBSOIL);
        place(level, origin.offset(i, groundLayer, k), hedge ? surface : CourseSliceBlock.lower(surface, cut));

        // Clear through the usual rail height too, even where a hedge stands lower.
        int aboveGround = groundLayer + 1;
        int ceiling = Math.max(clearTo, Math.max(aboveGround, courseLayer + 1));
        for (int h = aboveGround; h <= ceiling; h++) {
            BlockPos at = origin.offset(i, h, k);
            // A rail that stays keeps how it is joined to its neighbours (a fresh one would stand alone).
            if (h == aboveGround && above == RAIL && level.getBlockState(at).is(RAIL.getBlock()))
                continue;
            place(level, at, h == aboveGround && above != null ? above : AIR);
        }
        if (above == RAIL)
            rails.accept(origin.offset(i, aboveGround, k));
    }

    /** A loop's hedge, but flowers by its finish (as the stadium's). */
    private static BlockState hedge(List<CoursePlan.Line> lines, CoursePlan.Cell cell, int i, int k) {
        TrackGeometry loop = cell.line() < 0 ? null : lines.get(cell.line()).loop();
        return loop == null ? HEDGE : hedgeOrFlowers(loop.wrap(loop.locate(i + 0.5, k + 0.5).progress()), loop.lap(), i, k);
    }
}
