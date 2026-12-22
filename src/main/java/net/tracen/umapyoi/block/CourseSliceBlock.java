package net.tracen.umapyoi.block;

import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.tracen.umapyoi.race.track.CourseRelief;

/**
 * One tile of racecourse ground. Its flat top supports players and rails. The drawn surface meets the neighbouring
 * tiles at the corners, even where the ground crosses from one block layer to the next.
 */
public final class CourseSliceBlock extends Block {
    /** The surface shown by a tile, with the same colour, sound and pick item as the whole block. */
    public enum Finish implements StringRepresentable {
        TURF(Blocks.GRASS_BLOCK),
        MOSS(Blocks.MOSS_BLOCK),
        DIRT(Blocks.COARSE_DIRT),
        ROOT(Blocks.ROOTED_DIRT),
        BROWN(Blocks.BROWN_TERRACOTTA),
        BLACK(Blocks.BLACK_TERRACOTTA),
        WHITE(Blocks.WHITE_CONCRETE),
        APRON(Blocks.SMOOTH_STONE);

        private final Block block;

        Finish(Block block) {
            this.block = block;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** How far the top lies below the top of its own block, in steps of 1/32 block. */
    public static final IntegerProperty CUT = IntegerProperty.create("cut", 0, 31);
    public static final EnumProperty<Finish> FINISH = EnumProperty.create("finish", Finish.class);
    private static final VoxelShape[] SHAPES = new VoxelShape[32];
    private static final int MISSING = Integer.MAX_VALUE;
    /** The five rows of five tiles needed for all four corners, reused by each thread. */
    private static final ThreadLocal<int[]> DEPTHS = ThreadLocal.withInitial(() -> new int[25]);

    static {
        for (int cut = 0; cut < SHAPES.length; cut++)
            SHAPES[cut] = Block.box(0, 0, 0, 16, 16 - cut * 0.5, 16);
    }

    public CourseSliceBlock() {
        super(Properties.of().strength(0.6F).sound(SoundType.GRASS).noLootTable()
                .mapColor(state -> state.getValue(FINISH).block.defaultMapColor()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CUT, FINISH);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(CUT)];
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        return state.getValue(FINISH).block.defaultBlockState().getSoundType(level, pos, entity);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(state.getValue(FINISH).block);
    }

    /** Adjacent tiles share their top edge, so the side between them is hidden. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState next, Direction side) {
        return side.getAxis().isHorizontal() && next.is(this) || super.skipRendering(state, next, side);
    }

    /** The tile covers the top of the soil below it even at its thinnest. */
    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    /** The tile for a cut from normal ground. A whole block above or below it still needs a tile to join its neighbours. */
    public static BlockState lower(BlockState surface, int cut) {
        if (cut == 0)
            return surface;
        for (Finish finish : Finish.values())
            if (surface.is(finish.block))
                return BlockRegistry.COURSE_SLICE.get().defaultBlockState()
                        .setValue(FINISH, finish).setValue(CUT, Math.floorMod(cut, 32));
        return surface;
    }

    public static boolean isTile(BlockGetter level, BlockPos floor) {
        return level.getBlockState(floor).getBlock() instanceof CourseSliceBlock;
    }

    /** The cut within this block alone, zero for a whole block. */
    public static int cut(BlockGetter level, BlockPos floor) {
        return level.getBlockState(floor).getOptionalValue(CUT).orElse(0);
    }

    /** The ground in a world column, including thin tiles missed by the heightmap and ground under a rail. */
    public static BlockPos surface(Level level, int x, int z) {
        // A teleport or starting gate can need the destination chunk before a player is there.
        int y = level instanceof ServerLevel server
                ? server.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15)
                : level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        BlockPos top = new BlockPos(x, y, z);
        if (isTile(level, top.above()))
            return top.above();
        return level.getBlockState(top).getBlock() instanceof RaceRailBlock ? top.below() : top;
    }

    /** A neighbour's cut in steps of 1/32 block from the centre tile's layer, or {@link #MISSING} if there is no tile. */
    private static int localDepth(BlockGetter level, BlockPos.MutableBlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CourseSliceBlock)
            return state.getValue(CUT);
        state = level.getBlockState(pos.move(Direction.UP));
        if (state.getBlock() instanceof CourseSliceBlock)
            return state.getValue(CUT) - 32;
        state = level.getBlockState(pos.move(Direction.DOWN, 2));
        return state.getBlock() instanceof CourseSliceBlock ? state.getValue(CUT) + 32 : MISSING;
    }

    /**
     * How far a shared corner lies below the block top. The same four rows of four columns surround it from either
     * side. The inner two rows and columns each count three times as much as the outer ones.
     */
    private static float corner(int[] depths, int start) {
        int sum = 0;
        int totalWeight = 0;
        int lowestLayer = Integer.MAX_VALUE;
        int highestLayer = Integer.MIN_VALUE;
        boolean atEdge = false;
        for (int row = 0; row < 4; row++) {
            int rowWeight = row == 0 || row == 3 ? 1 : 3;
            for (int column = 0; column < 4; column++) {
                int weight = rowWeight * (column == 0 || column == 3 ? 1 : 3);
                boolean touchesCorner = weight == 9;
                int depth = depths[start + row * 5 + column];
                if (depth == MISSING) {
                    if (touchesCorner)
                        atEdge = true;
                    continue;
                }
                if (touchesCorner) {
                    int layer = CourseRelief.layer(depth);
                    lowestLayer = Math.min(lowestLayer, layer);
                    highestLayer = Math.max(highestLayer, layer);
                }
                sum += depth * weight;
                totalWeight += weight;
            }
        }
        if (totalWeight == 0)
            return 0;
        // Where the four touching tiles cross a block boundary, they must meet exactly on it.
        if (lowestLayer < highestLayer)
            return Mth.clamp(-lowestLayer, 0, 1);
        float drop = sum / (32F * totalWeight);
        if (atEdge && Math.abs(drop - Math.round(drop)) <= 0.125F)
            drop = Math.round(drop);
        return Mth.clamp(drop, 0F, 1F);
    }

    /** Drops from the block top in blocks, starting at the north-west corner and going across each row. */
    public record Corners(float nw, float ne, float sw, float se) {
        /** The drop at a point within the tile, measured from its north-west corner along each axis. */
        public float at(float x, float z) {
            return Mth.lerp(z, Mth.lerp(x, nw, ne), Mth.lerp(x, sw, se));
        }
    }

    /** The four corners of the drawn tile, sampled from the blocks available to the chunk renderer. */
    public static Corners corners(BlockGetter level, BlockPos floor, int cut) {
        int[] depths = DEPTHS.get();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int row = 0; row < 5; row++)
            for (int column = 0; column < 5; column++)
                depths[5 * row + column] = row == 2 && column == 2 ? cut
                        : localDepth(level, pos.setWithOffset(floor, column - 2, 0, row - 2));
        return new Corners(corner(depths, 0), corner(depths, 1), corner(depths, 5), corner(depths, 6));
    }

    /** World height of the drawn surface at a point over this block. */
    public static double visibleY(BlockGetter level, BlockPos floor, double x, double z) {
        if (!isTile(level, floor))
            return floor.getY() + 1;
        Corners corners = corners(level, floor, cut(level, floor));
        return floor.getY() + 1 - corners.at((float) Mth.frac(x), (float) Mth.frac(z));
    }

    /** Where to draw a runner at course coordinates, using normal ground until the client has the tile. */
    public static double shownTop(Level level, BlockPos origin, double localX, double localZ) {
        int x = origin.getX() + Mth.floor(localX);
        int z = origin.getZ() + Mth.floor(localZ);
        if (level.isClientSide() && !level.hasChunkAt(new BlockPos(x, origin.getY(), z)))
            return origin.getY() + 1;
        BlockPos floor = surface(level, x, z);
        return isTile(level, floor) ? visibleY(level, floor, localX, localZ) : origin.getY() + 1;
    }

    /** Players stand on the highest tile their 0.6-block footprint overlaps, excluding edges it only touches. */
    public static double feet(Level level, BlockPos origin, double localX, double localZ) {
        double halfWidth = 0.2999999;
        int leastCut = Integer.MAX_VALUE;
        for (int i = Mth.floor(localX - halfWidth); i <= Mth.floor(localX + halfWidth); i++)
            for (int k = Mth.floor(localZ - halfWidth); k <= Mth.floor(localZ + halfWidth); k++) {
                BlockPos floor = surface(level, origin.getX() + i, origin.getZ() + k);
                int depth = isTile(level, floor) ? (origin.getY() - floor.getY()) * 32 + cut(level, floor) : 0;
                leastCut = Math.min(leastCut, depth);
            }
        return origin.getY() + 1 - leastCut / 32.0;
    }
}
