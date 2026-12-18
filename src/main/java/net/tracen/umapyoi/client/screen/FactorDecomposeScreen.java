package net.tracen.umapyoi.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.FactorLook;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.container.FactorDecomposeMenu;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.factors.FactorData;
import net.tracen.umapyoi.registry.factors.FactorType;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.Inheritance;
import net.tracen.umapyoi.utils.UmaFactorUtils;

/**
 * The factor decomposing table: the will's colored and white factors in two lists, the picked one in the bar on top,
 * and one box that asks for whatever the confirm button would do next, with its cost.
 */
public class FactorDecomposeScreen extends AbstractContainerScreen<FactorDecomposeMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/factor_decompose.png");
    private static final int TEX = 512;
    private static final int DARK = 0x404040, PALE = 0x707070, GOOD = 0x2E8B2E, BAD = 0xC03030;
    private static final int BAR_X = 32, BAR_Y = 20, BAR_W = 280, BAR_H = 27, BAR_TEXT = 250;
    private static final int BOX_X = 47, BOX_Y = 115, BOX_W = 80, BOX_H = 24;
    private static final int LIST_Y = 64, ROW_H = 14, ROW_STEP = 16, TRACK_W = 12, KNOB_H = 15;
    /** The confirm button rests this long after a press, so that a double click doesn't confirm the next question too. */
    private static final int REST_MILLIS = 400;
    private static final Component NOTHING = Component.empty();

    private record Row(int index, UmaFactorStack stack) {
        boolean white() {
            return stack.getFactor().getFactorType() == FactorType.OTHER;
        }

        String level() {
            return FactorLook.level(stack.getLevel());
        }

        String name() {
            return FactorLook.name(stack);
        }

        int color() {
            return FactorLook.color(stack);
        }
    }

    /** One of the two lists. Its scrollbar only shows when there is something to scroll. */
    private class FactorList {
        final int x, width, shown, trackU;
        final List<Row> rows = new ArrayList<>();
        int scroll;

        FactorList(int x, int width, int shown, int trackU) {
            this.x = x;
            this.width = width;
            this.shown = shown;
            this.trackU = trackU;
        }

        int maxScroll() {
            return Math.max(0, rows.size() - shown);
        }

        int rowWidth() {
            return maxScroll() > 0 ? width - TRACK_W - 4 : width;
        }

        int height() {
            return shown * ROW_STEP - 2;
        }

        @Nullable
        Row at(double mouseX, double mouseY) {
            double y = mouseY - topPos - LIST_Y;
            if (!isHovering(x, LIST_Y, rowWidth(), height(), mouseX, mouseY) || y < 0 || y % ROW_STEP >= ROW_H)
                return null;
            int index = scroll + (int) y / ROW_STEP;
            return index < rows.size() ? rows.get(index) : null;
        }

        boolean onTrack(double mouseX, double mouseY) {
            return maxScroll() > 0 && isHovering(x + width - TRACK_W, LIST_Y, TRACK_W, height(), mouseX, mouseY);
        }

        void scrollTo(int to) {
            scroll = Mth.clamp(to, 0, maxScroll());
        }

        void dragTo(double mouseY) {
            scrollTo((int) Math.round((mouseY - topPos - LIST_Y - KNOB_H / 2.0) / (height() - KNOB_H) * maxScroll()));
        }

        void render(GuiGraphics graphics, int mouseX, int mouseY) {
            Row hovered = at(mouseX, mouseY);
            for (int i = 0; i < Math.min(shown, rows.size() - scroll); i++) {
                Row row = rows.get(scroll + i);
                int left = leftPos + x, top = topPos + LIST_Y + i * ROW_STEP, w = rowWidth();
                strip(graphics, left, top, 330, 162 + 16 * row.color(), w, ROW_H, 138);
                if (row == hovered)
                    graphics.fill(left + 1, top + 1, left + w - 1, top + ROW_H - 1, 0x66FFFFFF);
                int levelWidth = font.width(row.level());
                graphics.drawString(font, FactorLook.cut(font, row.name(), w - 12 - levelWidth), left + 4, top + 3, DARK, false);
                graphics.drawString(font, row.level(), left + w - 4 - levelWidth, top + 3, DARK, false);
                if (menu.paid() && !canTake(row))
                    graphics.fill(left, top, left + w, top + ROW_H, 0x88E5E5E5);
                if (row == picked)
                    strip(graphics, left - 1, top - 1, 330, 226, w + 2, 16, 140);
            }
            if (maxScroll() > 0) {
                int left = leftPos + x + width - TRACK_W, top = topPos + LIST_Y;
                graphics.blit(TEXTURE, left, top, trackU, 0, TRACK_W, height(), TEX, TEX);
                graphics.blit(TEXTURE, left, top + (height() - KNOB_H) * scroll / maxScroll(), 362, 0, TRACK_W, KNOB_H, TEX, TEX);
            }
        }
    }

    /** What the box says. action: the menu button that confirming presses, or -1 when there is nothing to confirm. */
    private record Prompt(Component title, Component detail, int action) {}

    private final FactorList colored = new FactorList(32, 138, 3, 346), white = new FactorList(178, 134, 10, 330);
    private ItemStack displayed = ItemStack.EMPTY;
    private List<FactorData> factors = List.of();
    @Nullable
    private Row picked, asked, got;
    @Nullable
    private UmaFactorStack lost;
    @Nullable
    private FactorList dragging;
    private boolean recycling;
    private long ready;
    private StyledButton recycle, confirm;

    public FactorDecomposeScreen(FactorDecomposeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 320;
        this.imageHeight = 236;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.umapyoi.decompose." + key, args);
    }

    private static Component amount(ItemLike item, String amount) {
        return item.asItem().getDescription().copy().append(" " + amount);
    }

    @Override
    protected void init() {
        super.init();
        recycle = addRenderableWidget(new StyledButton(leftPos + 8, topPos + 119, 36, 17, StyledButton.Style.BIG,
                () -> recycling ? CommonComponents.GUI_CANCEL : text("recycle"), () -> recycling = !recycling)
                .fitLabel().enabledWhen(() -> !menu.will().isEmpty()));
        confirm = addRenderableWidget(new StyledButton(leftPos + 130, topPos + 119, 40, 17, StyledButton.Style.BIG,
                () -> text("confirm"), this::confirm)
                .fitLabel().enabledWhen(() -> prompt().action() >= 0 && Util.getMillis() >= ready));
    }

    // ---- what is going on

    private int picks() {
        return displayed.getOrDefault(DataComponentsTypeRegistry.COLORED_PICKS, 0);
    }

    private boolean canTake(Row row) {
        return menu.paid() && (row.white() || picks() > 0);
    }

    /** Why nothing can be taken out as things are, or null. */
    @Nullable
    private Prompt problem() {
        if (displayed.isEmpty())
            return new Prompt(text("locked"), text("insert", ItemRegistry.UMA_FACTOR_ITEM.get().getDescription()), -1);
        if (white.rows.isEmpty() && (colored.rows.isEmpty() || menu.paid() && picks() <= 0))
            return new Prompt(text("done"), NOTHING, -1);
        if (!menu.paid() && !menu.canPay())
            return new Prompt(text("locked"), text("insert", ItemRegistry.FACTOR_BOOK.get().getDescription()), -1);
        return null;
    }

    private Prompt prompt() {
        if (recycling)
            return new Prompt(text("ask_recycle"), amount(ItemRegistry.JEWEL.get(), "+" + menu.jewels()), FactorDecomposeMenu.CONVERT);
        Prompt problem = problem();
        if (problem != null)
            return picked == null ? new Prompt(NOTHING, NOTHING, -1) : problem;
        if (!menu.paid())
            return new Prompt(text("ask_unlock"), text("cost_book"), FactorDecomposeMenu.PAY);
        if (picked == null)
            return new Prompt(NOTHING, NOTHING, -1);
        if (!canTake(picked))
            return new Prompt(text("locked"), text("no_picks"), -1);
        Component cost = text(!picked.white() ? "cost_picks" : white.rows.size() > 1 ? "cost_white" : "cost_none");
        return new Prompt(text("ask"), cost, FactorDecomposeMenu.TAKE_BASE + picked.index());
    }

    private void confirm() {
        int action = prompt().action();
        if (action >= FactorDecomposeMenu.TAKE_BASE) {
            asked = picked;
            picked = null;
        }
        recycling = false;
        ready = Util.getMillis() + REST_MILLIS;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    /** Reads the will again when it changed, and tells from what is missing which factors just left it. */
    private void update() {
        if (displayed == menu.will())
            return;
        displayed = menu.will();
        List<FactorData> before = factors;
        factors = Inheritance.factors(displayed);
        got = null;
        lost = null;
        if (asked != null && menu.paid()) {
            List<FactorData> gone = new ArrayList<>(before);
            gone.remove(asked.index());
            factors.forEach(gone::remove);
            if (gone.size() <= 1) {
                got = asked;
                lost = gone.isEmpty() ? null : UmaFactorUtils.deserializeData(gone).getFirst();
            }
        }
        asked = null;
        picked = null;
        recycling = false;
        colored.rows.clear();
        white.rows.clear();
        for (UmaFactorStack stack : UmaFactorUtils.deserializeData(factors)) {
            Row row = new Row(colored.rows.size() + white.rows.size(), stack);
            (row.white() ? white : colored).rows.add(row);
        }
        for (FactorList list : List.of(colored, white)) {
            list.rows.sort(Comparator.comparingInt(Row::color).thenComparing(Row::stack, UmaFactorStack.UmaFactorStackComparator.INSTANCE));
            list.scrollTo(list.scroll);
        }
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        update();
        recycle.refresh();
        confirm.refresh();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        // Only what didn't fit.
        if (picked != null && isHovering(BAR_X, BAR_Y, BAR_W, BAR_H, mouseX, mouseY) && font.width(picked.stack().getDescriptionDetail()) > BAR_TEXT)
            graphics.renderTooltip(font, font.split(picked.stack().getDescriptionDetail(), 200), mouseX, mouseY);
        for (FactorList list : List.of(colored, white)) {
            Row row = list.at(mouseX, mouseY);
            if (row != null && font.width(row.name()) > list.rowWidth() - 12 - font.width(row.level()))
                graphics.renderTooltip(font, Component.literal(row.name() + " " + row.level()), mouseX, mouseY);
        }
    }

    /** A piece of the texture, made narrower by leaving out some of its middle. */
    private static void strip(GuiGraphics graphics, int x, int y, int u, int v, int width, int height, int full) {
        graphics.blit(TEXTURE, x, y, u, v, width - 8, height, TEX, TEX);
        graphics.blit(TEXTURE, x + width - 8, y, u + full - 8, v, 8, height, TEX, TEX);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEX, TEX);
        renderBar(graphics, leftPos + BAR_X, topPos + BAR_Y);
        if (recycling)
            graphics.blit(TEXTURE, leftPos + BOX_X, topPos + BOX_Y, 330, 244, BOX_W, BOX_H, TEX, TEX);
        Prompt prompt = prompt();
        int center = leftPos + BOX_X + BOX_W / 2, top = topPos + BOX_Y;
        StyledButton.drawFittedLabel(graphics, font, prompt.title(), center, top + 3, BOX_W - 4, DARK, false);
        StyledButton.drawFittedLabel(graphics, font, prompt.detail(), center, top + 13, BOX_W - 4, prompt.action() < 0 ? BAD : PALE, false);
        colored.render(graphics, mouseX, mouseY);
        white.render(graphics, mouseX, mouseY);
    }

    private void renderBar(GuiGraphics graphics, int x, int y) {
        if (picked != null) {
            graphics.blit(TEXTURE, x, y, 0, 240 + 28 * picked.color(), BAR_W, BAR_H, TEX, TEX);
            UmaSkill skill = FactorLook.skill(picked.stack());
            if (skill != null)
                SkillTiers.icon(graphics, skill, x + 4, y + 5, 16, false);
            else
                graphics.blit(TEXTURE, x + 4, y + 5, 378, 0, 16, 16, TEX, TEX);
            graphics.drawString(font, picked.name() + " " + picked.level(), x + 24, y + 4, DARK, false);
            graphics.drawString(font, FactorLook.cut(font, picked.stack().getDescriptionDetail().getString(), BAR_TEXT), x + 24, y + 16, DARK, false);
            return;
        }
        graphics.blit(TEXTURE, x, y, 0, 240 + 28 * 4, BAR_W, BAR_H, TEX, TEX);
        if (got != null) {
            String level = FactorLook.level(menu.takenLevel());
            graphics.drawString(font, text("got", got.name() + " " + (level.equals(got.level()) ? level : got.level() + " → " + level)), x + 8, y + (lost == null ? 10 : 4), DARK, false);
            if (lost != null)
                graphics.drawString(font, text("lost", FactorLook.name(lost) + " " + FactorLook.level(lost.getLevel())), x + 8, y + 15, BAD, false);
            return;
        }
        Prompt problem = problem();
        Component title = problem == null ? text("none_picked") : problem.title();
        boolean two = problem != null && problem.detail() != NOTHING;
        graphics.drawString(font, title, x + (BAR_W - font.width(title)) / 2, y + (two ? 4 : 10), two ? DARK : PALE, false);
        if (two)
            graphics.drawString(font, problem.detail(), x + (BAR_W - font.width(problem.detail())) / 2, y + 15, PALE, false);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, (imageWidth - font.width(title)) / 2, 3, 0xFFFFFF, false);
        graphics.drawString(font, playerInventoryTitle, 9, 143, DARK, false);
        graphics.drawString(font, text("colored"), 32, 52, DARK, false);
        graphics.drawString(font, text("white"), 178, 52, DARK, false);
        if (menu.paid()) {
            Component picks = text("picks", picks());
            graphics.drawString(font, picks, 170 - font.width(picks), 52, picks() > 0 ? GOOD : PALE, false);
        }
    }

    // ---- input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (FactorList list : List.of(colored, white)) {
                Row row = list.at(mouseX, mouseY);
                if (row != null) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    picked = row;
                    recycling = false;
                    return true;
                }
                if (list.onTrack(mouseX, mouseY)) {
                    dragging = list;
                    list.dragTo(mouseY);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging != null) {
            dragging.dragTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = null;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        for (FactorList list : List.of(colored, white))
            if (isHovering(list.x, LIST_Y, list.width, list.height(), mouseX, mouseY)) {
                list.scrollTo(list.scroll - (int) Math.signum(scrollY));
                return true;
            }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
