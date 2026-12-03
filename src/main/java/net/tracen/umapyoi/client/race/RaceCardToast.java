package net.tracen.umapyoi.client.race;

import javax.annotation.ParametersAreNonnullByDefault;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.client.key.SkillKeyMapping;
import net.tracen.umapyoi.race.RaceCardPayload;
import net.tracen.umapyoi.race.RacePlatePayload;
import net.tracen.umapyoi.race.RaceWorld;
import net.tracen.umapyoi.utils.RaceRanking;

/**
 * A race flow card in Minecraft's own toast queue, so it never lands on top of an advancement. The queue
 * slides it in from the right and out again.
 */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceCardToast implements Toast {
    /** Gap to the screen's edge, above and to the right. */
    private static final int EDGE = 6;
    private static final int MIN_W = 160, MAX_W = 260;

    private final RaceCardPayload card;
    private final boolean major;
    private final Component title;
    private final Component sub;
    private final int titleColor;
    private final long millis;
    private final int w, h;
    /** Gap above: more on a narrow screen in the race world, to clear the plate at the top. */
    private final int top;

    private RaceCardToast(RaceCardPayload card) {
        this.card = card;
        this.major = card.kind() == RaceCardPayload.MAJOR;
        this.h = major ? 40 : 36;
        RaceRanking[] rankings = RaceRanking.values();
        RaceRanking ranking = rankings[Mth.clamp(card.ranking(), 0, rankings.length - 1)];
        boolean race = card.kind() == RaceCardPayload.RACE || major;
        boolean named = card.ranking() >= 0;
        Component name = Component.empty().append(RaceArt.tier(ranking)).append(" ").append(card.title()).withColor(RaceFlowArt.gradeColor(ranking));
        if (card.kind() == RaceCardPayload.RACE) {
            this.title = Component.translatable("umapyoi.notice.open", name);
        } else if (named && (card.kind() == RaceCardPayload.MEETING || card.kind() == RaceCardPayload.BAD)) {
            this.title = name;
        } else if (major) {
            this.title = Component.translatable("umapyoi.notice.major", card.title());
        } else {
            this.title = card.title();
        }
        this.titleColor = major ? RaceFlowArt.GOLD : card.kind() == RaceCardPayload.WHIM_FAILED ? RaceFlowArt.BAD : RaceFlowArt.WHITE;
        Minecraft minecraft = Minecraft.getInstance();
        boolean plate = minecraft.player != null && RaceWorld.isRaceWorld(minecraft.player.level()) && RacePlatePayload.latest().shown();
        this.top = plate && minecraft.getWindow().getGuiScaledWidth() < 480 ? 30 : EDGE;
        this.millis = switch (card.kind()) {
            case RaceCardPayload.RACE -> 6000;
            case RaceCardPayload.MAJOR -> 8000;
            case RaceCardPayload.WHIM_DONE, RaceCardPayload.WHIM_FAILED -> 4500;
            default -> 5000;
        };
        Font font = RaceFlowArt.font();
        int text = textX();
        int hint = race ? keyWidth() + 3 + font.width(Component.translatable("umapyoi.notice.join")) + 8 : 0;
        int want = Math.max(text + font.width(title) + 10, text + font.width(card.sub()) + (hint > 0 ? hint + 4 : 10));
        this.w = Mth.clamp(RaceFlowArt.even(want), MIN_W, MAX_W);
        this.sub = RaceFlowArt.fit(card.sub(), w - text - (hint > 0 ? hint + 4 : 10));
    }

    public static void show(RaceCardPayload card) {
        Minecraft.getInstance().getToasts().addToast(new RaceCardToast(card));
    }

    private int textX() {
        return major ? 26 : 28;
    }

    private static Component keyName() {
        return SkillKeyMapping.KEY_RACE_JOIN.getTranslatedKeyMessage();
    }

    private static int keyWidth() {
        int name = RaceFlowArt.font().width(keyName());
        return name <= 9 ? 13 : 8 + RaceFlowArt.even(name + 2);
    }

    @Override
    public int width() {
        return w + EDGE;
    }

    @Override
    public int height() {
        return h + top;
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent toasts, long time) {
        Visibility visibility = time >= millis * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
        if (RaceCallFade.darkness() > 0.05F)
            return visibility;
        int y = top;
        if (major)
            RaceFlowArt.strip(graphics, 0, y, w, 0, h, 56, 24, 80, 16, 96, 12);
        else
            RaceFlowArt.strip(graphics, 0, y, w, 0, h, 0, 24, 24, 16, 40, 12);
        int icon = switch (card.kind()) {
            case RaceCardPayload.MAJOR -> 1;
            case RaceCardPayload.BET -> 2;
            case RaceCardPayload.MAIL -> 3;
            case RaceCardPayload.WHIM_DONE -> 4;
            case RaceCardPayload.WHIM_FAILED, RaceCardPayload.BAD -> 5;
            default -> 0;
        };
        if (!major)
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, 3, y + 4, 148 + 4 * icon, 18, 3, 28);
        RaceFlowArt.blit(graphics, RaceFlowArt.HUD, major ? 6 : 8, y + (major ? 12 : 10), 112 + 16 * icon, 0, 16, 16);
        Font font = RaceFlowArt.font();
        int x = textX();
        RaceFlowArt.text(graphics, RaceFlowArt.fit(title, w - x - 8), x, y + (major ? 8 : 7), titleColor, true);
        RaceFlowArt.text(graphics, sub, x, y + (major ? 23 : 21), card.kind() == RaceCardPayload.BAD ? RaceFlowArt.BAD : RaceFlowArt.SOFT, true);
        if (card.kind() == RaceCardPayload.RACE || major) {
            Component prompt = Component.translatable("umapyoi.notice.join");
            int kw = keyWidth();
            int kx = w - kw - 3 - font.width(prompt) - 8, ky = y + h - 15;
            if (kw == 13) {
                RaceFlowArt.blit(graphics, RaceFlowArt.HUD, kx, ky, 112, 20, 13, 11);
            } else {
                RaceFlowArt.blit(graphics, RaceFlowArt.HUD, kx, ky, 128, 20, 4, 11);
                for (int at = 4; at < kw - 4; at += 6)
                    RaceFlowArt.blit(graphics, RaceFlowArt.HUD, kx + at, ky, 132, 20, Math.min(6, kw - 4 - at), 11);
                RaceFlowArt.blit(graphics, RaceFlowArt.HUD, kx + kw - 4, ky, 138, 20, 4, 11);
            }
            RaceFlowArt.text(graphics, keyName(), kx + (kw - font.width(keyName())) / 2 + 1, ky + 2, 0xFF303030, false);
            RaceFlowArt.text(graphics, prompt, kx + kw + 3, ky + 2, RaceFlowArt.KEY_TEXT, true);
        }
        return visibility;
    }
}
