package net.tracen.umapyoi.client.race;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import javax.annotation.ParametersAreNonnullByDefault;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.race.RaceFinishPayload;
import net.tracen.umapyoi.race.RaceMeetingClient;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.race.RaceWorld;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.utils.ClientUtils;
import net.tracen.umapyoi.utils.RaceRanking;

/**
 * The card under the plate when the result is out: one's own place, time and margin; the winner for those who
 * watched; just the time for a lone runner. Worked out here from the meeting's rows.
 */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceResultCard implements LayeredDraw.Layer {
    public static final RaceResultCard INSTANCE = new RaceResultCard();
    static final int H = 54, Y = 36, BOTTOM = Y + H;
    private static final int IN_MS = 300, STAY_MS = 6500, OUT_MS = 300;

    /** Which result was shown last, so each is shown once; and the meeting whose own card came at the line. */
    private String shownFor = "";
    private String ownShownFor = "";
    private long since;
    private Card card;

    private record Card(Component title, int titleColor, Component right, boolean gold, int place, Component line1, Component line2) {
    }

    private RaceResultCard() {
    }

    /** How far it is in: 0 not there, 1 all of it. */
    float in() {
        long age = Util.getMillis() - since;
        return card == null ? 0 : age < IN_MS + STAY_MS ? RaceFlowArt.easeOut(age, IN_MS) : 1 - Mth.clamp((age - IN_MS - STAY_MS) / (float) OUT_MS, 0, 1);
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null)
            return;
        RaceMeetingPayload held = RaceMeetingClient.current();
        String key = held == null || !held.announced() ? "" : key(held);
        if (!key.isEmpty() && !key.equals(shownFor)) {
            shownFor = key;
            // Who ran saw their card at the line already.
            boolean ran = held.rows().stream().anyMatch(row -> RaceArt.mine(row) && row.place() > 0);
            if (!(ran && meeting(held).equals(ownShownFor))) {
                card = RaceWorld.isRaceWorld(minecraft.player.level()) ? make(held) : null;
                since = Util.getMillis();
            }
        }
        if (card == null || minecraft.options.hideGui)
            return;
        long age = Util.getMillis() - since;
        if (age > IN_MS + STAY_MS + OUT_MS) {
            card = null;
            return;
        }
        float in = in();
        draw(graphics, card, in, age < IN_MS + STAY_MS ? -12 * (1 - in) : -6 * (1 - in));
    }

    private static String meeting(RaceMeetingPayload held) {
        return held.race() + "|" + held.applicant();
    }

    /** At the line: one's own card at once. */
    public static void finished(RaceFinishPayload finish) {
        RaceMeetingPayload held = RaceMeetingClient.current();
        Component name;
        int nameColor;
        if (held != null) {
            Race race = ClientUtils.getRaceRegistry().get(held.race());
            name = RaceArt.raceName(held.race());
            nameColor = RaceFlowArt.gradeColor(race == null ? RaceRanking.EX : race.ranking());
            INSTANCE.ownShownFor = meeting(held);
        } else {
            name = Component.translatable("gui.umapyoi.result_card.trial");
            nameColor = RaceFlowArt.WHITE;
        }
        Component time = Component.translatable("gui.umapyoi.result_card.time", clock(finish.time()));
        if (finish.solo()) {
            INSTANCE.show(new Card(name, nameColor, Component.translatable("gui.umapyoi.result_card.trial"), false, 0, time,
                    Component.translatable("gui.umapyoi.result_card.trial_stats", String.format("%.1f", finish.top()), Math.round(finish.stamina() * 100))));
            return;
        }
        Component margin = finish.margin() < 0 ? Component.empty()
                : Component.translatable(finish.place() == 1 ? "gui.umapyoi.result_card.ahead" : "gui.umapyoi.result_card.behind", lengths(finish.margin()));
        INSTANCE.show(new Card(name, nameColor, Component.translatable("gui.umapyoi.result_card.own"), finish.place() == 1, finish.place(), time, margin));
    }

    private void show(Card card) {
        this.card = card;
        this.since = Util.getMillis();
    }

    private static String key(RaceMeetingPayload held) {
        StringBuilder key = new StringBuilder(held.race() + "|" + held.applicant());
        for (RaceMeetingPayload.Row row : held.rows())
            key.append('|').append(row.player()).append(':').append(row.place()).append(':').append(row.time());
        return key.toString();
    }

    private static Card make(RaceMeetingPayload held) {
        Race race = ClientUtils.getRaceRegistry().get(held.race());
        RaceRanking ranking = race == null ? RaceRanking.EX : race.ranking();
        Component name = RaceArt.raceName(held.race());
        int nameColor = RaceFlowArt.gradeColor(ranking);
        List<RaceMeetingPayload.Row> placed = held.rows().stream().filter(row -> row.place() > 0).sorted(Comparator.comparingInt(RaceMeetingPayload.Row::place)).toList();
        Optional<RaceMeetingPayload.Row> mine = held.rows().stream().filter(RaceArt::mine).findFirst();
        if (mine.isPresent()) {
            RaceMeetingPayload.Row row = mine.get();
            if (row.place() <= 0)
                return new Card(name, nameColor, Component.translatable("gui.umapyoi.result_card.own"), false, 0,
                        Component.translatable("umapyoi.race.result.unplaced"), Component.empty());
            Component time = Component.translatable("gui.umapyoi.result_card.time", clock(row.time()));
            if (held.rows().size() == 1)
                return new Card(name, nameColor, Component.translatable("gui.umapyoi.result_card.trial"), false, 0, time,
                        Component.empty().append(RaceArt.surface(held)).append(" " + RaceArt.meters(held.meters())));
            Component margin;
            if (row.place() == 1)
                margin = placed.size() > 1 ? Component.translatable("gui.umapyoi.result_card.ahead", lengths(placed.get(1).time() - row.time())) : Component.empty();
            else
                margin = Component.translatable("gui.umapyoi.result_card.behind", lengths(row.time() - placed.get(Math.min(row.place() - 2, placed.size() - 1)).time()));
            return new Card(name, nameColor, Component.translatable("gui.umapyoi.result_card.own"), row.place() == 1, row.place(), time, margin);
        }
        if (placed.isEmpty())
            return null;
        RaceMeetingPayload.Row winner = placed.getFirst();
        return new Card(name, nameColor, Component.translatable("gui.umapyoi.result_card.watched"), true, 1,
                Component.translatable("umapyoi.meeting.winner", RaceArt.name(winner)), Component.translatable("gui.umapyoi.result_card.time", clock(winner.time())));
    }

    private static String clock(float seconds) {
        int minutes = (int) (seconds / 60);
        return String.format("%d:%04.1f", minutes, seconds - minutes * 60);
    }

    /** A margin in words: a nose, a head, a neck, so many lengths, or a distance. */
    private static Component lengths(double seconds) {
        double lengths = RaceArt.lengths(Math.max(0, seconds));
        Component margin = RaceArt.margin(lengths);
        return RaceArt.counted(lengths) ? Component.translatable("gui.umapyoi.result_card.lengths", margin) : margin;
    }

    private static void draw(GuiGraphics graphics, Card card, float in, float dy) {
        Font font = RaceFlowArt.font();
        int w = RaceFlowArt.even(Math.max(46 + Math.max(font.width(card.line1()), font.width(card.line2())) + 10,
                8 + font.width(card.title()) + 12 + font.width(card.right()) + 8));
        w = Mth.clamp(Math.max(w, 160), 160, graphics.guiWidth() - 20);
        int x = (graphics.guiWidth() - w) / 2, y = Y + Math.round(dy);
        int u = card.gold() ? 52 : 0;
        RaceFlowArt.fade(in);
        RaceFlowArt.strip(graphics, x, y, w, 102, H, u, 16, u + 16, 16, u + 32, 16);
        if (card.place() > 0) {
            int r = Math.min(card.place(), 18) - 1;
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, x + 8, y + 22, (r % 6) * 24, 164 + (r / 6) * 22, 24, 22);
        } else {
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, x + 12, y + 25, 112, 0, 16, 16);
        }
        RaceFlowArt.opaque();
        graphics.fill(x + 38, y + 19, x + 39, y + 49, RaceFlowArt.faded(card.gold() ? 0xFF8A7440 : 0xFF4A525C, in));
        Component right = card.right();
        RaceFlowArt.text(graphics, RaceFlowArt.fit(card.title(), w - 28 - font.width(right)), x + 8, y + 5, RaceFlowArt.faded(card.titleColor(), in), true);
        RaceFlowArt.text(graphics, right, x + w - 8 - font.width(right), y + 5, RaceFlowArt.faded(card.gold() ? RaceFlowArt.GOLD : RaceFlowArt.SOFT, in), true);
        RaceFlowArt.text(graphics, RaceFlowArt.fit(card.line1(), w - 56), x + 46, y + 22, RaceFlowArt.faded(RaceFlowArt.WHITE, in), true);
        RaceFlowArt.text(graphics, RaceFlowArt.fit(card.line2(), w - 56), x + 46, y + 36, RaceFlowArt.faded(card.gold() ? RaceFlowArt.KEY_TEXT : RaceFlowArt.SOFT, in), true);
    }
}
