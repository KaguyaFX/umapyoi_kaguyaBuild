package net.tracen.umapyoi.race.track;

import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.tracen.umapyoi.utils.Surface;

import static net.tracen.umapyoi.race.track.StadiumBuild.hedgeBlock;
import static net.tracen.umapyoi.race.track.StadiumBuild.surfaceBlock;
import static net.tracen.umapyoi.race.track.TrackBlocks.MARGIN;
import static net.tracen.umapyoi.race.track.TrackBlocks.bounds;
import static net.tracen.umapyoi.race.track.TrackBlocks.place;

/**
 * Repaints the stadium for one race: the running surface (turf, dirt or synthetic), the hedge's flowers by the finish,
 * the finish line, the goal post and the distance poles. It also turns a right-handed course into a left-handed one and
 * back, because the course is symmetric; only those things move. The stand, pond and trees stay.
 */
final class StadiumDress implements TrackBuilder.Work {
    private final ServerLevel level;
    private final CourseLayout layout;
    private final OvalTrack track;
    @Nullable
    private final OvalTrack previous;
    private final Surface surface;
    private final double poleSpacing;
    private final Runnable onDone;
    private final ColumnSweep sweep;

    StadiumDress(ServerLevel level, CourseLayout layout, @Nullable OvalTrack previous, Surface surface, double poleSpacing,
            IntConsumer onProgress, Runnable onDone) {
        this.level = level;
        this.layout = layout;
        this.previous = previous;
        this.track = layout.track();
        this.surface = surface;
        this.poleSpacing = poleSpacing;
        this.onDone = onDone;
        this.sweep = new ColumnSweep(bounds(track, MARGIN), onProgress);
    }

    @Override
    public boolean step(int budget) {
        // a race is waiting: as much as the budget allows, whatever the time
        if (!sweep.step(budget, Long.MAX_VALUE, this::column))
            return false;
        TrackScenery.clearPoles(level, new CourseLayout(track.withMirrored(false), layout.origin()), poleSpacing);
        TrackScenery.clearPoles(level, new CourseLayout(track.withMirrored(true), layout.origin()), poleSpacing);
        if (previous != null)
            TrackScenery.clearPoles(level, new CourseLayout(previous, layout.origin()), poleSpacing);
        TrackScenery.poles(level, layout, poleSpacing);
        onDone.run();
        return true;
    }

    private void column(int i, int k) {
        TrackGeometry.Spot spot = track.locate(i + 0.5, k + 0.5);
        double d = spot.offset();
        if (track.onSurface(d))
            place(level, layout.world(i, 0, k), surfaceBlock(track, spot, surface));
        else if (!CoursePlan.isRail(track, i, k, d) && CoursePlan.isHedge(track, i, k, d))
            place(level, layout.world(i, 1, k), hedgeBlock(track, spot, i, k));
    }
}
