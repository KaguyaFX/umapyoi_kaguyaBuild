package net.tracen.umapyoi.client.race;

import static net.tracen.umapyoi.client.race.RaceScreenRenderer.*;

import java.util.Arrays;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.race.RaceScreenRenderer.Fitted;
import net.tracen.umapyoi.client.race.RaceScreenRenderer.Painter;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.utils.ClientUtils;

/**
 * A look drawn on a picture of its own: 512 by 256, a texel to a screen pixel, with the same parts in the same places for every
 * country. The flag is at the left of the headers.
 */
abstract class PanelScreen extends ScreenLook {
    private static final int FLAG_W = 39, TITLE_X = 45;

    private final ResourceLocation panels;
    /** How high the dark end of a header is, above the lines under it, and how far down the title stands. */
    private final int endH, titleY;

    PanelScreen(String panels, int endH, int titleY) {
        this.panels = texture(panels);
        this.endH = endH;
        this.titleY = titleY;
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/" + name + ".png");
    }

    final void panel(Painter paint, int x, int y, int u, int v, int w, int h) {
        paint.graphics.blit(panels, x, y, (float) u, (float) v, w, h, 512, 256);
    }

    /** The header with its dark end from {@code edge} on, and the race's name up to there. */
    final void band(Painter paint, RaceMeetingPayload held, int edge) {
        panel(paint, 0, 0, 0, 144, W, 24);
        int x = Math.clamp(edge, FLAG_W, W);
        if (x < W)
            panel(paint, x, 0, 0, 168, W - x, endH);
        title(paint, held, edge - 4 - TITLE_X);
    }

    /** The race's tier and name, the name cut to what's left of {@code room}. */
    final void title(Painter paint, RaceMeetingPayload held, int room) {
        Race race = ClientUtils.getRaceRegistry().get(held.race());
        int x = TITLE_X, y = titleY, end = x + room;
        if (race != null) {
            Component tier = RaceArt.tier(race.ranking());
            int w = paint.width(tier) + 8;
            paint.rect(x, y, w, 18, RaceArt.tierColor(race.ranking()));
            paint.text(tier, x + 4, y + 5, WHITE, false);
            x += w + 6;
        }
        paint.text(paint.cut(RaceArt.raceName(held.race()), (end - x) / 2), x, y + 1, WHITE, true);
    }

    @Override
    int header(Painter paint, RaceMeetingPayload held, Component right, int besides) {
        Fitted fitted = paint.fit(right, W / 2);
        band(paint, held, W - 12 - fitted.width() - besides);
        paint.line(fitted, W - 6 - fitted.width(), 3, WHITE);
        return fitted.width();
    }

    @Override
    void label(Painter paint, int y) {
        panel(paint, 0, y, 0, 192, W, 12);
    }

    /** The background of the board beside the screen while the race is run. */
    final void side(Painter paint) {
        panel(paint, 0, 0, W, 0, BW, H);
    }

    /** The background of one of its five rows. */
    final void sideRow(Painter paint, int row) {
        panel(paint, 0, rowY(row), W, 144 + (row & 1) * 18, BW, 18);
    }

    static int rowY(int row) {
        return 52 + row * 18;
    }

    /** A word in the middle of the board. */
    static void centred(Painter paint, String word, int y, int argb) {
        Component text = Component.literal(word);
        paint.text(text, (BW - paint.width(text)) / 2, y, argb, false);
    }

    /** A row of digits in a picture 768 texels wide, each 64 on from the last, four texels to a screen pixel. */
    record Digits(ResourceLocation sheet, int sheetH, int v, int h, String chars, int[] widths) {
        /** @param digit the width of a digit; {@code others} those of what follows the ten in {@code chars} */
        static Digits of(String sheet, int sheetH, int v, int h, String chars, int digit, int... others) {
            int[] widths = new int[chars.length()];
            Arrays.fill(widths, digit);
            System.arraycopy(others, 0, widths, widths.length - others.length, others.length);
            return new Digits(texture(sheet), sheetH, v, h, chars, widths);
        }

        /** Numbers come as the player's language writes them. */
        private int index(char c) {
            int digit = Character.digit(c, 10);
            return digit >= 0 ? digit : chars.indexOf(c == ',' || c == '٫' ? '.' : c);
        }

        /**
         * @param align how much of it lies left of {@code x}: 0, 0.5 or 1
         * @param most  the widest it may be, in screen pixels
         */
        void draw(GuiGraphics g, String text, int x, int middle, float align, float most) {
            int width = 0;
            for (int i = 0; i < text.length(); ++i) {
                int index = index(text.charAt(i));
                if (index < 0)
                    return;
                width += widths[index];
            }
            if (width == 0)
                return;
            float scale = Math.min(0.25f, most / width);
            g.pose().pushPose();
            g.pose().translate(x, middle, 0);
            g.pose().scale(scale, scale, 1);
            int at = (int) (-width * align);
            for (int i = 0; i < text.length(); ++i) {
                int index = index(text.charAt(i));
                g.blit(sheet, at, -h / 2, (float) (64 * index), (float) v, widths[index], h, 768, sheetH);
                at += widths[index];
            }
            g.pose().popPose();
        }
    }
}
