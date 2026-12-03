package net.tracen.umapyoi.client.race;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.utils.RaceRanking;

/** The race flow's own art (race_flow_hud.png, race_join.png): dark plates over the world, and how to draw them. */
public final class RaceFlowArt {
    public static final ResourceLocation HUD = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/race_flow_hud.png");
    public static final ResourceLocation JOIN = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/race_join.png");

    public static final int WHITE = 0xFFFFFFFF, SOFT = 0xFFC4CBD2, KEY_TEXT = 0xFFFFE884, GOLD = 0xFFFFE066, BAD = 0xFFFF8282;

    private RaceFlowArt() {
    }

    /** A grade's colour on the dark plates. */
    public static int gradeColor(RaceRanking ranking) {
        return switch (ranking) {
            case DEBUT -> 0xFF55FF55;
            case PREOP -> 0xFFFFFF55;
            case OP -> 0xFFFFAA00;
            case GIII -> 0xFF28C850;
            case GII -> 0xFFFF66FF;
            case GI -> 0xFF6EAAFF;
            case EX -> 0xFFC466FF;
        };
    }

    /** Which of the badges in race_join.png, in its row of seven. */
    public static int badge(RaceRanking ranking) {
        return switch (ranking) {
            case DEBUT -> 0;
            case PREOP -> 1;
            case OP -> 2;
            case GIII -> 3;
            case GII -> 4;
            case GI -> 5;
            case EX -> 6;
        };
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static int even(int n) {
        return n + (n & 1);
    }

    public static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int u, int v, int w, int h) {
        RenderSystem.enableBlend();
        graphics.blit(texture, x, y, u, v, w, h, 256, 256);
    }

    /** A plate that stretches: its left end, its middle repeated, its right end. */
    public static void strip(GuiGraphics graphics, int x, int y, int w, int v, int h, int uLeft, int wLeft, int uMid, int wMid, int uRight, int wRight) {
        blit(graphics, HUD, x, y, uLeft, v, wLeft, h);
        for (int at = wLeft; at < w - wRight; at += wMid)
            blit(graphics, HUD, x + at, y, uMid, v, Math.min(wMid, w - wRight - at), h);
        blit(graphics, HUD, x + w - wRight, y, uRight, v, wRight, h);
    }

    /** Draws what follows a little see-through (0 to 1); call {@link #opaque()} after. */
    public static void fade(float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1, 1, 1, Mth.clamp(alpha, 0, 1));
    }

    public static void opaque() {
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /** A text colour with the fade on it; text this faint isn't drawn at all, as Minecraft would show it solid. */
    public static int faded(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * Mth.clamp(alpha, 0, 1));
        return a < 8 ? 0 : (a << 24) | (color & 0xFFFFFF);
    }

    public static void text(GuiGraphics graphics, Component text, int x, int y, int color, boolean shadow) {
        if ((color >>> 24) != 0)
            graphics.drawString(font(), text, x, y, color, shadow);
    }

    /** As much of the text as fits in the width, with "..." when it doesn't. */
    public static Component fit(Component text, int width) {
        Font font = font();
        if (font.width(text) <= width)
            return text;
        String dots = "...";
        String cut = font.plainSubstrByWidth(text.getString(), Math.max(0, width - font.width(dots)));
        return Component.literal(cut + dots).withStyle(text.getStyle());
    }

    /** Ease-out over {@code length} ms; 1 once done. */
    public static float easeOut(long since, long length) {
        float t = Mth.clamp(since / (float) length, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }
}
