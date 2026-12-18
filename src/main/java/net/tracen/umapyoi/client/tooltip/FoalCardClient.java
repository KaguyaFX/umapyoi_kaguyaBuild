package net.tracen.umapyoi.client.tooltip;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.item.factor.FoalCard;
import net.tracen.umapyoi.registry.factors.LineageParent;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.registry.umadata.UmaData;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.ClientUtils;
import net.tracen.umapyoi.utils.Inheritance;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** First what she gets, then the two wills it comes from, each with its parents. */
class FoalCardClient extends LineageCard {
    private static final int MIN_COLUMN = 112, MAX_COLUMN = 135, GAP = 10;

    private record Result(String name, String value) {}

    private final List<Result> blue = new ArrayList<>(), red = new ArrayList<>();
    private final List<ItemStack> wills;
    private final String name;
    private final int column;

    FoalCardClient(FoalCard card) {
        wills = List.of(card.left(), card.right());
        name = card.blank().isEmpty() ? "" : UmaSoulUtils.getTranslatedUmaName(UmaSoulUtils.getName(card.blank())).getString();
        Inheritance.Gains gains = Inheritance.gains(card.left(), card.right());
        gains.caps().forEach((stat, cap) -> blue.add(new Result(
                Component.translatable("gui.umapyoi.goddess.foal.cap", Component.translatable("gui.umapyoi.phone.stat." + stat.name().toLowerCase(java.util.Locale.ROOT))).getString(), "+" + cap)));
        gains.extras().forEach((factor, range) -> red.add(new Result(factor.getDescription().getString(),
                "+" + (range.min() == range.max() ? range.max() : range.min() + "~" + range.max()))));
        UmaData uma = card.blank().isEmpty() ? null : ClientUtils.getClientUmaDataRegistry().get(UmaSoulUtils.getName(card.blank()));
        gains.aptitudes().forEach((factor, steps) -> {
            String value = "+" + steps;
            if (uma != null) {
                Aptitude[] surfaces = uma.surfaceAptitude().clone(), distances = uma.distanceAptitude().clone();
                Aptitude before = factor.getGrade(surfaces, distances);
                factor.raise(surfaces, distances, steps);
                value = before + " → " + factor.getGrade(surfaces, distances);
            }
            red.add(new Result(factor.getDescription().getString(), value));
        });

        int widest = MIN_COLUMN;
        for (ItemStack will : wills) {
            for (UmaFactorStack factor : colored(will))
                widest = Math.max(widest, 4 + lineWidth(factor));
            for (LineageParent parent : parents(will))
                for (UmaFactorStack factor : stacks(parent.factors()))
                    widest = Math.max(widest, 10 + lineWidth(factor));
        }
        for (List<Result> list : List.of(blue, red))
            for (Result result : list)
                widest = Math.max(widest, font.width(result.name()) + font.width(result.value()) + 18);
        column = Math.min(widest, MAX_COLUMN);
    }

    private int resultRows() {
        return Math.max(blue.size(), red.size());
    }

    private static int willHeight(ItemStack will) {
        int height = LINE_STEP * (1 + colored(will).size()) + 1;
        for (LineageParent parent : parents(will))
            height += LINE_STEP * (1 + stacks(parent.factors()).size()) + 2;
        return height;
    }

    @Override
    public int getWidth(Font font) {
        return column * 2 + GAP;
    }

    @Override
    public int getHeight() {
        return (name.isEmpty() ? 0 : 12) + resultRows() * PLATE_STEP + 6 + Math.max(willHeight(wills.get(0)), willHeight(wills.get(1)));
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        if (!name.isEmpty()) {
            text(graphics, name, x, y, getWidth(font), TEXT);
            y += 12;
        }
        for (int side = 0; side < 2; side++) {
            List<Result> results = side == 0 ? blue : red;
            for (int i = 0; i < results.size(); i++)
                plate(graphics, side, results.get(i).name(), results.get(i).value(), x + side * (column + GAP), y + i * PLATE_STEP, column);
        }
        y += resultRows() * PLATE_STEP;
        graphics.fill(x, y + 1, x + getWidth(font), y + 2, TREE);
        for (int side = 0; side < 2; side++)
            will(graphics, wills.get(side), x + side * (column + GAP), y + 6);
    }

    private void will(GuiGraphics graphics, ItemStack will, int x, int y) {
        text(graphics, UmaSoulUtils.getTranslatedUmaName(UmaSoulUtils.getName(will)).getString(), x, y, column, TEXT);
        y += LINE_STEP;
        for (UmaFactorStack factor : colored(will)) {
            line(graphics, factor, x + 4, y, column - 4, 0);
            y += LINE_STEP;
        }
        int top = y;
        for (LineageParent parent : parents(will)) {
            y += 2;
            graphics.fill(x + 1, top, x + 2, y + 5, TREE);
            graphics.fill(x + 2, y + 4, x + 7, y + 5, TREE);
            text(graphics, name(parent), x + 10, y, column - 10, GRAY);
            y += LINE_STEP;
            for (UmaFactorStack factor : stacks(parent.factors())) {
                line(graphics, factor, x + 10, y, column - 10, 0.4F);
                y += LINE_STEP;
            }
        }
    }
}
