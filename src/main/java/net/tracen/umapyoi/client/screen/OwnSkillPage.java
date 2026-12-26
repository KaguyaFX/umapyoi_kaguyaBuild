package net.tracen.umapyoi.client.screen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.mojang.datafixers.util.Either;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.container.SkillLearningMenu;
import net.tracen.umapyoi.item.SkillBookCard;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.network.CustomSkillPacket;
import net.tracen.umapyoi.race.RaceSkills;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.CustomSkill.Effect;
import net.tracen.umapyoi.registry.skills.CustomSkill.Kind;
import net.tracen.umapyoi.registry.skills.CustomSkill.Limit;
import net.tracen.umapyoi.registry.skills.CustomSkill.Moment;
import net.tracen.umapyoi.registry.skills.CustomSkill.Purchase;
import net.tracen.umapyoi.registry.skills.CustomSkill.Survival;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** The soul's own skill, from choosing its conditions and spending points to the permanent card. */
final class OwnSkillPage {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/custom_unique.png");
    static final Component TITLE = text("title");
    private static final int RX = 180;
    private static final int INK = 0x363A34, SOFT = 0x60665E, FAINT = 0x888E86, GREEN = 0x38720A, RED = 0xC0302A, WHITE = 0xFFFFFF;
    private static final Component PUT_SOUL = Component.translatable("gui.umapyoi.skill_table.put_soul");

    private enum Part {
        CONDITIONS, EFFECTS
    }

    /** The same divisions of the tray are used for drawing and picking. */
    private record Row(int x, int y, int width, List<? extends Enum<?>> choices) {
        int edge(int i) {
            return x + 1 + i * (width - 2) / choices.size();
        }

        int at(double mx, double my) {
            if (inside(mx, my, x, y, width, 16))
                for (int i = 0; i < choices.size(); i++)
                    if (mx < edge(i + 1) || i == choices.size() - 1)
                        return i;
            return -1;
        }
    }

    private static final Row PARTS = new Row(8, 36, 160, List.of(Part.values()));
    private static final List<Row> CONDITIONS = List.of(
            new Row(8, 69, 160, List.of(Moment.ANY, Moment.OPENING, Moment.MIDDLE, Moment.FINAL)),
            new Row(8, 88, 160, List.of(Moment.FINAL_STRAIGHT, Moment.FINAL_CORNER)),
            new Row(8, 127, 160, List.of(Limit.SPRINT, Limit.MILE, Limit.MEDIUM, Limit.LONG)),
            new Row(8, 147, 160, List.of(Limit.FRONT, Limit.MIDDLE_PACK, Limit.BACK)),
            new Row(8, 167, 103, List.of(Limit.STAMINA_HIGH, Limit.STAMINA_LOW)),
            new Row(115, 167, 53, List.of(Limit.NEAR)),
            new Row(8, 187, 160, List.of(Limit.TIRING, Limit.STUMBLE)));

    private final SkillLearningScreen screen;
    private final SkillLearningMenu menu;
    private final Minecraft minecraft = Minecraft.getInstance();
    private final Font font = this.minecraft.font;
    private final EditBox name = new EditBox(this.font, 36, 17, 128, 15, text("name"));
    private final Map<Kind, Limit> limits = new EnumMap<>(Kind.class);
    /** Keeping the first point's position also keeps the skill type when two effects tie. */
    private final Map<Effect, Purchase> purchases = new LinkedHashMap<>();
    private final Map<Purchase, Component> values = new HashMap<>();
    private Moment moment = Moment.ANY;
    private Survival survival = Survival.SPEED;
    private Part part = Part.CONDITIONS;
    private ItemStack previous = ItemStack.EMPTY;
    private boolean editing, asking;

    OwnSkillPage(SkillLearningScreen screen) {
        this.screen = screen;
        this.menu = screen.getMenu();
        this.name.setMaxLength(CustomSkill.NAME_LENGTH);
        this.name.setBordered(false);
        this.name.setResponder(value -> this.cancel());
    }

    /** Learning a skill on the first page can replace the stack without replacing the horse. */
    private static boolean sameHorse(ItemStack before, ItemStack after) {
        if (!SkillLearningMenu.isSoul(before) || !SkillLearningMenu.isSoul(after))
            return false;
        ItemStack copy = before.copy();
        copy.set(DataComponentsTypeRegistry.UMADATA_SKILLS, after.get(DataComponentsTypeRegistry.UMADATA_SKILLS));
        return ItemStack.isSameItemSameComponents(copy, after);
    }

    void update() {
        ItemStack soul = this.menu.soul();
        if (soul != this.previous) {
            if (!sameHorse(this.previous, soul)) {
                this.name.setValue("");
                this.moment = Moment.ANY;
                this.limits.clear();
                this.purchases.clear();
                this.survival = Survival.SPEED;
                this.part = Part.CONDITIONS;
                this.editing = false;
                this.cancel();
            }
            this.previous = soul;
        }
        boolean active = this.menu.ownPage() && this.menu.canSetOwn();
        if (active != this.editing) {
            this.editing = active;
            this.name.setFocused(active);
            this.cancel();
        }
    }

    void cancel() {
        this.asking = false;
    }

    private CustomSkill choices() {
        return new CustomSkill(this.name.getValue(), this.moment, new ArrayList<>(this.limits.values()),
                new ArrayList<>(this.purchases.values()), this.survival);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.umapyoi.own_skill." + key, args);
    }

    private static Component label(Enum<?> choice) {
        String key = choice.name().toLowerCase(Locale.ROOT);
        if (choice instanceof Part)
            return text(key);
        String group = choice instanceof Moment ? "moment" : choice instanceof Limit ? "limit" : "effect";
        return Component.translatable("umapyoi.custom_skill." + group + "." + key);
    }

    private static Component potion(Survival survival) {
        int seconds = survival.ticks / 20;
        return survival.effect.value().getDisplayName().copy().append(String.format(Locale.ROOT, " %d:%02d", seconds / 60, seconds % 60));
    }

    private static Component points(CustomSkill skill) {
        return Component.literal(skill.spent() + "/" + skill.budget());
    }

    private static void blit(GuiGraphics g, int x, int y, int u, int v, int width, int height) {
        g.blit(TEXTURE, x, y, u, v, width, height, 512, 512);
    }

    private void draw(GuiGraphics g, Component text, int x, int y, int width, int color) {
        g.drawString(this.font, this.screen.fit(text, width), x, y, color, false);
    }

    private void center(GuiGraphics g, Component text, int x, int y, int width, int color, boolean shadow) {
        FormattedCharSequence line = this.screen.fit(text, width);
        g.drawString(this.font, line, x - this.font.width(line) / 2, y, color, shadow);
    }

    private void right(GuiGraphics g, Component text, int x, int y, int width, int color) {
        FormattedCharSequence line = this.screen.fit(text, width);
        g.drawString(this.font, line, x - this.font.width(line), y, color, false);
    }

    void headings(GuiGraphics g, Component title, Component inventory) {
        this.center(g, title, 88, 3, 170, WHITE, true);
        this.center(g, TITLE, RX + 61, 3, 116, WHITE, true);
        if (!this.editing)
            this.draw(g, inventory, 8, 129, 160, INK);
    }

    void draw(GuiGraphics g, int mx, int my) {
        blit(g, 0, 0, this.editing ? 0 : 306, 0, 176, 222);
        blit(g, RX, 0, 180, 0, 122, 222);
        ItemStack soul = this.menu.soul();
        if (!SkillLearningMenu.isSoul(soul)) {
            this.notice(g, "put_soul", "from_inventory");
            this.draw(g, PUT_SOUL, RX + 30, 24, 86, INK);
            return;
        }
        this.draw(g, soul.getHoverName(), RX + 30, 23, 86, INK);
        if (this.editing) {
            CustomSkill skill = this.choices();
            this.nameBox(g);
            this.row(g, PARTS, skill, mx, my);
            if (this.part == Part.CONDITIONS)
                this.conditions(g, skill, mx, my);
            else
                this.effects(g, skill, mx, my);
            this.preview(g, skill, mx, my);
        } else if (soul.has(DataComponentsTypeRegistry.CUSTOM_SKILL)) {
            this.finished(g, CustomSkill.of(soul));
        } else if (this.builtIn() != null) {
            this.builtIn(g, this.builtIn());
        } else {
            this.notice(g, "none", "learn_first");
        }
    }

    private void notice(GuiGraphics g, String title, String hint) {
        blit(g, 8, 19, 164, 256, 160, 102);
        this.center(g, text(title), 88, 58, 154, INK, false);
        this.center(g, text(hint), 88, 74, 154, SOFT, false);
    }

    private int nameStart() {
        if (!this.name.isFocused())
            return 0;
        String before = this.name.getValue().substring(0, this.name.getCursorPosition());
        return before.length() - this.font.plainSubstrByWidth(before, 96, true).length();
    }

    private void nameBox(GuiGraphics g) {
        this.draw(g, text("name"), 8, 21, 24, INK);
        String value = this.name.getValue();
        int start = this.nameStart();
        if (value.isEmpty())
            this.draw(g, UmaSkillRegistry.CUSTOM_SKILL.get().getDescription(), 36, 21, 97, FAINT);
        else
            this.draw(g, Component.literal(value.substring(start)), 36, 21, 97, INK);
        if (this.name.isFocused() && Util.getMillis() / 300 % 2 == 0) {
            int x = 36 + this.font.width(value.substring(start, this.name.getCursorPosition()));
            g.fill(x, 20, x + 1, 29, 0xFF38720A);
        }
        this.right(g, Component.literal(value.codePointCount(0, value.length()) + "/" + CustomSkill.NAME_LENGTH), 164, 21, 30, FAINT);
    }

    private boolean chosen(Enum<?> choice) {
        return choice == this.part || choice == this.moment || this.limits.containsValue(choice);
    }

    private static Component bonus(Enum<?> choice, CustomSkill skill) {
        if (choice == Part.EFFECTS)
            return points(skill);
        int n = choice == Part.CONDITIONS ? skill.budget() - 2 : choice instanceof Moment when ? when.points : 0;
        return n > 0 ? Component.literal("+" + n) : Component.empty();
    }

    private void row(GuiGraphics g, Row row, CustomSkill skill, int mx, int my) {
        int y = row.y(), hover = row.at(mx, my);
        SkillTiers.stretch(g, TEXTURE, 512, 512, row.x(), y, row.width(), 16, 56, 226, 48, 16, 3, 3);
        boolean plain = false;
        for (int i = 0; i < row.choices().size(); i++) {
            Enum<?> choice = row.choices().get(i);
            boolean selected = this.chosen(choice);
            int x = row.edge(i), w = row.edge(i + 1) - x;
            if (selected || i == hover)
                SkillTiers.stretch(g, TEXTURE, 512, 512, x, y + 1, w, 14, selected ? 108 : 212, 226, 48, 14, 3, 3);
            else if (plain)
                g.fill(x, y + 3, x + 1, y + 13, 0xFFB0B6AE);
            plain = !selected && i != hover;
            Component extra = bonus(choice, skill);
            int extraWidth = this.font.width(extra);
            int gap = extraWidth == 0 ? 0 : w >= 64 ? 4 : 2;
            FormattedCharSequence name = this.screen.fit(label(choice), w - extraWidth - gap);
            int start = x + (w - this.font.width(name) - gap - extraWidth) / 2;
            g.drawString(this.font, name, start, y + 4, selected ? GREEN : SOFT, false);
            g.drawString(this.font, extra, start + this.font.width(name) + gap, y + 4, selected ? 0x408A0C : 0x709454, false);
        }
    }

    private void conditions(GuiGraphics g, CustomSkill skill, int mx, int my) {
        this.draw(g, text("when"), 8, 58, 92, INK);
        int n = this.moment.points;
        this.right(g, n == 0 ? Component.literal("+0") : text("bonus", n), 168, 58, 64, n == 0 ? FAINT : GREEN);
        g.fill(8, 110, 168, 111, 0xFFB0B4AE);
        g.fill(8, 111, 168, 112, 0xFFFFFFFF);
        this.draw(g, text("limits"), 8, 116, 48, INK);
        int count = this.limits.size();
        this.right(g, count == 0 ? text("no_limits") : text("chosen", count, count), 168, 116, 110, count == 0 ? FAINT : GREEN);
        for (Row row : CONDITIONS)
            this.row(g, row, skill, mx, my);
    }

    private static SkillType type(Effect effect) {
        return switch (effect) {
            case SPEED, RELEASE -> SkillType.BUFF;
            case REST -> SkillType.HEAL;
            case HINDER -> SkillType.HINDER;
        };
    }

    private static void gems(GuiGraphics g, int x, int y, int spent, int available, boolean large) {
        int size = large ? 9 : 7;
        for (int i = 0; i < (large ? 5 : 4); i++) {
            int state = i < spent ? 0 : i < available ? 1 : 2;
            blit(g, x + i * (large ? 11 : 8), y, large ? 350 + state * 12 : 390 + state * 10, 226, size, size);
        }
    }

    private boolean locked(Effect effect) {
        return effect == Effect.RELEASE && !this.moment.finalLeg();
    }

    private int spent(Effect effect) {
        Purchase purchase = this.purchases.get(effect);
        return purchase == null ? 0 : purchase.points();
    }

    private boolean canBuy(Effect effect, CustomSkill skill) {
        return !this.locked(effect) && this.spent(effect) < 4 && skill.spent() < skill.budget();
    }

    private static void adjuster(GuiGraphics g, int mx, int my, int x, int y, int u, boolean active) {
        int state = !active ? 2 : inside(mx, my, x, y, 11, 13) ? 1 : 0;
        blit(g, x, y, u + 13 * state, 226, 11, 13);
    }

    private void icon(GuiGraphics g, Survival survival, int x, int y) {
        g.blit(x, y, 0, 18, 18, this.minecraft.getMobEffectTextures().get(survival.effect));
    }

    /** Each of the sixteen purchase values can appear both in its row and on the right. */
    private Component value(Purchase purchase) {
        return this.values.computeIfAbsent(purchase, RaceSkills::value);
    }

    private void effects(GuiGraphics g, CustomSkill skill, int mx, int my) {
        this.draw(g, text("race"), 8, 57, 76, INK);
        this.right(g, text("per_effect"), 168, 57, 82, FAINT);
        for (Effect effect : Effect.values()) {
            int y = 68 + 17 * effect.ordinal(), spent = this.spent(effect);
            boolean locked = this.locked(effect);
            blit(g, 8, y, 0, locked ? 400 : spent > 0 ? 364 : 382, 160, 15);
            g.blit(SkillTiers.SHEET, 10, y + 2, 11, 11, SkillTiers.iconU(type(effect), false), 200, 16, 16,
                    SkillTiers.SHEET_SIZE, SkillTiers.SHEET_SIZE);
            this.draw(g, label(effect), 22, y + 4, 41, spent > 0 ? GREEN : INK);
            gems(g, 64, y + 4, spent, locked ? 0 : spent + skill.budget() - skill.spent(), false);
            Component value = locked ? text("final_only") : spent == 0 ? Component.literal("-")
                    : this.value(this.purchases.get(effect));
            this.center(g, value, 119, y + 4, 44, locked ? RED : spent == 0 ? FAINT : GREEN, false);
            adjuster(g, mx, my, 142, y + 1, 424, spent > 0);
            adjuster(g, mx, my, 155, y + 1, 464, this.canBuy(effect, skill));
        }
        this.draw(g, text("survival"), 8, 139, 72, INK);
        this.right(g, potion(this.survival), 168, 139, 86, GREEN);
        for (Survival choice : Survival.values()) {
            int x = 8 + choice.ordinal() % 6 * 27, y = 150 + choice.ordinal() / 6 * 26;
            int u = choice == this.survival ? 264 : inside(mx, my, x, y, 25, 24) ? 320 : 292;
            blit(g, x, y, u, 226, 25, 24);
            this.icon(g, choice, x + 3, y + 3);
        }
    }

    private void plate(GuiGraphics g, Component name, SkillType type, int actionPoints) {
        int x = RX + 13;
        SkillTiers.plate(g, SkillRarity.UNIQUE, x, 40, false);
        SkillTiers.icon(g, UmaSkillRegistry.CUSTOM_SKILL.get(), type, x + 2, 42, 16, false);
        String cost = actionPoints >= 0 ? Integer.toString(actionPoints) : "";
        this.draw(g, name, x + 20, 46, 73 - this.font.width(cost) - (cost.isEmpty() ? 0 : 3), INK);
        g.drawString(this.font, cost, x + 93 - this.font.width(cost), 46, INK, false);
    }

    private void summary(GuiGraphics g, CustomSkill skill, boolean set) {
        int y = set ? 72 : 81, step = set ? 12 : 10;
        Component conditions = label(skill.moment());
        for (Limit limit : skill.limits()) {
            Component joined = Component.translatable("tooltip.umapyoi.skill_book.join", conditions, label(limit));
            // A second line where the effects leave room for it.
            if (this.font.width(joined) > 96 && skill.effects().size() < 4) {
                this.draw(g, conditions, RX + 13, y, 96, SOFT);
                y += step;
                joined = label(limit);
            }
            conditions = joined;
        }
        this.draw(g, conditions, RX + 13, y, 96, SOFT);
        y += step;
        if (skill.effects().isEmpty()) {
            this.draw(g, text("empty"), RX + 13, y, 96, FAINT);
            return;
        }
        for (Purchase purchase : skill.effects()) {
            this.draw(g, label(purchase.effect()).copy().append(" ").append(this.value(purchase)), RX + 13, y, 96, INK);
            y += step;
        }
        int left = skill.budget() - skill.spent();
        if (!set && left > 0 && y <= 121) {
            this.draw(g, text("left", left), RX + 13, y, 96, GREEN);
            y += step;
        }
        if (y <= 121)
            this.draw(g, text("once"), RX + 13, y, 96, FAINT);
    }

    private void survival(GuiGraphics g, Survival choice, int y) {
        this.draw(g, text("survival"), RX + 9, y - 10, 104, SOFT);
        blit(g, RX + 8, y, 328, 314, 106, 22);
        this.icon(g, choice, RX + 12, y + 2);
        Component name = potion(choice);
        this.draw(g, this.font.width(name) > 79 ? choice.effect.value().getDisplayName() : name, RX + 33, y + 7, 79, INK);
    }

    private void preview(GuiGraphics g, CustomSkill skill, int mx, int my) {
        Component name = skill.name().isEmpty() ? UmaSkillRegistry.CUSTOM_SKILL.get().getDescription() : Component.literal(skill.name());
        boolean empty = skill.effects().isEmpty();
        this.plate(g, name, empty ? SkillType.BUFF : skill.type(), empty ? -1 : skill.actionPoints());
        this.draw(g, text("points"), RX + 10, 65, 25, SOFT);
        gems(g, RX + 36, 64, skill.spent(), skill.budget(), true);
        int left = skill.budget() - skill.spent();
        this.right(g, points(skill), RX + 112, 65, 22, left > 0 ? GREEN : left < 0 ? RED : INK);
        blit(g, RX + 8, 77, 328, 256, 106, 54);
        this.summary(g, skill, false);
        this.survival(g, skill.survival(), 145);
        String hint = skill.name().isEmpty() ? "no_name" : empty ? "empty" : left < 0 ? "over"
                : this.asking ? "again" : "permanent";
        this.center(g, text(hint), RX + 61, 176, 116, RED, false);
        boolean valid = skill.valid(), hover = inside(mx, my, RX + 14, 190, 94, 18);
        int v = !valid ? 404 : (this.asking ? 424 : 364) + (hover ? 20 : 0);
        blit(g, RX + 14, 190, 284, v, 94, 18);
        this.center(g, text(this.asking ? "really" : "set"), RX + 61, 195, 90,
                !valid ? 0xB0C49A : this.asking ? 0xFFF8C4 : WHITE, valid);
    }

    /** The skill her data give her, if that is her own: it can't be changed here. */
    @Nullable
    private UmaSkill builtIn() {
        ResourceLocation own = UmaSoulUtils.ownSkill(this.menu.soul(), this.minecraft.level);
        return own == null || own.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()) ? null : UmaSkillRegistry.REGISTRY.get(own);
    }

    private void builtIn(GuiGraphics g, UmaSkill skill) {
        this.card(g, skill.getDescription(), skill.getType(), skill.getDescriptionDetail(), "built_in", "built_in_hint");
        this.plate(g, skill.getDescription(), skill.getType(), skill.getActionPoint());
    }

    /** The rainbow card with a stamp and a word on it, over the inventory. */
    private void card(GuiGraphics g, Component name, SkillType type, Component detail, String stamp, String word) {
        blit(g, 8, 19, 0, 256, 160, 102);
        SkillTiers.icon(g, UmaSkillRegistry.CUSTOM_SKILL.get(), type, 14, 23, 16, false);
        this.draw(g, name, 34, 27, 86, INK);
        blit(g, 122, 24, 328, 340, 40, 13);
        this.center(g, text(stamp), 142, 27, 38, 0x98600C, false);
        this.center(g, detail, 88, 53, 148, 0x4A445C, false);
        blit(g, 16, 77, 0, 420, 144, 34);
        this.center(g, text(word), 88, 84, 140, SOFT, false);
        this.center(g, text("swap"), 88, 97, 140, GREEN, false);
        blit(g, RX + 14, 188, 284, 464, 94, 18);
        this.center(g, text(stamp), RX + 61, 193, 90, SOFT, false);
    }

    private void finished(GuiGraphics g, CustomSkill own) {
        Component name = Component.literal(own.name());
        this.card(g, name, own.type(), UmaSkillRegistry.CUSTOM_SKILL.get().getDescriptionDetail(), "done", "finished");
        this.plate(g, name, own.type(), own.actionPoints());
        blit(g, RX + 8, 66, 168, 364, 106, 70);
        this.summary(g, own, true);
        this.survival(g, own.survival(), 150);
    }

    private static boolean inside(double mx, double my, int x, int y, int width, int height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    @Nullable
    private static Survival potionAt(double mx, double my) {
        for (Survival choice : Survival.values())
            if (inside(mx, my, 8 + choice.ordinal() % 6 * 27, 150 + choice.ordinal() / 6 * 26, 25, 24))
                return choice;
        return null;
    }

    void tooltip(GuiGraphics g, int mouseX, int mouseY) {
        int x = mouseX - this.screen.getGuiLeft(), y = mouseY - this.screen.getGuiTop();
        if (this.editing && this.part == Part.EFFECTS) {
            Survival hovered = potionAt(x, y);
            if (hovered != null)
                g.renderTooltip(this.font, potion(hovered), mouseX, mouseY);
        }
        if (!inside(x, y, RX + 13, 40, 96, 20) && !inside(x, y, RX + 8, this.editing ? 77 : 66, 106, this.editing ? 54 : 70))
            return;
        ItemStack card = this.menu.soul().copy();
        if (this.editing) {
            CustomSkill skill = this.choices();
            if (skill.name().isEmpty())
                skill = new CustomSkill(UmaSkillRegistry.CUSTOM_SKILL.get().getDescription().getString(), skill.moment(),
                        skill.limits(), skill.effects(), skill.survival());
            if (!CustomSkill.set(card, skill, this.minecraft.level))
                return;
        } else if (!card.has(DataComponentsTypeRegistry.CUSTOM_SKILL)) {
            UmaSkill own = SkillLearningMenu.isSoul(card) ? this.builtIn() : null;
            if (own == null)
                return;
            card = UmaSkillUtils.getSkillBook(own);
        }
        // A list of its own: a book's search words are taken out of it.
        g.renderComponentTooltipFromElements(this.font, new ArrayList<>(List.of(Either.right(new SkillBookCard(card)))), mouseX, mouseY, card);
    }

    boolean keyPressed(int key, int scanCode, int modifiers) {
        this.update();
        if (!this.editing || !this.name.isFocused())
            return false;
        this.name.keyPressed(key, scanCode, modifiers);
        return true;
    }

    boolean charTyped(char character, int modifiers) {
        return this.editing && this.name.charTyped(character, modifiers);
    }

    private void sound(float pitch) {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    private void choose(Enum<?> choice) {
        switch (choice) {
            case Part page -> this.part = page;
            case Moment when -> {
                this.moment = when;
                if (!when.finalLeg())
                    this.purchases.remove(Effect.RELEASE);
            }
            case Limit limit -> {
                if (this.limits.get(limit.kind) == limit) {
                    this.limits.remove(limit.kind);
                } else if (this.limits.size() == 2 && !this.limits.containsKey(limit.kind)) {
                    this.sound(0.5F);
                    return;
                } else {
                    this.limits.put(limit.kind, limit);
                }
            }
            default -> throw new IllegalArgumentException(choice.name());
        }
        this.sound(1F);
    }

    private void change(Effect effect, int delta) {
        int points = this.spent(effect) + delta;
        if (points == 0)
            this.purchases.remove(effect);
        else
            this.purchases.put(effect, new Purchase(effect, points));
        this.sound(1F);
    }

    boolean click(double mx, double my, int button) {
        this.update();
        boolean asked = this.asking;
        this.cancel();
        if (!this.editing)
            return false;
        boolean focus = button == 0 && inside(mx, my, 32, 17, 136, 15);
        int start = focus ? this.nameStart() : 0;
        this.name.setFocused(focus);
        if (button != 0)
            return false;
        if (focus) {
            String visible = this.name.getValue().substring(start);
            int width = Math.max(0, (int) mx - 36);
            this.name.moveCursorTo(start + this.font.plainSubstrByWidth(visible, width).length(), Screen.hasShiftDown());
            return true;
        }
        if (inside(mx, my, RX + 14, 190, 94, 18)) {
            CustomSkill skill = this.choices();
            if (skill.valid()) {
                this.sound(1F);
                if (asked)
                    PacketDistributor.sendToServer(new CustomSkillPacket(skill));
                else
                    this.asking = true;
            }
            return true;
        }
        int page = PARTS.at(mx, my);
        if (page >= 0) {
            this.choose(PARTS.choices().get(page));
            return true;
        }
        if (this.part == Part.CONDITIONS) {
            for (Row row : CONDITIONS) {
                int index = row.at(mx, my);
                if (index >= 0) {
                    this.choose(row.choices().get(index));
                    return true;
                }
            }
        } else {
            for (Effect effect : Effect.values()) {
                int y = 69 + 17 * effect.ordinal();
                if (inside(mx, my, 142, y, 11, 13) && this.spent(effect) > 0) {
                    this.change(effect, -1);
                    return true;
                }
                if (inside(mx, my, 155, y, 11, 13) && this.canBuy(effect, this.choices())) {
                    this.change(effect, 1);
                    return true;
                }
            }
            Survival hovered = potionAt(mx, my);
            if (hovered != null) {
                this.survival = hovered;
                this.sound(1F);
                return true;
            }
        }
        return false;
    }
}
