package net.tracen.umapyoi.client.race;

import java.util.List;

import javax.annotation.ParametersAreNonnullByDefault;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.client.race.RaceWords.Piece;
import net.tracen.umapyoi.race.RaceMeetingClient;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.race.RaceSayPayload;
import net.tracen.umapyoi.race.RaceTalkPayload;

/** What the commentator says, under the plate at the top. Loud lines, the ones not to miss, are on gold. */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceSubtitle implements LayeredDraw.Layer {
    public static final RaceSubtitle INSTANCE = new RaceSubtitle();
    private static final int Y = RacePlate.Y + RacePlate.H + 3, PAD = 10, CHIP = 11, BEFORE_CHIP = 2, GAP = 3;
    private static final int IN_MS = 150, STAY_MS = 4000, OUT_MS = 250;

    private RaceSubtitle() {
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        CustomPacketPayload line = RaceSayPayload.latest();
        if (line == null)
            return;
        long age = Util.getMillis() - RaceSayPayload.shownAt();
        Minecraft minecraft = Minecraft.getInstance();
        int stay = line instanceof RaceTalkPayload talk ? talk.ticks() * 50 - OUT_MS : STAY_MS;
        if (age >= stay + OUT_MS || !RacePlate.showing(minecraft))
            return;
        RaceMeetingPayload held = RaceMeetingClient.current();
        if (held == null)
            return;
        List<Piece> pieces = RaceWords.words(line, held);
        if (pieces.isEmpty())
            return;

        Font font = minecraft.font;
        int[] x = new int[pieces.size()], chip = new int[pieces.size()];
        int w = PAD;
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            if (piece.gate() != 0 && i > 0)
                w += BEFORE_CHIP;
            x[i] = w;
            if (piece.gate() != 0) {
                chip[i] = Math.max(CHIP, font.width(String.valueOf(piece.gate())) + 4);
                w += chip[i] + GAP;
            }
            w += font.width(piece.text());
        }
        w += PAD;
        float in = RaceFlowArt.easeOut(age, IN_MS);
        float alpha = age < stay ? in : 1 - (age - stay) / (float) OUT_MS;
        float scale = Math.min(1, (graphics.guiWidth() - 20f) / w);
        graphics.pose().pushPose();
        // Below the result card while that is there.
        int top = Mth.lerpInt(RaceResultCard.INSTANCE.in(), Y, RaceResultCard.BOTTOM + 3);
        graphics.pose().translate((graphics.guiWidth() - w * scale) / 2, top - Math.round(4 * (1 - in)), 0);
        graphics.pose().scale(scale, scale, 1);

        boolean loud = line instanceof RaceSayPayload say && say.loud();
        int h = loud ? 19 : 17, y = loud ? 6 : 5;
        graphics.fill(0, 0, w, h, RaceFlowArt.faded(loud ? 0xD2462800 : 0xAA0C1016, alpha));
        if (loud) {
            int edge = RaceFlowArt.faded(0xFFFFD654, alpha);
            graphics.fill(0, 0, w, 1, edge);
            graphics.fill(0, h - 1, w, h, edge);
        }
        int field = held.rows().size();
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            boolean name = piece.gate() != 0;
            if (name)
                RaceArt.chip(graphics, x[i], y - 1, chip[i], CHIP, piece.gate(), field, false, alpha);
            int color = loud && !name ? 0xFFFFECAA : RaceFlowArt.WHITE;
            if (i == 0 && line instanceof RaceTalkPayload talk)
                color = talk.kind().equals("add") ? 0xFF9AD8F7 : 0xFFFFCB6B;
            RaceFlowArt.text(graphics, piece.text(), x[i] + (name ? chip[i] + GAP : 0), y, RaceFlowArt.faded(color, alpha), true);
        }
        graphics.pose().popPose();
    }
}
