package net.tracen.umapyoi.client.screen;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.container.SkillLearningMenu;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * The skill learning table: on the left a skill book is learned and a picked skill evolved, on the right the
 * soul's skills, one plate each.
 */
public class SkillLearningScreen extends AbstractContainerScreen<SkillLearningMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/skill_learning_table.png");
    private static final int TEX_W = 512, TEX_H = 320;
    private static final int WEAKEN_V = 256;
    private static final int DARK = 0x404040, GOOD = 0x2E8B2E, BAD = 0xC03030;
    private static final int RIGHT = 180;
    /** The list: rows of 24 from y 44, seven shown; the plate sits 2 in from its row's frame. */
    private static final int LIST_X = RIGHT + 6, LIST_Y = 44, ROW = 24, ROWS = 7;
    private static final int TRACK_X = RIGHT + 106, TRACK_H = 166, KNOB_H = 15;
    private static final int LEARN_BUTTON_Y = 68, EVOLVE_BUTTON_Y = 100, BUTTON_X = 126, BUTTON_W = 42, BUTTON_H = 17;

    private int scroll;
    private boolean dragging;

    public SkillLearningScreen(SkillLearningMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = RIGHT + 122;
        this.imageHeight = 222;
        this.inventoryLabelY = 129;
    }

    private List<ResourceLocation> skills() {
        ItemStack soul = this.menu.soul();
        return SkillLearningMenu.isSoul(soul) ? UmaSoulUtils.getSkills(soul) : List.of();
    }

    private int maxScroll() {
        return Math.max(0, this.skills().size() - ROWS);
    }

    private static Component name(ResourceLocation skill) {
        return Component.translatable(Util.makeDescriptionId("uma_skill", skill));
    }

    private static Component name(UmaSkill skill) {
        return name(UmaSkillRegistry.REGISTRY.getKey(skill));
    }

    private static MutableComponent level(int stat) {
        return Component.translatable("umastatus.level." + Mth.clamp(stat, 0, 39));
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll());
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        this.listTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos, y = this.topPos;
        graphics.blit(TEXTURE, x, y, 0, 0, 176, this.imageHeight, TEX_W, TEX_H);
        graphics.blit(TEXTURE, x + RIGHT, y, RIGHT, 0, 122, this.imageHeight, TEX_W, TEX_H);
        this.learnCard(graphics, x, y);
        this.evolveCard(graphics, x, y);
        this.button(graphics, x + BUTTON_X, y + LEARN_BUTTON_Y, this.menu.learnCheck().ok(), mouseX, mouseY, "gui.umapyoi.skill_table.learn");
        this.button(graphics, x + BUTTON_X, y + EVOLVE_BUTTON_Y, this.menu.evolveCheck().ok(), mouseX, mouseY, "gui.umapyoi.skill_table.evolve");
        this.list(graphics, x, y, mouseX, mouseY);
    }

    private void button(GuiGraphics graphics, int x, int y, boolean active, int mouseX, int mouseY, String key) {
        boolean hover = active && mouseX >= x && mouseX < x + BUTTON_W && mouseY >= y && mouseY < y + BUTTON_H;
        graphics.blit(TEXTURE, x, y, 450, !active ? 40 : hover ? 20 : 0, BUTTON_W, BUTTON_H, TEX_W, TEX_H);
        Component text = Component.translatable(key);
        graphics.drawString(this.font, text, x + (BUTTON_W - this.font.width(text)) / 2, y + 5, active ? 0xFFFFFF : 0xB8C8A0, active);
    }

    private static int cardV(SkillRarity rarity) {
        return switch (rarity) {
            case NORMAL -> 0;
            case RARE -> 42;
            case EVOLVED -> 84;
            case UNIQUE -> 126;
            case WEAKEN -> WEAKEN_V;
        };
    }

    private static int smallCardV(UmaSkill skill) {
        return skill != null && skill.getRarity() == SkillRarity.WEAKEN ? WEAKEN_V : 226;
    }

    private void learnCard(GuiGraphics graphics, int left, int top) {
        int x = left + 30, y = top + 24;
        SkillLearningMenu.Learn learn = this.menu.learnCheck();
        UmaSkill skill = learn.skill();
        graphics.blit(TEXTURE, x, y, 308, skill == null ? 168 : cardV(skill.getRarity()), 138, 40, TEX_W, TEX_H);
        if (skill == null) {
            this.centered(graphics, Component.translatable("gui.umapyoi.skill_table.put_book"), x + 69, y + 16, 0x707070);
            return;
        }
        SkillTiers.icon(graphics, skill, x + 4, y + 3, 16, false);
        graphics.drawString(this.font, this.fit(name(skill), 108), x + 24, y + 7, DARK, false);
        List<FormattedCharSequence> lines = this.font.split(skill.getDescriptionDetail(), 130);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            graphics.drawString(this.font, lines.get(i), x + 4, y + 21 + i * 9, 0x505050, false);
        // Under it: what it asks for, or why not.
        int ly = top + LEARN_BUTTON_Y + 5;
        if (learn.problem() != null) {
            graphics.drawString(this.font, this.fit(learn.problem(), 94), left + 30, ly, BAD, false);
            return;
        }
        Component wisdom = Component.translatable("gui.umapyoi.skill_table.wisdom", level(skill.getRequiredWisdom()))
                .withColor(learn.wisdomOk() ? GOOD : BAD);
        Component jewels = Component.translatable("gui.umapyoi.skill_table.jewels", learn.cost())
                .withColor(learn.jewelsOk() ? GOOD : BAD);
        graphics.drawString(this.font, this.fit(Component.empty().append(wisdom).append("  ").append(jewels), 94), left + 30, ly, DARK, false);
    }

    private void evolveCard(GuiGraphics graphics, int left, int top) {
        int x = left + 30, y = top + 96;
        SkillLearningMenu.Evolve evolve = this.menu.evolveCheck();
        UmaSkill into = this.menu.hasStrangeJewel() ? evolve.into() : null;
        graphics.blit(TEXTURE, x, y, into == null ? 96 : 0, smallCardV(into), 94, 24, TEX_W, TEX_H);
        if (into == null) {
            Component hint = this.menu.hasStrangeJewel() ? Component.translatable("gui.umapyoi.skill_table.pick")
                    : Component.translatable("gui.umapyoi.skill_table.put_strange");
            this.centered(graphics, this.fit(hint, 88), x + 47, y + 8, 0x707070);
        } else {
            SkillTiers.icon(graphics, into, x + 4, y + 4, 16, false);
            graphics.drawString(this.font, this.fit(name(into), 68), x + 24, y + 3, DARK, false);
            Component wisdom = Component.translatable("gui.umapyoi.skill_table.wisdom", level(into.getRequiredWisdom()))
                    .withColor(evolve.wisdomOk() ? GOOD : BAD);
            graphics.drawString(this.font, wisdom, x + 24, y + 13, DARK, false);
        }
        // Under it: what becomes what, or why not.
        int ly = top + 122;
        if (evolve.from() != null && into != null && evolve.problem() == null)
            graphics.drawString(this.font, this.fit(Component.translatable("gui.umapyoi.skill_table.becomes", name(evolve.from()), name(into)), 140),
                    left + 30, ly, 0x9A3A6A, false);
        else if (evolve.problem() != null && this.menu.hasStrangeJewel() && evolve.from() != null)
            graphics.drawString(this.font, this.fit(evolve.problem(), 140), left + 30, ly, BAD, false);
    }

    private void list(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
        ItemStack soul = this.menu.soul();
        int x = left + RIGHT;
        if (!SkillLearningMenu.isSoul(soul)) {
            graphics.drawString(this.font, Component.translatable("gui.umapyoi.skill_table.put_soul"), x + 30, top + 24, DARK, false);
        } else {
            graphics.drawString(this.font, this.fit(soul.getHoverName(), 86), x + 30, top + 20, DARK, false);
            graphics.drawString(this.font, Component.translatable("gui.umapyoi.skill_table.slots", this.skills().size(),
                    UmaSoulUtils.getSkillSlots(soul)), x + 30, top + 30, DARK, false);
        }
        List<ResourceLocation> skills = this.skills();
        for (int r = 0; r < ROWS && this.scroll + r < skills.size(); r++) {
            int index = this.scroll + r;
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(skills.get(index));
            if (skill == null)
                continue;
            int rx = left + LIST_X, ry = top + LIST_Y + r * ROW;
            SkillTiers.plate(graphics, skill.getRarity(), rx + 2, ry + 2, false);
            SkillTiers.icon(graphics, skill, rx + 4, ry + 4, 16, false);
            Component ap = Component.literal(Integer.toString(skill.getActionPoint()));
            int apWidth = this.font.width(ap);
            graphics.drawString(this.font, this.fit(name(skill), 74 - apWidth - 4), rx + 22, ry + 8, DARK, false);
            graphics.drawString(this.font, ap, rx + 96 - apWidth, ry + 8, DARK, false);
            if (index == this.menu.picked())
                graphics.blit(TEXTURE, rx, ry, 192, smallCardV(skill), 100, 24, TEX_W, TEX_H);
            else if (this.menu.canEvolve(index))
                graphics.blit(TEXTURE, rx, ry, 400, 226, 100, 24, TEX_W, TEX_H);
        }
        int max = this.maxScroll();
        int knob = max == 0 ? 0 : (TRACK_H - KNOB_H) * this.scroll / max;
        graphics.blit(TEXTURE, left + TRACK_X, top + LIST_Y + knob, max == 0 ? 310 : 296, 226, 12, KNOB_H, TEX_W, TEX_H);
    }

    private void listTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int index = this.rowAt(mouseX, mouseY);
        if (index < 0)
            return;
        UmaSkill skill = UmaSkillRegistry.REGISTRY.get(this.skills().get(index));
        if (skill == null)
            return;
        List<Component> lines = new ArrayList<>();
        lines.add(name(skill));
        lines.add(skill.getDescriptionDetail().copy().withColor(0xA0A0A0));
        if (skill.getEvolution() != null)
            lines.add(Component.translatable("gui.umapyoi.skill_table.evolves_into", name(skill.getEvolution())).withColor(0xF080B0));
        graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, (176 - this.font.width(this.title)) / 2, 3, 0xFFFFFF, false);
        Component list = Component.translatable("gui.umapyoi.skill_table.skills");
        graphics.drawString(this.font, list, RIGHT + (122 - this.font.width(list)) / 2, 3, 0xFFFFFF, false);
        graphics.drawString(this.font, Component.translatable("gui.umapyoi.skill_table.learn_part"), 8, 15, 0x707070, false);
        graphics.drawString(this.font, Component.translatable("gui.umapyoi.skill_table.evolve_part"), 8, 91, 0x707070, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, DARK, false);
    }

    private void centered(GuiGraphics graphics, Component text, int x, int y, int color) {
        graphics.drawString(this.font, text, x - this.font.width(text) / 2, y, color, false);
    }

    private void centered(GuiGraphics graphics, FormattedCharSequence text, int x, int y, int color) {
        graphics.drawString(this.font, text, x - this.font.width(text) / 2, y, color, false);
    }

    /** The text, cut short with an ellipsis if it's wider than this. */
    private FormattedCharSequence fit(Component text, int width) {
        if (this.font.width(text) <= width)
            return text.getVisualOrderText();
        return Language.getInstance().getVisualOrder(FormattedText.composite(this.font.substrByWidth(text, width - this.font.width("…")), FormattedText.of("…")));
    }

    // ---- input

    private int rowAt(double mouseX, double mouseY) {
        double x = mouseX - this.leftPos - LIST_X, y = mouseY - this.topPos - LIST_Y;
        if (x < 0 || x >= 100 || y < 0 || y >= ROWS * ROW)
            return -1;
        int index = this.scroll + (int) (y / ROW);
        return index < this.skills().size() ? index : -1;
    }

    private boolean on(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= this.leftPos + x && mouseX < this.leftPos + x + w && mouseY >= this.topPos + y && mouseY < this.topPos + y + h;
    }

    private void press(int button) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (this.on(mouseX, mouseY, BUTTON_X, LEARN_BUTTON_Y, BUTTON_W, BUTTON_H) && this.menu.learnCheck().ok()) {
                this.press(SkillLearningMenu.BUTTON_LEARN);
                return true;
            }
            if (this.on(mouseX, mouseY, BUTTON_X, EVOLVE_BUTTON_Y, BUTTON_W, BUTTON_H) && this.menu.evolveCheck().ok()) {
                this.press(SkillLearningMenu.BUTTON_EVOLVE);
                return true;
            }
            int row = this.rowAt(mouseX, mouseY);
            if (row >= 0) {
                this.press(SkillLearningMenu.BUTTON_PICK + row);
                return true;
            }
            if (this.on(mouseX, mouseY, TRACK_X, LIST_Y, 12, TRACK_H) && this.maxScroll() > 0) {
                this.dragging = true;
                this.dragTo(mouseY);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void dragTo(double mouseY) {
        double at = (mouseY - this.topPos - LIST_Y - KNOB_H / 2.0) / (TRACK_H - KNOB_H);
        this.scroll = Mth.clamp((int) Math.round(at * this.maxScroll()), 0, this.maxScroll());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.dragging) {
            this.dragTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.on(mouseX, mouseY, RIGHT, LIST_Y, 122, TRACK_H) && scrollY != 0) {
            this.scroll = Mth.clamp(this.scroll - (int) Math.signum(scrollY), 0, this.maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
