package net.tracen.umapyoi.client.race;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.race.RaceClientState;
import net.tracen.umapyoi.race.RaceEffectsPayload;
import net.tracen.umapyoi.race.RaceEffectsPayload.Effect;
import net.tracen.umapyoi.race.RaceEffectsPayload.Kind;
import net.tracen.umapyoi.race.RaceEffectsPayload.Row;
import net.tracen.umapyoi.registry.UmaSkillRegistry;

/** One row per cast on the local runner. */
public final class RaceEffectsOverlay implements LayeredDraw.Layer {
    public static final RaceEffectsOverlay INSTANCE = new RaceEffectsOverlay();
    private static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/race_effects.png");
    private static final int WHITE = 0xFFFFFFFF, LIME = 0xFF9AE22C, RED = 0xFFF86658, GREY = 0xFF929BA5;
    private static final int WIDTH = 84, ROW = 18;
    private static final String[] LEVEL = { "", "I", "II", "III", "IV", "V" };

    private RaceEffectsOverlay() {
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft minecraft = Minecraft.getInstance();
        RaceEffectsPayload panel = RaceClientState.effects();
        if (minecraft.options.hideGui || !RaceClientState.active() || panel.rows().isEmpty()
                || minecraft.player == null || minecraft.player.isSpectator())
            return;
        int age = (int) Math.max(0, minecraft.player.level().getGameTime() - panel.time());
        boolean wind = false, cutoff = false;
        for (Row row : panel.rows())
            for (Effect effect : row.effects())
                if (effect.left() > 0) {
                    wind |= effect.kind() == Kind.SPEED || effect.kind() == Kind.SLOW;
                    cutoff |= effect.untilSpent();
                }

        boolean small = graphics.guiWidth() < 640 || graphics.guiHeight() < 360;
        int x = small ? 6 : 8;
        // Leave four pixels above the stamina percentage at the top of a full bar.
        int bottom = graphics.guiHeight() - 64 - 128 - 3 - 4;
        if (bottom < 21 + ROW)
            return;
        int y = Math.min(small ? 24 : 46, bottom - 21 - ROW);
        int limit = Math.min(small ? 3 : 5, (bottom - y - 6) / ROW);
        boolean header = wind || panel.rows().size() > limit;
        if (header)
            limit = Math.min(limit, (bottom - y - 21) / ROW);
        int shown = Math.min(limit, panel.rows().size());
        int head = header ? 18 : 3;
        frame(graphics, x, y, WIDTH, head + ROW * shown + 3, 0, 44, 40, 22);
        if (header)
            summary(graphics, minecraft.font, x, y, wind, panel.bonusFactor(), panel.rows().size() - shown);
        y += head;
        for (Row row : panel.rows()) {
            if (!RaceClientState.showEffect(row, limit))
                continue;
            row(graphics, minecraft.font, x, y, row, age, cutoff ? 47 : 56);
            y += ROW;
        }
    }

    private static void summary(GuiGraphics graphics, Font font, int x, int y, boolean wind, double factor, int hidden) {
        int width = WIDTH;
        if (hidden > 0) {
            String count = "+" + hidden;
            width -= font.width(count) + 4;
            graphics.drawString(font, count, x + width, y + 6, WHITE);
        }
        if (!wind)
            return;
        int bonus = (int) Math.round((factor - 1) * 100);
        String text = (bonus > 0 ? "+" : "") + bonus + "%";
        int start = (width - 13 - font.width(text)) / 2;
        if (start > 9) {
            graphics.fill(x + 5, y + 9, x + start - 4, y + 10, 0xFF465342);
            graphics.fill(x + width - start + 4, y + 9, x + width - 5, y + 10, 0xFF465342);
        }
        graphics.blit(ICONS, x + start, y + 5, 0, 48, 9, 9, 128, 128);
        graphics.drawString(font, text, x + start + 13, y + 6, bonus > 0 ? LIME : bonus < 0 ? RED : WHITE);
    }

    private static void row(GuiGraphics graphics, Font font, int x, int y, Row row, int age, int barWidth) {
        boolean dim = row.effects().stream().allMatch(Effect::overshadowed);
        SkillTiers.icon(graphics, UmaSkillRegistry.REGISTRY.get(row.skill()), x + 4, y, 16, dim);
        int ey = y + (row.total() == 0 ? 3 : 1);
        int right = x + WIDTH - 4;
        if (row.gate() != 0) {
            String gate = "#" + row.gate();
            int width = font.width(gate) + 6;
            right -= width;
            frame(graphics, right, ey - 2, width, 13, 124, 70, 32, 16);
            graphics.drawString(font, gate, right + 3, ey + 1, WHITE);
        }
        effects(graphics, font, x + 24, ey, right - x - 24, row.effects(), age);
        if (row.total() > 0)
            timer(graphics, x + 24, y + 13, barWidth, row.left() - age, row.gate() != 0, dim,
                    row.effects().stream().anyMatch(effect -> effect.left() > 0 && effect.untilSpent()));
    }

    private static void timer(GuiGraphics graphics, int x, int y, int width, int left, boolean rival, boolean dim, boolean cutoff) {
        if (cutoff)
            graphics.blit(ICONS, x + width + 2, y - 2, 48, 16, 7, 5, 128, 128);
        graphics.fill(x, y, x + width, y + 2, 0xFF414853);
        int n = Math.max(1, Math.round(width * left / (float) RaceClientState.effectScale()));
        if (dim)
            graphics.fill(x, y, x + n, y + 2, 0xFF717A85);
        else
            for (int at = 0; at < n; at += 32)
                RaceFlowArt.blit(graphics, RaceFlowArt.HUD, x + at, y, 44, left <= 20 ? 48 : rival ? 52 : 44, Math.min(32, n - at), 2);
        if (left <= 20)
            graphics.fill(x + n - 1, y - 1, x + n, y + 3, WHITE);
    }

    private static String value(Effect effect, int age, boolean compact) {
        double amount = effect.amount() + age * effect.grow();
        return switch (effect.kind()) {
            case SPEED, SLOW -> LEVEL[(int) amount];
            case ACCEL, CHARGE, DRAIN -> compact ? (amount > 1 ? "↑" : "↓") : "×" + amount;
            case FLAT, RELEASE -> "+" + Math.round(amount * 100) / 100.0;
            case STAMINA_BACK -> "+" + Math.round(amount * 100) + "%";
            default -> "";
        };
    }

    private static int width(Font font, String value) {
        return value.isEmpty() ? 9 : 11 + font.width(value);
    }

    private static void effects(GuiGraphics graphics, Font font, int x, int y, int space, List<Effect> effects, int age) {
        int gap = 6;
        int needed = (effects.size() - 1) * gap;
        for (Effect effect : effects)
            needed += width(font, value(effect, age, false));
        boolean compact = needed > space;
        int hidden = 0;
        if (compact) {
            gap = 2;
            needed = (effects.size() - 1) * gap;
            for (Effect effect : effects)
                needed += width(font, value(effect, age, true));
            if (needed > space) {
                effects = new ArrayList<>(effects);
                while (effects.size() > 1 && needed + (hidden == 0 ? 0 : gap + font.width("+" + hidden)) > space) {
                    int last = effects.size() - 1;
                    if (effects.get(last).kind() == Kind.NO_TOUCH)
                        last--;
                    needed -= gap + width(font, value(effects.remove(last), age, true));
                    hidden++;
                }
            }
        }
        for (Effect effect : effects) {
            String value = value(effect, age, compact);
            icon(graphics, x, y, effect);
            int color = effect.overshadowed() ? GREY : effect.kind() == Kind.SPEED ? LIME : effect.kind() == Kind.SLOW ? RED : WHITE;
            if (!value.isEmpty())
                graphics.drawString(font, value, x + 11, y + 1, color);
            x += width(font, value) + gap;
        }
        if (hidden > 0)
            graphics.drawString(font, "+" + hidden, x, y + 1, WHITE);
    }

    private static void icon(GuiGraphics graphics, int x, int y, Effect effect) {
        int tile = switch (effect.kind()) {
            case SPEED -> 0;
            case SLOW -> 1;
            case ACCEL -> 2;
            case FLAT -> 3;
            case DRAIN -> 4;
            case FREE -> 5;
            case STAMINA_BACK -> 6;
            case CHARGE -> 8;
            case NO_TOUCH -> 9;
            case RELEASE -> 10;
            case KEEP_BONUS -> 11;
        };
        if (effect.overshadowed()) {
            // Undo the sprite's own colour when tinting it grey.
            int color = effect.kind() == Kind.SLOW ? RED : effect.kind() == Kind.RELEASE ? 0xFF76CCF2 : LIME;
            graphics.setColor(146F / (color >> 16 & 255), 155F / (color >> 8 & 255), 165F / (color & 255), 1);
        }
        graphics.blit(ICONS, x, y, tile % 4 * 16, tile / 4 * 16, 9, 9, 128, 128);
        if (effect.overshadowed()) {
            graphics.setColor(1, 1, 1, 1);
            if (effect.kind() == Kind.FLAT)
                graphics.fill(x, y, x + 9, y + 1, GREY);
            if (effect.kind() == Kind.RELEASE) {
                graphics.fill(x, y + 6, x + 1, y + 9, GREY);
                graphics.fill(x + 8, y + 6, x + 9, y + 9, GREY);
                graphics.fill(x, y + 8, x + 9, y + 9, GREY);
            }
            graphics.blit(ICONS, x, y, 16, 48, 9, 9, 128, 128);
        }
    }

    /** Preserve the stepped corners and stretch just the plain pixel at (3, 5). */
    private static void frame(GuiGraphics graphics, int x, int y, int w, int h, int u, int v, int sw, int sh) {
        RenderSystem.enableBlend();
        band(graphics, x, y, w, 3, u, v, sw, 3);
        band(graphics, x, y + 3, w, h - 6, u, v + 5, sw, 1);
        band(graphics, x, y + h - 3, w, 3, u, v + sh - 3, sw, 3);
    }

    private static void band(GuiGraphics graphics, int x, int y, int w, int h, int u, int v, int sw, int sh) {
        graphics.blit(RaceFlowArt.HUD, x, y, 3, h, u, v, 3, sh, 256, 256);
        graphics.blit(RaceFlowArt.HUD, x + 3, y, w - 6, h, u + 3, v, 1, sh, 256, 256);
        graphics.blit(RaceFlowArt.HUD, x + w - 3, y, 3, h, u + sw - 3, v, 3, sh, 256, 256);
    }
}
