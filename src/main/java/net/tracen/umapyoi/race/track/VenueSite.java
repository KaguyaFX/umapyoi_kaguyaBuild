package net.tracen.umapyoi.race.track;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import static net.tracen.umapyoi.race.track.TrackBlocks.grow;

/**
 * Where a venue's facilities stand, and the loop they face: the outermost, from whose outside the apron runs to the
 * stand (on the stand's side of the venue).
 *
 * @param hidden loops nobody sees; each still has its goal post
 */
public record VenueSite(Facilities facilities, TrackGeometry outer, CourseRelief relief, List<? extends TrackGeometry> hidden,
        @Nullable VenueInfield scenery) {

    /** Apron kept behind a venue's stand, as on the stadium. */
    static final int BEHIND_STAND = 3;

    /** Whether a column is the apron: in front of the stand (or just behind it), outside the outer loop, on its side. */
    boolean apron(int i, int k) {
        double x = i + 0.5, z = k + 0.5;
        if (i < facilities.standMinX() || i >= facilities.standMaxX() || z >= facilities.standBack() + BEHIND_STAND)
            return false;
        TrackGeometry.Bounds b = outer.bounds(0);
        return z > (b.minZ() + b.maxZ()) / 2 && outer.locate(x, z).offset() >= outer.outer();
    }

    /** Whether one of the facilities (or the room kept round the deck) is at a column: the lines leave it alone. */
    boolean covers(int i, int k) {
        return facilities.partAt(i + 0.5, k + 0.5) != Facilities.Part.NONE;
    }

    /** The area the facilities take: min X, max X, min Z, max Z (the maxima exclusive). */
    int[] area() {
        int[] box = { facilities.standMinX(), facilities.standMaxX(), Mth.floor(facilities.standFront()),
                Mth.ceil(facilities.standBack()) + BEHIND_STAND };
        int[] paddock = TrackPaddock.area(facilities);
        grow(box, paddock[0] - 2, paddock[1] + 2, paddock[2] - 2, paddock[3] + 2);
        if (facilities.deck())
            grow(box, facilities.deckX() - Facilities.DECK_HALF - 3, facilities.deckX() + Facilities.DECK_HALF + 4,
                    facilities.deckRow(Facilities.DECK_NICHE + 3), facilities.deckRow(0) + 1);
        Facilities.Screen screen = facilities.screen();
        if (screen != null)
            grow(box, screen.screenX() - 2, screen.boardX() + Facilities.Screen.BOARD_WIDTH + 2, screen.faceZ() - 2, screen.faceZ() + 2);
        return box;
    }
}
