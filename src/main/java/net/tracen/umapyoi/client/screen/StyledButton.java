package net.tracen.umapyoi.client.screen;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.tracen.umapyoi.Umapyoi;

/** Buttons drawn with the mod's own GUI art: green bar, small green button, page arrows. */
public class StyledButton extends AbstractButton {
    private static final ResourceLocation GODDESS = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID,
            "textures/gui/three_goddess.png");
    private static final ResourceLocation BLESSING = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID,
            "textures/gui/three_goddess_blessing.png");

    public enum Style {
        /** The statue's green bar (17 tall, any width up to 68). */
        BIG,
        /** Flat green button. */
        SMALL,
        /** 10x10 page arrows. */
        ARROW_LEFT, ARROW_RIGHT
    }

    private final Style style;
    private final Supplier<Component> label;
    private final Runnable action;
    private BooleanSupplier enabled = () -> true;
    private boolean fitLabel;

    public StyledButton(int x, int y, int width, int height, Style style, Supplier<Component> label, Runnable action) {
        super(x, y, width, height, Component.empty());
        this.style = style;
        this.label = label;
        this.action = action;
    }

    public StyledButton enabledWhen(BooleanSupplier enabled) {
        this.enabled = enabled;
        return this;
    }

    StyledButton fitLabel() {
        fitLabel = true;
        return this;
    }

    /** Centred text; if it is wider than the space, it slides back and forth like vanilla buttons, never squeezed. */
    static void drawFittedLabel(GuiGraphics graphics, Font font, Component text, int center, int y,
                                int width, int color, boolean shadow) {
        int length = font.width(text);
        if (length <= width) {
            graphics.drawString(font, text, center - length / 2, y, color, shadow);
            return;
        }
        int left = center - width / 2, over = length - width;
        double seconds = Util.getMillis() / 1000.0;
        double sway = Math.sin(Math.PI / 2 * Math.cos(Math.PI * 2 * seconds / Math.max(over * 0.5, 3.0))) / 2 + 0.5;
        graphics.enableScissor(left, y - 1, left + width, y + font.lineHeight + 1);
        graphics.drawString(font, text, left - (int) Mth.lerp(sway, 0, over), y, color, shadow);
        graphics.disableScissor();
    }

    private void drawLabel(GuiGraphics graphics, Font font, Component text, int y, int color, boolean shadow) {
        if (fitLabel)
            drawFittedLabel(graphics, font, text, getX() + width / 2, y, width - 4, color, shadow);
        else
            graphics.drawString(font, text, getX() + (width - font.width(text)) / 2, y, color, shadow);
    }

    public void refresh() {
        this.active = this.enabled.getAsBoolean();
    }

    @Override
    public void onPress() {
        this.action.run();
    }

    @Override
    public Component getMessage() {
        return this.label.get();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = this.getX(), y = this.getY();
        boolean hover = this.isHoveredOrFocused() && this.active;
        Font font = Minecraft.getInstance().font;
        Component text = this.label.get();
        switch (this.style) {
            case ARROW_LEFT, ARROW_RIGHT -> graphics.blit(BLESSING, x, y,
                    180 + (this.style == Style.ARROW_LEFT ? 20 : 0) + (hover ? 10 : 0), 0, 10, 10, 256, 128);
            case BIG -> {
                int v = this.active ? 4 : 23;
                graphics.blit(GODDESS, x, y, 181, v, this.width - 6, this.height);
                graphics.blit(GODDESS, x + this.width - 6, y, 181 + 62, v, 6, this.height);
                int color = this.active ? (hover ? 0xFFFFA0 : 0xFFFFFF) : 0xB8C8A0;
                drawLabel(graphics, font, text, y + 4, color, this.active);
            }
            case SMALL -> {
                int body = !this.active ? 0xFF5D7F2A : hover ? 0xFFA6E61E : 0xFF8FD40A;
                graphics.fill(x, y, x + this.width, y + this.height, 0xFF3F7A06);
                graphics.fill(x + 1, y + 1, x + this.width - 1, y + this.height - 1, body);
                drawLabel(graphics, font, text, y + (this.height - 8) / 2,
                        this.active ? 0xFFFFFF : 0xB8C8A0, false);
            }
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
