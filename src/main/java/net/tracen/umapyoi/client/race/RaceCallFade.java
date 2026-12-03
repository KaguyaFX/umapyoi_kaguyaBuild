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
import net.tracen.umapyoi.utils.RaceRanking;

/**
 * The call to the gates, for those who run: the screen goes dark, 本馬場入場 and the race, and it lights up
 * again at the track. The server moves them while it's dark.
 */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceCallFade implements LayeredDraw.Layer {
    public static final RaceCallFade INSTANCE = new RaceCallFade();
    /** Going dark (as long as the server waits before moving them), staying dark, lighting up. */
    private static final int OUT_MS = 350, HOLD_MS = 900, IN_MS = 450;

    private RaceCardPayload call;
    private long since;

    private RaceCallFade() {
    }

    /** How dark the screen is now, 0 to 1: cards keep out of sight meanwhile (Minecraft draws them over everything). */
    public static float darkness() {
        RaceCallFade fade = INSTANCE;
        if (fade.call == null)
            return 0;
        long age = Util.getMillis() - fade.since;
        if (age > OUT_MS + HOLD_MS + IN_MS)
            return 0;
        float dark = age < OUT_MS ? age / (float) OUT_MS : age < OUT_MS + HOLD_MS ? 1 : 1 - (age - OUT_MS - HOLD_MS) / (float) IN_MS;
        return Mth.clamp(dark, 0, 1);
    }

    public static void start(RaceCardPayload payload) {
        INSTANCE.call = payload;
        INSTANCE.since = Util.getMillis();
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        if (call == null)
            return;
        long age = Util.getMillis() - since;
        if (age > OUT_MS + HOLD_MS + IN_MS) {
            call = null;
            return;
        }
        float dark = darkness();
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(0, 0, w, h, Math.round(dark * 255) << 24);
        // The words come in once it's mostly dark.
        float words = Mth.clamp((dark - 0.5F) * 2, 0, 1);
        if (words > 0) {
            Font font = Minecraft.getInstance().font;
            int cx = w / 2, cy = h / 2;
            RaceFlowArt.fade(words);
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, cx - 54, cy - 24, 104, 112, 40, 3);
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, cx - 12, cy - 26, 104, 102, 24, 7);
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, cx + 14, cy - 24, 148, 112, 40, 3);
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, cx - 40, cy + 23, 104, 112, 40, 3);
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, cx, cy + 23, 148, 112, 40, 3);
            RaceFlowArt.opaque();
            Component title = Component.translatable("umapyoi.call.title");
            RaceFlowArt.text(graphics, title, cx - font.width(title) / 2, cy - 11, RaceFlowArt.faded(0xFFFFF8DC, words), true);
            RaceRanking[] rankings = RaceRanking.values();
            RaceRanking ranking = rankings[Mth.clamp(call.ranking(), 0, rankings.length - 1)];
            Component sub = Component.empty().append(Component.empty().append(RaceArt.tier(ranking)).append(" ").append(call.title())
                    .withColor(RaceFlowArt.gradeColor(ranking))).append("　").append(call.sub());
            sub = RaceFlowArt.fit(sub, w - 24);
            RaceFlowArt.text(graphics, sub, cx - font.width(sub) / 2, cy + 5, RaceFlowArt.faded(0xFFA8D48E, words), true);
        }
        graphics.pose().popPose();
    }
}
