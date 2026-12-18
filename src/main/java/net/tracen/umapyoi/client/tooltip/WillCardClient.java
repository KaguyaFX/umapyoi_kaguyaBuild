package net.tracen.umapyoi.client.tooltip;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.item.factor.FactorReport;
import net.tracen.umapyoi.item.factor.WillCard;
import net.tracen.umapyoi.registry.factors.FactorType;
import net.tracen.umapyoi.registry.factors.LineageParent;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** Her own colored factors as plates, her parents below; Shift turns the card over to the white factors. */
class WillCardClient extends LineageCard {
    private static final int MIN_WIDTH = 156, MAX_WIDTH = 230, GAP = 10;
    /** More plates than this (wills from old versions) stand in two columns. */
    private static final int ONE_COLUMN = 4;

    private final List<UmaFactorStack> own, white;
    private final List<LineageParent> parents;
    private final String name, whiteCount;
    private final Component state;
    private final boolean family, whites, footer;
    private final int width, column;

    WillCardClient(WillCard card) {
        ItemStack will = card.will();
        own = colored(will);
        white = FactorReport.getFactorStacks(will).stream().filter(factor -> factor.getFactor().getFactorType() == FactorType.OTHER)
                .sorted(UmaFactorStack.UmaFactorStackComparator.INSTANCE).toList();
        parents = parents(will);
        name = UmaSoulUtils.getTranslatedUmaName(UmaSoulUtils.getName(will)).getString();
        whiteCount = Component.translatable("tooltip.umapyoi.will.white", white.size()).getString();

        boolean details = !UmapyoiConfig.TOOLTIP_SWITCH.get(), turned = Screen.hasShiftDown() && !white.isEmpty() && !details;
        family = !turned;
        whites = turned || details && !white.isEmpty();
        footer = !whites && !white.isEmpty();
        Integer picks = will.get(DataComponentsTypeRegistry.COLORED_PICKS);
        state = whites ? Component.literal(whiteCount) : picks == null ? Component.empty() : Component.translatable("tooltip.umapyoi.factors.opened", picks);

        int half = 0;
        for (LineageParent parent : parents) {
            half = Math.max(half, font.width(name(parent)));
            for (UmaFactorStack factor : stacks(parent.factors()))
                half = Math.max(half, lineWidth(factor));
        }
        for (UmaFactorStack factor : white)
            half = Math.max(half, lineWidth(factor));
        width = Math.clamp(Math.max(half * 2 + GAP, font.width(name) + 12 + font.width(state)), MIN_WIDTH, MAX_WIDTH);
        column = (width - GAP) / 2;
    }

    private int ownRows() {
        return own.size() > ONE_COLUMN ? (own.size() + 1) / 2 : own.size();
    }

    private int parentRows() {
        return parents.stream().mapToInt(parent -> stacks(parent.factors()).size()).max().orElse(0);
    }

    @Override
    public int getWidth(Font font) {
        return width;
    }

    @Override
    public int getHeight() {
        int height = 12;
        if (family) {
            height += ownRows() * PLATE_STEP;
            if (!parents.isEmpty())
                height += 8 + LINE_STEP * (1 + parentRows());
        }
        if (whites)
            height += 2 + (white.size() + 1) / 2 * LINE_STEP;
        return height + (footer ? 13 : 0);
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        text(graphics, name, x, y, width - font.width(state) - 6, TEXT);
        right(graphics, state.getString(), x + width, y, GRAY);
        y += 12;
        if (family) {
            boolean two = own.size() > ONE_COLUMN;
            for (int i = 0; i < own.size(); i++)
                plate(graphics, own.get(i), two ? x + i % 2 * (column + GAP) : x, y + (two ? i / 2 : i) * PLATE_STEP, two ? column : width);
            y += ownRows() * PLATE_STEP;
            if (!parents.isEmpty()) {
                fork(graphics, x, y);
                y += 8;
                for (int i = 0; i < parents.size(); i++) {
                    int left = x + i * (column + GAP);
                    text(graphics, name(parents.get(i)), left, y, column, GRAY);
                    List<UmaFactorStack> factors = stacks(parents.get(i).factors());
                    for (int row = 0; row < factors.size(); row++)
                        line(graphics, factors.get(row), left, y + (row + 1) * LINE_STEP, column, 0.25F);
                }
                y += LINE_STEP * (1 + parentRows());
            }
        }
        if (whites) {
            for (int i = 0; i < white.size(); i++)
                line(graphics, white.get(i), x + i % 2 * (column + GAP), y + 2 + i / 2 * LINE_STEP, column, 0);
        }
        if (footer) {
            graphics.drawString(font, whiteCount, x, y + 4, FAINT);
            right(graphics, "Shift", x + width, y + 4, FAINT);
        }
    }

    /** From the plates down to the parents' names. */
    private void fork(GuiGraphics graphics, int x, int y) {
        int left = x + column / 2, right = left + column + GAP, middle = (left + right) / 2;
        graphics.fill(middle, y, middle + 1, y + 2, TREE);
        graphics.fill(left, y + 2, right + 1, y + 3, TREE);
        graphics.fill(left, y + 3, left + 1, y + 6, TREE);
        graphics.fill(right, y + 3, right + 1, y + 6, TREE);
    }
}
