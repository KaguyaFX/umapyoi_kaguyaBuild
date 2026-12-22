package net.tracen.umapyoi.client.race;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.client.CareerEventsClient;
import net.tracen.umapyoi.race.RaceClientState;
import net.tracen.umapyoi.race.RaceClientState.Course;

/**
 * Where the two race panels go, between the career calendar and the stamina percentage; neither moves during a race. On a
 * tall enough screen the slope meter sits at the bottom of that space and the effects grow down from its top; otherwise the
 * meter stands to the right of the effects, at their top.
 */
record RacePanels(boolean small, int x, int top, int clearY, int effectsBottom, int meterX, int meterY, @Nullable Course meter) {
    static final int METER_WIDTH = 58, METER_HEIGHT = 39;
    private static final int CALENDAR_CLEARANCE = 54 + 4;
    /** The effects' header and one row, and the gap above the meter. */
    private static final int EFFECTS_LEAST = 21 + 18, GAP = 3;

    @Nullable
    static RacePanels layout(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || !RaceClientState.active() || minecraft.player == null || minecraft.player.isSpectator())
            return null;
        boolean small = graphics.guiWidth() < 640 || graphics.guiHeight() < 360;
        int x = small ? 6 : 8;
        int bottom = graphics.guiHeight() - 64 - 128 - 3 - 4;
        int calendarX = UmapyoiConfig.TOPLEFT_COORD_CAREER_X.get();
        int calendarY = UmapyoiConfig.TOPLEFT_COORD_CAREER_Y.get();
        int clearY = 0;
        if (calendarX < x + RaceEffectsOverlay.WIDTH && calendarY < bottom
                && UmapyoiConfig.OVERLAY_SWITCH.get() && CareerEventsClient.hasCareer())
            clearY = Math.max(0, calendarY + CALENDAR_CLEARANCE);
        int top = Math.max(small ? 24 : 46, clearY);
        Course course = RaceClientState.course();
        if (course == null || course.heights() == null)
            return new RacePanels(small, x, top, clearY, bottom, x, bottom, null);
        if (bottom - top >= EFFECTS_LEAST + GAP + METER_HEIGHT)
            return new RacePanels(small, x, top, clearY, bottom - METER_HEIGHT - GAP, x, bottom - METER_HEIGHT, course);
        int beside = x + RaceEffectsOverlay.WIDTH + 2;
        boolean fits = top + METER_HEIGHT <= graphics.guiHeight() && beside + METER_WIDTH <= graphics.guiWidth();
        return new RacePanels(small, x, top, clearY, bottom, beside, top, fits ? course : null);
    }
}
