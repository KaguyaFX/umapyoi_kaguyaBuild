package net.tracen.umapyoi.client.screen;

import static net.tracen.umapyoi.client.screen.CupArt.*;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.minecraft.network.chat.Component;
import net.tracen.umapyoi.client.race.RaceArt;
import net.tracen.umapyoi.client.tooltip.RaceTicketCardClient;
import net.tracen.umapyoi.race.CupDraw;
import net.tracen.umapyoi.race.CupHistoryPayload;
import net.tracen.umapyoi.race.CupHistoryPayload.Entry;
import net.tracen.umapyoi.race.CupViewPayload.View;
import net.tracen.umapyoi.utils.Surface;

/** One visit to the history tab, including the selection to return to after reviewing the five races. */
final class CupHistory {
    private static final int RX = REGISTRATION, BEST = -1;
    private static final int FAINT = 0xFF8A9088, RED = 0xFFB8342E, MUTED = 0xFF7C847A;
    private static final int[] PLACES = { 0xFF8C5000, 0xFF3A4C68, 0xFF7C3812, 0xFF4E544C, RED };
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());

    private List<Entry> last = List.of();
    private Optional<Entry> best = Optional.empty();
    private boolean loaded;
    private int row = BEST;

    void receive(CupHistoryPayload payload) {
        last = payload.last();
        best = payload.best();
        loaded = true;
        row = last.isEmpty() ? BEST : 0;
    }

    static String dateTime(Entry entry) {
        return TIME.format(Instant.ofEpochMilli(entry.time()));
    }

    /** The same circuit can occupy two different rows. */
    private Optional<Entry> selected() {
        return row == BEST ? best : Optional.of(last.get(row));
    }

    boolean click(CupScreen screen, double x, double y) {
        if (best.isPresent() && in(x, y, 7, 26, 242, 18)) {
            row = BEST;
            return true;
        }
        if (in(x, y, 8, 49, 240, last.size() * 16)) {
            row = (int) (y - 49) / 16;
            return true;
        }
        Optional<Entry> chosen = selected();
        if (in(x, y, RX + 8, 191, 118, 19) && chosen.isPresent()) {
            screen.review(chosen.get());
            return true;
        }
        return false;
    }

    void render(CupArt a) {
        a.center(text("history.title"), 0, 3, 256, WHITE, true);
        a.piece(RX, 0, REGISTRATION, 0, 134, 218);
        a.center(text("history.details"), RX, 3, 134, WHITE, true);
        Optional<Entry> chosen = selected();
        if (loaded && chosen.isEmpty())
            empty(a);
        else
            list(a);
        a.well(RX + 8, 153, 118, 34, 0xFFD6DAD4);
        if (chosen.isPresent())
            details(a, chosen.get());
        else if (loaded)
            noSelection(a);
        a.button(RX + 8, 191, ENTER, text("history.view"), chosen.isPresent());
    }

    void tooltip(CupArt a, int mouseX, int mouseY) {
        if (a.over(RX + 8, 153, 118, 34))
            selected().ifPresent(entry -> a.tooltip(entry.run().settings(), mouseX, mouseY));
    }

    private void list(CupArt a) {
        a.label(text("history.date"), 12, 16, SOFT);
        a.label(text("history.horse"), 47, 16, SOFT);
        a.center(text("history.places"), 106, 16, 70, SOFT, false);
        a.right(text("history.factor"), 209, 16, SOFT, false);
        a.right(text("history.score"), 244, 16, SOFT, false);
        best.ifPresent(entry -> {
            a.best(row == BEST);
            a.label(text("history.best"), 12, 31, 0xFFA66600);
            line(a, entry.run(), 31, INK, 0xFF8E681C, row == BEST ? GREEN : 0xFFA86200);
        });
        a.well(7, 48, 242, 162, 0xFFECF0EA);
        a.g.fill(8, 48, 248, 49, 0xFF9EA49C);
        for (int i = 0; i < last.size(); i++) {
            Entry entry = last.get(i);
            int y = 49 + i * 16;
            boolean on = row == i, hover = a.over(8, y, 240, 16);
            if (on || hover)
                a.pill(8, y, 240, 16, on, true);
            else if (i % 2 == 1)
                a.g.fill(9, y, 247, y + 16, 0xFFE4E8E2);
            int soft = on ? GREEN : SOFT;
            a.label(Component.literal(DATE.format(Instant.ofEpochMilli(entry.time()))), 12, y + 4, soft);
            int score = on || hover ? GREEN : entry.run().results().size() < CupDraw.COUNT ? RED : INK;
            line(a, entry.run(), y + 4, on ? GREEN : INK, soft, score);
        }
    }

    private void line(CupArt a, View run, int y, int name, int factor, int score) {
        RaceArt.line(a.g, RaceArt.umaName(run.horse()), 47, y, 55, name);
        for (int i = 0; i < CupDraw.COUNT; i++)
            chip(a, run, i, 106 + i * 14, y - 2);
        a.right(Component.literal(times(run.runFactor())), 209, y, factor, false);
        a.right(Component.literal(Integer.toString(run.score())), 244, y, score, false);
    }

    private void chip(CupArt a, View run, int i, int x, int y) {
        if (i >= run.results().size()) {
            a.chip(x, y, 5);
            return;
        }
        int place = run.results().get(i).place();
        int kind = chipKind(run, i, place);
        a.chip(x, y, kind);
        String number = place == 0 ? "-" : Integer.toString(place);
        a.g.drawString(a.font, number, x + (14 - a.font.width(number)) / 2, y + 2, PLACES[kind], false);
    }

    /** A podium finish keeps its medal even if the cutoff was stricter. */
    private static int chipKind(View run, int i, int place) {
        if (place == 0)
            return 4;
        if (place <= 3)
            return place - 1;
        boolean out = i == run.results().size() - 1 && run.settings().rules().stream().anyMatch(rule -> rule.endsRun(place));
        return out ? 4 : 3;
    }

    private void details(CupArt a, Entry entry) {
        View run = entry.run();
        CupDraw settings = run.settings();
        Component time = Component.literal(dateTime(entry));
        a.right(time, RX + 125, 20, SOFT, false);
        RaceArt.line(a.g, RaceArt.umaName(run.horse()), RX + 9, 20, Math.min(58, 112 - a.font.width(time)), INK);
        grounds(a, settings);
        outcome(a, run);
        a.board(RX, settings, run.runFactor());
        Component grade = RaceArt.grade(settings.level());
        a.label(grade, RX + 56, 90, RaceArt.gradeColor(grade));
        a.label(text("history.total"), RX + 14, 134, 0xFFB0BAAE);
        a.right(text("points", run.score()), RX + 120, 134, best.filter(entry::equals).isPresent() ? GOLD : WHITE, true);
        if (settings.rules().isEmpty())
            a.center(text("history.no_rules"), RX + 8, 166, 118, FAINT, false);
        else
            a.historyRules(RX + 12, settings.rules());
    }

    private void grounds(CupArt a, CupDraw settings) {
        boolean hidden = settings.hidden();
        Component tag = text(hidden ? "closed" : "open");
        int width = a.font.width(tag) + 8;
        int end = RX + 122 - width;
        RaceArt.roundBox(a.g, end, 39, width, 11, hidden ? 0xFFE8F4CE : 0xFFE4E8E2, hidden ? 0xFF86B23E : 0xFFACB2AA);
        a.center(tag, end, 41, width, hidden ? GREEN : SOFT, false);
        int x = RX + 12;
        int room = (end - x) / settings.surfaces().size() - 19;
        for (Surface surface : settings.surfaces()) {
            a.g.blit(RaceTicketCardClient.TEX, x, 39, surface.ordinal() * 16, 108, 13, 11);
            Component name = text("surface." + key(surface));
            a.compact(name, x + 16, 41, room, INK, false);
            x += 19 + Math.min(room, a.font.width(name));
        }
    }

    private void outcome(CupArt a, View run) {
        CupDraw settings = run.settings();
        int count = run.results().size();
        long wins = run.results().stream().filter(result -> result.place() == 1).count();
        boolean early = count < CupDraw.COUNT;
        Component result = early ? text("history.out", count) : wins == CupDraw.COUNT ? text("history.perfect") : text("history.wins", wins);
        int color = early ? RED : wins == CupDraw.COUNT ? 0xFFB06C00 : wins >= 3 ? GREEN : SOFT;
        a.right(result, RX + 122, 54, color, false);
        Component distances = settings.distances().isEmpty() ? Component.literal(settings.from() + "～" + settings.to() + " m")
                : names(settings.distances());
        RaceArt.line(a.g, distances, RX + 12, 54, 107 - a.font.width(result), SOFT);
    }

    private void empty(CupArt a) {
        a.well(14, 26, 228, 178, 0xFFECEFEA);
        a.piece(114, 72, 436, 480, 28, 28);
        a.cup(120, 78);
        a.center(text("history.empty"), 14, 110, 228, INK, false);
        a.center(text("history.saved"), 14, 125, 228, SOFT, false);
        a.center(text("history.kept"), 14, 138, 228, FAINT, false);
    }

    private void noSelection(CupArt a) {
        a.center(text("history.none"), RX, 20, 134, FAINT, false);
        a.center(text("history.ground"), RX, 47, 134, FAINT, false);
        muted(a, "range.label", 78);
        muted(a, "strength", 90);
        muted(a, "rules", 102);
        a.g.fill(RX + 13, 114, RX + 121, 115, 0xFF4C544A);
        muted(a, "factor", 120);
        a.label(text("history.total"), RX + 14, 134, MUTED);
        a.right(text("points", "—"), RX + 120, 134, MUTED, false);
        a.center(text("history.empty_rules"), RX + 8, 166, 118, FAINT, false);
    }

    private void muted(CupArt a, String key, int y) {
        a.label(text(key), RX + 14, y, MUTED);
        a.right(Component.literal("—"), RX + 120, y, MUTED, false);
    }
}
