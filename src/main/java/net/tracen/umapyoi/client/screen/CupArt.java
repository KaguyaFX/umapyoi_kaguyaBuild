package net.tracen.umapyoi.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.race.RaceArt;
import net.tracen.umapyoi.client.race.RaceFlowArt;
import net.tracen.umapyoi.race.CupCondition;
import net.tracen.umapyoi.race.CupDraw;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;

/** Pieces of the circuit machine and the short rule summaries shared by its pages. */
final class CupArt {
    enum Tab {
        SETTINGS, RULES, HISTORY;

        int y() {
            return 18 + ordinal() * 27;
        }
    }

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/cup_machine.png");
    private static final ResourceLocation TICKET = item("race_ticket_g1"), BOOK = item("skill_book_passive");
    private static final int WIDTH = 512, HEIGHT = 576, PIECES = 404, SECOND_COLUMN = 456;
    static final int REGISTRATION = 262, DISTANCE_ROW = 462, DOT_U = 492;
    static final int INK = 0xFF363A34, SOFT = 0xFF60665E, FAINT = 0xFF888E86, WHITE = RaceArt.WHITE;
    static final int GOLD = 0xFFFFDC4E, LIME = 0xFFA6EE56, GREEN = 0xFF38720A, RED = 0xFFC43A30;
    static final int ENTER = 480, NEXT = 504, BACK = 534;
    static final List<CupCondition> MOODS = List.of(CupCondition.HIGH_SPIRITS, CupCondition.COLLAPSE, CupCondition.NEVER_SAID);
    static final List<CupCondition> DEATH = List.of(CupCondition.SUDDEN_DEATH_1, CupCondition.SUDDEN_DEATH_2, CupCondition.SUDDEN_DEATH_3);
    static final List<CupCondition> LOCKS = List.of(CupCondition.BUFF_LOCK, CupCondition.HEAL_LOCK, CupCondition.HINDER_LOCK,
            CupCondition.PASSIVE_LOCK, CupCondition.UNIQUE_LOCK);
    static final List<CupCondition> CHALLENGES = List.of(CupCondition.UNWILLING, CupCondition.UNCHANGING,
            CupCondition.NAMELESS, CupCondition.FOG_OF_WAR, CupCondition.SYNTHETIC_FAN, CupCondition.ENEMYS_ENEMY,
            CupCondition.GENIUS_SYNDROME);
    private static final List<CupCondition> ORDER = Stream.of(MOODS, LOCKS, DEATH, CHALLENGES).flatMap(List::stream).toList();

    final GuiGraphics g;
    final Font font;
    final int mouseX, mouseY;

    CupArt(GuiGraphics graphics, int mouseX, int mouseY) {
        this.g = graphics;
        this.font = RaceFlowArt.font();
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    private static ResourceLocation item(String name) {
        return ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/item/" + name + ".png");
    }

    static MutableComponent text(String key, Object... args) {
        return Component.translatable("umapyoi.cup." + key, args);
    }

    static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    static Component names(List<Distance> classes) {
        return ComponentUtils.formatList(classes, Component.literal(" · "), distance -> text(key(distance)));
    }

    static Component surface(Surface surface) {
        return Component.translatable("umapyoi.race.surface." + key(surface));
    }

    static String total(double factor) {
        return String.format(Locale.ROOT, "%.3f", factor);
    }

    static String times(double factor) {
        return String.format(Locale.ROOT, "×%.2f", factor);
    }

    static MutableComponent hidden() {
        return text("closed").append(" ×1.10");
    }

    static boolean in(double x, double y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    boolean over(int x, int y, int w, int h) {
        return in(mouseX, mouseY, x, y, w, h);
    }

    void label(Component label, int x, int y, int color) {
        g.drawString(font, label, x, y, color, false);
    }

    void center(Component label, int x, int y, int w, int color, boolean shadow) {
        RaceArt.center(g, RaceFlowArt.fit(label, w), x, w, y, color, shadow);
    }

    void right(Component label, int x, int y, int color, boolean shadow) {
        g.drawString(font, label, x - font.width(label), y, color, shadow);
    }

    /** Keep numbers and their units together even in wider translations. */
    void compact(Component label, int x, int y, int width, int color, boolean shadow) {
        if (font.width(label) <= width) {
            g.drawString(font, label, x, y, color, shadow);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) width / font.width(label), 1, 1);
        g.drawString(font, label, 0, 0, color, shadow);
        g.pose().popPose();
    }

    void piece(int x, int y, int u, int v, int w, int h) {
        g.blit(TEXTURE, x, y, u, v, w, h, WIDTH, HEIGHT);
    }

    private void strip(int x, int y, int w, int h, int u, int v, int sw, int sh, int edge) {
        g.blit(TEXTURE, x, y, edge, h, u, v, edge, sh, WIDTH, HEIGHT);
        g.blit(TEXTURE, x + edge, y, w - 2 * edge, h, u + edge, v, sw - 2 * edge, sh, WIDTH, HEIGHT);
        g.blit(TEXTURE, x + w - edge, y, edge, h, u + sw - edge, v, edge, sh, WIDTH, HEIGHT);
    }

    private void nine(int x, int y, int w, int h, int u, int v, int sw, int sh, int edge) {
        strip(x, y, w, edge, u, v, sw, edge, edge);
        strip(x, y + edge, w, h - 2 * edge, u, v + edge, sw, sh - 2 * edge, edge);
        strip(x, y + h - edge, w, edge, u, v + sh - edge, sw, edge, edge);
    }

    void groove(int x, int y, int w, int h, boolean dark) {
        nine(x, y, w, h, dark ? SECOND_COLUMN : PIECES, 34, 48, 20, 3);
    }

    void well(int x, int y, int w, int h) {
        well(x, y, w, h, 0xFFD2D6D0);
    }

    void well(int x, int y, int w, int h, int fill) {
        groove(x, y, w, h, false);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, fill);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, fill);
    }

    void handle(int x) {
        piece(x - 2, 66, 174, 461, 5, 11);
    }

    void pill(int x, int y, int w, int h, boolean on, boolean segment) {
        boolean hover = !on && over(x, y, w, h);
        if (on || hover || !segment)
            nine(x, y, w, h, on || hover ? PIECES : SECOND_COLUMN, hover ? 80 : 58, 48, 18, 3);
    }

    void tab(Tab tab, boolean selected) {
        int y = tab.y();
        int x = selected ? -22 : -21;
        piece(x, y, selected ? PIECES : 432, 0, selected ? 25 : 22, 24);
        if (tab == Tab.HISTORY) {
            cup(x + (selected ? 5 : 3), y + 4);
            return;
        }
        boolean rules = tab == Tab.RULES;
        int icon = x + (selected ? 6 : 4);
        int size = rules ? 15 : 16;
        g.blit(rules ? BOOK : TICKET, icon, y + 4, size, size, 0, 0, 16, 16, 16, 16);
        if (rules)
            piece(icon + 8, y + 11, DOT_U, 10, 7, 8);
    }

    void cup(int x, int y) {
        piece(x, y, PIECES, 480, 16, 16);
    }

    void best(boolean selected) {
        if (selected)
            nine(6, 25, 244, 20, SECOND_COLUMN, 542, 50, 20, 4);
        else
            nine(7, 26, 242, 18, PIECES, 542, 48, 18, 3);
    }

    void chip(int x, int y, int kind) {
        piece(x, y, PIECES + 15 * kind, 512, 13, 11);
    }

    void board(int x, CupDraw settings, double factor) {
        boardRow(x, "range.label", 78, settings.rangeFactor());
        boardRow(x, "strength", 90, settings.levelFactor());
        boardRow(x, "rules", 102, settings.rulesFactor());
        g.fill(x + 13, 114, x + 121, 115, 0xFF4C544A);
        g.drawString(font, text("factor"), x + 14, 120, WHITE, true);
        right(Component.literal("×" + total(factor)), x + 120, 120, GOLD, true);
    }

    private void boardRow(int x, String key, int y, double value) {
        label(text(key), x + 14, y, 0xFFB0BAAE);
        right(Component.literal(times(value)), x + 120, y, LIME, true);
    }

    void button(int x, int y, int row, Component label, boolean enabled) {
        int w = row == ENTER ? 118 : 94, h = row == NEXT ? 26 : 19;
        int state = !enabled && row != BACK ? 2 : enabled && over(x, y, w, h) ? 1 : 0;
        piece(x, y, state * (w + 2), row, w, h);
        boolean green = row != BACK && enabled;
        center(label, x + 3, y + (h - 9) / 2, w - 6, green ? WHITE : INK, green);
    }

    void card(int x, int y, boolean next, boolean done, boolean hidden) {
        if (next)
            nine(x - 2, y - 2, 77, 126, PIECES, 436, 40, 40, 4);
        if (hidden)
            piece(x, y, PIECES, 268, 73, 122);
        else if (!next)
            nine(x, y, 73, 122, done ? 442 : PIECES, 396, 36, 36, 2);
    }

    void icon(int x, int y, CupCondition rule) {
        boolean mood = MOODS.contains(rule);
        int index = (mood ? MOODS : LOCKS).indexOf(rule);
        piece(x, y, PIECES + index * 18, mood ? 228 : 246, 16, 16);
    }

    void tag(int x, int y, int w, int style, Component label, int color) {
        strip(x, y, w, 12, PIECES + style % 4 * 26, 196 + style / 4 * 14, 24, 12, 2);
        center(label, x + 3, y + 2, w - 6, color, false);
    }

    void coloredTag(int x, int y, int w, Component label, int fill, int edge, int color) {
        RaceArt.roundBox(g, x, y, w, 12, fill, edge);
        center(label, x + 3, y + 2, w - 6, color, false);
    }

    private int tagWidth(Component label) {
        return font.width(label) + 8;
    }

    void tooltip(CupDraw settings, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (settings.hidden())
            lines.add(hidden().append("  ").append(text("face_down.note").withStyle(ChatFormatting.GRAY)));
        for (CupCondition rule : settings.rules())
            lines.add(rule.title().copy().append("  ").append(rule.description().copy().withStyle(ChatFormatting.GRAY)));
        if (!lines.isEmpty())
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    int summary(int x, int y, int end, List<CupCondition> rules, boolean dark, boolean hidden) {
        if (hidden) {
            Component label = text("closed");
            int w = tagWidth(label);
            coloredTag(x, y + 2, w, label, 0xFF4C6226, 0xFFA2D452, 0xFFEEFFCC);
            x += w + 3;
        }
        return ruleLine(x, y, end, ORDER.stream().filter(rules::contains).toList(), dark, false);
    }

    void historyRules(int x, List<CupCondition> rules) {
        ruleLine(x, 156, x + 110, ORDER.stream().filter(rules::contains).toList(), false, true);
    }

    /** The first line can wrap. Only the last one needs room for a count. */
    private int ruleLine(int x, int y, int end, List<CupCondition> chosen, boolean dark, boolean wrap) {
        int[] widths = new int[chosen.size()];
        int length = -3;
        for (int i = 0; i < chosen.size(); i++) {
            CupCondition rule = chosen.get(i);
            widths[i] = MOODS.contains(rule) || LOCKS.contains(rule) ? 16 : tagWidth(text(rule.id + ".tag"));
            length += widths[i] + gap(rule, dark || wrap);
        }
        int shown = chosen.size(), extra = 0;
        while (shown > 0 && x + length + extra > end) {
            shown--;
            length -= widths[shown] + gap(chosen.get(shown), dark || wrap);
            if (!wrap)
                extra = 3 + tagWidth(text("more", chosen.size() - shown));
        }
        int start = x;
        for (int i = 0; i < shown; i++) {
            CupCondition rule = chosen.get(i);
            if (MOODS.contains(rule) || LOCKS.contains(rule))
                icon(x, y, rule);
            else
                ruleTag(x, y + 2, widths[i], rule, dark);
            x += widths[i] + gap(rule, dark || wrap);
        }
        if (shown < chosen.size()) {
            if (wrap)
                return ruleLine(start, 171, end, chosen.subList(shown, chosen.size()), false, false);
            Component more = text("more", chosen.size() - shown);
            int w = tagWidth(more);
            tag(x, y + 2, w, dark ? 5 : 7, more, dark ? 0xFFF4FFDC : GREEN);
            x += w + 3;
        }
        return x;
    }

    private static int gap(CupCondition rule, boolean wide) {
        return !wide && MOODS.contains(rule) ? 2 : 3;
    }

    private void ruleTag(int x, int y, int w, CupCondition rule, boolean dark) {
        Component label = text(rule.id + ".tag");
        if (DEATH.contains(rule)) {
            if (dark)
                tag(x, y, w, 2, label, 0xFFFFECEC);
            else
                coloredTag(x, y, w, label, 0xFFECDEE0, 0xFFB8868A, 0xFF762A30);
        } else if (!dark)
            tag(x, y, w, 6, label, 0xFF303E58);
        else if (rule == CupCondition.UNCHANGING)
            tag(x, y, w, 4, label, 0xFFE2FCF6);
        else
            tag(x, y, w, 3, label, 0xFFEAF2FF);
    }
}
