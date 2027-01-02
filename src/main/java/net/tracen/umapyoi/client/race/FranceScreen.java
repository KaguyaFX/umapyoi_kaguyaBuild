package net.tracen.umapyoi.client.race;

import static net.tracen.umapyoi.client.race.RaceScreenRenderer.*;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.tracen.umapyoi.client.race.RaceScreenRenderer.Painter;
import net.tracen.umapyoi.race.RaceMeeting;
import net.tracen.umapyoi.race.RaceMeetingClient;
import net.tracen.umapyoi.race.RaceMeetingPayload;

/** Wine red and gold, seven-segment digits, and the first five beside the screen during the race. */
final class FranceScreen extends PanelScreen {
    private static final Digits DISTANCE = Digits.of("france_seven_segment", 160, 0, 80, "0123456789m", 54, 56);
    private static final Digits TIME = Digits.of("france_seven_segment", 160, 88, 68, "0123456789:.", 46, 14, 14);

    FranceScreen() {
        super("france_screen", 23, 3);
    }

    @Override
    void live(Painter paint, RaceMeetingPayload held, @Nullable RaceScreenTrack map) {
        if (held.stageNow() == RaceMeeting.Stage.RESULTS) {
            header(paint, held, Component.translatable("umapyoi.meeting.stage.results"), 0);
            return;
        }
        panel(paint, 0, 0, 0, 0, 200, 24);
        title(paint, held, 139);
        DISTANCE.draw(paint.graphics, RaceMeetingClient.metersLeft() + "m", 340, 12, 0.5f, 76);
    }

    @Override
    int order(Painter paint) {
        panel(paint, 0, 118, 0, 118, W, 26);
        return 122;
    }

    @Override
    boolean running(Painter paint, RaceMeetingPayload held) {
        side(paint);
        centred(paint, "TEMPS", 4, WHITE);
        centred(paint, "EN TÊTE", 40, WHITE);
        TIME.draw(paint.graphics, RaceMeetingClient.raceClockText(), 48, 24, 0.5f, 80);
        List<Integer> order = RaceMeetingClient.order();
        for (int k = 0; k < Math.min(5, order.size()); k++) {
            RaceMeetingPayload.Row row = held.row(order.get(k));
            if (row == null)
                continue;
            int y = rowY(k);
            sideRow(paint, k);
            paint.text(Component.literal(String.valueOf(k + 1)), 3, y + 5, 0xFFE3BC7D, false);
            paint.chip(12, y + 1, 22, 16, row.gate(), held.rows().size(), false);
            paint.text(paint.cut(RaceArt.name(row), 56), 37, y + 5, WHITE, false);
        }
        return true;
    }
}
