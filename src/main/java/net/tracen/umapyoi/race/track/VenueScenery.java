package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/**
 * A venue's things placed one by one after its ground (new track system), worked out from its lines and facilities so
 * any venue gets them: the goal post and distance poles of each loop, light over every line for races at night (unseen
 * blocks), lamp posts on the apron, and the trees: two rows round the outside with gaps to see through, some in the
 * infield, a cherry tree in the paddock. Nothing goes where any of the venue's lines has anything in any race's layout
 * (so laying one out never touches them), nor on the facilities; only the lamps stand on the apron. Trees are only
 * chosen here and grown later, a few at a time ({@link TrackScenery#grow}). Seeded from the venue's place.
 */
final class VenueScenery {
    /** Poles stand this far inside a loop's surface, or beyond its hedge where the inside is another line's. */
    private static final double POLE_INSET = 2.5, POLE_OUTSIDE = 3.5;
    private static final int LAMP_SPACING = 12;
    private static final double LAMP_FROM_STAND = 2;
    private static final double ROW_1 = 7, ROW_2 = 12, TREE_SPACING = 7, GAP_EVERY = 110, GAP = 16;
    /** Trees keep this far from any line, facility or the apron (their crowns). */
    private static final int TREE_CLEAR = 3;
    /**
     * A cherry tree's crown is far wider (branches 2-4 out, then a crown of radius 4): it keeps this far, and where there
     * isn't room for one an oak or a birch grows instead.
     */
    private static final int CHERRY_CLEAR = 8;
    private static final double TREE_RING = 7, INFIELD_TREE_GAP = 7;
    private static final int INFIELD_TREES = 26;
    /** No infield trees between the screen and the stand, this far either side of it too. */
    private static final double SCREEN_VIEW_MARGIN = 4;
    private static final int FLOODLIGHT_HEIGHT = 5;
    private static final double FLOODLIGHT_SPACING = 8;

    private static final BlockState POLE_WHITE = Blocks.WHITE_CONCRETE.defaultBlockState();
    private static final BlockState POLE_RED = Blocks.RED_CONCRETE.defaultBlockState();
    private static final BlockState LAMP_POST = Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState();
    private static final BlockState LAMP = Blocks.LANTERN.defaultBlockState();
    /** Unseen, so races at night can be seen. */
    private static final BlockState FLOODLIGHT = Blocks.LIGHT.defaultBlockState();

    /** Which columns of the venue's area nothing is in (no line in any layout, no facility), as the build found them. */
    interface Free {
        boolean isFree(int i, int k);
    }

    private VenueScenery() {
    }

    /**
     * Places the poles, lights and lamps; returns the trees to grow.
     *
     * @param lines       the venue's lines, its loops first (the outer first), then its chutes
     * @param site        its facilities, or null if it has none
     * @param poleSpacing blocks between distance poles, counted back from each loop's finish
     * @param connect     gets the lamp posts, to be joined once all is built
     */
    static List<TrackScenery.Tree> decorate(ServerLevel level, BlockPos origin, List<CoursePlan.Line> lines, @Nullable VenueSite site,
            double poleSpacing, Free free, List<BlockPos> connect) {
        RandomSource random = RandomSource.create(origin.asLong() ^ 0x5643454EL);
        List<TrackGeometry> loops = lines.stream().filter(l -> l.loop() != null).map(CoursePlan.Line::loop).toList();
        for (TrackGeometry loop : loops)
            poles(level, origin, loop, poleSpacing, free, site);
        for (CoursePlan.Line line : lines)
            floodlights(level, origin, line, site);
        List<TrackScenery.Tree> trees = new ArrayList<>();
        if (site != null) {
            lamps(level, origin, site, free, connect);
            TrackGeometry.Point cherry = TrackPaddock.tree(site.facilities());
            trees.add(new TrackScenery.Tree(origin.offset(Mth.floor(cherry.x()), 1, Mth.floor(cherry.z())), TreeFeatures.CHERRY, random.nextLong()));
        }
        if (!loops.isEmpty()) {
            rows(origin, loops.getFirst(), random, free, site, trees);
            infield(origin, loops.getLast(), random, free, site, trees);
        }
        return trees;
    }

    /** Whether a column and those round it are clear of every line and the facilities (the apron too, unless allowed). */
    private static boolean clear(int i, int k, int radius, Free free, @Nullable VenueSite site, boolean apronOk) {
        for (int di = -radius; di <= radius; di++)
            for (int dk = -radius; dk <= radius; dk++) {
                if (di * di + dk * dk > radius * radius + radius)
                    continue;
                int a = i + di, b = k + dk;
                if (!free.isFree(a, b))
                    return false;
                if (site != null && (site.covers(a, b) || site.facilities().onStand(a + 0.5, b + 0.5) || !apronOk && site.apron(a, b)))
                    return false;
            }
        return true;
    }

    // ---- poles, lights, lamps

    /** The goal post and the distance poles of a loop, inside it, or outside where the inside is another line's. */
    private static void poles(ServerLevel level, BlockPos origin, TrackGeometry loop, double poleSpacing, Free free, @Nullable VenueSite site) {
        pole(level, origin, loop, 0, true, free, site);
        for (double p = loop.lap() - poleSpacing; p > poleSpacing / 2; p -= poleSpacing)
            pole(level, origin, loop, p, false, free, site);
    }

    private static void pole(ServerLevel level, BlockPos origin, TrackGeometry loop, double progress, boolean goal, Free free,
            @Nullable VenueSite site) {
        for (double offset : new double[] { loop.inner() - POLE_INSET, loop.outer() + POLE_OUTSIDE }) {
            TrackGeometry.Point at = loop.pointAt(progress, offset);
            int i = Mth.floor(at.x()), k = Mth.floor(at.z());
            if (!clear(i, k, 0, free, site, false))
                continue;
            int height = goal ? 5 : 3;
            int cut = site == null ? 0 : site.relief().cut(i, k);
            int layer = CourseRelief.layer(cut);
            if (cut != 0)
                TrackBlocks.place(level, origin.offset(i, layer, k), goal ? POLE_WHITE : POLE_RED);
            for (int h = 1; h <= height; h++)
                TrackBlocks.place(level, origin.offset(i, layer + h, k), poleColour(goal, h, height));
            return;
        }
    }

    /** The goal post has a red cap. Distance poles alternate red and white from the ground up. */
    private static BlockState poleColour(boolean goal, int h, int height) {
        boolean red = goal ? h == height : h % 2 == 1;
        return red ? POLE_RED : POLE_WHITE;
    }

    /** Three rows of unseen light over a line's running surface. */
    private static void floodlights(ServerLevel level, BlockPos origin, CoursePlan.Line line, @Nullable VenueSite site) {
        if (line.loop() != null) {
            TrackGeometry loop = line.loop();
            for (double p = 0; p < loop.lap(); p += FLOODLIGHT_SPACING)
                for (double offset : new double[] { loop.inner() + 3, loop.middle(), loop.outer() - 3 })
                    light(level, origin, loop.pointAt(p, offset), site);
        } else {
            OpenLine chute = line.chute();
            for (double along = 0; along < chute.length(); along += FLOODLIGHT_SPACING)
                for (double offset : new double[] { 2, chute.width() / 2 - TrackGeometry.MEASURE_FROM_INNER, chute.width() - 4 })
                    light(level, origin, chute.pointAt(along, offset), site);
        }
    }

    /** Raise the light over higher ground, keeping it at least as high as on a level course. */
    private static void light(ServerLevel level, BlockPos origin, TrackGeometry.Point at, @Nullable VenueSite site) {
        int i = Mth.floor(at.x());
        int k = Mth.floor(at.z());
        int layer = site == null ? 0 : CourseRelief.layer(site.relief().cut(i, k));
        TrackBlocks.place(level, origin.offset(i, FLOODLIGHT_HEIGHT + Math.max(0, layer), k), FLOODLIGHT);
    }

    /** A row of lamp posts on the apron, in front of the stand. */
    private static void lamps(ServerLevel level, BlockPos origin, VenueSite site, Free free, List<BlockPos> connect) {
        Facilities facilities = site.facilities();
        int k = Mth.floor(facilities.standFront() - LAMP_FROM_STAND);
        for (int along = LAMP_SPACING / 2; along < facilities.standLength(); along += LAMP_SPACING) {
            int i = facilities.standMinX() + along;
            if (!site.apron(i, k) || !clear(i, k, 0, free, site, true))
                continue;
            for (int h = 1; h <= 3; h++) {
                BlockPos pos = origin.offset(i, h, k);
                TrackBlocks.place(level, pos, LAMP_POST);
                connect.add(pos);
            }
            TrackBlocks.place(level, origin.offset(i, 4, k), LAMP);
        }
    }

    // ---- trees

    /** Start at the first open block over the grass, keeping the full trunk above the slope. */
    private static BlockPos treeBase(BlockPos origin, int i, int k, @Nullable VenueSite site) {
        int cut = site == null ? 0 : site.relief().cut(i, k);
        return origin.offset(i, CourseRelief.layer(cut) + 1, k);
    }

    /** Two rows outside the outer loop, the second between the first's, with gaps through both now and then. */
    private static void rows(BlockPos origin, TrackGeometry outer, RandomSource random, Free free, @Nullable VenueSite site,
            List<TrackScenery.Tree> trees) {
        for (double row : new double[] { ROW_1, ROW_2 }) {
            double start = row == ROW_1 ? 0 : TREE_SPACING / 2;
            for (double p = start; p < outer.lap(); p += TREE_SPACING) {
                double along = p + (random.nextDouble() * 2 - 1) * 2;
                double offset = outer.outer() + row + random.nextDouble() * 2;
                ResourceKey<ConfiguredFeature<?, ?>> kind = TrackScenery.outsideKind(random);
                long seed = random.nextLong();
                if (Math.floorMod((long) along, (long) GAP_EVERY) < GAP)
                    continue;
                TrackGeometry.Point at = outer.pointAt(outer.wrap(along), offset);
                int i = Mth.floor(at.x()), k = Mth.floor(at.z());
                if (clear(i, k, TREE_CLEAR, free, site, false))
                    trees.add(new TrackScenery.Tree(treeBase(origin, i, k, site), roomFor(kind, i, k, seed, free, site), seed));
            }
        }
    }

    /** Trees scattered over the infield of the inner loop, clear of everything and each other, and not between the screen and the stand. */
    private static void infield(BlockPos origin, TrackGeometry inner, RandomSource random, Free free, @Nullable VenueSite site,
            List<TrackScenery.Tree> trees) {
        TrackGeometry.Bounds box = inner.bounds(0);
        double inside = inner.inner() - TREE_RING;
        List<double[]> placed = new ArrayList<>();
        for (int attempt = 0; attempt < 800 && placed.size() < INFIELD_TREES; attempt++) {
            double x = box.minX() + random.nextDouble() * (box.maxX() - box.minX());
            double z = box.minZ() + random.nextDouble() * (box.maxZ() - box.minZ());
            float roll = random.nextFloat();
            long seed = random.nextLong();
            if (inner.locate(x, z).offset() > inside)
                continue;
            boolean crowded = false;
            for (double[] other : placed)
                if (Math.hypot(other[0] - x, other[1] - z) < INFIELD_TREE_GAP)
                    crowded = true;
            int i = Mth.floor(x), k = Mth.floor(z);
            if (crowded || !clear(i, k, TREE_CLEAR, free, site, false) || beforeScreen(site, x, z))
                continue;
            placed.add(new double[] { x, z });
            ResourceKey<ConfiguredFeature<?, ?>> kind = roll < 0.5F ? TreeFeatures.OAK : roll < 0.8F ? TreeFeatures.BIRCH : TreeFeatures.CHERRY;
            trees.add(new TrackScenery.Tree(treeBase(origin, i, k, site), roomFor(kind, i, k, seed, free, site), seed));
        }
    }

    /** The tree to grow here: a cherry where its wide crown stays clear of everything, else an oak or a birch (by its seed). */
    private static ResourceKey<ConfiguredFeature<?, ?>> roomFor(ResourceKey<ConfiguredFeature<?, ?>> kind, int i, int k, long seed, Free free,
            @Nullable VenueSite site) {
        if (kind != TreeFeatures.CHERRY || clear(i, k, CHERRY_CLEAR, free, site, false))
            return kind;
        return (seed & 1) == 0 ? TreeFeatures.OAK : TreeFeatures.BIRCH;
    }

    /** Whether a place is between the big screen and the stand (within the screen's width and a little), where a tree would hide it. */
    private static boolean beforeScreen(@Nullable VenueSite site, double x, double z) {
        Facilities.Screen screen = site == null ? null : site.facilities().screen();
        return screen != null && z > screen.faceZ() && x >= screen.screenX() - SCREEN_VIEW_MARGIN
                && x < screen.boardX() + Facilities.Screen.BOARD_WIDTH + SCREEN_VIEW_MARGIN;
    }
}
