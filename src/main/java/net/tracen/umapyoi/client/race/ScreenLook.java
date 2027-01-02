package net.tracen.umapyoi.client.race;

import static net.tracen.umapyoi.client.race.RaceScreenRenderer.*;

import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.tracen.umapyoi.client.race.RaceScreenRenderer.Fitted;
import net.tracen.umapyoi.client.race.RaceScreenRenderer.Painter;
import net.tracen.umapyoi.race.RaceMeeting;
import net.tracen.umapyoi.race.RaceMeetingClient;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.utils.ClientUtils;

/**
 * How the big screen and the board beside it look. This is the look at home; a country with one of its own changes what differs, and
 * the racecourse's country alone decides which it is.
 */
class ScreenLook {
    private static final ScreenLook HOME = new ScreenLook();
    private static final Map<String, ScreenLook> ABROAD = Map.of("fr", new FranceScreen(), "us", new AmericaScreen());

    static ScreenLook of(RaceMeetingPayload held) {
        RaceField field = ClientUtils.getRaceFieldRegistry().get(held.field());
        return field == null ? HOME : ABROAD.getOrDefault(field.country(), HOME);
    }

    /** A heading or a lamp's word. */
    Component word(String key) {
        return Component.translatable("umapyoi.screen." + key);
    }

    /** The heading over the win odds. */
    Component oddsHeading() {
        return word("win");
    }

    /**
     * The race's tier and name, and something on the right: doubled if it takes no more than half the
     * width, else plain. The name is cut to what's left, less {@code besides} for what the caller puts
     * just left of the right-hand text.
     *
     * @return the width the right-hand text took
     */
    int header(Painter paint, RaceMeetingPayload held, Component right, int besides) {
        paint.rect(0, 0, W, 22, NAVY);
        paint.rect(0, 22, W, 2, GOLD);
        Race race = ClientUtils.getRaceRegistry().get(held.race());
        int x = 4;
        if (race != null) {
            Component tier = RaceArt.tier(race.ranking());
            int w = paint.width(tier) + 8;
            paint.rect(4, 4, w, 14, RaceArt.tierColor(race.ranking()));
            paint.text(tier, 8, 7, WHITE, false);
            x += w + 6;
        }
        Fitted fitted = paint.fit(right, W / 2);
        paint.text(paint.cut(RaceArt.raceName(held.race()), (W - x - fitted.width() - besides - 12) / 2), x, 3, WHITE, true);
        paint.line(fitted, W - 6 - fitted.width(), 3, WHITE);
        return fitted.width();
    }

    /** The header before the start: how long until then. */
    void countdown(Painter paint, RaceMeetingPayload held) {
        header(paint, held, Component.translatable("umapyoi.screen.off", RaceMeetingClient.clock()), 0);
    }

    /** The header over the result: the lamp and the winner's time. */
    void confirmed(Painter paint, RaceMeetingPayload held, String time) {
        Fitted confirmed = paint.fit(word("confirmed"), 72);
        int cw = confirmed.width() + 8;
        int timeW = header(paint, held, Component.literal(time), cw + 6);
        paint.rect(W - 12 - timeW - cw, 4, cw, 15, RED);
        paint.line(confirmed, W - 8 - timeW - cw, 3, WHITE);
    }

    /** The band behind a table's headings. */
    void label(Painter paint, int y) {
        paint.rect(0, y, W, 12, NAVY2);
    }

    /**
     * A runner's win odds in a row of the table, up to {@code right}.
     *
     * @return where they begin
     */
    int odds(Painter paint, Component odds, int right, int y, int argb) {
        int left = right - paint.width(odds) * 2;
        paint.text(odds, left, y, argb, true);
        return left;
    }

    /** What a bet paid. */
    void paid(Painter paint, String pays, int x, int y, int argb) {
        paint.text(Component.literal(pays), x, y, argb, true);
    }

    /**
     * What lies over the course while the race is run and until the result is in: the race, how far is left and the time.
     *
     * @param map the course as it's drawn, if it is
     */
    void live(Painter paint, RaceMeetingPayload held, @Nullable RaceScreenTrack map) {
        int boxW;
        if (held.stageNow() == RaceMeeting.Stage.RESULTS) {
            Fitted waiting = paint.fit(Component.translatable("umapyoi.meeting.stage.results"), W / 2);
            boxW = waiting.width() + 8;
            paint.rect(W - 4 - boxW, 4, boxW, 18, 0xD2101010);
            paint.line(waiting, W - boxW, 5, AMBER);
        } else {
            Component left = Component.translatable("umapyoi.screen.left", RaceMeetingClient.metersLeft() + "m");
            Component clock = Component.literal(RaceMeetingClient.raceClockText());
            // Both doubled if they take no more than a little over half the width, else both plain.
            boolean big = (paint.width(left) + paint.width(clock)) * 2 + 20 <= W / 2 + 32;
            int scale = big ? 2 : 1;
            boxW = (paint.width(left) + paint.width(clock)) * scale + 20;
            paint.rect(W - 4 - boxW, 4, boxW, 18, 0xD2101010);
            int y = big ? 5 : 9;
            paint.text(left, W - boxW, y, AMBER, big);
            paint.text(clock, W - 8 - paint.width(clock) * scale, y, WHITE, big);
        }
        Race race = ClientUtils.getRaceRegistry().get(held.race());
        int x = 4;
        if (race != null) {
            Component tier = RaceArt.tier(race.ranking());
            int w = paint.width(tier) + 8;
            paint.rect(4, 4, w, 18, RaceArt.tierColor(race.ranking()));
            paint.text(tier, 8, 9, WHITE, false);
            x += w;
        }
        Component name = paint.cut(RaceArt.raceName(held.race()), Math.min(64, (W - 4 - boxW - 6 - x - 8) / 2));
        paint.rect(x, 4, paint.width(name) * 2 + 8, 18, 0xDC101826);
        paint.text(name, x + 4, 5, WHITE, true);
    }

    /**
     * The band the running order goes on.
     *
     * @return the top of the runners' numbers
     */
    int order(Painter paint) {
        paint.rect(0, 118, W, 26, 0xE10C1424);
        return 122;
    }

    /** What the board beside the screen shows while the race is run, or false to leave it the empty result board. */
    boolean running(Painter paint, RaceMeetingPayload held) {
        return false;
    }

    /** The board's two lamps, the first lit once the result is in. */
    void lamps(Painter paint, boolean lit) {
        lamp(paint, word("confirmed"), 4, lit ? RED : 0xFF2A1210, lit ? WHITE : 0xFF5A2A26);
        lamp(paint, word("inquiry"), 50, 0xFF2A1D08, 0xFF5A4A20);
    }

    private static final int LAMP_W = 42;

    /** One of the lamps, its word doubled if it fits. */
    private static void lamp(Painter paint, Component word, int x, int lampColor, int wordColor) {
        paint.rect(x, 4, LAMP_W, 16, lampColor);
        Fitted fitted = paint.fit(word, LAMP_W - 2);
        paint.line(fitted, x + (LAMP_W - fitted.width()) / 2 + 1, 4, wordColor);
    }

    /** The winner's time at the foot of the board, null while it isn't known. */
    void winningTime(Painter paint, @Nullable String time) {
        paint.text(word("time"), 4, 131, 0xFF8A6A20, false);
        Component shown = Component.literal(time == null ? "-:--.-" : time);
        paint.text(shown, BW - 4 - paint.width(shown) * 2, 128, time == null ? 0xFF3A2A10 : AMBER, true);
    }
}
