package net.tracen.umapyoi.race.track;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.block.RaceRailBlock;
import net.tracen.umapyoi.utils.Surface;

/**
 * What the racecourse builders ({@link StadiumBuild}, {@link StadiumDress}, {@link VenueBuild}, {@link VenueLay},
 * {@link TrackSkirt}) share: the blocks they build with and how high they clear, the columns both kinds of course have
 * (the stand's, the paddock's), a surface's stripes, the flowers by a finish, and boxes of columns (min X, max X, min Z,
 * max Z, the maxima exclusive, round a course's origin).
 */
final class TrackBlocks {
    /**
     * Ground kept round a course's lines (beyond the stadium's outer rail): room for the rows of trees. A venue's own
     * area, and what its layouts go over, reach this far beyond its lines.
     */
    static final int MARGIN = 16;
    /** Blocks cleared above the ground near a stand: enough to clear one left by an earlier, differently sized course. */
    static final int CLEAR_STAND = Grandstand.HEIGHT + 2;
    /** The most blocks cleared above the ground: over the race world's hills, woods and whatever an earlier course left. */
    static final int CLEAR_TOP = 40;
    /** Trees grown each tick at most. */
    static final int TREES_PER_TICK = 12;
    /** Work stops for the tick after this long, so that the server keeps up. */
    static final long TICK_NANOS = 20_000_000L;
    /** Flowers replace the hedge this far either side of the finish line. */
    static final double FLOWER_SPAN = 15;

    static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** The two stripes of each surface. */
    private static final BlockState[] TURF = { Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.MOSS_BLOCK.defaultBlockState() };
    private static final BlockState[] DIRT = { Blocks.COARSE_DIRT.defaultBlockState(), Blocks.ROOTED_DIRT.defaultBlockState() };
    private static final BlockState[] SYNTHETIC = { Blocks.BROWN_TERRACOTTA.defaultBlockState(), Blocks.BLACK_TERRACOTTA.defaultBlockState() };
    static final BlockState GROUND = Blocks.GRASS_BLOCK.defaultBlockState();
    static final BlockState SUBSOIL = Blocks.DIRT.defaultBlockState();
    /** The racecourse rail (its posts are spaced once a run is joined up, {@link #joinUp}). */
    static final BlockState RAIL = BlockRegistry.RACE_RAIL.get().defaultBlockState();
    static final BlockState HEDGE = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    static final BlockState FINISH = Blocks.WHITE_CONCRETE.defaultBlockState();
    static final BlockState APRON = Blocks.SMOOTH_STONE.defaultBlockState();
    /** The paddock: the walking ring, the apron round it and its steps, the way to it. */
    private static final BlockState PADDOCK_PATH = Blocks.DIRT_PATH.defaultBlockState();
    private static final BlockState PADDOCK_FLOOR = Blocks.SMOOTH_STONE.defaultBlockState();
    private static final BlockState PADDOCK_STEP = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState WAY = Blocks.POLISHED_ANDESITE.defaultBlockState();
    /** Unseen, so the paddock can be seen at night. */
    private static final BlockState PADDOCK_LIGHT = Blocks.LIGHT.defaultBlockState();
    private static final BlockState BENCH = Blocks.SPRUCE_STAIRS.defaultBlockState();
    private static final BlockState[] FLOWERS = {
            Blocks.POPPY.defaultBlockState(), Blocks.DANDELION.defaultBlockState(),
            Blocks.PINK_TULIP.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState(),
            Blocks.OXEYE_DAISY.defaultBlockState(), Blocks.RED_TULIP.defaultBlockState(),
            Blocks.ALLIUM.defaultBlockState(), Blocks.ORANGE_TULIP.defaultBlockState() };

    private TrackBlocks() {
    }

    /** Fill cuts left by an earlier venue and clear any ground that reaches above the usual clearing height. */
    static void restoreColumn(ServerLevel level, BlockPos origin, int i, int k) {
        BlockPos ground = origin.offset(i, 0, k);
        int x = ground.getX();
        int z = ground.getZ();
        // A canopy can hide a cut from the heightmap. Look down from normal ground, including buried tree bases.
        BlockPos floor = ground.below();
        while (floor.getY() >= level.getMinBuildHeight()) {
            BlockState state = level.getBlockState(floor);
            if (!state.isAir() && !(state.getBlock() instanceof RaceRailBlock) && !(state.getBlock() instanceof CourseSliceBlock)
                    && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES))
                break;
            floor = floor.below();
        }
        if (floor.getY() >= level.getMinBuildHeight())
            for (int y = floor.getY() + 1; y < ground.getY(); y++)
                place(level, new BlockPos(x, y, z), SUBSOIL);
        if (!level.getBlockState(ground.above(CLEAR_TOP)).isAir()) {
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            for (int y = ground.getY() + CLEAR_TOP + 1; y <= top; y++)
                place(level, new BlockPos(x, y, z), AIR);
        }
    }

    /** Rejoin rails beside those put up or taken down, then space the posts along the affected runs. */
    static void rejoinRails(ServerLevel level, Set<BlockPos> changed, @Nullable VenueSite site) {
        boolean sloping = site != null && site.relief() != CourseRelief.FLAT;
        Set<BlockPos> around = new HashSet<>();
        for (BlockPos pos : changed) {
            around.add(pos);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(side);
                around.add(next);
                if (sloping) {
                    around.add(next.above());
                    around.add(next.below());
                }
            }
        }
        for (BlockPos pos : around) {
            BlockState state = level.getBlockState(pos);
            if (state.is(RAIL.getBlock()))
                level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), TrackBuilder.FLAGS);
        }
        RaceRailBlock.spacePosts(level, around, TrackBuilder.FLAGS);
    }

    /** Places a block unless it's already there. */
    static void place(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos) != state)
            level.setBlock(pos, state, TrackBuilder.FLAGS);
    }

    /** Joins fences, panes and walls to their neighbours, once those are all there, and spaces the rails' posts. */
    static void joinUp(ServerLevel level, List<BlockPos> connect) {
        for (BlockPos pos : connect)
            level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), TrackBuilder.FLAGS);
        RaceRailBlock.spacePosts(level, connect, TrackBuilder.FLAGS);
    }

    /** A number from 0 to {@code range} - 1 for a column, the same every time (where a bush goes, and the like). */
    static int roll(int x, int z, int range) {
        return Math.floorMod(x * 73_856_093 ^ z * 19_349_663, range);
    }

    /** A column of the stand: {@code row} blocks back from its front wall. */
    static void standColumn(ServerLevel level, BlockPos origin, Facilities facilities, int i, int k, int row, List<BlockPos> connect) {
        int along = i - facilities.standMinX();
        place(level, origin.offset(i, -1, k), SUBSOIL);
        place(level, origin.offset(i, 0, k), APRON);
        for (int h = 1; h <= CLEAR_STAND; h++) {
            BlockState state = h <= Grandstand.HEIGHT ? Grandstand.blockAt(row, h, along, facilities.standLength()) : AIR;
            BlockPos pos = origin.offset(i, h, k);
            place(level, pos, state);
            if (Grandstand.connects(state))
                connect.add(pos);
        }
    }

    /** A column of the paddock. */
    static void paddockColumn(ServerLevel level, BlockPos origin, Facilities facilities, int i, int k, TrackPaddock.Part part,
            List<BlockPos> connect) {
        double x = i + 0.5, z = k + 0.5;
        TrackPaddock.Spot seat = part == TrackPaddock.Part.LAWN ? TrackPaddock.bench(facilities, x, z) : null;
        // A seat faced north has its back, the stairs' high side, to the south.
        Direction bench = seat == null ? null : seat.yaw() == 180 ? Direction.SOUTH : Direction.NORTH;
        int top = switch (part) {
            case STEP_1 -> 1;
            case STEP_2 -> 2;
            case STEP_3 -> 3;
            default -> 0;
        };
        BlockState surface = switch (part) {
            case LAWN -> GROUND;
            case PATH -> PADDOCK_PATH;
            case WAY -> WAY;
            case STEP_1, STEP_2, STEP_3 -> PADDOCK_STEP;
            default -> PADDOCK_FLOOR;
        };
        place(level, origin.offset(i, -1, k), SUBSOIL);
        for (int h = 0; h <= CLEAR_STAND; h++) {
            BlockState state;
            if (h <= top)
                state = surface;
            else if (h == 1 && part == TrackPaddock.Part.RAIL)
                state = RAIL;
            else if (h == 1 && bench != null)
                state = BENCH.setValue(StairBlock.FACING, bench);
            else if (h == 1 && part == TrackPaddock.Part.LAWN && Math.floorMod(i * 31 + k * 17, 23) == 0 && TrackPaddock.clear(facilities, x, z))
                state = flower(i, k);
            else if (h == 4 && part == TrackPaddock.Part.PATH && Math.floorMod(i, 6) == 0 && Math.floorMod(k, 6) == 0)
                state = PADDOCK_LIGHT;
            else
                state = AIR;
            place(level, origin.offset(i, h, k), state);
        }
        if (part == TrackPaddock.Part.RAIL)
            connect.add(origin.offset(i, 1, k));
    }

    /** The flower a column gets (wherever flowers are planted), the same every time. */
    static BlockState flower(int i, int k) {
        return FLOWERS[Math.floorMod(i * 7 + k * 3, FLOWERS.length)];
    }

    /** A loop's hedge at this progress round it: flowers within {@link #FLOWER_SPAN} of its finish, else the hedge. */
    static BlockState hedgeOrFlowers(double progress, double lap, int i, int k) {
        return progress < FLOWER_SPAN || progress > lap - FLOWER_SPAN ? flower(i, k) : HEDGE;
    }

    /** The two stripes of a surface. */
    static BlockState[] stripes(Surface surface) {
        return switch (surface) {
            case DIRT -> DIRT;
            case SYNTHETIC -> SYNTHETIC;
            default -> TURF;
        };
    }

    /**
     * The area lines cover, loops up to {@code beyond} blocks outside them, chutes with their rails and a little more:
     * min X, max X (exclusive), min Z, max Z (exclusive).
     */
    static int[] bounds(List<CoursePlan.Line> lines, double beyond) {
        int[] box = { Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE };
        for (CoursePlan.Line line : lines) {
            TrackGeometry.Bounds b = line.loop() != null ? line.loop().bounds(beyond) : line.chute().bounds();
            grow(box, Mth.floor(b.minX()), Mth.ceil(b.maxX()), Mth.floor(b.minZ()), Mth.ceil(b.maxZ()));
        }
        return box;
    }

    /**
     * The area a course covers, in blocks around its origin: min X, max X (exclusive), min Z, max Z
     * (exclusive); up to {@code beyond} blocks outside the surface.
     */
    static int[] bounds(OvalTrack track, double beyond) {
        CourseLayout layout = new CourseLayout(track, BlockPos.ZERO);
        return new int[] {
                Mth.floor(-track.halfLengthX(beyond)),
                Mth.ceil(track.halfLengthX(beyond)),
                Mth.floor(-track.halfLengthZ(beyond)),
                Math.max(Math.max(Mth.ceil(track.halfLengthZ(beyond)),
                        Mth.ceil(track.radius() + layout.standStart() + Grandstand.DEPTH + 3)),
                        Mth.ceil(TrackPaddock.farEdge(layout.facilities()) + 2)) };
    }

    static void grow(int[] box, int minX, int maxX, int minZ, int maxZ) {
        box[0] = Math.min(box[0], minX);
        box[1] = Math.max(box[1], maxX);
        box[2] = Math.min(box[2], minZ);
        box[3] = Math.max(box[3], maxZ);
    }

    /** Grows a box to take in another too. */
    static void grow(int[] box, int[] other) {
        grow(box, other[0], other[1], other[2], other[3]);
    }

    /** A box made larger by this much on every side. */
    static int[] grown(int[] box, int by) {
        return new int[] { box[0] - by, box[1] + by, box[2] - by, box[3] + by };
    }

    /** How far a column is outside a box of columns (min X, max X, min Z, max Z, the maxima exclusive); 0 inside. */
    static double beyond(int[] box, int i, int k) {
        double x = i + 0.5, z = k + 0.5;
        double dx = Math.max(0, Math.max(box[0] - x, x - box[1])), dz = Math.max(0, Math.max(box[2] - z, z - box[3]));
        return Math.hypot(dx, dz);
    }
}
