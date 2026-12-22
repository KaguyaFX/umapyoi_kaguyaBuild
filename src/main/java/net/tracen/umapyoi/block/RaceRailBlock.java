package net.tracen.umapyoi.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A racecourse's rail: a white rail on green posts. It is a fence (the same height to walk into, joined to its
 * neighbours) but joins only other rails. Straight runs stand on a post every {@link #POST_EVERY} blocks along the
 * rail; corners turn without one unless a post falls there; ends and junctions always have one.
 */
public class RaceRailBlock extends FenceBlock {
    public static final MapCodec<RaceRailBlock> CODEC = simpleCodec(RaceRailBlock::new);
    /** Whether this block of a straight run or corner stands on a post. */
    public static final BooleanProperty POST = BooleanProperty.create("post");
    /** Blocks along the rail from one post to the next. */
    public static final int POST_EVERY = 4;

    public RaceRailBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POST, true));
    }

    /** The fence's own codec type, which a subclass cannot narrow; it makes rails. */
    @Override
    @SuppressWarnings("unchecked")
    public MapCodec<FenceBlock> codec() {
        return (MapCodec<FenceBlock>) (MapCodec<?>) CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POST);
    }

    @Override
    public boolean connectsTo(BlockState state, boolean isSideSolid, Direction direction) {
        return state.is(this);
    }

    /** Both the outline and the collision box rest on the flat top of the tile below the rail. */
    private static VoxelShape atFloor(VoxelShape shape, BlockGetter level, BlockPos pos) {
        int cut = CourseSliceBlock.cut(level, pos.below());
        return cut == 0 ? shape : shape.move(0, -cut / 32.0, 0);
    }

    /** Across a change of layer, rails still join when their feet are within four steps of 1/32 block. */
    private static BlockPos neighbour(BlockGetter level, BlockPos pos, Direction side) {
        BlockPos next = pos.relative(side);
        if (isRail(level, next))
            return next;
        BlockPos other = isRail(level, next.above()) ? next.above() : next.below();
        if (!isRail(level, other))
            return next;
        int rise = 32 * (other.getY() - pos.getY()) + CourseSliceBlock.cut(level, pos.below())
                - CourseSliceBlock.cut(level, other.below());
        return Math.abs(rise) <= 4 ? other : next;
    }

    /** Keep the fence's usual joins and add those that cross a layer on a slope. */
    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState adjacent, LevelAccessor level, BlockPos pos,
            BlockPos next) {
        BlockState result = super.updateShape(state, side, adjacent, level, pos, next);
        if (side.getAxis().isHorizontal() && !adjacent.is(this) && isRail(level, neighbour(level, pos, side)))
            return result.setValue(PROPERTY_BY_DIRECTION.get(side), true);
        return result;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return atFloor(super.getCollisionShape(state, level, pos, context), level, pos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return atFloor(super.getShape(state, level, pos, context), level, pos);
    }

    /** One placed by hand: a post where its place along a straight run of rails would have one. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        return super.getStateForPlacement(context).setValue(POST, Math.floorMod(pos.getX() + pos.getZ(), POST_EVERY) == 0);
    }

    /**
     * Spaces the posts along every run of rails that any of these blocks belong to: a post every {@link #POST_EVERY}
     * blocks counted from each end or junction (which have one anyway), and round a closed loop from its most
     * north-western block, so a run comes out the same however it was put up. Blocks that are not rails are ignored.
     *
     * @param flags how blocks are set ({@link Level#setBlock})
     */
    public static void spacePosts(Level level, Collection<BlockPos> touched, int flags) {
        Set<BlockPos> rails = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        for (BlockPos pos : touched)
            if (isRail(level, pos) && rails.add(pos.immutable()))
                open.add(pos.immutable());
        // Every rail joined to them, so whole runs are counted.
        while (!open.isEmpty()) {
            BlockPos pos = open.poll();
            for (Direction side : sides(level.getBlockState(pos))) {
                BlockPos next = neighbour(level, pos, side);
                if (isRail(level, next) && rails.add(next))
                    open.add(next);
            }
        }
        Comparator<BlockPos> order = Comparator.comparingInt((BlockPos pos) -> pos.getZ()).thenComparingInt(pos -> pos.getX()).thenComparingInt(pos -> pos.getY());
        List<BlockPos> sorted = rails.stream().sorted(order).toList();
        Set<BlockPos> done = new HashSet<>();
        for (BlockPos end : sorted)
            if (sides(level.getBlockState(end)).size() != 2) {
                done.add(end);
                for (Direction side : sides(level.getBlockState(end)))
                    walk(level, neighbour(level, end, side), side.getOpposite(), 1, done, flags);
            }
        for (BlockPos start : sorted)
            if (!done.contains(start))
                walk(level, start, null, 0, done, flags);
    }

    /**
     * Along a run from {@code pos}, the block {@code step} blocks from where the counting started, having come in from
     * {@code from} (null: the first block of a loop); stops at an end, a junction or a block already done.
     */
    private static void walk(Level level, BlockPos pos, Direction from, int step, Set<BlockPos> done, int flags) {
        while (isRail(level, pos) && !done.contains(pos)) {
            BlockState state = level.getBlockState(pos);
            List<Direction> sides = sides(state);
            if (sides.size() != 2)
                return;
            if (state.getValue(POST) != (step % POST_EVERY == 0))
                level.setBlock(pos, state.setValue(POST, step % POST_EVERY == 0), flags);
            done.add(pos);
            Direction going = sides.get(0) == from ? sides.get(1) : sides.get(0);
            pos = neighbour(level, pos, going);
            from = going.getOpposite();
            step++;
        }
    }

    private static boolean isRail(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof RaceRailBlock;
    }

    /** The sides it is joined on, north, east, south, west. */
    private static List<Direction> sides(BlockState state) {
        List<Direction> sides = new ArrayList<>(4);
        if (state.getValue(NORTH))
            sides.add(Direction.NORTH);
        if (state.getValue(EAST))
            sides.add(Direction.EAST);
        if (state.getValue(SOUTH))
            sides.add(Direction.SOUTH);
        if (state.getValue(WEST))
            sides.add(Direction.WEST);
        return sides;
    }
}
