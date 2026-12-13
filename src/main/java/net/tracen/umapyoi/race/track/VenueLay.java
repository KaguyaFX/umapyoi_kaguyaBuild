package net.tracen.umapyoi.race.track;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.utils.Surface;

import static net.tracen.umapyoi.race.track.TrackBlocks.*;
import static net.tracen.umapyoi.race.track.TrackBuilder.FLAGS;
import static net.tracen.umapyoi.race.track.VenueBuild.venueColumn;

/**
 * Lays a venue out anew where its lines trade places ({@link TrackBuilder#lay}): only the columns where a line leaving
 * the top or one coming on top has anything, the facilities' left as built; then the rails there joined up.
 */
final class VenueLay implements TrackBuilder.Work {
    private final ServerLevel level;
    private final BlockPos origin;
    private final List<List<CoursePlan.Line>> order;
    private final List<CoursePlan.Line> lines;
    private final List<Surface> surfaces;
    private final List<CoursePlan.Line> touched;
    @Nullable
    private final VenueSite site;
    private final Runnable onDone;
    private final Set<BlockPos> changed = new HashSet<>();
    private final ColumnSweep sweep;

    VenueLay(ServerLevel level, BlockPos origin, List<List<CoursePlan.Line>> order, List<Surface> surfaces, List<CoursePlan.Line> touched,
            @Nullable VenueSite site, IntConsumer onProgress, Runnable onDone) {
        this.level = level;
        this.origin = origin;
        this.order = List.copyOf(order);
        this.lines = this.order.stream().flatMap(List::stream).toList();
        this.surfaces = List.copyOf(surfaces);
        this.touched = List.copyOf(touched);
        this.site = site;
        this.onDone = onDone;
        this.sweep = new ColumnSweep(bounds(this.touched, MARGIN), onProgress);
    }

    @Override
    public boolean step(int budget) {
        if (!sweep.step(budget, System.nanoTime() + TICK_NANOS, this::column))
            return false;
        // Rails beside a rail put up or taken down join up anew.
        Set<BlockPos> around = new HashSet<>();
        for (BlockPos pos : changed) {
            around.add(pos);
            for (Direction side : Direction.Plane.HORIZONTAL)
                around.add(pos.relative(side));
        }
        for (BlockPos pos : around) {
            BlockState state = level.getBlockState(pos);
            if (state.is(RAIL.getBlock()))
                level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), FLAGS);
        }
        onDone.run();
        return true;
    }

    /** One column: placed anew if a line whose place changes has anything there (noting a rail put up or taken down). */
    private void column(int i, int k) {
        if (!touches(i, k))
            return;
        CoursePlan.Cell cell = CoursePlan.layered(order, i, k);
        BlockPos pos = origin.offset(i, 1, k);
        if (level.getBlockState(pos).is(RAIL.getBlock()) != (cell.kind() == CoursePlan.Kind.RAIL))
            changed.add(pos);
        venueColumn(level, origin, i, k, cell, lines, surfaces, site != null && site.apron(i, k), false, 1, rail -> {
        });
    }

    /**
     * Whether a line whose place changes has anything in this column (elsewhere the plan stays as it was); the
     * facilities' columns stay as built.
     */
    private boolean touches(int i, int k) {
        if (site != null && site.covers(i, k))
            return false;
        for (CoursePlan.Line line : touched)
            if ((line.loop() != null ? CoursePlan.bare(line.loop(), i, k) : CoursePlan.chute(line.chute(), i, k)) != CoursePlan.Kind.GROUND)
                return true;
        return false;
    }
}
