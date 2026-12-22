package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.utils.Surface;

/**
 * Builds racecourses into the race world a slice of columns per tick, so the server keeps up: the stadium
 * ({@link StadiumBuild}, repainted for each race by {@link StadiumDress}) and venues ({@link VenueBuild}, laid out for
 * each race by {@link VenueLay}), the ground round them blended into the race world's hills ({@link TrackSkirt}). This is
 * the way in for all of them, the queue of work in progress, and the stadium's places other classes ask about.
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
public final class TrackBuilder {
    /** Send to clients, skip neighbour shape updates (everything is placed explicitly). */
    public static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Work spread over ticks; each gets a budget of columns per tick. */
    interface Work {
        /** @return true when finished */
        boolean step(int budget);
    }

    private static final List<Work> JOBS = new ArrayList<>();

    /** @param sizeX blocks along X @param sizeZ blocks along Z @param view where to stand to see the home straight */
    public record Result(int sizeX, int sizeZ, TrackGeometry.Point view, long millis) {
        /** A course built over this area (min X, max X, min Z, max Z), seen from its main loop's home straight, begun then. */
        static Result of(int[] area, TrackGeometry main, long startNanos) {
            return new Result(area[1] - area[0], area[3] - area[2], main.pointAt(main.homeStraightStart() + 2, main.middle()),
                    (System.nanoTime() - startNanos) / 1_000_000);
        }
    }

    private TrackBuilder() {
    }

    public static boolean busy() {
        return !JOBS.isEmpty();
    }

    /**
     * Builds the stadium ({@link StadiumBuild}), replacing what is there.
     *
     * @param origin      the infield's middle, at ground height
     * @param previous    a course built at the same origin before, whose area is cleared too; or null
     * @param poleSpacing blocks between distance poles, counted back from the finish
     * @param onProgress  told every 10% of the ground pass
     * @param onDone      told when everything is placed
     */
    public static void startStadium(ServerLevel level, BlockPos origin, OvalTrack track, @Nullable OvalTrack previous,
            @Nullable int[] oldVenue, double poleSpacing, IntConsumer onProgress, Consumer<Result> onDone) {
        JOBS.add(new StadiumBuild(level, new CourseLayout(track, origin), previous, oldVenue, poleSpacing, onProgress, onDone));
    }

    /**
     * Builds a venue (new track system): what {@link CoursePlan#layered} says for every column (running surfaces,
     * finish lines, rails, hedge, flowers by each finish) and plain ground around it; the stand, paddock, deck and big
     * screen where its drawing puts them, and the apron in front of the stand; then its poles, lights, lamps and trees
     * ({@link VenueScenery}); round it the race world's hills blended down to it ({@link TrackSkirt}). Clears the stadium
     * or venue that stood at the same origin before ({@link VenueBuild}).
     *
     * @param order    the venue's lines in groups ({@link CoursePlan#layered}) in its usual look: the main loop's group
     *                 first (its last line the main loop), then the other loops
     * @param surfaces what each line is run on, through all the groups in order
     * @param allLines every line of the venue, its loops first (the outer first), then its chutes: the area built is where
     *                 they all are ({@link #venueArea})
     * @param site     its facilities, or null if it has none
     * @param poleSpacing blocks between distance poles, counted back from each loop's finish
     * @param previous the stadium built there before, or null
     * @param oldArea  the area a venue built there before covered, its skirt included (min X, max X, min Z, max Z), or null
     */
    public static void startVenue(ServerLevel level, BlockPos origin, List<List<CoursePlan.Line>> order, List<Surface> surfaces,
            List<CoursePlan.Line> allLines, @Nullable VenueSite site, double poleSpacing, @Nullable OvalTrack previous, @Nullable int[] oldArea,
            IntConsumer onProgress, Consumer<Result> onDone) {
        JOBS.add(new VenueBuild(level, origin, order, surfaces, allLines, site, poleSpacing, previous, oldArea, onProgress, onDone));
    }

    /** The area a venue with these lines and facilities covers when built: min X, max X, min Z, max Z (the maxima exclusive). */
    public static int[] venueArea(List<CoursePlan.Line> lines, @Nullable VenueSite site) {
        int[] box = TrackBlocks.bounds(lines, TrackBlocks.MARGIN);
        // The relief runs into the skirt. Keeping its working grid out of the bounds preserves the hill and tree line.
        if (site != null)
            TrackBlocks.grow(box, site.area());
        return box;
    }

    /**
     * Lays a venue out for a race (or back in its usual look): its lines planned in a new order. Only where the lines
     * leaving the top or those coming on top have anything can that change, so only there is the plan placed again
     * (blocks already right are left alone, so a layout cut short is put right by the next).
     *
     * @param order    the venue's lines in groups ({@link CoursePlan#layered}), the one on top first
     * @param surfaces what each line is run on, through all the groups in order
     * @param touched  the lines whose place changes (all of them after a layout cut short)
     * @param site     the venue's facilities, or null: they are left as they are, and the apron put back where a line leaves
     */
    public static void layVenue(ServerLevel level, BlockPos origin, List<List<CoursePlan.Line>> order, List<Surface> surfaces,
            List<CoursePlan.Line> touched, @Nullable VenueSite site, IntConsumer onProgress, Runnable onDone) {
        JOBS.add(new VenueLay(level, origin, order, surfaces, touched, site, onProgress, onDone));
    }

    /**
     * The columns of this area whose kind differs between two layouts of a venue ({@link VenueSwitch#changed}): what a
     * race that switches loops changes on the way.
     */
    public static int[][] switchColumns(List<List<CoursePlan.Line>> from, List<List<CoursePlan.Line>> to, double[] area,
            @Nullable VenueSite site) {
        return VenueSwitch.changed(from, to, area, site);
    }

    /** Lays those columns out as the {@code to} layout during a race ({@link VenueSwitch}). */
    public static void switchVenue(ServerLevel level, BlockPos origin, List<List<CoursePlan.Line>> to, List<Surface> surfaces, int[][] columns,
            @Nullable VenueSite site, Runnable onDone) {
        JOBS.add(new VenueSwitch(level, origin, to, surfaces, columns, site, onDone));
    }

    /**
     * Repaints the running surface, hedge flowers, finish line, goal post and distance poles of the
     * course already there (right- or left-handed as {@code track} says) for a race.
     *
     * @param track       the course, as it should be after dressing (progress 0 at the finish)
     * @param previous    the course as it was last dressed: its poles come down
     * @param surface     what it is run on
     * @param poleSpacing blocks between distance poles, counted back from the finish
     * @param onProgress  told every 10%
     * @param onDone      told when the course is ready
     */
    public static void dressStadium(ServerLevel level, BlockPos origin, OvalTrack track, @Nullable OvalTrack previous, Surface surface,
            double poleSpacing, IntConsumer onProgress, Runnable onDone) {
        JOBS.add(new StadiumDress(level, new CourseLayout(track, origin), previous, surface, poleSpacing, onProgress, onDone));
    }

    /** How high above the ground (the origin's height) people stand at the stand's entrance. */
    public static final int STAND_ENTRANCE_HEIGHT = Grandstand.entranceHeight();

    /** Beyond the outer rail people may go this far (where there's no stand). */
    private static final double GROUNDS = 12;

    /** Whether a place (in the course's own coordinates) is on the racecourse's grounds: not behind the stand, nor far out. */
    public static boolean onGrounds(OvalTrack track, double x, double z) {
        CourseLayout layout = new CourseLayout(track, BlockPos.ZERO);
        Facilities facilities = layout.facilities();
        if (TrackPaddock.part(facilities, x, z) != TrackPaddock.Part.NONE || facilities.onDeck(x, z))
            return true;
        double limit = layout.besideStand(Mth.floor(x), z) ? layout.standStart() + Grandstand.DEPTH : track.outer() + GROUNDS;
        return track.locate(x, z).offset() < limit;
    }

    /** Where people come into the stand, facing the course; {@code aside} blocks from its middle. */
    public static TrackGeometry.Point standEntrance(OvalTrack track, int aside) {
        CourseLayout layout = new CourseLayout(track, BlockPos.ZERO);
        return layout.facilities().standEntrance(aside);
    }

    /**
     * The far end of one of the stand's tunnels, facing the course: spectators come in there and walk out
     * to the front. Null if the stand has none.
     */
    @Nullable
    public static TrackGeometry.Point standTunnel(OvalTrack track, RandomSource random) {
        CourseLayout layout = new CourseLayout(track, BlockPos.ZERO);
        List<Integer> tunnels = Grandstand.tunnels(layout.standLength());
        if (tunnels.isEmpty())
            return null;
        int along = tunnels.get(random.nextInt(tunnels.size()));
        return layout.facilities().standTunnel(along);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (JOBS.isEmpty())
            return;
        int budget = UmapyoiConfig.TRACK_BUILD_COLUMNS_PER_TICK.get();
        // A copy: what is done with one job may start the next.
        for (Work job : List.copyOf(JOBS))
            if (job.step(budget))
                JOBS.remove(job);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        JOBS.clear();
    }
}
