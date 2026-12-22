package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.tracen.umapyoi.block.CourseSliceBlock;

/**
 * The things placed one by one after the ground is laid: the goal post and distance poles, lamp
 * posts on the apron, lily pads, and the trees: two rows round the outside with gaps to see through,
 * the woods on the hills ({@link TrackHills}), some in the infield and a cherry tree in the paddock. Trees are only chosen here and
 * grown later, a few at a time. Random choices are seeded from the position, so the same spot always
 * gets the same course.
 */
final class TrackScenery {
    /** Poles stand this far inside the surface's inner edge. */
    private static final double POLE_INSET = 2.5;
    private static final int LAMP_SPACING = 12;
    /** Rows in front of the stand's front wall. */
    private static final double LAMP_FROM_STAND = 2;
    /** The two rows outside: how far beyond the surface's outer edge (plus up to 2), and how far apart along them. */
    private static final double ROW_1 = 7, ROW_2 = 12, TREE_SPACING = 7;
    /** A gap through both rows every so often, this long. */
    private static final double GAP_EVERY = 110, GAP = 16;
    /** Infield trees at least this far inside the surface's inner edge. */
    private static final double TREE_RING = 7;
    /** Trees on the hills: one chance in each square this wide, better the higher the hill. */
    private static final int WOOD_GRID = 6;
    private static final double WOOD_CHANCE = 0.6;
    private static final int INFIELD_TREES = 26;
    private static final double INFIELD_TREE_GAP = 7;

    private static final BlockState POLE_WHITE = Blocks.WHITE_CONCRETE.defaultBlockState();
    private static final BlockState POLE_RED = Blocks.RED_CONCRETE.defaultBlockState();
    private static final BlockState LAMP_POST = Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState();
    private static final BlockState LAMP = Blocks.LANTERN.defaultBlockState();
    private static final BlockState LILY_PAD = Blocks.LILY_PAD.defaultBlockState();
    /** Unseen, so races at night can be seen. */
    private static final BlockState FLOODLIGHT = Blocks.LIGHT.defaultBlockState();
    private static final double FLOODLIGHT_SPACING = 8;
    private static final int FLOODLIGHT_HEIGHT = 5;

    private TrackScenery() {
    }

    /** A tree to grow at a place on the ground, and the seed it grows from. */
    record Tree(BlockPos pos, ResourceKey<ConfiguredFeature<?, ?>> kind, long seed) {
    }

    /** Places the poles, lamps, lights and lily pads; returns the trees to grow. */
    static List<Tree> decorate(ServerLevel level, CourseLayout layout, TrackHills hills, double poleSpacing, List<BlockPos> connect) {
        RandomSource random = RandomSource.create(layout.origin().asLong());
        poles(level, layout, poleSpacing);
        lamps(level, layout, connect);
        floodlights(level, layout);
        lilyPads(level, layout, random);
        List<Tree> trees = new ArrayList<>();
        rows(layout, random, trees);
        infieldTrees(layout, random, trees);
        TrackGeometry.Point tree = TrackPaddock.tree(layout.facilities());
        trees.add(new Tree(layout.world(Mth.floor(tree.x()), 1, Mth.floor(tree.z())), TreeFeatures.CHERRY, random.nextLong()));
        woods(layout, hills, random, trees);
        return trees;
    }

    /** The goal post and the distance poles, counted back from the finish. */
    static void poles(ServerLevel level, CourseLayout layout, double poleSpacing) {
        OvalTrack track = layout.track();
        double offset = layout.track().inner() - POLE_INSET;
        pole(level, layout, track.pointAt(0, offset), true);
        for (double p = track.lap() - poleSpacing; p > poleSpacing / 2; p -= poleSpacing)
            pole(level, layout, track.pointAt(p, offset), false);
    }

    /** Takes away the poles a course of this shape would have (only blocks that are ours: concrete). */
    static void clearPoles(ServerLevel level, CourseLayout layout, double poleSpacing) {
        OvalTrack track = layout.track();
        double offset = track.inner() - POLE_INSET;
        clearPole(level, layout, track.pointAt(0, offset));
        for (double p = track.lap() - poleSpacing; p > poleSpacing / 2; p -= poleSpacing)
            clearPole(level, layout, track.pointAt(p, offset));
    }

    private static void clearPole(ServerLevel level, CourseLayout layout, TrackGeometry.Point point) {
        int i = Mth.floor(point.x());
        int k = Mth.floor(point.z());
        for (int h = 1; h <= 5; h++) {
            BlockPos pos = layout.world(i, h, k);
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.WHITE_CONCRETE) || state.is(Blocks.RED_CONCRETE))
                TrackBlocks.place(level, pos, Blocks.AIR.defaultBlockState());
        }
    }

    private static void pole(ServerLevel level, CourseLayout layout, TrackGeometry.Point point, boolean goal) {
        int i = Mth.floor(point.x());
        int k = Mth.floor(point.z());
        int height = goal ? 5 : 3;
        for (int h = 1; h <= height; h++) {
            BlockState state;
            if (goal)
                state = h == height ? POLE_RED : POLE_WHITE;
            else
                state = h % 2 == 1 ? POLE_RED : POLE_WHITE;
            TrackBlocks.place(level, layout.world(i, h, k), state);
        }
    }

    /** A row of lamp posts along the apron, in front of the stand. */
    private static void lamps(ServerLevel level, CourseLayout layout, List<BlockPos> connect) {
        int k = Mth.floor(layout.track().radius() + layout.standStart() - LAMP_FROM_STAND);
        for (int along = LAMP_SPACING / 2; along < layout.standLength(); along += LAMP_SPACING) {
            int i = layout.standMinX() + along;
            for (int h = 1; h <= 3; h++) {
                BlockPos pos = layout.world(i, h, k);
                TrackBlocks.place(level, pos, LAMP_POST);
                connect.add(pos);
            }
            TrackBlocks.place(level, layout.world(i, 4, k), LAMP);
        }
    }

    /** Three rows of light over the running surface. */
    private static void floodlights(ServerLevel level, CourseLayout layout) {
        OvalTrack track = layout.track();
        for (double p = 0; p < track.lap(); p += FLOODLIGHT_SPACING)
            for (double offset : new double[] { track.inner() + 3, track.middle(), track.outer() - 3 }) {
                TrackGeometry.Point at = track.pointAt(p, offset);
                TrackBlocks.place(level, layout.world(Mth.floor(at.x()), FLOODLIGHT_HEIGHT, Mth.floor(at.z())), FLOODLIGHT);
            }
    }

    private static void lilyPads(ServerLevel level, CourseLayout layout, RandomSource random) {
        double a = layout.track().straight() / 2;
        double b = layout.track().radius();
        for (int n = 0; n < 40; n++) {
            double x = (random.nextDouble() * 2 - 1) * a;
            double z = (random.nextDouble() * 2 - 1) * b;
            if (layout.pondNorm(x, z) < 0.8)
                TrackBlocks.place(level, layout.world(Mth.floor(x), 1, Mth.floor(z)), LILY_PAD);
        }
    }

    /**
     * Two rows of trees outside the course, the second between the first's, except on the stand's side
     * of the home straight, with gaps through both now and then.
     */
    private static void rows(CourseLayout layout, RandomSource random, List<Tree> trees) {
        OvalTrack track = layout.track();
        for (double row : new double[] { ROW_1, ROW_2 }) {
            double start = row == ROW_1 ? 0 : TREE_SPACING / 2;
            for (double p = start; p < track.lap(); p += TREE_SPACING) {
                double along = p + (random.nextDouble() * 2 - 1) * 2;
                double offset = track.outer() + row + random.nextDouble() * 2;
                if (Math.floorMod((long) along, (long) GAP_EVERY) < GAP)
                    continue;
                TrackGeometry.Point point = track.pointAt(along, offset);
                if (point.z() > 0 && Math.abs(point.x()) <= track.straight() / 2 + 4 || TrackDeck.nearDeck(track, point.x(), point.z()))
                    continue;
                trees.add(new Tree(layout.world(Mth.floor(point.x()), 1, Mth.floor(point.z())), outsideKind(random), random.nextLong()));
            }
        }
    }

    /** Woods on the hills, thicker where they're higher. */
    private static void woods(CourseLayout layout, TrackHills hills, RandomSource random, List<Tree> trees) {
        OvalTrack track = layout.track();
        int halfX = Mth.ceil(track.halfLengthX(TrackHills.TO)), halfZ = Mth.ceil(track.halfLengthZ(TrackHills.TO));
        for (int gi = -halfX; gi < halfX; gi += WOOD_GRID)
            for (int gk = -halfZ; gk < halfZ; gk += WOOD_GRID) {
                int i = gi + random.nextInt(WOOD_GRID), k = gk + random.nextInt(WOOD_GRID);
                int h = hills.height(i, k);
                if (h < 2 || random.nextDouble() > WOOD_CHANCE * Math.min(1, h / 5.0))
                    continue;
                trees.add(new Tree(layout.world(i, h + 1, k), outsideKind(random), random.nextLong()));
            }
    }

    /** Outside the course the woods are mostly cedar-like spruce and oak, with some birch and cherry. */
    static ResourceKey<ConfiguredFeature<?, ?>> outsideKind(RandomSource random) {
        float roll = random.nextFloat();
        return roll < 0.35F ? TreeFeatures.SPRUCE : roll < 0.65F ? TreeFeatures.OAK : roll < 0.8F ? TreeFeatures.BIRCH : TreeFeatures.CHERRY;
    }

    /** Trees scattered over the infield, clear of the pond, the poles and each other. */
    private static void infieldTrees(CourseLayout layout, RandomSource random, List<Tree> trees) {
        OvalTrack track = layout.track();
        double halfX = track.straight() / 2 + track.radius();
        double halfZ = track.radius();
        double inside = track.inner() - TREE_RING;
        List<double[]> placed = new ArrayList<>();
        for (int attempt = 0; attempt < 600 && placed.size() < INFIELD_TREES; attempt++) {
            double x = (random.nextDouble() * 2 - 1) * halfX;
            double z = (random.nextDouble() * 2 - 1) * halfZ;
            if (track.locate(x, z).offset() > inside || layout.pondNorm(x, z) < 1.5)
                continue;
            boolean crowded = false;
            for (double[] other : placed)
                if (Math.hypot(other[0] - x, other[1] - z) < INFIELD_TREE_GAP)
                    crowded = true;
            if (crowded)
                continue;
            placed.add(new double[] { x, z });
            float roll = random.nextFloat();
            ResourceKey<ConfiguredFeature<?, ?>> kind = roll < 0.5F ? TreeFeatures.OAK : roll < 0.8F ? TreeFeatures.BIRCH : TreeFeatures.CHERRY;
            trees.add(new Tree(layout.world(Mth.floor(x), 1, Mth.floor(z)), kind, random.nextLong()));
        }
    }

    /**
     * Grows trees from the {@code from}th on, a few each tick (as many as there is time for).
     *
     * @return how many of them are grown now
     */
    static int growSome(ServerLevel level, List<Tree> trees, int from, long until) {
        int grown = from;
        for (int n = 0; n < TrackBlocks.TREES_PER_TICK && grown < trees.size() && System.nanoTime() < until; n++)
            grow(level, trees.get(grown++));
        return grown;
    }

    /** Grows a tree the way a sapling would. */
    static void grow(ServerLevel level, Tree tree) {
        level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(tree.kind()).ifPresent(feature -> {
            BlockPos soil = tree.pos().below();
            boolean partial = CourseSliceBlock.cut(level, soil) != 0;
            if (!feature.value().place(level, level.getChunkSource().getGenerator(), RandomSource.create(tree.seed()), tree.pos()))
                return;
            // Vanilla puts a full dirt block under the trunk. Extend the trunk through that step on sloping ground.
            if (partial) {
                BlockState trunk = level.getBlockState(tree.pos());
                if (trunk.is(BlockTags.LOGS))
                    TrackBlocks.place(level, soil, trunk);
            }
        });
    }
}
