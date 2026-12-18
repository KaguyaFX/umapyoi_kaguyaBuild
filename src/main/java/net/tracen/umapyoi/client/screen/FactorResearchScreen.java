package net.tracen.umapyoi.client.screen;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.FactorLook;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.container.FactorResearchMenu;
import net.tracen.umapyoi.item.factor.FactorReport;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.Inheritance;

/** The factor research table: what merging changes, or why it can't be done, above the slots. The bar beside the jewels shows the uses left. */
public class FactorResearchScreen extends ItemCombinerScreen<FactorResearchMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/factor_research.png");
    private static final int TEX_W = 512, TEX_H = 256;
    private static final int DARK = 0x404040, PALE = 0x707070, BAD = 0xC03030;
    private static final int INFO_X = 8, INFO_Y = 19, INFO_W = 160, INFO_H = 46, CARD_TEXT = 132;
    private static final int ROWS = 3, ROW_STEP = 16, TRACK_W = 12, KNOB_H = 15;
    private static final int BAR_X = 28, BAR_Y = 70, BAR_W = 6, BAR_H = 22, USE_HEIGHT = 2;

    /** before: the level it had, 0 when it is new. */
    private record Change(UmaFactorStack factor, int before) {
        String name() {
            String name = FactorLook.name(factor);
            return before == 0 ? text("new", name).getString() : name;
        }

        String level() {
            String level = FactorLook.level(factor.getLevel());
            return before == 0 ? level : FactorLook.level(before) + " → " + level;
        }
    }

    private List<Change> changes = List.of();
    private int scroll;
    private boolean dragging;
    /** The uses the bar shows; runs after the real number. */
    private float bar = -1, oldBar;

    public FactorResearchScreen(FactorResearchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TEXTURE);
        this.imageHeight = 192;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.umapyoi.research." + key, args);
    }

    private List<Change> readChanges() {
        List<UmaFactorStack> old = FactorReport.getFactorStacks(menu.getSlot(0).getItem());
        List<Change> list = new ArrayList<>();
        for (UmaFactorStack factor : FactorReport.getFactorStacks(menu.getSlot(menu.getResultSlot()).getItem())) {
            int before = old.stream().filter(factor::equalsFactorStackIgnoreVersion).mapToInt(UmaFactorStack::getLevel).max().orElse(0);
            if (before < factor.getLevel())
                list.add(new Change(factor, before));
        }
        return list;
    }

    private int maxScroll() {
        return Math.max(0, changes.size() - ROWS);
    }

    private int rowWidth() {
        return maxScroll() > 0 ? INFO_W - TRACK_W - 4 : INFO_W;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        oldBar = bar < 0 ? menu.getUses() : bar;
        bar = Mth.approach(oldBar, menu.getUses(), 0.5F);
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        changes = readChanges();
        scroll = Math.min(scroll, maxScroll());
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, (imageWidth - font.width(title)) / 2, 3, 0xFFFFFF, false);
        graphics.drawString(font, playerInventoryTitle, 8, 98, DARK, false);
    }

    @Override
    protected void renderErrorIcon(GuiGraphics graphics, int x, int y) {
        if (menu.hasMaterials() && menu.problem() != null)
            graphics.blit(TEXTURE, x + 122, y + 76, 392, 64, 11, 11, TEX_W, TEX_H);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEX_W, TEX_H);
        renderErrorIcon(graphics, leftPos, topPos);
        renderInfo(graphics, leftPos + INFO_X, topPos + INFO_Y);
        int x = leftPos + BAR_X, y = topPos + BAR_Y;
        graphics.blit(TEXTURE, x, y, 376, 64, BAR_W, BAR_H, TEX_W, TEX_H);
        int filled = Math.round(Mth.lerp(partialTick, oldBar, bar) * USE_HEIGHT);
        if (filled > 0)
            graphics.blit(TEXTURE, x, y + BAR_H - 1 - filled, 384, 64 + BAR_H - 1 - filled, BAR_W, filled, TEX_W, TEX_H);
    }

    private void renderInfo(GuiGraphics graphics, int x, int y) {
        Component problem = menu.problem();
        if (problem == null && changes.size() == 1) {
            renderCard(graphics, changes.getFirst(), x, y);
        } else if (problem == null && !changes.isEmpty()) {
            renderRows(graphics, x, y);
        } else {
            graphics.blit(TEXTURE, x, y, 180, 48 * 4, INFO_W, INFO_H, TEX_W, TEX_H);
            if (problem != null && menu.hasMaterials()) {
                centered(graphics, text("locked"), x, y + 12, BAD);
                centered(graphics, problem, x, y + 25, DARK);
            } else if (problem != null)
                centered(graphics, problem, x, y + 19, PALE);
        }
    }

    private void centered(GuiGraphics graphics, Component text, int x, int y, int color) {
        StyledButton.drawFittedLabel(graphics, font, text, x + INFO_W / 2, y, INFO_W - 8, color, false);
    }

    private void renderCard(GuiGraphics graphics, Change change, int x, int y) {
        graphics.blit(TEXTURE, x, y, 180, 48 * FactorLook.color(change.factor()), INFO_W, INFO_H, TEX_W, TEX_H);
        UmaSkill skill = FactorLook.skill(change.factor());
        if (skill != null)
            SkillTiers.icon(graphics, skill, x + 4, y + 5, 16, false);
        else
            graphics.blit(TEXTURE, x + 4, y + 5, 408, 64, 16, 16, TEX_W, TEX_H);
        int width = font.width(change.level());
        graphics.drawString(font, FactorLook.cut(font, change.name(), CARD_TEXT - width - 4), x + 24, y + 4, DARK, false);
        graphics.drawString(font, change.level(), x + INFO_W - 5 - width, y + 4, DARK, false);
        List<FormattedCharSequence> lines = font.split(change.factor().getDescriptionDetail(), CARD_TEXT);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            graphics.drawString(font, i == 1 && lines.size() > 2 ? FormattedCharSequence.composite(lines.get(i), FormattedCharSequence.forward("...", Style.EMPTY))
                    : lines.get(i), x + 24, y + 18 + i * 11, DARK, false);
    }

    private void renderRows(GuiGraphics graphics, int x, int y) {
        int width = rowWidth();
        for (int i = 0; i < Math.min(ROWS, changes.size()); i++) {
            Change change = changes.get(scroll + i);
            int top = y + i * ROW_STEP, v = 16 * FactorLook.color(change.factor()), level = font.width(change.level());
            graphics.blit(TEXTURE, x, top, 344, v, width - 8, 14, TEX_W, TEX_H);
            graphics.blit(TEXTURE, x + width - 8, top, 344 + INFO_W - 8, v, 8, 14, TEX_W, TEX_H);
            graphics.drawString(font, FactorLook.cut(font, change.name(), width - 12 - level), x + 4, top + 3, DARK, false);
            graphics.drawString(font, change.level(), x + width - 4 - level, top + 3, DARK, false);
        }
        if (maxScroll() > 0) {
            int left = x + INFO_W - TRACK_W;
            graphics.blit(TEXTURE, left, y, 344, 64, TRACK_W, INFO_H, TEX_W, TEX_H);
            graphics.blit(TEXTURE, left, y + (INFO_H - KNOB_H) * scroll / maxScroll(), 360, 64, TRACK_W, KNOB_H, TEX_W, TEX_H);
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(BAR_X, BAR_Y, BAR_W, BAR_H, mouseX, mouseY))
            graphics.renderTooltip(font, text("charge", menu.getUses(), Inheritance.MAX_USES), mouseX, mouseY);
        // Only what didn't fit.
        if (menu.problem() != null || changes.isEmpty() || !isHovering(INFO_X, INFO_Y, INFO_W, INFO_H, mouseX, mouseY))
            return;
        if (changes.size() == 1) {
            Change change = changes.getFirst();
            if (font.split(change.factor().getDescriptionDetail(), CARD_TEXT).size() > 2 || font.width(change.name()) > CARD_TEXT - font.width(change.level()) - 4) {
                List<FormattedCharSequence> lines = new ArrayList<>(font.split(Component.literal(change.name() + " " + change.level()), 200));
                lines.addAll(font.split(change.factor().getDescriptionDetail(), 200));
                graphics.renderTooltip(font, lines, mouseX, mouseY);
            }
            return;
        }
        int row = scroll + (mouseY - topPos - INFO_Y) / ROW_STEP;
        if (row < changes.size() && mouseX < leftPos + INFO_X + rowWidth()
                && font.width(changes.get(row).name()) > rowWidth() - 12 - font.width(changes.get(row).level()))
            graphics.renderTooltip(font, Component.literal(changes.get(row).name() + " " + changes.get(row).level()), mouseX, mouseY);
    }

    // ---- scrolling

    private void dragTo(double mouseY) {
        double at = (mouseY - topPos - INFO_Y - KNOB_H / 2.0) / (INFO_H - KNOB_H);
        scroll = Mth.clamp((int) Math.round(at * maxScroll()), 0, maxScroll());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && maxScroll() > 0 && isHovering(INFO_X + INFO_W - TRACK_W, INFO_Y, TRACK_W, INFO_H, mouseX, mouseY)) {
            dragging = true;
            dragTo(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            dragTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isHovering(INFO_X, INFO_Y, INFO_W, INFO_H, mouseX, mouseY)) {
            scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
