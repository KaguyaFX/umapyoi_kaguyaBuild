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
import net.tracen.umapyoi.race.RacePlatePayload;
import net.tracen.umapyoi.race.RaceWorld;
import net.tracen.umapyoi.utils.RaceRanking;

/** The plate at the top of the screen in the race world: the race, what's going on, and a bar. */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RacePlate implements LayeredDraw.Layer {
    public static final RacePlate INSTANCE = new RacePlate();
    static final int Y = 4, H = 22;
    private static final int MIN_W = 148, SLIDE_MS = 250, RESIZE_MS = 150;
    /** The width as drawn, easing towards what the text needs. */
    private float shownW = -1;
    private long lastFrame;

    private RacePlate() {
    }

    static boolean showing(Minecraft minecraft) {
        return !minecraft.options.hideGui && minecraft.player != null && RacePlatePayload.latest().shown()
                && RaceWorld.isRaceWorld(minecraft.player.level());
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!showing(minecraft))
            return;
        RacePlatePayload plate = RacePlatePayload.latest();
        Font font = minecraft.font;
        RaceRanking[] rankings = RaceRanking.values();
        int nameColor = RaceFlowArt.gradeColor(rankings[Mth.clamp(plate.ranking(), 0, rankings.length - 1)]);
        Component name = plate.name();
        int maxW = Math.max(MIN_W, graphics.guiWidth() - 180);
        Component status = RaceFlowArt.fit(plate.status(), Math.max(20, maxW - 20 - 9 - font.width(name) - 3));
        int group = 5 + 4 + font.width(name) + 3 + font.width(status);
        int target = Mth.clamp(RaceFlowArt.even(group + 20), MIN_W, maxW);
        long now = Util.getMillis();
        shownW = shownW < 0 || now - RacePlatePayload.shownAt() < SLIDE_MS ? target
                : shownW + (target - shownW) * Mth.clamp((now - lastFrame) / (float) RESIZE_MS, 0, 1);
        lastFrame = now;
        int w = RaceFlowArt.even(Math.round(shownW));
        float in = RaceFlowArt.easeOut(Util.getMillis() - RacePlatePayload.shownAt(), SLIDE_MS);
        int x = (graphics.guiWidth() - w) / 2, y = Y - Math.round(10 * (1 - in));

        RaceFlowArt.fade(in);
        RaceFlowArt.strip(graphics, x, y, w, 44, H, 0, 12, 12, 16, 28, 12);
        int fill = Math.round((w - 12) * Mth.clamp(plate.progress(), 0, 1));
        int color = Mth.clamp(plate.color(), 0, 3);
        for (int at = 0; at < fill; at += 32)
            RaceFlowArt.blit(graphics, RaceFlowArt.HUD, x + 6 + at, y + 17, 44, 44 + 4 * color, Math.min(32, fill - at), 2);
        int start = x + (w - group) / 2;
        RaceFlowArt.blit(graphics, RaceFlowArt.HUD, start, y + 6, 80 + 6 * color, 44, 5, 5);
        RaceFlowArt.opaque();
        RaceFlowArt.text(graphics, name, start + 9, y + 5, RaceFlowArt.faded(nameColor, in), true);
        RaceFlowArt.text(graphics, status, start + 9 + font.width(name) + 3, y + 5, RaceFlowArt.faded(RaceFlowArt.WHITE, in), true);
    }
}
