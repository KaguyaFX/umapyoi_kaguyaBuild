package net.tracen.umapyoi.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.container.RaceCustomMenu;
import net.tracen.umapyoi.network.CustomRacePacket;
import net.tracen.umapyoi.race.CustomRace;
import net.tracen.umapyoi.race.RaceWeather;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.utils.Surface;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The race select block's custom race page: what the race will be like, one row each, and the distance. */
public class RaceCustomScreen extends AbstractContainerScreen<RaceCustomMenu> {
    private static final ResourceLocation MOODS = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/motivations.png");
    private static final int DARK = 0x404040;
    private static final int ROWS = 7, ROW_Y = 16, ROW_STEP = 15, VALUE_X = 108, VALUE_W = 90;
    private static final String[] LABELS = {"type", "runners", "level", "mood", "weather", "field", "surface"};
    /** The slider: 37 steps of 4 px from 1000 m to 4600 m. */
    private static final int SLIDER_X = 13, SLIDER_Y = 133, STEP_W = 4;
    private static final int STEPS = (CustomRace.MAX_METERS - CustomRace.MIN_METERS) / CustomRace.METERS_STEP;

    /** What was chosen last time, for the next visit. */
    private static CustomRace last = CustomRace.DEFAULT;

    private CustomRace settings = last;
    private final List<StyledButton> arrows = new ArrayList<>();
    private boolean dragging;

    public RaceCustomScreen(RaceCustomMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 270;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        this.arrows.clear();
        for (int row = 0; row < ROWS; row++) {
            int r = row, y = this.topPos + ROW_Y + row * ROW_STEP + 2;
            this.arrows.add(this.addRenderableWidget(new StyledButton(this.leftPos + 52, y, 10, 10, StyledButton.Style.ARROW_LEFT,
                    Component::empty, () -> this.change(r, -1)).enabledWhen(() -> this.canChange(r, -1))));
            this.arrows.add(this.addRenderableWidget(new StyledButton(this.leftPos + 154, y, 10, 10, StyledButton.Style.ARROW_RIGHT,
                    Component::empty, () -> this.change(r, 1)).enabledWhen(() -> this.canChange(r, 1))));
        }
        this.send();
    }

    // ---- choosing

    private List<ResourceLocation> fields() {
        if (this.minecraft == null || this.minecraft.level == null)
            return List.of(this.settings.field());
        return UmapyoiAPI.getRaceFieldRegistry(this.minecraft.level).stream().sorted().map(RaceField::id).toList();
    }

    private static int step(int by) {
        return Screen.hasShiftDown() ? by * 5 : by;
    }

    private static int wrap(int value, int count) {
        return Math.floorMod(value, count);
    }

    /** Numbers stop at their ends; lists go round. */
    private boolean canChange(int row, int by) {
        CustomRace s = this.settings;
        return switch (row) {
            case 1 -> by < 0 ? s.runners() > CustomRace.minRunners(s.trial()) : s.runners() < CustomRace.MAX_RUNNERS;
            case 2 -> by < 0 ? s.level() > 1 : s.level() < CustomRace.MAX_LEVEL;
            default -> true;
        };
    }

    private void change(int row, int by) {
        CustomRace s = this.settings;
        this.set(switch (row) {
            case 0 -> s.withTrial(!s.trial());
            case 1 -> s.withRunners(s.runners() + step(by));
            case 2 -> s.withLevel(s.level() + step(by));
            case 3 -> s.withMood(wrap(s.mood() + by, Motivations.values().length + 1));
            case 4 -> s.withWeather(wrap(s.weather() + by, RaceWeather.values().length + 1));
            case 5 -> {
                List<ResourceLocation> fields = this.fields();
                yield fields.isEmpty() ? s : s.withField(fields.get(wrap(fields.indexOf(s.field()) + by, fields.size())));
            }
            case 6 -> {
                List<Surface> surfaces = Arrays.asList(CustomRace.SURFACES);
                yield s.withSurface(CustomRace.SURFACES[wrap(surfaces.indexOf(s.surface()) + by, surfaces.size())]);
            }
            default -> s;
        });
    }

    private void set(CustomRace settings) {
        if (settings.equals(this.settings))
            return;
        this.settings = settings;
        last = settings;
        this.send();
    }

    private void send() {
        PacketDistributor.sendToServer(new CustomRacePacket(this.settings));
    }

    private int knobStep() {
        return (this.settings.meters() - CustomRace.MIN_METERS) / CustomRace.METERS_STEP;
    }

    private boolean onSlider(double mouseX, double mouseY) {
        double x = mouseX - this.leftPos, y = mouseY - this.topPos;
        return x >= SLIDER_X && x < SLIDER_X + STEPS * STEP_W + 5 && y >= SLIDER_Y - 2 && y < SLIDER_Y + 13;
    }

    private void slideTo(double mouseX) {
        int at = Mth.clamp((int) Math.round((mouseX - this.leftPos - SLIDER_X - 2) / STEP_W), 0, STEPS);
        this.set(this.settings.withMeters(CustomRace.MIN_METERS + at * CustomRace.METERS_STEP));
    }

    /** The row under the mouse, or -1. */
    private int rowAt(double mouseX, double mouseY) {
        double x = mouseX - this.leftPos, y = mouseY - this.topPos - ROW_Y;
        if (x < 8 || x >= 166 || y < 0 || y >= ROWS * ROW_STEP)
            return -1;
        return (int) (y / ROW_STEP);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (RaceSelectTabs.click(mouseX, mouseY, this.leftPos, this.topPos, 1, this.menu.containerId))
            return true;
        if (button == 0 && this.onSlider(mouseX, mouseY)) {
            this.dragging = true;
            this.slideTo(mouseX);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.dragging) {
            this.slideTo(mouseX);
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
        int by = scrollY > 0 ? 1 : scrollY < 0 ? -1 : 0;
        if (by == 0)
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        if (this.onSlider(mouseX, mouseY)) {
            this.set(this.settings.withMeters(this.settings.meters() + step(by) * CustomRace.METERS_STEP));
            return true;
        }
        int row = this.rowAt(mouseX, mouseY);
        if (row >= 0) {
            if (this.canChange(row, by))
                this.change(row, by);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return super.hasClickedOutside(mouseX, mouseY, left, top, button) && RaceSelectTabs.at(mouseX, mouseY, left, top) < 0;
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (StyledButton arrow : this.arrows)
            arrow.refresh();
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        RaceSelectTabs.tooltip(graphics, this.font, this.leftPos, this.topPos, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos, y = this.topPos;
        graphics.blit(RaceSelectTabs.TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, 256, 272);
        RaceSelectTabs.render(graphics, this.font, x, y, 1, mouseX, mouseY);
        int mood = this.settings.mood();
        graphics.blit(MOODS, x + 76, y + ROW_Y + 3 * ROW_STEP, 0, mood <= 0 ? 75 : (mood - 1) * 15, 64, 14, 64, 96);
        int knobX = x + SLIDER_X + this.knobStep() * STEP_W;
        boolean lit = this.dragging || this.onSlider(mouseX, mouseY);
        graphics.blit(RaceSelectTabs.TEXTURE, knobX, y + SLIDER_Y, lit ? 188 : 180, 56, 5, 11, 256, 272);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, (this.imageWidth - this.font.width(this.title)) / 2, 3, 0xFFFFFF);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, DARK, false);
        for (int row = 0; row < ROWS; row++) {
            int y = ROW_Y + row * ROW_STEP + 3;
            graphics.drawString(this.font, Component.translatable("gui.umapyoi.custom_race." + LABELS[row]), 8, y, DARK, false);
            if (row == 3)
                this.centered(graphics, CustomRace.moodName(this.settings.mood()), VALUE_X + 5, y, 48);
            else
                this.centered(graphics, this.value(row), VALUE_X, y, VALUE_W);
        }
        int y = 123;
        graphics.drawString(this.font, Component.translatable("gui.umapyoi.custom_race.distance"), 8, y, DARK, false);
        Component distance = Component.literal(this.settings.meters() + "m  ").append(
                Component.translatable("gui.umapyoi.custom_race.category." + this.settings.category().name().toLowerCase(Locale.ROOT)));
        graphics.drawString(this.font, distance, VALUE_X - this.font.width(distance) / 2, y, DARK, false);
    }

    private Component value(int row) {
        CustomRace s = this.settings;
        return switch (row) {
            case 0 -> CustomRace.typeName(s.trial());
            case 1 -> Component.literal(Integer.toString(s.runners()));
            case 2 -> Component.translatable("umastatus.level." + s.level());
            case 4 -> CustomRace.weatherName(s.weather());
            case 5 -> CustomRace.fieldName(s.field(), this.minecraft == null || this.minecraft.level == null ? null : this.minecraft.level.registryAccess());
            case 6 -> Component.translatable("race.umapyoi.surface." + s.surface().name().toLowerCase(Locale.ROOT));
            default -> Component.empty();
        };
    }

    /** White text centred on x, cut short if it doesn't fit. */
    private void centered(GuiGraphics graphics, Component text, int x, int y, int width) {
        FormattedCharSequence line = text.getVisualOrderText();
        if (this.font.width(text) > width)
            line = net.minecraft.locale.Language.getInstance().getVisualOrder(
                    FormattedText.composite(this.font.substrByWidth(text, width - this.font.width("…")), FormattedText.of("…")));
        graphics.drawString(this.font, line, x - this.font.width(line) / 2, y, 0xFFFFFF, true);
    }
}
