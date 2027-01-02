package net.tracen.umapyoi.race.track;

import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.FlagpoleBlock;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The big screen and the results board beside it, in the infield between the pond and the back
 * straight, facing the stand across the course. Only their frames are blocks: what they show is drawn
 * by the client, from the race being held (client/race/RaceScreenRenderer).
 * <p>
 * The screen is 48 x 18 blocks, the board 12 x 18, two blocks apart, inside a dark frame that stands a
 * block proud of them, on short legs. Eight screen pixels to a block.
 */
public final class TrackScreens {
    public static final int PIXELS = Facilities.Screen.PIXELS;
    public static final int SCREEN_WIDTH = Facilities.Screen.SCREEN_WIDTH, BOARD_WIDTH = Facilities.Screen.BOARD_WIDTH,
            HEIGHT = Facilities.Screen.HEIGHT, GAP = Facilities.Screen.GAP;
    /** Height of the screens' lower edge above the ground. */
    public static final int BOTTOM = Facilities.Screen.BOTTOM;
    /** The flag beside them: how far to the right of the board's frame, and how high, a little over the screens. */
    private static final int FLAG_GAP = 5, FLAG_HEIGHT = 26;

    private static final BlockState FACE = Blocks.BLACK_CONCRETE.defaultBlockState();
    private static final BlockState FRAME = Blocks.POLISHED_DEEPSLATE.defaultBlockState();

    private TrackScreens() {
    }

    /** The frames, faces and legs, where the stadium's facilities have them. */
    static void build(ServerLevel level, CourseLayout layout) {
        build(level, layout.origin(), layout.facilities().screen());
    }

    /** The frames, faces and legs at this place (none if null). */
    static void build(ServerLevel level, BlockPos origin, @Nullable Facilities.Screen place) {
        if (place == null)
            return;
        int from = place.screenX() - 1, to = place.boardX() + BOARD_WIDTH;
        int k = place.faceZ() - 1;
        for (int i = from; i <= to; i++)
            for (int h = BOTTOM - 1; h <= BOTTOM + HEIGHT; h++) {
                boolean edge = i == from || i == to || h == BOTTOM - 1 || h == BOTTOM + HEIGHT
                        || i >= place.screenX() + SCREEN_WIDTH && i < place.boardX();
                TrackBlocks.place(level, origin.offset(i, h, k), edge ? FRAME : FACE);
                // The frame stands a block proud of the faces.
                TrackBlocks.place(level, origin.offset(i, h, k + 1), edge ? FRAME : Blocks.AIR.defaultBlockState());
            }
        for (int i : new int[] { from + 4, place.screenX() + SCREEN_WIDTH / 2, place.screenX() + SCREEN_WIDTH - 4, to - 4 })
            for (int h = 1; h < BOTTOM - 1; h++)
                TrackBlocks.place(level, origin.offset(i, h, k), FRAME);
    }

    /** Hoists a flag to the right of the screens, flying away from them; changes the one that is there. */
    public static void hoist(ServerLevel level, BlockPos origin, @Nullable Facilities.Screen place, FlagpoleBlock.Flag flag) {
        if (place == null)
            return;
        BlockPos foot = origin.offset(place.boardX() + BOARD_WIDTH + FLAG_GAP, 1, place.faceZ() - 1);
        BlockState pole = BlockRegistry.FLAGPOLE.get().defaultBlockState().setValue(FlagpoleBlock.FLAG, flag);
        for (int h = 0; h < FLAG_HEIGHT; h++)
            TrackBlocks.place(level, foot.above(h), pole.setValue(FlagpoleBlock.PART, h == 0 ? FlagpoleBlock.Part.BASE
                    : h < FLAG_HEIGHT - 1 ? FlagpoleBlock.Part.MIDDLE : FlagpoleBlock.Part.TOP_GIANT));
    }
}
