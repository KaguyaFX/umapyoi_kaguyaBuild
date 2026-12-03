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
import net.tracen.umapyoi.race.RaceCardPayload;

/** The banner when a three-year career starts or ends: once in a career, so a little more than a card. */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceBanner implements LayeredDraw.Layer {
    public static final RaceBanner INSTANCE = new RaceBanner();
    private static final int H = 34, Y = 40, IN_MS = 400, STAY_MS = 5500, OUT_MS = 400;

    private RaceCardPayload banner;
    private long since;

    private RaceBanner() {
    }

    public static void show(RaceCardPayload payload) {
        INSTANCE.banner = payload;
        INSTANCE.since = Util.getMillis();
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (banner == null || minecraft.options.hideGui)
            return;
        long age = Util.getMillis() - since;
        if (age > IN_MS + STAY_MS + OUT_MS) {
            banner = null;
            return;
        }
        float in = age < IN_MS + STAY_MS ? RaceFlowArt.easeOut(age, IN_MS) : 1 - Mth.clamp((age - IN_MS - STAY_MS) / (float) OUT_MS, 0, 1);
        boolean end = banner.kind() == RaceCardPayload.CAREER_END;
        Font font = minecraft.font;
        int maxW = Math.min(310, graphics.guiWidth() - 24);
        Component line1 = RaceFlowArt.fit(banner.title(), maxW - 24);
        Component line2 = RaceFlowArt.fit(banner.sub(), maxW - 24);
        int w = Mth.clamp(RaceFlowArt.even(Math.max(font.width(line1), font.width(line2)) + 36), Math.min(188, maxW), maxW);
        int x = (graphics.guiWidth() - w) / 2, y = Y - Math.round(8 * (1 - in));
        int u = end ? 156 : 104;
        RaceFlowArt.fade(in);
        RaceFlowArt.strip(graphics, x, y, w, 120, H, u, 16, u + 16, 16, u + 32, 16);
        RaceFlowArt.opaque();
        int cx = x + w / 2;
        RaceFlowArt.text(graphics, line1, cx - font.width(line1) / 2, y + 8, RaceFlowArt.faded(end ? 0xFFFFEC8E : RaceFlowArt.WHITE, in), true);
        RaceFlowArt.text(graphics, line2, cx - font.width(line2) / 2, y + 20, RaceFlowArt.faded(end ? 0xFFECE4C4 : 0xFFB2E4FF, in), true);
    }
}
