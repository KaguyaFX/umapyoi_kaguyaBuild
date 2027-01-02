package net.tracen.umapyoi.client.tooltip;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.client.race.RaceEffectsOverlay;
import net.tracen.umapyoi.item.SkillBookCard;
import net.tracen.umapyoi.item.SkillBookItem;
import net.tracen.umapyoi.race.RaceEffectsPayload;
import net.tracen.umapyoi.race.RaceSkills;
import net.tracen.umapyoi.race.RaceSkills.Card;
import net.tracen.umapyoi.race.RaceSkills.Line;
import net.tracen.umapyoi.race.RaceSkills.Span;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.RaceOnlySkill;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.SurvivalSkills;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** A skill book shows learning requirements and survival effects, with race effects on Shift. */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class SkillBookCardClient implements ClientTooltipComponent {
    private static final int ROW = 13, SPAN_HEIGHT = 15;
    private static final int RULE = 0xA5362654, TEXT = 0xFFECF0F8, GOLD = 0xFFF6D276, UNLIT = 0xC8302A44;
    private static final int MUTED = 0xFF9AA0B4, HARMFUL = 0xFFFC8E8E;
    private static final Component HOLD = text("hold_shift"), RELEASE = text("release_shift"), NEEDS = text("condition");
    private static final Component OPENING = Component.translatable("umapyoi.race.phase.opening"),
            FINAL = Component.translatable("umapyoi.race.phase.final");

    private final UmaSkill skill;
    private final SkillType type;
    private final Component name, pill, source;
    private final Component wisdom = text("wisdom");
    private final String grade;
    private final boolean passive, evolved;
    private final int pillW, width, height;
    private final List<FormattedCharSequence> description;
    private final boolean showLearning, showSurvival, showRace, footer;
    private final List<EffectRow> survivalRows, raceRows;
    private final Card race;
    private final Component phase, middle, condition;

    /** Closing punctuation that may not begin a line. */
    private static final String NO_LINE_START = "。，、．！？：；）」』】〉》…";

    /** Wraps the description; a line that would begin with closing punctuation takes the character before it along. */
    private static List<FormattedCharSequence> wrap(Font font, Component text, int width) {
        List<String> lines = new ArrayList<>(font.getSplitter().splitLines(text, width, Style.EMPTY).stream().map(FormattedText::getString).toList());
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i), above = lines.get(i - 1);
            if (line.isEmpty() || NO_LINE_START.indexOf(line.charAt(0)) < 0 || above.codePointCount(0, above.length()) < 2)
                continue;
            int cut = above.offsetByCodePoints(above.length(), -1);
            lines.set(i - 1, above.substring(0, cut));
            lines.set(i, above.substring(cut) + line);
        }
        return lines.stream().map(line -> Language.getInstance().getVisualOrder(FormattedText.of(line))).toList();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("tooltip.umapyoi.skill_book." + key, args);
    }

    public SkillBookCardClient(ItemStack stack) {
        Font font = Minecraft.getInstance().font;
        skill = stack.getItem() instanceof SkillBookItem book ? book.getSkill(stack) : UmaSkillRegistry.CUSTOM_SKILL.get();
        ItemStack soul = stack.getItem() instanceof SkillBookItem ? ItemStack.EMPTY : stack;
        ResourceLocation id = UmaSkillRegistry.REGISTRY.getKey(skill);
        name = UmaSkillUtils.name(soul, id);
        type = UmaSkillUtils.type(soul, id);
        passive = type == SkillType.PASSIVE || type == SkillType.WEAKEN;
        pill = passive ? text("passive") : text("ap", UmaSkillUtils.actionPoints(soul, id));
        pillW = font.width(pill) + 10;
        int w = Math.max(164, 22 + font.width(name) + 8 + pillW + 4);

        int wit = Mth.clamp(skill.getRequiredWisdom(), 0, UmaSoulUtils.MAX_PROPERTY);
        grade = wit > 0 ? ChatFormatting.stripFormatting(Component.translatable("umastatus.level." + wit).getString()) : null;
        UmaSkill from = null;
        for (UmaSkill candidate : UmaSkillRegistry.REGISTRY) {
            if (id.equals(candidate.getEvolution())) {
                from = candidate;
                break;
            }
            if (id.equals(candidate.getUpperSkill()))
                from = candidate;
        }
        evolved = from != null && id.equals(from.getEvolution());
        source = from == null ? null : text(evolved ? "from_evolved" : "from_lower", from.getDescription());
        int sourceW = grade == null ? 0 : font.width(wisdom) + 4 + font.width(grade);
        if (source != null)
            sourceW += (grade == null ? 0 : 12) + font.width(source);

        footer = UmapyoiConfig.TOOLTIP_SWITCH.get();
        showSurvival = !footer || !Screen.hasShiftDown();
        showLearning = showSurvival && (grade != null || source != null);
        showRace = !footer || !showSurvival;

        survivalRows = survivalRows(soul, id);
        race = RaceSkills.card(soul, id);
        phase = race == null ? text("phase.none")
                : race.once() ? text("phase.once")
                : race.active() ? text("phase.rest", race.restSeconds()) : text("phase.passive");
        middle = race != null && race.span() == Span.LAST_40 ? text("phase.last40") : Component.translatable("umapyoi.race.phase.middle");
        List<Component> shared = sharedConditions(race);
        raceRows = race == null ? List.of() : race.lines().stream().map(line -> raceRow(line, shared)).toList();
        Component needs = race == null ? null : race.condition();
        for (Component note : shared)
            needs = needs == null ? note : text("join", needs, note);
        condition = needs;

        if (footer)
            w = Math.max(w, Math.max(font.width(HOLD), font.width(RELEASE)) + 2);
        Size survivalSize = measureRows(font, survivalRows, sourceW + 2, 0);
        Size raceSize = measureRace(font);
        width = Math.max(w, Math.max(survivalSize.width(), raceSize.width()));
        description = wrap(font, skill.getDescriptionDetail(), width - 4);
        height = 22 + description.size() * 10 + 4 + (showLearning ? 14 : 0)
                + (showSurvival ? survivalSize.height() : 0) + (showRace ? raceSize.height() : 0) + (footer ? ROW : 0) + 1;
    }

    /** A row and its indented notes, measured and drawn alike in both views. */
    private record EffectRow(RaceEffectsPayload.Kind icon, Component label, int labelColor, Component value, int valueColor,
            List<Component> notes) {
    }

    private List<EffectRow> survivalRows(ItemStack soul, ResourceLocation id) {
        List<SurvivalSkills.Line> lines = SurvivalSkills.card(soul, id);
        if (lines != null)
            return lines.stream().map(line -> new EffectRow(null, line.label(), TEXT, line.value(),
                    line.harmful() ? HARMFUL : 0xFF84E0FF, line.notes())).toList();
        if (!(skill instanceof RaceOnlySkill) && type != SkillType.WEAKEN)
            return List.of();
        Component label = text(skill instanceof RaceOnlySkill ? "survival.race_only" : "survival.none");
        return List.of(new EffectRow(null, label, MUTED, Component.empty(), TEXT, List.of()));
    }

    /** A passive skill's conditions that hold for all its effects, shown once as its condition. */
    private static List<Component> sharedConditions(Card card) {
        if (card == null || card.active() || card.lines().isEmpty())
            return List.of();
        List<Component> conditions = new ArrayList<>(card.lines().getFirst().conditions());
        for (Line line : card.lines())
            conditions.retainAll(line.conditions());
        return conditions;
    }

    /** Shows only conditions that aren't already in the race header. */
    private static EffectRow raceRow(Line line, List<Component> shared) {
        List<Component> notes = new ArrayList<>(line.conditions());
        notes.removeAll(shared);
        notes.addAll(line.notes());
        return new EffectRow(line.icon(), line.label(), TEXT, line.value(), valueColor(line), notes);
    }

    /** Space used by a section of the card. */
    private record Size(int width, int height) {
    }

    private Size measureRace(Font font) {
        int w = font.width(phase) + 2;
        int h = SPAN_HEIGHT;
        if (race == null)
            return new Size(w, h);
        if (race.active()) {
            int widest = Math.max(font.width(OPENING), Math.max(font.width(middle), font.width(FINAL)));
            w += 3 * (widest + 6) + 6 + 10;
        }
        if (condition != null) {
            w = Math.max(w, font.width(NEEDS) + 12 + font.width(condition) + 2);
            h += ROW;
        }
        return measureRows(font, raceRows, w, h);
    }

    private static Size measureRows(Font font, List<EffectRow> rows, int w, int h) {
        for (EffectRow line : rows) {
            int label = font.width(line.label()) + (line.icon() == null ? 0 : 12);
            w = Math.max(w, label + 12 + font.width(line.value()) + 2);
            h += ROW;
            for (Component note : line.notes()) {
                w = Math.max(w, 8 + font.width(note) + 2);
                h += ROW;
            }
        }
        return new Size(w, h);
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getWidth(Font font) {
        return width;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics g) {
        SkillTiers.plate(g, skill.getRarity(), x, y, width);
        SkillTiers.icon(g, skill, type, x + 3, y + 2, 16, false);
        g.drawString(font, name, x + 22, y + 6, 0xFF362E34, false);
        int right = x + width - 4, left = right - pillW;
        g.fill(left + 1, y + 4, right - 1, y + 5, 0xEB444A5E);
        g.fill(left, y + 5, left + 1, y + 15, 0xEB444A5E);
        g.fill(right - 1, y + 5, right, y + 15, 0xEB444A5E);
        g.fill(left + 1, y + 15, right - 1, y + 16, 0xEB444A5E);
        g.fill(left + 1, y + 5, right - 1, y + 15, 0xE81A1C26);
        g.drawString(font, pill, left + 5, y + 6, passive ? 0xFFACF29A : 0xFF88E8FF, false);

        int cy = y + 22;
        for (FormattedCharSequence line : description) {
            g.drawString(font, line, x + 1, cy + 1, 0xFFA4ACBE, false);
            cy += 10;
        }
        g.fill(x, cy + 1, x + width, cy + 2, 0xBE4C3676);
        cy += 4;
        if (showLearning) {
            learningRow(font, x, cy, g);
            cy += 14;
        }
        if (showSurvival)
            cy = effectRows(font, x, cy, g, survivalRows);
        if (showRace)
            cy = raceSection(font, x, cy, g);
        if (footer)
            g.drawString(font, showRace ? RELEASE : HOLD, x + 1, cy + 3, showRace ? 0xFF80D698 : 0xFF868CA2, false);
    }

    private void learningRow(Font font, int x, int cy, GuiGraphics g) {
        if (grade != null) {
            g.drawString(font, wisdom, x + 1, cy, MUTED, false);
            g.drawString(font, grade, x + 1 + font.width(wisdom) + 4, cy, 0xFF8ED6FF, false);
        }
        if (source != null) {
            int sx = grade == null ? x + 1 : x + width - 1 - font.width(source);
            g.drawString(font, source, sx, cy, evolved ? 0xFFFFA2D2 : 0xFFEED492, false);
        }
        g.fill(x, cy + 10, x + width, cy + 11, 0xBE4C3676);
    }

    private int raceSection(Font font, int x, int cy, GuiGraphics g) {
        spanRow(font, x, cy, g);
        cy += SPAN_HEIGHT;
        if (race == null)
            return cy;
        if (condition != null) {
            conditionRow(font, x, cy, g);
            cy += ROW;
        }
        return effectRows(font, x, cy, g, raceRows);
    }

    private int effectRows(Font font, int x, int cy, GuiGraphics g, List<EffectRow> rows) {
        for (EffectRow line : rows) {
            effectRow(font, x, cy, g, line);
            cy += ROW;
            for (Component note : line.notes()) {
                noteRow(font, x, cy, g, note);
                cy += ROW;
            }
        }
        return cy;
    }

    private void spanRow(Font font, int x, int cy, GuiGraphics g) {
        int left = x + 1, right = x + width - 1;
        if (race == null || !race.active()) {
            g.drawString(font, phase, left, cy, race == null ? 0xFF8E94A6 : 0xFF9CF2AE, false);
            g.fill(left, cy + 11, right, cy + 13, race == null ? 0xD23A384A : 0xEB4ABA68);
            return;
        }
        int rest = right - font.width(phase);
        g.drawString(font, phase, rest, cy, 0xFFBCCAE4, false);
        g.fill(rest, cy + 12, right, cy + 13, RULE);
        int space = rest - 10 - left - 6;
        for (int i = 0; i < 3; i++) {
            int start = left + i * 3 + space * i / 3;
            int end = left + i * 3 + space * (i + 1) / 3;
            segment(font, start, end, cy, g, i);
        }
    }

    private void segment(Font font, int left, int right, int cy, GuiGraphics g, int i) {
        Component label = i == 0 ? OPENING : i == 1 ? middle : FINAL;
        boolean lit = switch (race.span()) {
            case ALL -> true;
            case OPENING -> i == 0;
            case MIDDLE -> i == 1;
            case FINAL, LAST_40 -> i == 2;
            case MIDDLE_FINAL -> i > 0;
        };
        int color = !lit ? 0xFF686C7E : i == 2 ? 0xFFFFDA6C : 0xFF9EF6AE;
        int bar = !lit ? UNLIT : i == 2 ? 0xF5F2B030 : 0xF548C66A;
        int tx = left + (right - left - font.width(label)) / 2;
        if (race.span() == Span.LAST_40 && i == 1) {
            color = 0xFF94D8FF;
            bar = 0xF556B2F8;
            int mid = (left + right) / 2;
            g.fill(left, cy + 11, mid, cy + 13, UNLIT);
            left = mid;
        }
        g.drawString(font, label, tx, cy, color, false);
        g.fill(left, cy + 11, right, cy + 13, bar);
    }

    private void conditionRow(Font font, int x, int cy, GuiGraphics g) {
        g.drawString(font, NEEDS, x + 1, cy, MUTED, false);
        g.drawString(font, condition, x + width - 1 - font.width(condition), cy, 0xFFFFD87C, false);
        g.fill(x, cy + 10, x + width, cy + 11, RULE);
    }

    private void effectRow(Font font, int x, int cy, GuiGraphics g, EffectRow line) {
        int labelX = x + 1;
        if (line.icon() != null) {
            int tile = RaceEffectsOverlay.tile(line.icon());
            g.blit(RaceEffectsOverlay.ICONS, x + 1, cy, tile % 4 * 16, tile / 4 * 16, 9, 9, 128, 128);
            labelX += 12;
        }
        g.drawString(font, line.label(), labelX, cy, line.labelColor(), false);
        g.drawString(font, line.value(), x + width - 1 - font.width(line.value()), cy, line.valueColor(), false);
        g.fill(x, cy + 10, x + width, cy + 11, RULE);
    }

    private static int valueColor(Line line) {
        if (line.harmful())
            return HARMFUL;
        return switch (line.icon()) {
            case SPEED, FLAT, RELEASE -> 0xFF98F270;
            case STAMINA_BACK, FREE, KEEP_BONUS -> 0xFF76DEFF;
            case CHARGE, ACCEL, UPHILL -> 0xFFF8C666;
            case SLOW -> 0xFFFCA2C0;
            case null, default -> TEXT;
        };
    }

    private void noteRow(Font font, int x, int cy, GuiGraphics g, Component note) {
        for (int i = 0; i < 3; i++)
            g.fill(x + 3 + i, cy + 2 + i, x + 4 + i, cy + 7 - i, GOLD);
        g.drawString(font, note, x + 8, cy, GOLD, false);
        g.fill(x, cy + 10, x + width, cy + 11, RULE);
    }

    @SubscribeEvent
    public static void factories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(SkillBookCard.class, card -> new SkillBookCardClient(card.stack()));
    }

    /** Hides the skill book's search text when the tooltip is drawn. */
    @EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static class TooltipEvents {
        @SubscribeEvent
        public static void gather(RenderTooltipEvent.GatherComponents event) {
            ItemStack stack = event.getItemStack();
            if (!(stack.getItem() instanceof SkillBookItem book))
                return;
            TooltipFlag flag = Minecraft.getInstance().options.advancedItemTooltips ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL;
            List<Component> lines = SkillBookItem.searchLines(book.getSkill(stack), flag);
            event.getTooltipElements().removeIf(element -> element.left().filter(lines::contains).isPresent());
        }
    }
}
