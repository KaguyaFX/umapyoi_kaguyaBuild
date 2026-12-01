package net.tracen.umapyoi.race.track;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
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
    /** Half the deck's length along the straight, its middle at the straight's. */
    private static final int HALF = 10;
    private static final int WALKWAY = 3, TOP = 10, BACK = 11, NICHE = 12, ROOF = 8;
    /** The doorway in the deck's back wall: these two blocks along, standing on the top row's floor. */
    private static final int DOOR_X = -1, DOOR_FLOOR = 4;
    /** The stand's door: this far east of the middle tunnel's middle, in these rows back from the front wall. */
    private static final int STAND_DOOR_ALONG = 2, STAND_DOOR_ROW = 7;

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

    /** Which passage door a place is in, if any. */
    public enum Door {
        STAND, DECK
    }

    /** The block row (Z) of a row outward from the back straight's outer edge. */
    private static int row(TrackGeometry track, int out) {
        return Mth.floor(-(track.radius() + track.outer())) - out;
    }

    /** Where the stand's middle tunnel is along X. */
    private static int tunnelX(CourseLayout layout) {
        return layout.standMinX() + layout.standLength() / 2;
    }

    /** The stand's front wall row (Z). */
    private static int standFront(CourseLayout layout) {
        return Mth.floor(layout.track().radius() + layout.standStart());
    }

    /** On the deck or by it: people may be there. */
    public static boolean onDeck(TrackGeometry track, double x, double z) {
        return Math.abs(x) <= HALF + 2 && z < 0 && z >= row(track, NICHE + 2) && z < row(track, WALKWAY - 1) + 1;
    }

    /** Keeps trees off the deck and its roof. */
    static boolean nearDeck(TrackGeometry track, double x, double z) {
        return Math.abs(x) <= HALF + 5 && z < 0 && z >= row(track, NICHE + 6);
    }

    /** Which door this place (course coordinates, height above the ground) is in, or null. */
    @Nullable
    public static Door doorAt(TrackGeometry track, double x, double h, double z) {
        CourseLayout layout = new CourseLayout(track, BlockPos.ZERO);
        int i = Mth.floor(x), k = Mth.floor(z);
        int front = standFront(layout);
        if (i == tunnelX(layout) + STAND_DOOR_ALONG && k >= front + STAND_DOOR_ROW && k <= front + STAND_DOOR_ROW + 1 && h >= 0.5 && h < 3)
            return Door.STAND;
        if (i >= DOOR_X && i <= DOOR_X + 1 && k <= row(track, BACK) && k >= row(track, NICHE) && h >= DOOR_FLOOR - 0.5 && h < DOOR_FLOOR + 2)
            return Door.DECK;
        return null;
    }

    /** Where someone coming through the passage steps out, facing the course, in course coordinates and height above ground. */
    public static TrackGeometry.Point arrival(TrackGeometry track, Door at) {
        CourseLayout layout = new CourseLayout(track, BlockPos.ZERO);
        if (at == Door.STAND)
            return new TrackGeometry.Point(tunnelX(layout) + 0.5, standFront(layout) + STAND_DOOR_ROW + 0.5, 180);
        return new TrackGeometry.Point(DOOR_X + 1, row(track, TOP) + 0.5, 0);
    }

    /** How high above the ground someone stands on arriving there. */
    public static int arrivalHeight(Door at) {
        return at == Door.STAND ? 1 : DOOR_FLOOR;
    }

    // ---- building

    /** @param connect gets the glass panes, which join their neighbours once all is built */
    static void build(ServerLevel level, CourseLayout layout, java.util.List<BlockPos> connect) {
        TrackGeometry track = layout.track();
        for (int i = -HALF - 1; i <= HALF + 1; i++)
            for (int out = WALKWAY; out <= NICHE + 1; out++)
                for (int h = 0; h <= ROOF + 1; h++) {
                    BlockState state = deckBlock(i, out, h);
                    if (state != null)
                        TrackBuilder.place(level, layout.world(i, h, row(track, out)), state);
                    if (state == RAILING)
                        connect.add(layout.world(i, h, row(track, out)));
                }
        // The signs by the doorways.
        sign(level, layout.world(DOOR_X - 1, DOOR_FLOOR + 1, row(track, TOP)), Direction.SOUTH, "umapyoi.race.passage.to_stand");
        int x = tunnelX(layout) + STAND_DOOR_ALONG;
        int front = standFront(layout);
        for (int row = STAND_DOOR_ROW; row <= STAND_DOOR_ROW + 1; row++) {
            for (int h = 1; h <= 3; h++) {
                TrackBuilder.place(level, layout.world(x, h, front + row), AIR);
                TrackBuilder.place(level, layout.world(x + 1, h, front + row), DARK);
            }
            TrackBuilder.place(level, layout.world(x, 0, front + row), FLOOR);
        }
        sign(level, layout.world(x - 1, 2, front + STAND_DOOR_ROW + 2), Direction.WEST, "umapyoi.race.passage.to_deck");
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
        TrackBuilder.place(level, pos, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing));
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
