package net.tracen.umapyoi.client.race;

import static net.tracen.umapyoi.client.race.RaceScreenRenderer.*;

import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.tracen.umapyoi.client.race.RaceScreenRenderer.Painter;
import net.tracen.umapyoi.race.CustomRace;
import net.tracen.umapyoi.race.RaceMeeting;
import net.tracen.umapyoi.race.RaceMeetingClient;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.utils.Surface;

/** Navy with red and cream lines, digits of light bulbs, the odds in windows, and the first runner's quarter-mile times during the race. */
final class AmericaScreen extends PanelScreen {
    private static final int CREAM = 0xFFF5EDD8, MUTED = 0xFF535E73, OFFICIAL_DIM = 0xFF86404A, INQUIRY_DIM = 0xFF7B602B;
    private static final Digits DISTANCE = Digits.of("usa_bulbs", 256, 0, 68, "0123456789m", 54, 48);
    private static final Digits TIME = Digits.of("usa_bulbs", 256, 80, 56, "0123456789:.", 46, 14, 14);
    private static final Digits ODDS = Digits.of("usa_bulbs", 256, 144, 48, "0123456789.-", 40, 12, 40);
    /** A time that isn't known yet, in bulbs that are out. */
    private static final Digits IDLE = Digits.of("usa_bulbs", 256, 200, 56, "-:.", 46, 14, 14);
    private static final String NO_TIME = "-:--.-";
    private static final Map<String, String> WORDS = Map.of("number", "NO.", "name", "NAME", "favourite", "RK", "win", "WIN", "place", "SHOW",
            "confirmed", "OFFICIAL", "inquiry", "INQUIRY", "time", "TIME");

    AmericaScreen() {
        super("usa_screen", 21, 2);
    }

    @Override
    Component word(String key) {
        return Component.literal(WORDS.get(key));
    }

    @Override
    Component oddsHeading() {
        return Component.literal("WIN ODDS");
    }

    @Override
    void countdown(Painter paint, RaceMeetingPayload held) {
        band(paint, held, 289);
        paint.text(Component.literal("TIME"), 296, 2, CREAM, false);
        paint.text(Component.literal("TO POST"), 296, 12, CREAM, false);
        TIME.draw(paint.graphics, RaceMeetingClient.clock(), 378, 11, 1, 40);
    }

    @Override
    void confirmed(Painter paint, RaceMeetingPayload held, String time) {
        band(paint, held, 213);
        panel(paint, 220, 3, 384, 204, 60, 15);
        Component official = word("confirmed");
        paint.text(official, 250 - paint.width(official) / 2, 7, WHITE, false);
        TIME.draw(paint.graphics, time, 378, 11, 1, 80);
    }

    @Override
    int odds(Painter paint, Component odds, int right, int y, int argb) {
        int window = right - 37;
        panel(paint, window, y, 384, 184, 38, 16);
        ODDS.draw(paint.graphics, odds.getString(), window + 35, y + 8, 1, 34);
        return window;
    }

    @Override
    void paid(Painter paint, String pays, int x, int y, int argb) {
        ODDS.draw(paint.graphics, pays, x, y + 8, 0, 90);
    }

    @Override
    void live(Painter paint, RaceMeetingPayload held, @Nullable RaceScreenTrack map) {
        if (held.stageNow() == RaceMeeting.Stage.RESULTS)
            header(paint, held, Component.translatable("umapyoi.meeting.stage.results"), 0);
        else {
            panel(paint, 0, 0, 0, 0, 240, 24);
            title(paint, held, 181);
            paint.right(Component.literal("TO GO"), 303, 12, CREAM);
            DISTANCE.draw(paint.graphics, RaceMeetingClient.metersLeft() + "m", 342, 12, 0.5f, 72);
        }
        if (map != null)
            where(paint, held, map);
    }

    /** The racecourse and the race's length: in the corner if the course leaves it free, else inside the course. */
    private static void where(Painter paint, RaceMeetingPayload held, RaceScreenTrack map) {
        Component field = CustomRace.fieldName(held.field(), null);
        Component length = Component.literal(length(held.meters()) + (held.surfaceNow() == Surface.DIRT ? "  DIRT" : "  TURF"));
        int w = Math.max(paint.width(field), paint.width(length)), middle = (W - w) / 2, centre = RaceScreenTrack.TOP + RaceScreenTrack.HEIGHT / 2;
        if (map.free(0, 25, w + 12, 24)) {
            paint.text(field, 6, 28, CREAM, false);
            paint.text(length, 6, 38, GREY, false);
        } else if (map.free(middle - 6, centre - 12, w + 12, 24)) {
            paint.text(field, (W - paint.width(field)) / 2, centre - 9, CREAM, false);
            paint.text(length, (W - paint.width(length)) / 2, centre + 1, GREY, false);
        }
    }

    /** As America gives a race's length: in furlongs up to a mile, in miles from there; metres where neither comes out even. */
    private static String length(float meters) {
        double furlongs = meters / (RaceMeetingClient.QUARTER_MILE / 2);
        int halves = (int) Math.round(furlongs * 2);
        if (Math.abs(halves / 2.0 - furlongs) > 0.05)
            return Math.round(meters) + " M";
        return halves < 16 ? parts(halves, 2) + " FURLONGS" : parts(halves, 16) + (halves == 16 ? " MILE" : " MILES");
    }

    /** {@code count} of {@code of} parts as a whole number and a fraction: 5 of 4 is "1 1/4". */
    private static String parts(int count, int of) {
        int whole = count / of, rest = count % of;
        while (rest > 0 && rest % 2 == 0) {
            rest /= 2;
            of /= 2;
        }
        return rest == 0 ? String.valueOf(whole) : (whole == 0 ? "" : whole + " ") + rest + "/" + of;
    }

    @Override
    int order(Painter paint) {
        panel(paint, 0, 117, 0, 117, W, 27);
        return 123;
    }

    @Override
    boolean running(Painter paint, RaceMeetingPayload held) {
        side(paint);
        centred(paint, "TIME", 4, CREAM);
        centred(paint, "FRACTIONS", 40, WHITE);
        TIME.draw(paint.graphics, RaceMeetingClient.raceClockText(), 48, 23, 0.5f, 76);
        List<Double> quarters = RaceMeetingClient.quarters();
        // Five rows; in a longer race the last one is for the quarter being run.
        int inAll = (int) Math.ceil(held.meters() / RaceMeetingClient.QUARTER_MILE) - 1;
        int from = Math.max(0, Math.min(quarters.size() + 1, inAll) - 5);
        for (int k = 0; k < 5; k++) {
            sideRow(paint, k);
            int quarter = from + k;
            boolean known = quarter < quarters.size() && !quarters.get(quarter).isNaN();
            Component mark = Component.literal(parts(quarter + 1, 4) + (quarter % 4 == 3 ? "M" : ""));
            float scale = known ? Math.min(1.75f, 30f / paint.width(mark)) : 1;
            paint.text(mark, 5, rowY(k) + Math.round((18 - 7 * scale) / 2), known ? CREAM : MUTED, scale);
            if (known)
                TIME.draw(paint.graphics, RaceMeetingClient.clockText(quarters.get(quarter)), 93, rowY(k) + 9, 1, 53);
            else
                IDLE.draw(paint.graphics, NO_TIME, 93, rowY(k) + 9, 1, 40);
        }
        return true;
    }

    @Override
    void lamps(Painter paint, boolean lit) {
        panel(paint, 2, 3, 384, lit ? 239 : 222, 45, 14);
        panel(paint, 49, 3, 432, 222, 43, 14);
        Component official = word("confirmed"), inquiry = word("inquiry");
        paint.text(official, 25 - paint.width(official) / 2, 7, lit ? WHITE : OFFICIAL_DIM, false);
        paint.text(inquiry, 71 - paint.width(inquiry) / 2, 7, INQUIRY_DIM, false);
    }

    @Override
    void winningTime(Painter paint, @Nullable String time) {
        paint.text(word("time"), 4, 131, time == null ? INQUIRY_DIM : CREAM, false);
        if (time == null)
            IDLE.draw(paint.graphics, NO_TIME, 93, 135, 1, 40);
        else
            TIME.draw(paint.graphics, time, 93, 135, 1, 56);
    }
}
