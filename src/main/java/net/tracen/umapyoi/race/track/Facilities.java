package net.tracen.umapyoi.race.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

/**
 * Where a racecourse's facilities stand, in the course's own coordinates (blocks from its origin), and what of them
 * isn't blocks: the stand (the {@link Grandstand} with the {@link TrackPaddock} behind it), the deck across the course
 * with the passage between them ({@link TrackDeck}), the big screen ({@link TrackScreens}). Free of Minecraft, so the
 * builders, the race meetings and the course preview outside the game all work from the same numbers.
 * <p>
 * They always stand as on the stadium: the stand along x, south of the course (its front wall faces north, towards
 * smaller z), the deck north of the course facing south, the screen in between facing the stand. A venue is turned so
 * that its stand side is south.
 *
 * @param standMinX  the stand's first column
 * @param standMaxX  after its last column
 * @param standFront where its front wall begins (z)
 * @param deck       whether there is a deck (and so a passage to it)
 * @param deckX      the deck's middle column
 * @param deckEdge   where the deck is built out from, northwards (z): on the stadium, the back straight's outer edge
 * @param screen     the big screen, or null for none
 */
public record Facilities(int standMinX, int standMaxX, double standFront, boolean deck, int deckX, double deckEdge, @Nullable Screen screen) {
    /** The stand's rows, from the front wall to the back of the building. */
    public static final int STAND_DEPTH = 31;
    /** People come into the stand on this row (the 1F walkway). */
    public static final int STAND_ENTRANCE_ROW = 12;
    /** Blocks between the stand's tunnels, from the middle one. */
    static final int TUNNEL_SPACING = 36;
    /** The stand's front wall is this far outside the running surface, beyond the rail, hedge and apron. */
    static final double STAND_FROM_EDGE = 9;
    /** The stand stops this many blocks short of each end of the stadium's straight. */
    private static final int STAND_END_GAP = 2;

    /** The deck: half its length; rows outward from its edge (walkway, top row, back wall, the doorway's niche); roof height. */
    public static final int DECK_HALF = 10, DECK_WALKWAY = 3, DECK_TOP = 10, DECK_BACK = 11, DECK_NICHE = 12, DECK_ROOF = 8;
    /** The doorway in the deck's back wall: these two blocks along from its middle, on the top row's floor. */
    public static final int DECK_DOOR_X = -1, DECK_DOOR_FLOOR = 4;
    /** The stand's door to the passage: this far east of the middle tunnel's middle, in these rows back from the front wall. */
    public static final int STAND_DOOR_ALONG = 2, STAND_DOOR_ROW = 7;

    /** Which passage door a place is in. */
    public enum Door {
        STAND, DECK
    }

    /** What of the facilities is at a place, seen from above. */
    public enum Part {
        NONE, STAND, PADDOCK, DECK, SCREEN;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * The big screen and the results board beside it, facing the stand (south), in the course's coordinates.
     *
     * @param faceZ   the screens' face is the stand side of the blocks at {@code faceZ - 1}
     * @param screenX the screen's left edge, seen from the stand
     * @param boardX  the board's
     */
    public record Screen(int faceZ, int screenX, int boardX) {
        public static final int PIXELS = 8;
        public static final int SCREEN_WIDTH = 48, BOARD_WIDTH = 12, HEIGHT = 18, GAP = 2;
        /** Height of the screens' lower edge above the ground. */
        public static final int BOTTOM = 4;

        /** The stadium's: in the infield between the pond and the back straight. Null if the infield is too small. */
        @Nullable
        public static Screen of(double straight, double radius) {
            double infield = radius - TrackGeometry.MEASURE_FROM_INNER;
            int total = SCREEN_WIDTH + GAP + BOARD_WIDTH;
            if (straight < total + 8 || infield < 30)
                return null;
            int left = -total / 2;
            return new Screen(-(int) Math.round(infield * 0.68), left, left + SCREEN_WIDTH + GAP);
        }

        /** Its frame's columns and row, from the left: the frame stands a block proud of the faces. */
        public int frameFrom() {
            return screenX - 1;
        }

        public int frameTo() {
            return boardX + BOARD_WIDTH;
        }

        /** Whether a place is under it (its frame, the faces, the legs). */
        public boolean covers(double x, double z) {
            return x >= frameFrom() && x < frameTo() + 1 && z >= faceZ - 1 && z < faceZ + 1;
        }
    }

    /** The stadium's, worked out from its oval as it always has been. */
    public static Facilities of(OvalTrack track) {
        double standStart = track.outer() + STAND_FROM_EDGE;
        return new Facilities((int) Math.ceil(-track.straight() / 2) + STAND_END_GAP, (int) Math.floor(track.straight() / 2) - STAND_END_GAP,
                track.radius() + standStart, true, 0, -(track.radius() + track.outer()), Screen.of(track.straight(), track.radius()));
    }

    /**
     * A venue's, from the boxes its drawing has for them ({@code x0, x1, z0, z1} in metres, in the venue's turned frame:
     * {@code field_convert.py}), whole blocks at this scale. The stand's box: its length (west to east) and its front
     * wall (the north edge). The deck's: its middle and the edge it's built out from (south, towards the course). The
     * screen's: its middle and its north edge. Null without a stand; no deck, no passage; no screen, none.
     */
    @Nullable
    public static Facilities fromBoxes(@Nullable double[] stand, @Nullable double[] deck, @Nullable double[] screen, double metersPerBlock) {
        if (stand == null)
            return null;
        int deckX = deck == null ? 0 : (int) Math.round((deck[0] + deck[1]) / 2 / metersPerBlock);
        double deckEdge = deck == null ? 0 : Math.round(deck[3] / metersPerBlock);
        Screen big = null;
        if (screen != null) {
            int left = (int) Math.round((screen[0] + screen[1]) / 2 / metersPerBlock - (Screen.SCREEN_WIDTH + Screen.GAP + Screen.BOARD_WIDTH) / 2.0);
            big = new Screen((int) Math.round(screen[2] / metersPerBlock) + 1, left, left + Screen.SCREEN_WIDTH + Screen.GAP);
        }
        return new Facilities((int) Math.round(stand[0] / metersPerBlock), (int) Math.round(stand[1] / metersPerBlock),
                Math.round(stand[2] / metersPerBlock), deck != null, deckX, deckEdge, big);
    }

    /** What of the facilities is at a place (the stand, the paddock behind it with its way, the deck, the screen). */
    public Part partAt(double x, double z) {
        if (onStand(x, z))
            return Part.STAND;
        if (TrackPaddock.part(this, x, z) != TrackPaddock.Part.NONE)
            return Part.PADDOCK;
        if (onDeck(x, z))
            return Part.DECK;
        if (screen != null && screen.covers(x, z))
            return Part.SCREEN;
        return Part.NONE;
    }

    // ---- the stand

    public int standLength() {
        return Math.max(0, standMaxX - standMinX);
    }

    /** Where its back wall ends (z). */
    public double standBack() {
        return standFront + STAND_DEPTH;
    }

    /** The middle tunnel's middle column: the way to the paddock and the door to the passage are there. */
    public int middleTunnel() {
        return standMinX + standLength() / 2;
    }

    /** Whether a place is under the stand. */
    public boolean onStand(double x, double z) {
        return x >= standMinX && x < standMaxX && z >= standFront && z < standBack();
    }

    /** Where people come into the stand: on its 1F walkway, {@code aside} blocks from its middle, facing the course. */
    public TrackGeometry.Point standEntrance(int aside) {
        double x = (standMinX + standMaxX) / 2.0 + aside;
        return new TrackGeometry.Point(x, standFront + STAND_ENTRANCE_ROW + 0.5, 180);
    }

    /** The far end of the stand's tunnel this far along it, facing the course. */
    public TrackGeometry.Point standTunnel(int along) {
        return new TrackGeometry.Point(standMinX + along + 0.5, standFront + STAND_DEPTH - 2 + 0.5, 180);
    }

    /** Where the tunnels are along a stand of this length: their middles. */
    public static List<Integer> tunnels(int length) {
        List<Integer> tunnels = new ArrayList<>();
        for (int along = 0; along < length; along++)
            if (along >= 4 && along <= length - 5 && Math.floorMod(along - length / 2, TUNNEL_SPACING) == 0)
                tunnels.add(along);
        return tunnels;
    }

    // ---- the deck and the passage

    /** The block row (z) of a row of the deck outward from its edge. */
    public int deckRow(int out) {
        return (int) Math.floor(deckEdge) - out;
    }

    /** On the deck or by it: people may be there. */
    public boolean onDeck(double x, double z) {
        return deck && Math.abs(x - deckX) <= DECK_HALF + 2 && z >= deckRow(DECK_NICHE + 2) && z < deckRow(DECK_WALKWAY - 1) + 1;
    }

    /** Which passage door this place (height above the ground) is in, or null. */
    @Nullable
    public Door doorAt(double x, double h, double z) {
        if (!deck)
            return null; // a passage to nowhere
        int i = (int) Math.floor(x), k = (int) Math.floor(z);
        int front = (int) Math.floor(standFront);
        if (i == middleTunnel() + STAND_DOOR_ALONG && k >= front + STAND_DOOR_ROW && k <= front + STAND_DOOR_ROW + 1 && h >= 0.5 && h < 3)
            return Door.STAND;
        if (i >= deckX + DECK_DOOR_X && i <= deckX + DECK_DOOR_X + 1 && k <= deckRow(DECK_BACK) && k >= deckRow(DECK_NICHE)
                && h >= DECK_DOOR_FLOOR - 0.5 && h < DECK_DOOR_FLOOR + 2)
            return Door.DECK;
        return null;
    }

    /** Where someone coming through the passage steps out at this door, facing the course. */
    public TrackGeometry.Point arrival(Door at) {
        if (at == Door.STAND)
            return new TrackGeometry.Point(middleTunnel() + 0.5, (int) Math.floor(standFront) + STAND_DOOR_ROW + 0.5, 180);
        return new TrackGeometry.Point(deckX + DECK_DOOR_X + 1, deckRow(DECK_TOP) + 0.5, 0);
    }

    /** How high above the ground someone stands on arriving there. */
    public static int arrivalHeight(Door at) {
        return at == Door.STAND ? 1 : DECK_DOOR_FLOOR;
    }
}
