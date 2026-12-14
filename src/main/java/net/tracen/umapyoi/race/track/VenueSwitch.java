package net.tracen.umapyoi.race.track;

import static net.tracen.umapyoi.race.track.TrackBlocks.*;
import static net.tracen.umapyoi.race.track.TrackBuilder.FLAGS;
import static net.tracen.umapyoi.race.track.VenueBuild.venueColumn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.utils.Surface;

/**
 * Lays chosen columns of a venue anew during a race, from one layout to another: a race that starts on one loop's own
 * stretch and goes on round another (Nakayama's Arima Kinen: outer course, then inner) is laid out as the first loop's
 * until everyone is past the join, then as its own loop's. Only the columns whose kind differs between the two layouts
 * change ({@link #changed}, worked out before the race), a budget a tick; then the rails there join up. Stripes that only
 * change owner stay as they are.
 */
final class VenueSwitch implements TrackBuilder.Work {
    private final ServerLevel level;
    private final BlockPos origin;
    private final List<List<CoursePlan.Line>> order;
    private final List<CoursePlan.Line> lines;
    private final List<Surface> surfaces;
    @Nullable
    private final VenueSite site;
    private final int[][] columns;
    private final Runnable onDone;
    private final Set<BlockPos> changed = new HashSet<>();
    private int next, ticks;

    VenueSwitch(ServerLevel level, BlockPos origin, List<List<CoursePlan.Line>> order, List<Surface> surfaces, int[][] columns,
            @Nullable VenueSite site, Runnable onDone) {
        this.level = level;
        this.origin = origin;
        this.order = List.copyOf(order);
        this.lines = this.order.stream().flatMap(List::stream).toList();
        this.surfaces = List.copyOf(surfaces);
        this.columns = columns;
        this.site = site;
        this.onDone = onDone;
    }

    @Override
    public boolean step(int budget) {
        ticks++;
        for (int n = 0; n < budget && next < columns.length; n++, next++) {
            int i = columns[next][0], k = columns[next][1];
            CoursePlan.Cell cell = CoursePlan.layered(order, i, k);
            BlockPos pos = origin.offset(i, 1, k);
            if (level.getBlockState(pos).is(RAIL.getBlock()) != (cell.kind() == CoursePlan.Kind.RAIL))
                changed.add(pos);
            venueColumn(level, origin, i, k, cell, lines, surfaces, site != null && site.apron(i, k), false, 1, rail -> {
            });
        }
        if (next < columns.length)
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
        com.mojang.logging.LogUtils.getLogger().debug("Switched {} columns ({} rails put up or taken down) in {} ticks", columns.length,
                changed.size(), ticks);
        onDone.run();
        return true;
    }

    /**
     * The columns of this area (min X, max X, min Z, max Z) whose kind differs between two layouts (a rail, hedge,
     * ground, finish line or running surface, and which surface), the facilities' left out.
     */
    static int[][] changed(List<List<CoursePlan.Line>> from, List<List<CoursePlan.Line>> to, double[] area, @Nullable VenueSite site) {
        List<CoursePlan.Line> fromLines = from.stream().flatMap(List::stream).toList(), toLines = to.stream().flatMap(List::stream).toList();
        List<int[]> out = new ArrayList<>();
        for (int i = (int) Math.floor(area[0]); i <= (int) Math.ceil(area[1]); i++)
            for (int k = (int) Math.floor(area[2]); k <= (int) Math.ceil(area[3]); k++) {
                if (site != null && site.covers(i, k))
                    continue;
                CoursePlan.Cell a = CoursePlan.layered(from, i, k), b = CoursePlan.layered(to, i, k);
                if (kind(a) != kind(b) || surface(a, fromLines) != surface(b, toLines))
                    out.add(new int[] { i, k });
            }
        return out.toArray(new int[0][]);
    }

    /** A cell's kind, the two stripes as one. */
    private static int kind(CoursePlan.Cell cell) {
        return cell.kind() == CoursePlan.Kind.SURFACE_B ? CoursePlan.Kind.SURFACE_A.ordinal() : cell.kind().ordinal();
    }

    /** Whether a running cell is dirt (-1 when not a running cell). */
    private static int surface(CoursePlan.Cell cell, List<CoursePlan.Line> lines) {
        return cell.line() < 0 ? -1 : lines.get(cell.line()).dirt() ? 1 : 0;
    }
}
