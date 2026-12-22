package net.tracen.umapyoi.client.race;

import java.util.Locale;
import java.util.function.DoubleUnaryOperator;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.race.RaceClientState;
import net.tracen.umapyoi.race.RaceClientState.Course;

import static net.tracen.umapyoi.race.track.HeightProfile.FLAT_LIMIT;
import static net.tracen.umapyoi.race.track.HeightProfile.grade;

/** The grade under the runner and the ground ahead, relative to the runner's height. */
public final class RaceSlopeOverlay implements LayeredDraw.Layer {
    public static final RaceSlopeOverlay INSTANCE = new RaceSlopeOverlay();
    private static final int VIEW_WIDTH = 50, VIEW_HEIGHT = 20, NOW = 11, NEAR_END = 18;
    private static final double METERS_PER_PIXEL = 3.5;
    private static final float PIXELS_PER_METER = 3.6F;
    private static final double STEEP_UP = 1.35, STEEP_DOWN = -1.25;
    private static final int FLAT = 0xFF98AC9E;

    private RaceSlopeOverlay() {
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        RacePanels panels = RacePanels.layout(graphics);
        if (panels == null || panels.meter() == null)
            return;
        Course course = panels.meter();
        double progress = RaceClientState.current().progress();
        double grade = grade(course.heights(), progress, course.shape().scale());
        int x = panels.meterX(), y = panels.meterY();
        RaceEffectsOverlay.frame(graphics, x, y, RacePanels.METER_WIDTH, RacePanels.METER_HEIGHT, 0, 44, 40, 22);
        direction(graphics, x + 4, y + 6, grade);
        profile(graphics, x + 4, y + 15, course, progress);
        Font font = Minecraft.getInstance().font;
        String text = Math.abs(grade) < 0.05 ? "0.0%" : String.format(Locale.ROOT, "%+.1f%%", grade);
        graphics.drawString(font, text, x + 54 - font.width(text), y + 5, color(grade), true);
    }

    private static int color(double grade) {
        if (grade >= STEEP_UP)
            return 0xFFFF6844;
        if (grade >= FLAT_LIMIT)
            return 0xFFFFB83E;
        if (grade <= STEEP_DOWN)
            return 0xFF3AE0FF;
        if (grade <= -FLAT_LIMIT)
            return 0xFF62C6FF;
        return FLAT;
    }

    private static void direction(GuiGraphics g, int x, int y, double grade) {
        int color = color(grade);
        if (grade >= FLAT_LIMIT) {
            g.fill(x + 2, y, x + 3, y + 1, color);
            g.fill(x + 1, y + 1, x + 4, y + 2, color);
            g.fill(x, y + 2, x + 5, y + 4, color);
        } else if (grade <= -FLAT_LIMIT) {
            g.fill(x, y, x + 5, y + 2, color);
            g.fill(x + 1, y + 2, x + 4, y + 3, color);
            g.fill(x + 2, y + 3, x + 3, y + 4, color);
        } else {
            g.fill(x, y + 2, x + 5, y + 3, color);
        }
    }

    private static void profile(GuiGraphics g, int x, int y, Course course, double progress) {
        int midY = y + 10;
        g.fill(x, y, x + VIEW_WIDTH, y + VIEW_HEIGHT, 0xE0101416);
        g.fill(x, y, x + VIEW_WIDTH, y + 1, 0xD236423A);
        g.fill(x, y + 19, x + VIEW_WIDTH, y + 20, 0xD236423A);
        for (int dx = 2; dx <= 46; dx += 4)
            g.fill(x + dx, midY, x + dx + 2, midY + 1, 0x91404E48);
        for (int dy = 2; dy <= 17; dy += 3)
            g.fill(x + NOW, y + dy, x + NOW + 1, y + dy + 2, 0x9B687C72);
        g.fill(x + 25, y + 17, x + 26, y + 19, 0xB45C6E66);
        g.fill(x + 40, y + 17, x + 41, y + 19, 0xB45C6E66);

        double scale = course.shape().scale();
        DoubleUnaryOperator heights = course.heights();
        double here = heights.applyAsDouble(progress);
        for (int i = 1; i <= 48; i++) {
            double at = progress + (i - NOW) * METERS_PER_PIXEL / scale;
            float rise = (float) (heights.applyAsDouble(at) - here);
            int surface = Mth.clamp(Math.round(midY - rise * PIXELS_PER_METER), y + 2, y + 17);
            column(g, x, i, surface, y + 18, color(grade(heights, at, scale)));
        }

        int finish = NOW + (int) Math.round((course.distance() - progress) * scale / METERS_PER_PIXEL);
        if (finish >= 2 && finish <= 47)
            for (int dy = 2; dy <= 16; dy += 2)
                g.fill(x + finish, y + dy, x + finish + 1, y + dy + 1, 0xE6FFF296);
        g.fill(x + NOW - 1, midY - 2, x + NOW + 2, midY + 1, 0xFF14181A);
        g.fill(x + NOW - 1, midY - 2, x + NOW + 1, midY, 0xFFFFFFFF);
    }

    private static void column(GuiGraphics g, int x, int i, int surface, int bottom, int color) {
        int left = x + i;
        boolean near = i <= NEAR_END;
        int rgb = color & 0xFFFFFF;
        g.fill(left, surface, left + 1, surface + 1, near ? color : 0xE1000000 | rgb);
        if (color == FLAT) {
            g.fill(left, surface + 1, left + 1, bottom + 1, near ? 0x41607E68 : 0x26607E68);
            return;
        }
        int stripe = near ? 128 : 88;
        int soil = near ? 64 : 42;
        for (int fy = surface + 1; fy <= bottom; fy++) {
            int alpha = (i + fy) % 3 == 0 ? stripe : soil;
            g.fill(left, fy, left + 1, fy + 1, alpha << 24 | rgb);
        }
    }
}
