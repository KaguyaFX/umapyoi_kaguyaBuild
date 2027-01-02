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
import net.tracen.umapyoi.race.CourseLibrary;
import net.tracen.umapyoi.race.CustomRace;
import net.tracen.umapyoi.race.RaceLoop;
import net.tracen.umapyoi.race.RaceWeather;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

/**
 * The race select block's custom race page: a view of the course as it will be, then race or trial and the
 * racecourse, the ground and the weather as buttons, the distance, runners and level, and the mood.
 */
public class RaceCustomScreen extends AbstractContainerScreen<RaceCustomMenu> {
    static final int TEX = 512;
    private static final int LABEL = 0x404640;
    /** Rows that change by arrows or the wheel. */
    private static final int TYPE = 0, RUNNERS = 1, LEVEL = 2, MOOD = 3, WEATHER = 4, FIELD = 5, SURFACE = 6;
    /** The slider: 37 steps of 4 px from 1000 m to 4600 m. */
    private static final int SLIDER_X = 13, SLIDER_Y = 97, STEP_W = 4;
    private static final int STEPS = (CustomRace.MAX_METERS - CustomRace.MIN_METERS) / CustomRace.METERS_STEP;
    /** The button for the other ruler, its states below one another. */
    private static final ResourceLocation RULER = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/custom_race_ruler.png");
    private static final int RULER_X = 101, RULER_Y = 85, RULER_W = 16, RULER_H = 11;
    /** Where each category's colour is on the bar. */
    private static final int[] CATEGORY_BAR = {15, 35, 51, 75, 123};
    private static final int SURFACE_X = 8, SURFACE_STEP = 25, WEATHER_X = 86, WEATHER_STEP = 21, ICON_Y = 66, ICON_H = 16;
    private static final int MOOD_X = 55, MOOD_STEP = 19, MOOD_Y = 129;
    /** Category text colours: sprint, mile, medium, long, hyper. */
    private static final int[] CATEGORY_COLORS = {0x18446C, 0x185214, 0x603E08, 0x622C0A, 0x4C206C};

    /** What was chosen last time, for the next visit. */
    private static CustomRace last = CustomRace.DEFAULT;

    private CustomRace settings = last;
    private final List<StyledButton> arrows = new ArrayList<>();
    private boolean dragging;

    /**
     * The inner / outer panel (custom_race.png (240, 196, 30, 66)): out from under the page's right edge while the
     * racecourse has two loops of the surface (fully out at x 172, its left 4 still under the page), back under it
     * otherwise. Its buttons (280 + c * 21, 196 + state * 18, 19 x 16): auto, inner, outer; then for three loops
     * (Longchamp's turf), where it is a button longer: any, large, middle, small.
     */
    private static final int PANEL_Y = 16, PANEL_W = 30, PANEL_H = 66, PANEL_SLIDE = 26;
    private static final int LOOP_X = 7, LOOP_Y = 5, LOOP_STEP = 20, LOOP_W = 19, LOOP_H = 16;
    /** What the buttons choose from the top ({@link CustomRace#loop}), and the names of those choices by number. */
    private static final int[] TWO_LOOPS = { 0, 1, 2 }, THREE_LOOPS = { 0, 2, 3, 1 };
    private static final String[] TWO_NAMES = { "auto", "inner", "outer" }, THREE_NAMES = { "any", "small", "large", "middle" };
    /** Ticks to slide all the way. */
    private static final float SLIDE_TICKS = 6;
    private boolean loops;
    /**
     * The bar has two rulers: whole hundreds of metres, or the racecourse's official starts, a step each. The second is
     * there where the first can't reach them all (America's are in miles).
     */
    private boolean rulers, official;
    private List<Integer> starts = List.of();
    private int[] choices = TWO_LOOPS;
    private float slide, slideBefore;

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
        this.arrow(87, 51, FIELD, -1);
        this.arrow(156, 51, FIELD, 1);
        this.arrow(21, 113, RUNNERS, -1);
        this.arrow(67, 113, RUNNERS, 1);
        this.arrow(107, 113, LEVEL, -1);
        this.arrow(156, 113, LEVEL, 1);
        this.lookAtLoops();
        this.send();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.slideBefore = this.slide;
        this.slide = Mth.approach(this.slide, this.loops ? 1 : 0, 1 / SLIDE_TICKS);
    }

    /** Whether the racecourse chosen has two loops of the surface chosen (Kyoto's turf, Oi's dirt...) or three, and what to choose from. */
    private void lookAtLoops() {
        CourseLibrary.Venue venue = CourseLibrary.venue(this.settings.field(), CourseLibrary.METERS_PER_BLOCK);
        int count = venue == null ? 0 : venue.loops(this.settings.surface()).size();
        this.loops = count >= 2;
        if (this.loops)
            this.choices = count > 2 ? THREE_LOOPS : TWO_LOOPS;
        if (this.loops && this.settings.loop() >= this.choices.length)
            this.settings = this.settings.withLoop(0);
        this.lookAtStarts();
    }

    /** What the bar's ruler is for the racecourse, surface and loop chosen. */
    private void lookAtStarts() {
        CustomRace s = this.settings;
        this.rulers = CustomRace.official(s.field(), s.surface(), null).stream().anyMatch(meters -> meters != CustomRace.hundreds(meters));
        this.starts = this.rulers ? CustomRace.official(s.field(), s.surface(), this.loops ? RaceLoop.of(s.loop()) : null) : List.of();
        this.official = !this.starts.isEmpty() && (this.official || s.meters() != CustomRace.hundreds(s.meters()));
        this.settings = s.withMeters(this.official ? this.starts.get(this.nearestStart(s.meters())) : CustomRace.hundreds(s.meters()));
    }

    private int nearestStart(int meters) {
        int best = 0;
        for (int i = 1; i < this.starts.size(); i++)
            if (Math.abs(this.starts.get(i) - meters) < Math.abs(this.starts.get(best) - meters))
                best = i;
        return best;
    }

    private void changeRuler() {
        this.official = !this.official;
        this.settings = this.settings.withMeters(CustomRace.hundreds(this.settings.meters()));
        this.lookAtStarts();
        last = this.settings;
        this.send();
    }

    /** What a choice of loop is called here, for its translation key. */
    private String loopName(int loop) {
        return "gui.umapyoi.custom_race.loop." + (this.choices == THREE_LOOPS ? THREE_NAMES : TWO_NAMES)[loop];
    }

    private int panelHeight() {
        return PANEL_H + (this.choices.length - TWO_LOOPS.length) * LOOP_STEP;
    }

    /** The panel's left edge in the window's coordinates, slid this far out (0 = under the page, 1 = out). */
    private int panelX(float out) {
        float eased = out * out * (3 - 2 * out);
        return this.imageWidth - PANEL_W + Math.round(eased * PANEL_SLIDE);
    }

    private void arrow(int x, int y, int row, int by) {
        this.arrows.add(this.addRenderableWidget(new StyledButton(this.leftPos + x, this.topPos + y, 10, 10,
                by < 0 ? StyledButton.Style.ARROW_LEFT : StyledButton.Style.ARROW_RIGHT, Component::empty, () -> this.change(row, by))
                .enabledWhen(() -> this.canChange(row, by))));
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
            case RUNNERS -> by < 0 ? s.runners() > CustomRace.minRunners(s.trial()) : s.runners() < CustomRace.MAX_RUNNERS;
            case LEVEL -> by < 0 ? s.level() > 1 : s.level() < CustomRace.MAX_LEVEL;
            default -> true;
        };
    }

    private void change(int row, int by) {
        CustomRace s = this.settings;
        this.set(switch (row) {
            case TYPE -> s.withTrial(!s.trial());
            case RUNNERS -> s.withRunners(s.runners() + step(by));
            case LEVEL -> s.withLevel(s.level() + step(by));
            case MOOD -> s.withMood(wrap(s.mood() + by, Motivations.values().length + 1));
            case WEATHER -> s.withWeather(wrap(s.weather() + by, RaceWeather.values().length + 1));
            case FIELD -> {
                List<ResourceLocation> fields = this.fields();
                yield fields.isEmpty() ? s : s.withField(fields.get(wrap(fields.indexOf(s.field()) + by, fields.size())));
            }
            case SURFACE -> s.withSurface(CustomRace.SURFACES[wrap(this.surfaceIndex() + by, CustomRace.SURFACES.length)]);
            default -> s;
        });
    }

    private void set(CustomRace settings) {
        if (settings.equals(this.settings))
            return;
        this.settings = settings;
        this.lookAtLoops();
        last = this.settings;
        this.send();
    }

    private void send() {
        PacketDistributor.sendToServer(new CustomRacePacket(this.settings));
    }

    private int surfaceIndex() {
        return Math.max(0, Arrays.asList(CustomRace.SURFACES).indexOf(this.settings.surface()));
    }

    /** How many steps the bar has, and which of them the distance is. */
    private int steps() {
        return this.official ? this.starts.size() - 1 : STEPS;
    }

    private int knobStep() {
        return this.official ? this.nearestStart(this.settings.meters()) : (this.settings.meters() - CustomRace.MIN_METERS) / CustomRace.METERS_STEP;
    }

    private int metersAt(int step) {
        int at = Mth.clamp(step, 0, this.steps());
        return this.official ? this.starts.get(at) : CustomRace.MIN_METERS + at * CustomRace.METERS_STEP;
    }

    /** Pixels from the bar's first step to this one; the steps share out its whole length. */
    private int stepX(int step) {
        return Math.round(step * STEPS * STEP_W / (float) Math.max(1, this.steps()));
    }

    private boolean onRuler(double x, double y) {
        return this.rulers && in(x, y, RULER_X, RULER_Y, RULER_W, RULER_H);
    }

    // ---- where the mouse is (in the window's own coordinates)

    private static boolean in(double x, double y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }

    private boolean onSlider(double x, double y) {
        return x >= SLIDER_X && x < SLIDER_X + STEPS * STEP_W + 5 && y >= SLIDER_Y - 2 && y < SLIDER_Y + 13;
    }

    /** Race (0) or trial (1) half of the switch, or -1. */
    private static int typeAt(double x, double y) {
        return in(x, y, 9, 50, 36, 12) ? 0 : in(x, y, 45, 50, 36, 12) ? 1 : -1;
    }

    private static int surfaceAt(double x, double y) {
        for (int s = 0; s < CustomRace.SURFACES.length; s++)
            if (in(x, y, SURFACE_X + s * SURFACE_STEP, ICON_Y, 23, ICON_H))
                return s;
        return -1;
    }

    private static int weatherAt(double x, double y) {
        for (int w = 0; w <= RaceWeather.values().length; w++)
            if (in(x, y, WEATHER_X + w * WEATHER_STEP, ICON_Y, 19, ICON_H))
                return w;
        return -1;
    }

    /** The loop chosen by the button here ({@link CustomRace#loop}), only once the panel is all the way out; or -1. */
    private int loopAt(double x, double y) {
        if (!this.loops || this.slide < 1)
            return -1;
        int px = this.panelX(1);
        for (int i = 0; i < this.choices.length; i++)
            if (in(x, y, px + LOOP_X, PANEL_Y + LOOP_Y + i * LOOP_STEP, LOOP_W, LOOP_H))
                return this.choices[i];
        return -1;
    }

    /**
     * Where the panel is on the screen when all the way out, while it is out or on its way (so JEI keeps its list off it,
     * one area for the whole slide rather than a new one each tick), or null.
     */
    @Nullable
    public net.minecraft.client.renderer.Rect2i panelArea() {
        if (!this.loops && this.slide <= 0)
            return null;
        return new net.minecraft.client.renderer.Rect2i(this.leftPos + this.panelX(1), this.topPos + PANEL_Y, PANEL_W, this.panelHeight());
    }

    private boolean onPanel(double x, double y) {
        return this.slide > 0 && in(x, y, this.panelX(this.slide), PANEL_Y, PANEL_W, this.panelHeight());
    }

    private static int moodAt(double x, double y) {
        for (int m = 0; m <= Motivations.values().length; m++)
            if (in(x, y, MOOD_X + m * MOOD_STEP, MOOD_Y, 18, 16))
                return m;
        return -1;
    }

    /** The setting the wheel turns here, or -1. */
    private static int rowAt(double x, double y) {
        if (in(x, y, 8, 49, 75, 14))
            return TYPE;
        if (in(x, y, 85, 49, 83, 14))
            return FIELD;
        if (in(x, y, 8, ICON_Y, 73, ICON_H))
            return SURFACE;
        if (in(x, y, WEATHER_X, ICON_Y, 82, ICON_H))
            return WEATHER;
        if (in(x, y, 8, 111, 71, 14))
            return RUNNERS;
        if (in(x, y, 84, 111, 84, 14))
            return LEVEL;
        if (in(x, y, 8, MOOD_Y, 160, 16))
            return MOOD;
        return -1;
    }

    private void slideTo(double x) {
        this.set(this.settings.withMeters(this.metersAt((int) Math.round((x - SLIDER_X - 2) * this.steps() / (STEPS * STEP_W)))));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (RaceSelectTabs.click(mouseX, mouseY, this.leftPos, this.topPos, 1, this.menu.containerId))
            return true;
        double x = mouseX - this.leftPos, y = mouseY - this.topPos;
        if (button == 0) {
            if (this.onSlider(x, y)) {
                this.dragging = true;
                this.slideTo(x);
                return true;
            }
            if (this.onRuler(x, y)) {
                this.changeRuler();
                return true;
            }
            int loop = this.loopAt(x, y);
            if (loop >= 0) {
                this.set(this.settings.withLoop(loop));
                return true;
            }
            int type = typeAt(x, y), surface = surfaceAt(x, y), weather = weatherAt(x, y), mood = moodAt(x, y);
            if (type >= 0)
                this.set(this.settings.withTrial(type == 1));
            else if (surface >= 0)
                this.set(this.settings.withSurface(CustomRace.SURFACES[surface]));
            else if (weather >= 0)
                this.set(this.settings.withWeather(weather));
            else if (mood >= 0)
                this.set(this.settings.withMood(mood));
            if (type >= 0 || surface >= 0 || weather >= 0 || mood >= 0)
                return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.dragging) {
            this.slideTo(mouseX - this.leftPos);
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
        double x = mouseX - this.leftPos, y = mouseY - this.topPos;
        if (by == 0)
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        if (this.onSlider(x, y)) {
            this.set(this.settings.withMeters(this.metersAt(this.knobStep() + step(by))));
            return true;
        }
        if (this.loops && this.slide >= 1 && this.onPanel(x, y)) {
            int at = org.apache.commons.lang3.ArrayUtils.indexOf(this.choices, this.settings.loop());
            this.set(this.settings.withLoop(this.choices[Math.floorMod(at + by, this.choices.length)]));
            return true;
        }
        int row = rowAt(x, y);
        if (row >= 0) {
            if (this.canChange(row, by))
                this.change(row, by);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return super.hasClickedOutside(mouseX, mouseY, left, top, button) && RaceSelectTabs.at(mouseX, mouseY, left, top) < 0
                && !this.onPanel(mouseX - left, mouseY - top);
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (StyledButton arrow : this.arrows)
            arrow.refresh();
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        Component tip = this.tipAt(mouseX - this.leftPos, mouseY - this.topPos);
        if (tip != null)
            graphics.renderTooltip(this.font, tip, mouseX, mouseY);
        RaceSelectTabs.tooltip(graphics, this.font, this.leftPos, this.topPos, mouseX, mouseY);
    }

    /** What the icon under the mouse stands for. */
    @Nullable
    private Component tipAt(double x, double y) {
        int surface = surfaceAt(x, y), weather = weatherAt(x, y), mood = moodAt(x, y), loop = this.loopAt(x, y);
        if (loop >= 0)
            return Component.translatable(this.loopName(loop));
        if (this.onRuler(x, y))
            return Component.translatable("gui.umapyoi.custom_race.ruler." + (this.official ? "hundreds" : "official"));
        if (surface >= 0)
            return surfaceName(CustomRace.SURFACES[surface]);
        if (weather >= 0)
            return CustomRace.weatherName(weather);
        if (mood >= 0)
            return CustomRace.moodName(mood);
        if (in(x, y, 8, 111, 12, 14))
            return Component.translatable("gui.umapyoi.custom_race.runners");
        if (in(x, y, 84, 111, 18, 14))
            return Component.translatable("gui.umapyoi.custom_race.level");
        return null;
    }

    private static Component surfaceName(Surface surface) {
        return Component.translatable("race.umapyoi.surface." + surface.name().toLowerCase(Locale.ROOT));
    }

    /** A button's look: picked, under the mouse, or neither. */
    private static int state(boolean picked, boolean over) {
        return picked ? 2 : over ? 1 : 0;
    }

    /** The panel and its buttons, at where the slide has got to (drawn before the page, which hides its left part). */
    private void renderLoopPanel(GuiGraphics graphics, int x, int y, double mx, double my, float partialTick) {
        float out = Mth.lerp(partialTick, this.slideBefore, this.slide);
        if (out <= 0)
            return;
        int px = x + this.panelX(out), py = y + PANEL_Y;
        int longer = this.panelHeight() - PANEL_H, top = PANEL_H / 2;
        graphics.blit(RaceSelectTabs.TEXTURE, px, py, 240, 196, PANEL_W, top, TEX, TEX);
        graphics.blit(RaceSelectTabs.TEXTURE, px, py + top, 240, 196 + top - longer, PANEL_W, longer, TEX, TEX);
        graphics.blit(RaceSelectTabs.TEXTURE, px, py + top + longer, 240, 196 + top, PANEL_W, PANEL_H - top, TEX, TEX);
        int hover = this.loopAt(mx, my);
        for (int i = 0; i < this.choices.length; i++) {
            int loop = this.choices[i], st = state(this.settings.loop() == loop, hover == loop);
            int picture = this.choices == THREE_LOOPS ? TWO_LOOPS.length + i : i;
            graphics.blit(RaceSelectTabs.TEXTURE, px + LOOP_X, py + LOOP_Y + i * LOOP_STEP, 280 + picture * 21, 196 + st * 18, LOOP_W, LOOP_H, TEX, TEX);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos, y = this.topPos;
        double mx = mouseX - x, my = mouseY - y;
        CustomRace s = this.settings;
        // under the page: it slides out from beneath its right edge
        this.renderLoopPanel(graphics, x, y, mx, my, partialTick);
        graphics.blit(RaceSelectTabs.TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, TEX, TEX);
        RaceSelectTabs.render(graphics, this.font, x, y, 1, mouseX, mouseY);
        // The course as it will be: one picture per ground and weather.
        graphics.blit(RaceSelectTabs.TEXTURE, x + 9, y + 17, this.surfaceIndex() * 160, 280 + Mth.clamp(s.weather(), 0, 3) * 30, 158, 28, TEX, TEX);
        int capW = Mth.clamp(this.font.width(this.summary()) + 8, 48, 152);
        graphics.blit(RaceSelectTabs.TEXTURE, x + 11, y + 33, 370, 132, 6, 11, TEX, TEX);
        for (int at = 6; at < capW - 6; at += 16)
            graphics.blit(RaceSelectTabs.TEXTURE, x + 11 + at, y + 33, 376, 132, Math.min(16, capW - 6 - at), 11, TEX, TEX);
        graphics.blit(RaceSelectTabs.TEXTURE, x + 11 + capW - 6, y + 33, 392, 132, 6, 11, TEX, TEX);
        // Race or trial: the picked half lit, the other a little lighter under the mouse.
        int type = typeAt(mx, my);
        if (!s.trial())
            graphics.blit(RaceSelectTabs.TEXTURE, x + 9, y + 50, type == 0 ? 280 : 240, 0, 36, 12, TEX, TEX);
        else if (type == 0)
            graphics.blit(RaceSelectTabs.TEXTURE, x + 9, y + 50, 240, 32, 36, 12, TEX, TEX);
        if (s.trial())
            graphics.blit(RaceSelectTabs.TEXTURE, x + 45, y + 50, type == 1 ? 280 : 240, 16, 36, 12, TEX, TEX);
        else if (type == 1)
            graphics.blit(RaceSelectTabs.TEXTURE, x + 45, y + 50, 240, 32, 36, 12, TEX, TEX);
        int surfaceOver = surfaceAt(mx, my), weatherOver = weatherAt(mx, my), moodOver = moodAt(mx, my);
        for (int i = 0; i < CustomRace.SURFACES.length; i++)
            graphics.blit(RaceSelectTabs.TEXTURE, x + SURFACE_X + i * SURFACE_STEP, y + ICON_Y, 240 + i * 25,
                    52 + state(i == this.surfaceIndex(), i == surfaceOver) * 18, 23, 16, TEX, TEX);
        for (int i = 0; i <= RaceWeather.values().length; i++)
            graphics.blit(RaceSelectTabs.TEXTURE, x + WEATHER_X + i * WEATHER_STEP, y + ICON_Y, 320 + i * 21,
                    52 + state(i == s.weather(), i == weatherOver) * 18, 19, 16, TEX, TEX);
        graphics.blit(RaceSelectTabs.TEXTURE, x + 120, y + 85, 240 + this.categoryIndex() * 50, 112, 48, 11, TEX, TEX);
        for (int i = 0; i <= Motivations.values().length; i++)
            graphics.blit(RaceSelectTabs.TEXTURE, x + MOOD_X + i * MOOD_STEP, y + MOOD_Y, 240 + i * 20,
                    132 + state(i == s.mood(), i == moodOver) * 18, 18, 16, TEX, TEX);
        if (this.rulers)
            graphics.blit(RULER, x + RULER_X, y + RULER_Y, 0, state(this.official, this.onRuler(mx, my)) * RULER_H, RULER_W, RULER_H, RULER_W, RULER_H * 3);
        if (this.official)
            this.renderStarts(graphics, x + SLIDER_X + 2, y + SLIDER_Y + 3);
        int knobX = x + SLIDER_X + this.stepX(this.knobStep());
        boolean lit = this.dragging || this.onSlider(mx, my);
        graphics.blit(RaceSelectTabs.TEXTURE, knobX, y + SLIDER_Y, lit ? 188 : 180, 56, 5, 11, TEX, TEX);
    }

    /** The bar over the official starts: each with the colour of its category and a notch. */
    private void renderStarts(GuiGraphics graphics, int x, int y) {
        for (int i = 0; i <= this.steps(); i++) {
            int from = i == 0 ? -1 : (this.stepX(i - 1) + this.stepX(i)) / 2, to = i == this.steps() ? STEPS * STEP_W + 2 : (this.stepX(i) + this.stepX(i + 1)) / 2;
            graphics.blit(RaceSelectTabs.TEXTURE, x + from, y, to - from, 5, CATEGORY_BAR[categoryIndex(this.starts.get(i))], 100, 1, 5, TEX, TEX);
            graphics.fill(x + this.stepX(i), y + 2, x + this.stepX(i) + 1, y + 5, 0x90202820);
        }
    }

    /** Sprint, mile, medium, long, or hyper from 3700 m. */
    private static int categoryIndex(int meters) {
        return meters >= CustomRace.HYPER_FROM ? 4 : Mth.clamp(Distance.match(meters).ordinal(), 0, 3);
    }

    private int categoryIndex() {
        return categoryIndex(this.settings.meters());
    }

    private Component summary() {
        CustomRace s = this.settings;
        Component name = this.fieldName();
        // the course, once one is picked where there are several: Kyoto·R·In
        if (this.loops && s.loop() > 0)
            name = Component.empty().append(name).append("·").append(Component.translatable(this.loopName(s.loop()) + "_short"));
        return Component.empty().append(name).append("  ").append(surfaceName(s.surface())).append("·").append(CustomRace.weatherName(s.weather()));
    }

    private Component fieldName() {
        return CustomRace.fieldName(this.settings.field(), this.minecraft == null || this.minecraft.level == null ? null : this.minecraft.level.registryAccess(), true);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        CustomRace s = this.settings;
        graphics.drawString(this.font, this.title, (this.imageWidth - this.font.width(this.title)) / 2, 3, 0xFFFFFF);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, LABEL, false);
        graphics.drawString(this.font, this.cut(this.summary(), 144), 15, 35, 0xFFFFFF, true);
        this.centered(graphics, Component.translatable("gui.umapyoi.custom_race.race.short"), 27, 52, 34, !s.trial());
        this.centered(graphics, Component.translatable("gui.umapyoi.custom_race.trial.short"), 63, 52, 34, s.trial());
        this.centered(graphics, this.fieldName(), 126, 52, 56, true);
        Component distance = Component.translatable("gui.umapyoi.custom_race.distance").append("  " + s.meters() + "m");
        graphics.drawString(this.font, distance, 8, 87, 0x383E38, false);
        int category = this.categoryIndex();
        Component categoryName = Component.translatable("gui.umapyoi.custom_race.category."
                + (category == 4 ? "hyper" : s.category().name().toLowerCase(Locale.ROOT)));
        FormattedCharSequence line = this.cut(categoryName, 46);
        graphics.drawString(this.font, line, 144 - this.font.width(line) / 2, 87, CATEGORY_COLORS[category], false);
        this.centered(graphics, Component.literal(Integer.toString(s.runners())), 49, 114, 30, true);
        FormattedCharSequence ai = Component.literal("AI").getVisualOrderText();
        graphics.drawString(this.font, ai, 92 - this.font.width(ai) / 2, 114, LABEL, false);
        this.centered(graphics, Component.translatable("umastatus.level." + s.level()), 136, 114, 38, true);
        graphics.drawString(this.font, this.cut(Component.translatable("gui.umapyoi.custom_race.mood"), 45), 8, 133, LABEL, false);
    }

    private FormattedCharSequence cut(Component text, int width) {
        if (this.font.width(text) <= width)
            return text.getVisualOrderText();
        return net.minecraft.locale.Language.getInstance().getVisualOrder(
                FormattedText.composite(this.font.substrByWidth(text, width - this.font.width("…")), FormattedText.of("…")));
    }

    /** Text centred on x, cut short if it doesn't fit: white when lit, grey otherwise. */
    private void centered(GuiGraphics graphics, Component text, int x, int y, int width, boolean lit) {
        FormattedCharSequence line = this.cut(text, width);
        graphics.drawString(this.font, line, x - this.font.width(line) / 2, y, lit ? 0xFFFFFF : 0x4C524C, lit);
    }
}
