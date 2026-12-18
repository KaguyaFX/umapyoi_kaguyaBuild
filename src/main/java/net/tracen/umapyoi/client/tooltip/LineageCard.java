package net.tracen.umapyoi.client.tooltip;

import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.client.FactorLook;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.item.factor.FactorReport;
import net.tracen.umapyoi.item.factor.FoalCard;
import net.tracen.umapyoi.item.factor.WillCard;
import net.tracen.umapyoi.registry.factors.FactorData;
import net.tracen.umapyoi.registry.factors.FactorType;
import net.tracen.umapyoi.registry.factors.LineageParent;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.utils.UmaFactorUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * What the two cards about a family share. They are drawn straight onto the tooltip's own dark background, without a panel of
 * their own: plates for what counts most, colored lines for the rest.
 */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
abstract class LineageCard implements ClientTooltipComponent {
    static final int TEXT = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, FAINT = 0xFF76767E, TREE = 0xFF54308C;
    static final int PLATE = 13, PLATE_STEP = 15, LINE_STEP = 10;
    private static final int BLACK = 0xFF000000, HUSH = 0xFF5A5A64;
    /** Blue, red, green, gray as {@link FactorLook#color} counts them. */
    private static final int[] SOLID = { 0xFF2874BE, 0xFFBA3A48, 0xFF429434, 0xFF6C7078 };
    private static final int[] LIGHT = { 0xFF82C8FF, 0xFFFF969B, 0xFF96E678, 0xFFD6D8DE };

    final Font font = Minecraft.getInstance().font;

    static List<UmaFactorStack> colored(List<UmaFactorStack> factors) {
        return factors.stream().filter(factor -> factor.getFactor().getFactorType() != FactorType.OTHER)
                .sorted(Comparator.comparingInt(FactorLook::color)).toList();
    }

    static List<UmaFactorStack> colored(ItemStack will) {
        return colored(FactorReport.getFactorStacks(will));
    }

    static List<UmaFactorStack> stacks(List<FactorData> factors) {
        return colored(UmaFactorUtils.deserializeData(factors));
    }

    static List<LineageParent> parents(ItemStack will) {
        return will.getOrDefault(DataComponentsTypeRegistry.LINEAGE, List.of());
    }

    static String name(LineageParent parent) {
        return UmaSoulUtils.getTranslatedUmaName(parent.name()).getString();
    }

    /** How wide a line for this factor wants to be. */
    int lineWidth(UmaFactorStack factor) {
        return font.width(FactorLook.name(factor)) + 8 + font.width(FactorLook.level(factor.getLevel()));
    }

    void text(GuiGraphics graphics, String text, int x, int y, int width, int color) {
        graphics.drawString(font, FactorLook.cut(font, text, width), x, y, color);
    }

    void right(GuiGraphics graphics, String text, int right, int y, int color) {
        graphics.drawString(font, text, right - font.width(text) + 1, y, color);
    }

    /** hush: how far the color fades, 0 to 1. */
    void line(GuiGraphics graphics, UmaFactorStack factor, int x, int y, int width, float hush) {
        int color = FastColor.ARGB32.lerp(hush, LIGHT[FactorLook.color(factor)], HUSH);
        String level = FactorLook.level(factor.getLevel());
        text(graphics, FactorLook.name(factor), x, y, width - font.width(level) - 4, color);
        right(graphics, level, x + width, y, color);
    }

    void plate(GuiGraphics graphics, UmaFactorStack factor, int x, int y, int width) {
        plate(graphics, FactorLook.color(factor), FactorLook.name(factor), FactorLook.level(factor.getLevel()), x, y, width);
    }

    /** Like the buttons: a dark edge, a light upper rim; the value on a brighter field. */
    void plate(GuiGraphics graphics, int color, String name, String value, int x, int y, int width) {
        int solid = SOLID[color], body = FastColor.ARGB32.lerp(0.5F, solid, BLACK);
        int field = Math.max(20, font.width(value) + 8), split = x + width - 1 - field, bottom = y + PLATE - 1;
        graphics.fill(x + 1, y, x + width - 1, y + PLATE, BLACK);
        graphics.fill(x, y + 1, x + width, bottom, BLACK);
        shaded(graphics, x + 1, y + 1, split, bottom, body, 0.18F);
        shaded(graphics, split, y + 1, x + width - 1, bottom, solid, 0.4F);
        text(graphics, name, x + 5, y + 3, split - x - 7, TEXT);
        graphics.drawString(font, value, split + (field - font.width(value) + 1) / 2, y + 3, TEXT);
    }

    private static void shaded(GuiGraphics graphics, int left, int top, int right, int bottom, int color, float light) {
        graphics.fill(left, top, right, bottom, color);
        graphics.fill(left, top, right, top + 1, FastColor.ARGB32.lerp(light, color, TEXT));
        graphics.fill(left, bottom - 1, right, bottom, FastColor.ARGB32.lerp(0.32F, color, BLACK));
    }

    @SubscribeEvent
    public static void factories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(WillCard.class, WillCardClient::new);
        event.register(FoalCard.class, FoalCardClient::new);
    }
}
