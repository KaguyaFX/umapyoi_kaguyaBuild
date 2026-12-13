package net.tracen.umapyoi.race.track;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The small viewing deck outside the middle of the back straight, and the underground passage between it and
 * the stand: a dark doorway in the east wall of the stand's middle tunnel, and one in the deck's back wall.
 * Walking into either comes out at the other ({@code RacePassage}). Built on the course as built (right-handed).
 * <pre>
 *  rows outward from the outer edge:  3-4 walkway | 5 seat | 6 floor | 7 seat | 8 floor | 9 seat | 10 top | 11 back wall | 12 doorway
 * </pre>
 */
public final class TrackDeck {
    /** The deck's measures and doors ({@link Facilities}): rows outward from its edge, along from its middle. */
    private static final int HALF = Facilities.DECK_HALF;
    private static final int WALKWAY = Facilities.DECK_WALKWAY, TOP = Facilities.DECK_TOP, BACK = Facilities.DECK_BACK,
            NICHE = Facilities.DECK_NICHE, ROOF = Facilities.DECK_ROOF;
    private static final int DOOR_X = Facilities.DECK_DOOR_X, DOOR_FLOOR = Facilities.DECK_DOOR_FLOOR;
    private static final int STAND_DOOR_ALONG = Facilities.STAND_DOOR_ALONG, STAND_DOOR_ROW = Facilities.STAND_DOOR_ROW;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WALL = Blocks.WHITE_CONCRETE.defaultBlockState();
    private static final BlockState FLOOR = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState DARK = Blocks.BLACK_CONCRETE.defaultBlockState();
    private static final BlockState SEAT = Blocks.MANGROVE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
    private static final BlockState RAILING = Blocks.GLASS_PANE.defaultBlockState();
    private static final BlockState ROOF_SLAB = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    private static final BlockState LIGHT = Blocks.SEA_LANTERN.defaultBlockState();

    private TrackDeck() {
    }

    /** Keeps trees off the deck and its roof (the stadium's scenery). */
    static boolean nearDeck(OvalTrack track, double x, double z) {
        return Math.abs(x) <= HALF + 5 && z < 0 && z >= Facilities.of(track).deckRow(NICHE + 6);
    }

    // ---- building

    /** @param connect gets the glass panes, which join their neighbours once all is built */
    static void build(ServerLevel level, CourseLayout layout, List<BlockPos> connect) {
        build(level, layout.origin(), layout.facilities(), connect);
    }

    /** The deck and the passage's doors where the facilities say. */
    static void build(ServerLevel level, BlockPos origin, Facilities facilities, List<BlockPos> connect) {
        int mid = facilities.deckX();
        for (int i = -HALF - 1; i <= HALF + 1; i++)
            for (int out = WALKWAY; out <= NICHE + 1; out++)
                for (int h = 0; h <= ROOF + 1; h++) {
                    BlockState state = deckBlock(i, out, h);
                    BlockPos pos = origin.offset(mid + i, h, facilities.deckRow(out));
                    if (state != null)
                        TrackBlocks.place(level, pos, state);
                    if (state == RAILING)
                        connect.add(pos);
                }
        // The signs by the doorways.
        sign(level, origin.offset(mid + DOOR_X - 1, DOOR_FLOOR + 1, facilities.deckRow(TOP)), Direction.SOUTH, "umapyoi.race.passage.to_stand");
        int x = facilities.middleTunnel() + STAND_DOOR_ALONG;
        int front = (int) Math.floor(facilities.standFront());
        for (int row = STAND_DOOR_ROW; row <= STAND_DOOR_ROW + 1; row++) {
            for (int h = 1; h <= 3; h++) {
                TrackBlocks.place(level, origin.offset(x, h, front + row), AIR);
                TrackBlocks.place(level, origin.offset(x + 1, h, front + row), DARK);
            }
            TrackBlocks.place(level, origin.offset(x, 0, front + row), FLOOR);
        }
        sign(level, origin.offset(x - 1, 2, front + STAND_DOOR_ROW + 2), Direction.WEST, "umapyoi.race.passage.to_deck");
    }

    /** One block of the deck; null where the ground is left as it is. */
    @Nullable
    private static BlockState deckBlock(int i, int out, int h) {
        boolean door = i >= DOOR_X && i <= DOOR_X + 1;
        boolean opening = door && h >= DOOR_FLOOR && h < DOOR_FLOOR + 3;
        if (Math.abs(i) > HALF + 1)
            return null;
        // Behind the back wall: the doorway's dark end, and a second wall either side of it.
        if (out == NICHE + 1)
            return door && h >= DOOR_FLOOR && h < DOOR_FLOOR + 3 ? DARK : door && h > 0 && h < ROOF ? WALL : null;
        if (out == NICHE) {
            if (Math.abs(i) > HALF)
                return null;
            if (h == 0)
                return FLOOR;
            return opening ? AIR : door && h < DOOR_FLOOR ? FLOOR : h < ROOF ? WALL : null;
        }
        if (h > ROOF)
            return AIR;
        boolean side = Math.abs(i) == HALF + 1;
        if (side) {
            if (h == ROOF)
                return AIR;
            if (out <= WALKWAY + 1)
                return h == 0 ? FLOOR : h == 1 ? RAILING : AIR;
            return h == 0 ? FLOOR : WALL;
        }
        if (h == ROOF)
            return out == 6 && Math.floorMod(i, 6) == 3 ? LIGHT : ROOF_SLAB;
        if (out == BACK)
            return opening ? AIR : door && h < DOOR_FLOOR ? FLOOR : WALL;
        if (Math.abs(i) == HALF && out == WALKWAY && h >= 1)
            return WALL;
        // Walkway, then a seat and a floor a block higher each time, up to the top row.
        int top = switch (out) {
            case 5, 6 -> 1;
            case 7, 8 -> 2;
            case 9, 10 -> 3;
            default -> 0;
        };
        boolean seat = out == 5 || out == 7 || out == 9;
        if (h < top || h == 0)
            return FLOOR;
        if (h == top)
            return seat ? SEAT : FLOOR;
        return AIR;
    }

    private static void sign(ServerLevel level, BlockPos pos, Direction facing, String key) {
        TrackBlocks.place(level, pos, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing));
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = new SignText()
                    .setMessage(1, Component.translatable("umapyoi.race.passage.sign"))
                    .setMessage(2, Component.translatable(key));
            sign.setText(text, true);
            sign.setWaxed(true);
            sign.setChanged();
            level.sendBlockUpdated(pos, sign.getBlockState(), sign.getBlockState(), 3);
        }
    }
}
