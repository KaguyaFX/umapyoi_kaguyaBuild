package net.tracen.umapyoi.client.race;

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
import net.tracen.umapyoi.client.RaceStart;

/**
 * In the stall: keep still, with a lamp for each move one may still make; then how long one took to get
 * out once the gates opened.
 */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceGateCard implements LayeredDraw.Layer {
    public static final RaceGateCard INSTANCE = new RaceGateCard();
    private static final int H = 32, Y = 36, MIN_W = 180, IN_MS = 220;
    private static final int PILL_H = 16, PILL_STAY_MS = 2200, PILL_OUT_MS = 250;
    private static final int GREEN = 0, YELLOW = 1, RED = 2, OFF = 3;

    private long stillSince;
    private Component pill = Component.empty();
    private boolean late;
    private long pillSince = -1;

    private RaceGateCard() {
    }

    /** The runner was called to keep still. */
    public static void still() {
        INSTANCE.stillSince = Util.getMillis();
        INSTANCE.pillSince = -1;
    }

    /** Off: the time out of the stall. */
    public static void out(Component text, boolean late) {
        INSTANCE.pill = text;
        INSTANCE.late = late;
        INSTANCE.pillSince = Util.getMillis();
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null)
            return;
        if (RaceStart.waiting())
            card(graphics, minecraft.font);
        else if (pillSince >= 0)
            pill(graphics, minecraft.font);
    }

    private void card(GuiGraphics graphics, Font font) {
        int allowed = RaceStart.allowedFidgets(), fidgets = RaceStart.fidgets();
        int left = allowed - fidgets;
        Component main;
        int mainColor;
        if (fidgets == 0) {
            main = Component.translatable("umapyoi.race.start.settled");
            mainColor = RaceFlowArt.WHITE;
        } else if (left > 0) {
            main = Component.translatable("umapyoi.race.start.fidget", left);
            mainColor = RaceFlowArt.GOLD;
        } else if (left == 0) {
            main = Component.translatable("umapyoi.race.start.fidget_last");
            mainColor = 0xFFFFAA00;
        } else {
            main = Component.translatable("umapyoi.race.start.fidget_late");
            mainColor = RaceFlowArt.BAD;
        }
        Component sub = Component.translatable("umapyoi.race.start.still");
        // One lamp per move left, and one for the last warning: they go out one by one.
        int lamps = Mth.clamp(allowed + 1, 1, 5);
        int lampW = 12 * lamps + 6;
        int w = Mth.clamp(RaceFlowArt.even(8 + Math.max(font.width(main), font.width(sub)) + 8 + lampW), MIN_W, graphics.guiWidth() - 20);
        main = RaceFlowArt.fit(main, w - 16 - lampW);
        sub = RaceFlowArt.fit(sub, w - 16 - lampW);
        float in = RaceFlowArt.easeOut(Util.getMillis() - stillSince, IN_MS);
        int x = (graphics.guiWidth() - w) / 2, y = Y - Math.round(8 * (1 - in));
        RaceFlowArt.fade(in);
        RaceFlowArt.strip(graphics, x, y, w, 68, H, 0, 12, 12, 16, 28, 12);
        int lit = fidgets == 0 ? lamps : Math.max(0, lamps - fidgets);
        for (int i = 0; i < lamps; i++) {
            int lamp = fidgets == 0 ? GREEN : left < 0 ? RED : i < lit ? (lit == 1 ? RED : YELLOW) : OFF;
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, x + w - 6 - 12 * (lamps - i), y + 12, 44 + 10 * lamp, 70, 9, 9);
        }
        RaceFlowArt.opaque();
        RaceFlowArt.text(graphics, main, x + 8, y + 6, RaceFlowArt.faded(mainColor, in), true);
        RaceFlowArt.text(graphics, sub, x + 8, y + 18, RaceFlowArt.faded(RaceFlowArt.SOFT, in), true);
    }

    private void pill(GuiGraphics graphics, Font font) {
        long age = Util.getMillis() - pillSince;
        if (age > PILL_STAY_MS + PILL_OUT_MS) {
            pillSince = -1;
            return;
        }
        float in = age < PILL_STAY_MS ? 1 : 1 - (age - PILL_STAY_MS) / (float) PILL_OUT_MS;
        int w = RaceFlowArt.even(font.width(pill) + 20);
        int x = (graphics.guiWidth() - w) / 2, y = Y - Math.round(6 * (1 - in));
        int u = late ? 124 : 88;
        RaceFlowArt.fade(in);
        RaceFlowArt.strip(graphics, x, y, w, 70, PILL_H, u, 8, u + 8, 16, u + 24, 8);
        RaceFlowArt.opaque();
        RaceFlowArt.text(graphics, pill, x + (w - font.width(pill)) / 2, y + 4, RaceFlowArt.faded(late ? RaceFlowArt.BAD : 0xFFB8F070, in), true);
    }
}
