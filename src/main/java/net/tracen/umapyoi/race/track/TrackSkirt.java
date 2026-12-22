package net.tracen.umapyoi.race.track;

import java.util.List;
import java.util.OptionalInt;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.race.terrain.RaceTerrain;
import net.tracen.umapyoi.race.terrain.RaceTerrainGenerator;

import static net.tracen.umapyoi.race.track.TrackBlocks.*;

/**
 * Round a course's own area its builder brings the race world's hills down to the course's level, over a skirt that
 * wobbles between {@link #SKIRT_MIN} and {@link #SKIRT} blocks wide, bushes and now and then a tree on its slope;
 * beyond that the ground is left, or put back, as it was generated. Only where the race world has terrain
 * ({@link RaceTerrainGenerator}) and the course stands at its base.
 */
public final class TrackSkirt {
    /**
     * Over at most this far beyond a course's own area its builder brings the race world's hills down to the course's
     * level (where the race world has terrain), over SKIRT_MIN to SKIRT blocks as it wobbles round; further out the
     * ground is left, or put back, as it was generated.
     */
    public static final int SKIRT = 48;
    private static final int SKIRT_MIN = 20;
    /** On the skirt's slope a bush on one column in this many, a tree on one in TREE_EVERY (from TREES_FROM beyond the area). */
    private static final int BUSH_EVERY_SKIRT = 30, TREE_EVERY = 160;
    private static final double TREES_FROM = 8;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    /** How wide the skirt is at this column (in the course's coordinates and its origin's place). */
    private static double skirtWidth(BlockPos origin, int i, int k) {
        double t = 0.5 + 0.5 * RaceTerrain.wobble(origin.getX() + i, origin.getZ() + k);
        return SKIRT_MIN + (SKIRT - SKIRT_MIN) * t;
    }

    /**
     * One column outside a course's own area, {@code d} blocks beyond it: the race world's natural ground, brought down
     * to the course's level the nearer it is (all the way at the area's edge, not at all from the skirt's width out),
     * with what grew on it cleared; on the slope now and then a bush, or a tree to grow later. Nothing is placed where
     * the race world has no terrain (an old flat one) or the course isn't at its base.
     *
     * @param trees told of the trees to grow on the slope
     * @return whether it was placed
     */
    static boolean skirtColumn(ServerLevel level, BlockPos origin, int i, int k, double d, int clearTo, List<TrackScenery.Tree> trees) {
        return skirtColumn(level, origin, i, k, d, clearTo, trees, 0);
    }

    /** Fade the remaining course relief into the same hills, with the same bushes and trees as on level venues. */
    static boolean skirtColumn(ServerLevel level, BlockPos origin, int i, int k, double d, int clearTo, List<TrackScenery.Tree> trees,
            int cut) {
        if (origin.getY() != RaceTerrain.BASE)
            return false;
        OptionalInt natural = RaceTerrainGenerator.ground(level, origin.getX() + i, origin.getZ() + k);
        if (natural.isEmpty())
            return false;
        double width = skirtWidth(origin, i, k);
        double blend = smoothstep(d / width);
        int hill = (int) Math.round((natural.getAsInt() - origin.getY()) * blend);
        int roll = roll(origin.getX() + i, origin.getZ() + k, BUSH_EVERY_SKIRT * TREE_EVERY);
        boolean slope = hill > 0 && d < width;
        boolean bush = slope && roll % BUSH_EVERY_SKIRT == 0;
        cut = (int) Math.round(cut * (1 - blend));
        int top = hill + (bush ? (int) Math.round(-cut / 32.0) : CourseRelief.layer(cut));
        for (int h = Math.min(0, top - 3); h < top; h++)
            place(level, origin.offset(i, h, k), h >= top - 3 ? SUBSOIL : STONE);
        place(level, origin.offset(i, top, k), bush ? GROUND : CourseSliceBlock.lower(GROUND, cut));
        int bushTop = bush ? top + 1 + roll / BUSH_EVERY_SKIRT % 2 : top;
        for (int h = top + 1; h <= clearTo; h++)
            place(level, origin.offset(i, h, k), h <= bushTop ? HEDGE : AIR);
        if (slope && d >= TREES_FROM && roll % TREE_EVERY == 1) {
            RandomSource random = RandomSource.create(roll * 31L + i * 7L + k);
            trees.add(new TrackScenery.Tree(origin.offset(i, top + 1, k), TrackScenery.outsideKind(random), random.nextLong()));
        }
        return true;
    }

    private static double smoothstep(double t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private TrackSkirt() {
    }
}
