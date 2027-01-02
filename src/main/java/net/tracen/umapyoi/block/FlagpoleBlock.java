package net.tracen.umapyoi.block;

import java.util.Locale;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A flagpole, a block of it at a time: using another one on it makes it higher, and sneaking with empty hands changes the flag.
 * {@link #FACING} is where the flag flies to. Every block of a pole carries the flag, so whichever is on top shows it, as big as
 * the height leaves room for.
 */
public class FlagpoleBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<FlagpoleBlock> CODEC = simpleCodec(FlagpoleBlock::new);
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final EnumProperty<Flag> FLAG = EnumProperty.create("flag", Flag.class);

    /** One alone, the foot, the shaft, and the top of a pole of two blocks, of three or four, of more, and of {@link #TALL} or more. */
    public enum Part implements StringRepresentable {
        SINGLE, BASE, MIDDLE, TOP_LOW, TOP, TOP_HIGH, TOP_GIANT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** White, or a country's by its code in the race fields. */
    public enum Flag implements StringRepresentable {
        WHITE, JP, FR, US, AU;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** From this many blocks on, the flag is the biggest. */
    private static final int TALL = 12;

    private static final VoxelShape SHAFT = box(6.25, 0, 6.25, 9.75, 16, 9.75);
    private static final VoxelShape FOOT = Shapes.or(box(0.5, 0, 0.5, 15.5, 2.75, 15.5), box(2.25, 2.75, 2.25, 13.75, 10, 13.75), box(5.25, 10, 5.25, 10.75, 16, 10.75));
    private static final VoxelShape ALONE = Shapes.or(box(0.5, 0, 0.5, 15.5, 2.75, 15.5), box(2.75, 2.75, 2.75, 13.25, 4, 13.25), box(5, 4, 5, 11, 16, 11));

    public FlagpoleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.EAST).setValue(PART, Part.SINGLE).setValue(FLAG, Flag.WHITE));
    }

    @Override
    protected MapCodec<FlagpoleBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, FLAG);
    }

    // ---- what it looks like where it stands

    private Part part(BlockGetter level, BlockPos pos) {
        boolean above = level.getBlockState(pos.above()).is(this);
        int below = 0;
        while (below < TALL - 1 && level.getBlockState(pos.below(below + 1)).is(this))
            below++;
        if (below == 0)
            return above ? Part.BASE : Part.SINGLE;
        return above ? Part.MIDDLE : below == 1 ? Part.TOP_LOW : below < 4 ? Part.TOP : below < TALL - 1 ? Part.TOP_HIGH : Part.TOP_GIANT;
    }

    /** On another it goes on with that one; else the flag flies to the right of whoever puts it up. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState below = context.getLevel().getBlockState(context.getClickedPos().below());
        BlockState state = below.is(this) ? below : defaultBlockState().setValue(FACING, context.getHorizontalDirection().getClockWise());
        return state.setValue(PART, part(context.getLevel(), context.getClickedPos()));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(this) || canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState adjacent, LevelAccessor level, BlockPos pos, BlockPos next) {
        if (side == Direction.DOWN && !canSurvive(state, level, pos))
            level.scheduleTick(pos, this, 1);
        return side.getAxis().isVertical() ? state.setValue(PART, part(level, pos)) : state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!canSurvive(state, level, pos))
            level.destroyBlock(pos, true);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(PART)) {
            case SINGLE -> ALONE;
            case BASE -> FOOT;
            default -> SHAFT;
        };
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    // ---- using it

    private BlockPos top(BlockGetter level, BlockPos pos) {
        while (level.getBlockState(pos.above()).is(this))
            pos = pos.above();
        return pos;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(asItem()) || player.isSecondaryUseActive())
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        BlockPos next = top(level, pos).above();
        if (level.isOutsideBuildHeight(next) || !level.getBlockState(next).canBeReplaced() || !player.mayUseItemAt(next, hit.getDirection(), stack))
            return ItemInteractionResult.FAIL;
        if (!level.isClientSide) {
            level.setBlock(next, state.setValue(PART, part(level, next)), UPDATE_ALL);
            level.playSound(null, next, SoundType.METAL.getPlaceSound(), SoundSource.BLOCKS, 1, 1);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isSecondaryUseActive() || !player.mayBuild())
            return InteractionResult.PASS;
        if (!level.isClientSide) {
            Flag next = state.cycle(FLAG).getValue(FLAG);
            for (BlockPos at = top(level, pos); level.getBlockState(at).is(this); at = at.below())
                level.setBlock(at, level.getBlockState(at).setValue(FLAG, next), UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
