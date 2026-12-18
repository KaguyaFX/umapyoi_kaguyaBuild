package net.tracen.umapyoi.race.track;

import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Three galleries in the original 31-row footprint. Row 0 faces the course.
 * Heights of walking surfaces (feet): tunnel 1, lower crosswalk 7, upper galleries 12 and 22.
 * Everything repeats about the tunnel centres. TrackDeck adds the passage only if a deck exists.
 */
final class Grandstand {
    static final int DEPTH = Facilities.STAND_DEPTH;
    static final int HEIGHT = 34;
    private static final int BAY = Facilities.TUNNEL_SPACING;
    private static final int LOWER = 6, MIDDLE = 11, UPPER = 21;
    private static final int ROOF_REAR = HEIGHT - 3;
    private static final int STAIR_FOOT = 28;
    private static final int BACK = DEPTH - 1;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WHITE = Blocks.WHITE_CONCRETE.defaultBlockState();
    private static final BlockState FLOOR = Blocks.POLISHED_ANDESITE.defaultBlockState();
    private static final BlockState TRIM = Blocks.DARK_PRISMARINE.defaultBlockState();
    private static final BlockState WOOD = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState LIGHT = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    // Thin rails on level edges only. The stepped end walls take timber fences.
    private static final BlockState FENCE = Blocks.SPRUCE_FENCE.defaultBlockState();
    private static final BlockState GUARD = Blocks.GLASS_PANE.defaultBlockState();
    private static final BlockState WINDOW = Blocks.CYAN_STAINED_GLASS.defaultBlockState();
    private static final BlockState ROOF = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState();
    private static final BlockState SEAT = Blocks.WARPED_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.SOUTH);
    private static final BlockState RESERVED = Blocks.DARK_PRISMARINE_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.SOUTH);
    private static final BlockState STEP = Blocks.QUARTZ_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.SOUTH);
    private static final BlockState UP = Blocks.QUARTZ_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.NORTH);
    private static final BlockState BENCH = Blocks.SPRUCE_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.SOUTH);

    private Grandstand() {}

    static BlockState blockAt(int row, int h, int along, int length) {
        int centre = length / 2;
        int x = along - centre;
        int edge = Math.min(along, length - 1 - along);
        int offset = Math.floorMod(x + BAY / 2, BAY) - BAY / 2;
        int mid = along - offset;
        int d = Math.abs(offset);
        boolean tunnel = length < 9 || mid >= 4 && mid <= length - 5;
        boolean portal = tunnel && d <= 1;
        boolean jamb = tunnel && d == 2;
        // Even the shortest custom oval needs the fallback spawn and ground passage.
        if (length < 6)
            return AIR;

        if (h >= ROOF_REAR - 2)
            return canopy(row, h, edge, d);
        if (row == 29 && Math.abs(x) <= 2 && h == 5)
            return Math.abs(x) == 1 ? LIGHT : WOOD;
        if (row == BACK) {
            if (h <= 4 && Math.abs(x) <= 1)
                return AIR;
            if ((h <= 5 && Math.abs(x) == 2) || (h == 5 && Math.abs(x) <= 2))
                return WOOD;
            if (h == MIDDLE || h == UPPER)
                return WOOD;
            if (edge == 0 || d % 6 == 0)
                return WHITE;
            if (h == 1 || h == MIDDLE + 1 || h == UPPER + 1)
                return TRIM;
            // Keep the darker horizontal windows on the paddock side.
            return windowBand(h) ? WINDOW : WHITE;
        }
        int room = offset < 0 ? mid : length - 1 - mid;
        // Both sides of a full bay, truncated only where a short end cannot fit a core.
        int start = length < 9 ? 2 : length < 27 ? 3 : 9;
        int width = Math.min(length < 9 ? 1 : 3, room - start);
        boolean core = tunnel && width > 0 && (length < 9 ? offset < 0 : length >= 27 || offset > 0 || length <= 11);
        if (row >= 18 && row < STAIR_FOOT && core) {
            if (d >= start && d < start + width)
                return flights(row, h);
            if (d == start - 1 || d == start + width)
                return stairWall(row, h);
        }
        if (row == STAIR_FOOT && core && d >= start && d < start + width) {
            // The lower run starts one row earlier. Keep the return landing at MIDDLE.
            if (h == 1)
                return UP;
            if (h == UPPER + 1)
                return GUARD;
        }

        boolean aisle = edge == 1 || d == 6 || d == 7 || d == 17 || d == 18;
        if (h < MIDDLE)
            return ground(row, h, edge, d, portal, jamb, aisle, tunnel, room, offset, length);
        int floor = h < UPPER ? MIDDLE : UPPER;
        int front = floor == UPPER ? 3 : 4;
        int last = floor == UPPER ? 16 : 14;
        if (row < front)
            return AIR;
        if (h == floor)
            return portal && row >= 7 && row <= last && d == 1 ? WOOD : deck(row, front, d, edge);
        if (edge == 0) {
            if (row > last)
                return row > 17 && row % 6 != 0 && windowBand(h) ? WINDOW : WHITE;
            int top = floor + (row < 7 ? 0 : 1 + (row - 7) / 2);
            if (h <= top)
                return WHITE;
            if (h == top + 1)
                return row == front || row == last ? WHITE : FENCE;
            return AIR;
        }
        if (row == front)
            return h == floor + 1 ? GUARD : AIR;
        if (row >= 7 && row <= last && !portal) {
            int rise = 1 + (row - 7) / 2;
            if (h < floor + rise)
                return WHITE;
            if (h == floor + rise) {
                if (row % 2 == 0)
                    return jamb ? WHITE : FLOOR;
                if (aisle || jamb)
                    return STEP;
                return floor == MIDDLE ? RESERVED : SEAT;
            }
            // Side steps remain open to the aisle. Only the flat back landing has a pane.
            if (row == last && h == floor + rise + 1)
                return GUARD;
        }
        if (row == 17 && d == 15)
            return h == floor + 1 ? TRIM : WHITE;

        if (row == 29 && h == floor + 1 && d >= 14 && d <= 16)
            return BENCH;
        if (h == UPPER - 1 && (row == 4 || row == 17 || row == 25))
            return soffit(row, d);
        return AIR;
    }

    private static BlockState ground(int row, int h, int edge, int d, boolean portal,
            boolean jamb, boolean aisle, boolean tunnel, int room, int offset, int length) {
        if (row <= 10) {
            if (portal) {
                if (length < 9 && offset == -1 && row >= 1 && row <= 9) {
                    int top = (row + 1) / 2;
                    return h <= top ? WHITE : AIR;
                }
                if (row == 9 && h == LOWER + 1)
                    return GUARD;
                if (row >= 9 && h == LOWER)
                    return WHITE;
                if (row == 9 && h == 5)
                    return d == 0 ? LIGHT : WOOD;
                return AIR;
            }
            if (row == 0)
                return AIR;
            int rise = row == 10 ? LOWER : (row + 1) / 2;
            if (length < 9 && offset == -2) {
                if (h < rise)
                    return WHITE;
                if (h == rise)
                    return row % 2 == 0 && row < 10 ? FLOOR : STEP;
                return AIR;
            }
            if (edge == 0 || jamb) {
                // TrackDeck carves the east wall at rows 7..8, then mounts a sign against row 9.
                if (h <= rise)
                    return WHITE;
                return edge == 0 && h == rise + 1 ? FENCE : AIR;
            }
            if (h < rise)
                return WHITE;
            if (h == rise)
                return row == 10 || aisle ? STEP : row % 2 == 0 ? FLOOR : SEAT;
            if (h == MIDDLE - 1 && row == 5)
                return soffit(row, d);
            return AIR;
        }
        boolean shortStair = tunnel && room >= 5 && (length >= 27 || offset < 0 && length > 11);
        int stop = Math.min(7, room);
        boolean access = shortStair && d >= 4 && d < stop;
        if (row <= 14) {
            if (h == LOWER)
                return edge == 0 ? WHITE : row == 13 && d % 6 == 0 ? LIGHT : FLOOR;
            if (h < LOWER) {
                if (edge == 0 || d % 6 == 3 && row == 13)
                    return WHITE;
                if (row == 11 && !portal)
                    return WHITE;
            }
            if (h == LOWER + 1) {
                if (edge == 0)
                    return row == 14 ? WHITE : FENCE;
                if (row == 14 && !access)
                    return GUARD;
            }
        }
        if (shortStair && row >= 15 && row <= 20) {
            int step = 21 - row;
            if (access && h <= step)
                return h == step ? UP : WHITE;
            if (d == 3 || d == stop) {
                if (h <= step)
                    return WHITE;
                if (h == step + 1)
                    return WOOD;
            }
        }
        if (edge == 0 && row >= 15)
            return row % 6 != 0 && windowBand(h) ? WINDOW : WHITE;
        if (h == MIDDLE - 1 && (row == 13 || row == 17 || row == 25))
            return soffit(row, d);
        if (row == 29 && h == 1 && d >= 14 && d <= 16)
            return BENCH;
        return AIR;
    }

    private static boolean windowBand(int h) {
        return h >= 2 && h <= 5
                || h >= MIDDLE + 2 && h <= MIDDLE + 4
                || h >= UPPER + 2 && h <= UPPER + 4;
    }

    // Solid stair cheeks with a diagonal strip of coloured glazing and wood at the entrances.
    private static BlockState stairWall(int row, int h) {
        if (row == 18 || row == STAIR_FOOT - 1)
            return h == 4 || h == MIDDLE + 4 || h == UPPER + 4 ? LIGHT : WOOD;
        int lower = h - (STAIR_FOOT + 1 - row);
        int upper = h - (MIDDLE + STAIR_FOOT - row);
        if (lower == 0 || upper == 0)
            return WOOD;
        if (lower == 1 || lower == 2 || upper == 1 || upper == 2)
            return WINDOW;
        return WHITE;
    }

    // Two northbound runs, with a protected return along the outside of the stairwell.
    private static BlockState flights(int row, int h) {
        // Both flights now reach their floor at row 18. Row 17 stays clear.
        int first = STAIR_FOOT + 1 - row;
        int second = MIDDLE + STAIR_FOOT - row;
        if (h <= first)
            return h == first ? UP : h == first - 1 ? WHITE : AIR;
        if (h == second)
            return UP;
        return h == second - 1 ? WHITE : AIR;
    }

    private static BlockState deck(int row, int front, int d, int edge) {
        if (row == front || edge == 0)
            return WHITE;
        if (row == 17 || row == 28)
            return WOOD;
        return row >= 18 && d % 6 == 3 && row % 6 == 2 ? LIGHT : FLOOR;
    }

    private static BlockState soffit(int row, int d) {
        return d % 6 == 3 ? LIGHT : row <= 5 ? TRIM : WOOD;
    }

    private static BlockState canopy(int row, int h, int edge, int d) {
        if (row < 2)
            return AIR;
        // A shallow upsweep at the two ends. The centre section can repeat at any length.
        int lift = edge < 4 ? 2 : edge < 9 ? 1 : 0;
        int top = ROOF_REAR + (row <= 7 ? 1 + lift : row <= 14 ? 1 : 0);
        if (h == top)
            return row <= 7 || row == 14 || row == BACK ? WHITE : ROOF;
        if (row <= 7 && lift > 0 && h == top - 1 && row > 2)
            return WHITE;
        if (h == top - 1 && row == 2)
            return TRIM;
        if (row == 7 && h == ROOF_REAR || h == top - 1 && (row == 14 || row == 22 || row == 28))
            return soffit(row, d);
        if (row == BACK && h < top)
            return h == ROOF_REAR - 1 ? WOOD : WHITE;
        if (row == 17 && d == 15 && h < top)
            return WHITE;
        if (h < top && (edge == 0 && row >= 17 || d % 6 == 3 && row >= 14 && row <= 20 && h == ROOF_REAR - 1))
            return WHITE;
        return AIR;
    }

    static int entranceHeight() {
        return LOWER + 1;
    }

    static List<Integer> tunnels(int length) {
        return Facilities.tunnels(length);
    }

    static boolean connects(BlockState state) {
        return state.is(Blocks.GLASS_PANE) || state.is(Blocks.SPRUCE_FENCE);
    }
}
