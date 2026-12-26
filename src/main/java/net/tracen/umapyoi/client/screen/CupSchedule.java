package net.tracen.umapyoi.client.screen;

import static net.tracen.umapyoi.client.screen.CupArt.*;

import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.client.race.RaceArt;
import net.tracen.umapyoi.client.race.RaceFlowArt;
import net.tracen.umapyoi.client.tooltip.RaceTicketCardClient;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.CupActionPayload.Action;
import net.tracen.umapyoi.race.CupCondition;
import net.tracen.umapyoi.race.CupDraw;
import net.tracen.umapyoi.race.CupHistoryPayload.Entry;
import net.tracen.umapyoi.race.CupViewPayload;
import net.tracen.umapyoi.race.CupViewPayload.Leg;
import net.tracen.umapyoi.race.CupViewPayload.Result;
import net.tracen.umapyoi.race.CupViewPayload.View;

/** The five races of one circuit, including the cards still face down. */
final class CupSchedule {
    private static final int CARD_Y = 42, CARD_W = 73, CARD_H = 122;
    private static final int BUTTON_X = 297, NEXT_Y = 172, BACK_Y = 202;
    private final View run;
    private final int score, best;
    private final boolean busy, reviewing;
    private final Optional<Component> notice;
    private final Component title;
    private long confirmUntil;
    private int rulesEnd;
    private int openX = Integer.MIN_VALUE, openY;
    private boolean moved;

    CupSchedule(CupViewPayload view) {
        this.run = view.run().orElseThrow();
        this.score = run.score();
        this.best = view.best();
        this.busy = view.busy();
        this.notice = view.notice();
        this.reviewing = false;
        this.title = text(run.over() ? "results" : "machine");
    }

    CupSchedule(Entry entry) {
        this.run = entry.run();
        this.score = run.score();
        this.best = 0;
        this.busy = false;
        this.notice = Optional.empty();
        this.reviewing = true;
        this.title = text("history.title").append(" · ").append(CupHistory.dateTime(entry));
    }

    private boolean confirming() {
        return Util.getMillis() < confirmUntil;
    }

    @Nullable
    private Component blocked() {
        if (run.over())
            return null;
        if (busy)
            return text("busy");
        ItemStack soul = UmapyoiAPI.getUmaSoul(Minecraft.getInstance().player);
        if (!Integer.valueOf(run.id()).equals(soul.get(DataComponentsTypeRegistry.CUP_RUN)))
            return text("wrong_soul", RaceArt.umaName(run.horse()));
        return null;
    }

    boolean click(CupScreen screen, double x, double y) {
        if (reviewing) {
            if (!in(x, y, BUTTON_X, BACK_Y, 94, 19))
                return false;
            screen.backToHistory();
            return true;
        }
        if (in(x, y, BUTTON_X, NEXT_Y, 94, 26) && blocked() == null)
            screen.send(run.over() ? Action.START : Action.NEXT);
        else if (in(x, y, BUTTON_X, BACK_Y, 94, 19)) {
            if (run.over())
                screen.send(Action.CLOSE);
            else if (confirming())
                screen.send(Action.ABANDON);
            else
                confirmUntil = Util.getMillis() + 3000;
        } else
            return false;
        return true;
    }

    /** The mouse stands in the middle of a new screen, on a card: it only counts once it has been moved. */
    private void watch(CupArt a) {
        if (openX == Integer.MIN_VALUE) {
            openX = a.mouseX;
            openY = a.mouseY;
        }
        moved |= a.mouseX != openX || a.mouseY != openY;
    }

    void render(CupArt a, boolean pending) {
        watch(a);
        a.piece(0, 0, 0, 224, 400, 232);
        a.center(title, 0, 3, 400, WHITE, true);
        RaceArt.line(a.g, RaceArt.umaName(run.horse()), 15, 23, 36, WHITE, true);
        a.g.fill(53, 21, 54, 33, 0xFF626A60);
        String factor = total(run.runFactor());
        Component status = run.over() ? text(run.results().size() == CupDraw.COUNT ? "finished" : "knocked_out", factor) : text("so_far", factor, score);
        a.right(status, 385, 23, run.over() ? LIME : GOLD, true);
        CupDraw settings = run.settings();
        rulesEnd = a.summary(59, 19, 380 - a.font.width(status), settings.rules(), true, settings.hidden());

        int selected = run.over() ? -1 : run.results().size();
        for (int i = 0; i < CupDraw.COUNT; i++) {
            int x = 10 + i * 77;
            boolean next = !run.over() && i == run.results().size();
            boolean done = run.over() || i < run.results().size();
            a.card(x, CARD_Y, next, done, run.legs().get(i).isEmpty());
            if (run.legs().get(i).isPresent())
                face(a, x, i, run.legs().get(i).get(), done, next);
            else
                back(a, x, i, next);
            if (moved && a.over(x, CARD_Y, CARD_W, CARD_H))
                selected = i;
        }
        if (selected == -1)
            results(a);
        else
            details(a, selected);

        if (reviewing) {
            a.button(BUTTON_X, BACK_Y, BACK, text("history.back"), true);
            return;
        }
        Component enter = run.over() ? text("again") : text("join", run.results().size() + 1);
        a.button(BUTTON_X, NEXT_Y, NEXT, enter, !pending && blocked() == null);
        a.button(BUTTON_X, BACK_Y, BACK, text(run.over() ? "back" : confirming() ? "sure" : "drop"), !pending);
    }

    void tooltip(CupArt a, int mouseX, int mouseY) {
        if (!reviewing && a.over(BUTTON_X, NEXT_Y, 94, 26)) {
            Component problem = blocked();
            if (problem != null)
                a.g.renderTooltip(a.font, problem, mouseX, mouseY);
        } else if (a.over(59, 17, rulesEnd - 59, 20))
            a.tooltip(run.settings(), mouseX, mouseY);
    }

    private void back(CupArt a, int x, int index, boolean next) {
        number(a, x, index);
        if (run.over())
            a.right(text("unrun"), x + 68, CARD_Y + 108, SOFT, false);
        else if (next)
            a.center(text("next_card"), x, CARD_Y + 108, CARD_W, GREEN, false);
    }

    private static void number(CupArt a, int x, int index) {
        a.g.fill(x + 60, CARD_Y + 3, x + 70, CARD_Y + 13, 0xAF181C20);
        a.center(Component.literal(String.valueOf(index + 1)), x + 60, CARD_Y + 4, 10, WHITE, true);
    }

    private void face(CupArt a, int x, int index, Leg leg, boolean done, boolean next) {
        int y = CARD_Y;
        a.g.blit(RaceSelectTabs.TEXTURE, x + 1, y + 1, 44 + 160 * leg.surface().ordinal(), 310 + 30 * leg.weather().ordinal(),
                71, 26, RaceCustomScreen.TEX, RaceCustomScreen.TEX);
        a.g.blit(RaceTicketCardClient.TEX, x + 3, y + 3, leg.ranking().ordinal() * 24, 72, 23, 11);
        number(a, x, index);
        a.center(RaceArt.raceName(leg.race()), x + 3, y + 30, 67, done ? SOFT : INK, false);
        String meters = " · " + RaceArt.meters(leg.meters());
        Component field = RaceFlowArt.fit(RaceArt.field(leg.field()), 67 - a.font.width(meters));
        a.center(field.copy().append(meters), x + 3, y + 41, 67, SOFT, false);
        a.right(text("rival"), x + 36, y + 52, FAINT, false);
        Component grade = RaceArt.grade(leg.level());
        a.label(grade, x + 38, y + 52, RaceArt.gradeColor(grade));
        a.g.fill(x + 6, y + 63, x + 67, y + 64, 0xFFDADED8);
        for (int i = 0; i < Math.min(2, leg.conditions().size()); i++) {
            Component label = leg.conditions().get(i).title();
            int top = y + 67 + i * 14;
            if (done)
                a.coloredTag(x + 4, top, 65, label, 0xFFE8E6EC, 0xFFB6B2BE, 0xFF726C7E);
            else if (next)
                a.tag(x + 4, top, 65, 0, label, 0xFF522E84);
            else
                a.coloredTag(x + 4, top, 65, label, 0xFFF5F0FC, 0xFFB49ED2, 0xFF60408C);
        }
        if (index < run.results().size())
            result(a, x, run.results().get(index));
        else if (done)
            a.right(text("unrun"), x + 68, y + 108, SOFT, false);
        else if (next)
            a.center(text("next_card"), x, y + 108, CARD_W, GREEN, false);
    }

    private void result(CupArt a, int x, Result result) {
        int n = result.place() - 1;
        if (n >= 0)
            RaceFlowArt.blit(a.g, RaceFlowArt.HUD, x + 4, CARD_Y + 98, n % 6 * 24, 164 + n / 6 * 22, 24, 22);
        Component points = n < 0 ? text("dnf") : text("points", result.points());
        int width = n < 0 ? 64 : 40;
        a.compact(points, x + 68 - Math.min(width, a.font.width(points)), CARD_Y + 108, width, n == 0 ? 0xFFBA7608 : INK, false);
    }

    private void details(CupArt a, int index) {
        boolean crowded = notice.isPresent() && run.legs().get(index).filter(leg -> leg.conditions().size() == 2).isPresent();
        int divider = crowded ? 185 : 187;
        a.g.fill(15, divider, 285, divider + 1, 0xFFCED4CA);
        if (run.legs().get(index).isEmpty()) {
            a.label(text("detail", index + 1, text("face_down")), 16, 176, INK);
            a.right(hidden(), 284, 176, GREEN, false);
            a.label(text("face_down.note"), 16, 196, SOFT);
        } else {
            Leg leg = run.legs().get(index).get();
            Component course = text("course", RaceArt.field(leg.field()), surface(leg.surface()), leg.meters(), RaceArt.grade(leg.level()));
            a.right(course, 284, 176, SOFT, false);
            RaceArt.line(a.g, text("detail", index + 1, RaceArt.raceName(leg.race())), 16, 176, 264 - a.font.width(course), INK);
            for (int i = 0; i < Math.min(2, leg.conditions().size()); i++) {
                CupCondition rule = leg.conditions().get(i);
                int y = crowded ? 187 + 12 * i : 191 + 15 * i;
                int w = a.font.width(rule.title()) + 12;
                a.tag(16, y, w, 0, rule.title(), 0xFF522E84);
                RaceArt.line(a.g, rule.description(), 20 + w, y + 2, 264 - w, INK);
            }
        }
        notice.ifPresent(message -> RaceArt.line(a.g, message, 16, 212, 268, RED));
    }

    private void results(CupArt a) {
        a.groove(9, 170, 282, 53, true);
        a.g.fill(10, 171, 290, 222, 0xFF323631);
        a.label(text("final"), 19, 177, 0xFFB8C2B6);
        a.g.pose().pushPose();
        a.g.pose().translate(19, 190, 0);
        a.g.pose().scale(3, 3, 1);
        a.g.drawString(a.font, Integer.toString(score), 0, 0, GOLD, true);
        a.g.pose().popPose();

        int x = Math.max(123, 23 + 3 * a.font.width(Integer.toString(score)));
        if (!reviewing && run.record()) {
            Component record = text("record");
            a.coloredTag(x, notice.isPresent() ? 175 : 188, a.font.width(record) + 8,
                    record, 0xFF942A26, 0xFFF68476, 0xFFFFF2E0);
        }
        long firsts = run.results().stream().filter(r -> r.place() == 1).count();
        long seconds = run.results().stream().filter(r -> r.place() == 2).count();
        Component wins = text("wins", firsts, seconds);
        Component line = best > 0 ? text("before", best).append("  ·  ").append(wins) : wins;
        a.compact(line, x, notice.isPresent() ? 191 : 204, 285 - x, LIME, true);
        notice.ifPresent(message -> RaceArt.line(a.g, message, x, 207, 285 - x, RED));
    }
}
