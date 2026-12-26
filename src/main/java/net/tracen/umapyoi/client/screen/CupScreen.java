package net.tracen.umapyoi.client.screen;

import static net.tracen.umapyoi.client.screen.CupArt.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.client.race.RaceArt;
import net.tracen.umapyoi.client.race.RaceFlowArt;
import net.tracen.umapyoi.client.tooltip.RaceTicketCardClient;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.race.Cup;
import net.tracen.umapyoi.race.CupActionPayload;
import net.tracen.umapyoi.race.CupActionPayload.Action;
import net.tracen.umapyoi.race.CupCondition;
import net.tracen.umapyoi.race.CupDraw;
import net.tracen.umapyoi.race.CupHistoryPayload;
import net.tracen.umapyoi.race.CupViewPayload;
import net.tracen.umapyoi.race.CustomRace;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.GachaRanking;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** The circuit machine: its main page first, with the settings of the last visit. */
public class CupScreen extends Screen {
    private static final int MIN = CustomRace.MIN_METERS, MAX = 4000;
    private static final int BAR_X = 70, BAR_WIDTH = 168, STEP = CustomRace.METERS_STEP;
    private static final List<Distance> DISTANCES = List.of(Distance.SPRINT, Distance.MILE, Distance.MEDIUM, Distance.LONG);
    private static final List<Surface> SURFACES = List.of(Surface.TURF, Surface.DIRT);
    private static CupDraw settings = CupDraw.DEFAULT;

    @Nullable
    private CupSchedule schedule;
    @Nullable
    private CupCondition explained;
    private Optional<Component> notice;
    private Tab tab = Tab.SETTINGS;
    private CupHistory history;
    private int historyRequests;
    private boolean pending;
    private int races = -1, dragging;

    private CupScreen(CupViewPayload view) {
        super(text("machine"));
        update(view);
    }

    public static void receive(CupViewPayload view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CupScreen screen) {
            if (view.show())
                screen.update(view);
            else
                screen.onClose();
        } else if (view.show() && minecraft.screen == null)
            minecraft.setScreen(new CupScreen(view));
    }

    /** Replies arrive in order, even if the player has already left and reopened the tab. */
    public static void receive(CupHistoryPayload payload) {
        if (Minecraft.getInstance().screen instanceof CupScreen screen && screen.historyRequests > 0) {
            screen.historyRequests--;
            if (screen.historyRequests == 0 && screen.tab == Tab.HISTORY && screen.schedule == null)
                screen.history.receive(payload);
        }
    }

    private void update(CupViewPayload view) {
        pending = false;
        dragging = 0;
        notice = view.notice();
        if (view.run().isPresent()) {
            tab = Tab.SETTINGS;
            settings = view.run().get().settings();
            schedule = new CupSchedule(view);
        } else if (schedule != null || races < 0) {
            schedule = null;
            tab = Tab.SETTINGS;
            races = settings.pool(Minecraft.getInstance().level).size();
        }
    }

    void send(Action action) {
        pending = action != Action.HISTORY;
        PacketDistributor.sendToServer(new CupActionPayload(action, action == Action.START ? Optional.of(settings) : Optional.empty()));
    }

    void review(CupHistoryPayload.Entry entry) {
        schedule = new CupSchedule(entry);
    }

    void backToHistory() {
        schedule = null;
    }

    private int left() {
        return schedule == null ? Math.max(23, (width - 396) / 2) : (width - 400) / 2;
    }

    private int top() {
        return (height - (schedule == null ? 218 : 232)) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x7D0A0C10);
        int x = left(), y = top();
        CupArt art = new CupArt(graphics, mouseX - x, mouseY - y);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        if (schedule != null) {
            schedule.render(art, pending);
            graphics.pose().popPose();
            schedule.tooltip(art, mouseX, mouseY);
            return;
        }
        for (Tab page : Tab.values())
            art.tab(page, tab == page);
        art.piece(0, 0, 0, 0, 256, 218);
        if (tab == Tab.HISTORY) {
            history.render(art);
            graphics.pose().popPose();
            history.tooltip(art, mouseX, mouseY);
        } else {
            art.center(text(tab == Tab.RULES ? "rules" : "machine"), 0, 3, 256, WHITE, true);
            if (tab == Tab.RULES)
                rules(art);
            else
                main(art);
            graphics.pose().translate(REGISTRATION, 0, 0);
            ItemStack ticket = registration(new CupArt(graphics, mouseX - x - REGISTRATION, mouseY - y));
            graphics.pose().popPose();
            if (!ticket.isEmpty() && art.over(REGISTRATION + 8, 156, 118, 16))
                graphics.renderTooltip(font, ticket, mouseX, mouseY);
        }
    }

    private void main(CupArt a) {
        a.label(text("surface"), 11, 25, INK);
        a.groove(63, 21, 114, 17, false);
        for (int i = 0; i < SURFACES.size(); i++) {
            Surface surface = SURFACES.get(i);
            boolean on = settings.surfaces().contains(surface);
            a.pill(65 + i * 56, 23, 54, 13, on, true);
            a.g.blit(RaceTicketCardClient.TEX, 70 + i * 56, 24, i * 16, 108, 13, 11);
            a.center(text("surface." + key(surface)), 82 + i * 58, 25, 32, on ? GREEN : SOFT, false);
        }
        Component factor = Component.literal(times(settings.rangeFactor()));
        a.right(factor, 245, 25, GREEN, false);
        int end = 242 - font.width(factor);
        Component count = text("races", races);
        a.compact(count, Math.max(178, end - font.width(count)), 25, end - 178, races < CupDraw.COUNT ? RED : GREEN, false);

        a.label(text("distance"), 11, 48, INK);
        a.groove(63, 44, 182, 17, false);
        for (int i = 0; i <= DISTANCES.size(); i++) {
            int x = 65 + 36 * i;
            boolean last = i == DISTANCES.size();
            boolean on = last ? settings.distances().isEmpty() : settings.distances().contains(DISTANCES.get(i));
            a.pill(x, 46, 34, 13, on, true);
            if (i > 0 && !on)
                a.g.fill(x - 1, 48, x, 57, 0xFFB0B6AE);
            a.center(text(last ? "custom" : key(DISTANCES.get(i))), x, 48, 34, on ? GREEN : SOFT, false);
        }
        range(a);

        a.label(text("rivals"), 11, 98, INK);
        a.groove(63, 94, 132, 16, true);
        a.piece(64, 95, 458, a.over(64, 95, 14, 14) ? 16 : 0, 14, 14);
        a.piece(180, 95, 474, a.over(180, 95, 14, 14) ? 16 : 0, 14, 14);
        Component grade = RaceArt.grade(settings.level());
        a.center(grade, 78, 98, 102, FastColor.ARGB32.lerp(0.45F, RaceArt.gradeColor(grade), WHITE), true);
        a.right(Component.literal(times(settings.levelFactor())), 245, 98, GREEN, false);

        a.label(text("schedule"), 11, 121, INK);
        a.groove(63, 117, 182, 17, false);
        a.pill(65, 119, 86, 13, !settings.hidden(), true);
        a.pill(153, 119, 90, 13, settings.hidden(), true);
        a.center(text("open"), 65, 121, 86, settings.hidden() ? SOFT : GREEN, false);
        a.center(hidden(), 153, 121, 90, settings.hidden() ? GREEN : SOFT, false);
        a.g.fill(11, 141, 245, 142, 0xFFA6AAA4);
        a.g.fill(11, 142, 245, 143, WHITE);

        a.label(text("rules.label"), 11, 153, INK);
        a.well(63, 148, 182, 20);
        if (settings.rules().isEmpty())
            a.label(text("no_rules"), 67, 154, SOFT);
        else
            a.summary(67, 150, 241, settings.rules(), false, false);
    }

    private static int handle(int meters) {
        return BAR_X + (meters - MIN) * BAR_WIDTH / (MAX - MIN);
    }

    private void range(CupArt a) {
        a.well(63, 64, 182, 23);
        a.piece(69, 68, 0, DISTANCE_ROW, 170, 8);
        List<Distance> classes = settings.distances();
        if (classes.isEmpty()) {
            int from = handle(settings.from()), to = handle(settings.to());
            shade(a, BAR_X, from);
            shade(a, to, BAR_X + BAR_WIDTH);
            lit(a, from, to);
            a.handle(from);
            a.handle(to);
            Component meters = Component.literal(settings.from() + "m ～ " + settings.to() + "m");
            a.label(meters, 69, 77, INK);
            Component names = names(DISTANCES.stream().filter(CupScreen::uses).toList());
            a.right(RaceFlowArt.fit(names, 166 - font.width(meters)), 239, 77, SOFT, false);
            return;
        }
        // Side by side, classes are one stretch.
        MutableComponent stretches = Component.empty();
        int start = low(classes.getFirst());
        for (Distance distance : DISTANCES)
            if (!classes.contains(distance))
                shade(a, handle(low(distance)), handle(end(distance)));
        for (int i = 0; i < classes.size(); i++) {
            Distance distance = classes.get(i);
            if (i + 1 < classes.size() && classes.get(i + 1).ordinal() == distance.ordinal() + 1)
                continue;
            lit(a, handle(start), handle(end(distance)));
            stretches.append(stretches.getSiblings().isEmpty() ? "" : "  ").append(start + "～" + high(distance) + "m");
            if (i + 1 < classes.size())
                start = low(classes.get(i + 1));
        }
        a.label(stretches, 69, 77, INK);
    }

    private static boolean uses(Distance distance) {
        return settings.distances().isEmpty() ? settings.from() <= distance.maximum && settings.to() >= distance.minimum
                : settings.distances().contains(distance);
    }

    private static int low(Distance distance) {
        return Math.max(MIN, distance.minimum);
    }

    private static int high(Distance distance) {
        return Math.min(MAX, distance.maximum);
    }

    /** Where the next class starts. */
    private static int end(Distance distance) {
        return distance == Distance.LONG ? MAX : distance.maximum + 1;
    }

    private static void shade(CupArt a, int from, int to) {
        a.g.fill(from, 69, to, 75, 0xA5181C20);
    }

    private static void lit(CupArt a, int from, int to) {
        a.g.fill(from, 68, to, 69, 0xFFFFF49C);
        a.g.fill(from, 75, to, 76, 0xFFFFF49C);
    }

    private void rules(CupArt a) {
        choices(a, MOODS, 18, true);
        choices(a, DEATH, 42, false);
        a.compact(text("locks"), 8, 70, 40, INK, false);
        for (int i = 0; i < LOCKS.size(); i++) {
            CupCondition lock = LOCKS.get(i);
            int x = 50 + i * 40;
            boolean on = settings.rules().contains(lock);
            a.pill(x, 64, 38, 20, on, false);
            Component label = text(lock.id + ".label");
            boolean fits = font.width(label) <= 18;
            a.icon(x + (fits ? 2 : 11), 66, lock);
            if (fits)
                a.center(label, x + 19, 70, 18, on ? GREEN : INK, false);
            if (a.over(x, 64, 38, 20))
                explained = lock;
        }
        a.g.fill(8, 88, 248, 89, 0xFFA8AEA6);
        a.g.fill(8, 89, 248, 90, WHITE);
        a.label(text("challenges"), 8, 94, INK);
        for (int i = 0; i < CHALLENGES.size(); i++) {
            CupCondition rule = CHALLENGES.get(i);
            int x = 8 + i % 2 * 122, y = 103 + i / 2 * 19;
            boolean on = settings.rules().contains(rule);
            a.pill(x, y, 118, 18, on, false);
            a.piece(x + 4, y + 6, on ? DOT_U : 500, 0, 6, 6);
            double worth = settings.factor(rule);
            Component factor = Component.literal(times(worth));
            RaceArt.line(a.g, rule.title(), x + 12, y + 5, 99 - font.width(factor), on ? GREEN : INK);
            a.right(factor, x + 114, y + 5, worth == 1 ? FAINT : worth < 1 ? RED : GREEN, false);
            if (a.over(x, y, 118, 18))
                explained = rule;
        }
        if (explained != null)
            explain(a, explained);
    }

    private void choices(CupArt a, List<CupCondition> group, int y, boolean mood) {
        int h = mood ? 20 : 18, inset = mood ? 1 : 2, line = y + h / 2 - 4;
        a.compact(text(mood ? "mood" : "death"), 8, line, 40, INK, false);
        a.groove(50, y, 198, h, false);
        int step = 196 / (group.size() + 1);
        for (int i = 0; i <= group.size(); i++) {
            int x = 52 + i * step;
            boolean on = i == 0 ? group.stream().noneMatch(settings.rules()::contains) : settings.rules().contains(group.get(i - 1));
            a.pill(x, y + inset, step - 2, h - 2 * inset, on, true);
            if (!on && i > 0)
                a.g.fill(x - 1, line - 1, x, line + 9, 0xFFB0B6AE);
            Component label;
            if (i == 0)
                label = text(mood ? "any" : "off");
            else {
                CupCondition rule = group.get(i - 1);
                label = text(rule.id + ".label");
                if (mood)
                    a.icon(x + 3, y + 2, rule);
                if (a.over(x - 1, y, step, h))
                    explained = rule;
            }
            if (mood && i > 0)
                a.center(label, x + 20, line, step - 25, on ? GREEN : SOFT, false);
            else
                a.center(label, x + 2, line, step - 6, on ? GREEN : SOFT, false);
        }
    }

    private void explain(CupArt a, CupCondition rule) {
        var lines = font.split(rule.description(), 228);
        int count = Math.min(2, lines.size());
        int y = 210 - 12 - 10 * (count + 1);
        a.groove(8, y, 240, 210 - y, true);
        double worth = settings.factor(rule);
        String factor = " " + times(worth);
        Component title = RaceFlowArt.fit(rule.title(), 228 - font.width(factor));
        a.g.drawString(font, title, 14, y + 6, LIME, true);
        a.g.drawString(font, factor, 14 + font.width(title), y + 6, worth == 1 ? 0xFFB0BAAE : LIME, true);
        for (int i = 0; i < count; i++)
            a.g.drawString(font, lines.get(i), 14, y + 16 + i * 10, WHITE, false);
    }

    private ItemStack registration(CupArt a) {
        a.piece(0, 0, REGISTRATION, 0, 134, 218);
        a.center(text("entry"), 0, 3, 134, WHITE, true);
        ItemStack soul = UmapyoiAPI.getUmaSoul(minecraft.player);
        boolean worn = UmaSoulUtils.hasSoulData(soul);
        a.compact(text("horse"), 9, 22, 25, SOFT, false);
        RaceArt.line(a.g, worn ? RaceArt.umaName(UmaSoulUtils.getName(soul)) : text("no_soul"), 36, 22, worn ? 72 : 90, INK);
        if (worn)
            a.piece(110, 19, UmaSoulUtils.getMotivation(soul).ordinal() * 18, 556, 16, 16);
        aptitudes(a, soul, worn);

        a.board(0, settings, settings.runFactor());
        a.label(text("perfect"), 14, 134, 0xFFB0BAAE);
        a.right(text("points", settings.perfect()), 120, 134, WHITE, true);

        ItemStack ticket = ticket();
        Component problem = problem(soul, ticket);
        if (!minecraft.player.hasInfiniteMaterials()) {
            boolean ticketMissing = ticket.isEmpty();
            if (ticketMissing)
                ticket = ItemRegistry.UMA_RACE_TICKET.get().getDefaultInstance();
            a.g.renderItem(ticket, 9, 156);
            a.label(text("ticket"), 28, 160, ticketMissing ? RED : INK);
        }
        Component message = problem != null ? problem : notice.orElse(Component.empty());
        a.center(message, 8, 180, 118, RED, false);
        a.button(8, 191, ENTER, text("enter"), !pending && problem == null);
        return ticket;
    }

    private void aptitudes(CupArt a, ItemStack soul, boolean worn) {
        boolean synthetic = settings.rules().contains(CupCondition.SYNTHETIC_FAN);
        Aptitude[] surfaceGrades = UmaSoulUtils.getSurfaceAptitude(soul);
        for (int i = 0; i < (synthetic ? 1 : 2); i++) {
            Surface surface = synthetic ? Surface.SYNTHETIC : SURFACES.get(i);
            int x = 11 + i * 58;
            boolean on = worn && (synthetic || settings.surfaces().contains(surface));
            a.piece(x, 39, on ? 184 : 240, DISTANCE_ROW, 54, 11);
            a.label(text("short." + key(surface)), x + 6, 40, on ? INK : FAINT);
            if (worn)
                a.right(Component.literal(surfaceGrades[surface.ordinal()].name()), x + 48, 40, on ? GREEN : RED, false);
        }
        Aptitude[] distanceGrades = UmaSoulUtils.getDistanceAptitude(soul);
        for (Distance distance : DISTANCES) {
            int x = 11 + distance.ordinal() * 28;
            boolean on = worn && uses(distance);
            a.piece(x, 52, on ? 296 : 324, DISTANCE_ROW, 26, 11);
            a.label(text("short." + key(distance)), x + 3, 53, on ? INK : FAINT);
            if (worn)
                a.right(Component.literal(distanceGrades[distance.ordinal()].name()), x + 23, 53, on ? GREEN : SOFT, false);
        }
    }

    private ItemStack ticket() {
        return minecraft.player.hasInfiniteMaterials() ? ItemStack.EMPTY : Cup.ticket(minecraft.player);
    }

    @Nullable
    private Component problem(ItemStack soul, ItemStack ticket) {
        if (!UmaSoulUtils.hasSoulData(soul))
            return text("need_soul");
        if (races < CupDraw.COUNT)
            return text("few");
        if (settings.rules().contains(CupCondition.NAMELESS) && UmapyoiAPI.getUmaDataRegistry(minecraft.level)
                .getOptional(UmaSoulUtils.getName(soul)).filter(data -> data.ranking() == GachaRanking.R).isEmpty())
            return text("need_r");
        if (!minecraft.player.hasInfiniteMaterials() && ticket.isEmpty())
            return text("need_ticket");
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (pending || button != 0)
            return false;
        double x = mouseX - left(), y = mouseY - top();
        boolean clicked = schedule != null ? schedule.click(this, x, y) : pageClick(x, y);
        if (clicked)
            clickSound();
        return clicked;
    }

    private void clickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private boolean pageClick(double x, double y) {
        for (Tab page : Tab.values()) {
            if (page == tab || !in(x, y, -21, page.y(), 22, 24))
                continue;
            tab = page;
            dragging = 0;
            if (page == Tab.HISTORY) {
                history = new CupHistory();
                historyRequests++;
                send(Action.HISTORY);
            }
            return true;
        }
        if (tab == Tab.HISTORY)
            return history.click(this, x, y);
        if (tab == Tab.SETTINGS && in(x, y, 11, 148, 234, 20)) {
            tab = Tab.RULES;
            return true;
        }
        if (in(x, y, REGISTRATION + 8, 191, 118, 19)) {
            if (problem(UmapyoiAPI.getUmaSoul(minecraft.player), ticket()) != null)
                return false;
            send(Action.START);
            return true;
        }
        return tab == Tab.RULES ? rulesClick(x, y) : mainClick(x, y);
    }

    private boolean change(CupDraw draw) {
        if (settings.equals(draw))
            return false;
        if (draw.from() != settings.from() || draw.to() != settings.to() || !draw.distances().equals(settings.distances()) || !draw.surfaces().equals(settings.surfaces()))
            races = draw.pool(minecraft.level).size();
        settings = draw;
        notice = Optional.empty();
        return true;
    }

    private boolean mainClick(double x, double y) {
        CupDraw s = settings;
        if (in(x, y, 63, 21, 114, 17)) {
            Surface surface = x < 120 ? Surface.TURF : Surface.DIRT;
            List<Surface> surfaces = new ArrayList<>(s.surfaces());
            if (!surfaces.remove(surface))
                surfaces.add(surface);
            return !surfaces.isEmpty() && change(settings.withSurfaces(surfaces));
        }
        if (in(x, y, 63, 44, 182, 17)) {
            int index = Math.clamp((int) (x - 64) / 36, 0, DISTANCES.size());
            List<Distance> classes = new ArrayList<>(s.distances());
            if (index == DISTANCES.size())
                return !classes.isEmpty() && setRange(low(classes.getFirst()), high(classes.getLast()));
            if (!classes.remove(DISTANCES.get(index)))
                classes.add(DISTANCES.get(index));
            Collections.sort(classes);
            return !classes.isEmpty() && change(s.withDistances(classes));
        }
        if (s.distances().isEmpty() && in(x, y, BAR_X - 2, 66, BAR_WIDTH + 5, 11)) {
            int from = handle(s.from()), to = handle(s.to());
            dragging = from == to ? 2 : x <= (from + to) / 2.0 ? -1 : 1;
            if (Math.min(Math.abs(x - from), Math.abs(x - to)) > 2.5)
                slide(x);
            return true;
        }
        if (in(x, y, 64, 95, 14, 14))
            return level(-1);
        if (in(x, y, 180, 95, 14, 14))
            return level(1);
        if (in(x, y, 63, 117, 182, 17))
            return change(settings.withHidden(x >= 152));
        return false;
    }

    private boolean setRange(int from, int to) {
        return change(settings.withRange(from, to));
    }

    /** When the handles coincide, the first movement decides which one to pull away. */
    private void slide(double x) {
        int steps = (MAX - MIN) / STEP;
        int meters = MIN + Math.clamp(Math.round((x - BAR_X) * steps / BAR_WIDTH), 0, steps) * STEP;
        if (dragging == 2) {
            if (meters == settings.from())
                return;
            dragging = meters < settings.from() ? -1 : 1;
        }
        if (dragging < 0)
            setRange(Math.min(meters, settings.to() / STEP * STEP), settings.to());
        else
            setRange(settings.from(), Math.max(meters, settings.from()));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!pending && button == 0 && dragging != 0) {
            slide(mouseX - left());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && dragging != 0) {
            dragging = 0;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean level(int direction) {
        int level = Math.clamp(settings.level() + direction * (hasShiftDown() ? 5 : 1), 1, CustomRace.MAX_LEVEL);
        return change(settings.withLevel(level));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!pending && schedule == null && tab == Tab.SETTINGS && scrollY != 0 && in(mouseX - left(), mouseY - top(), 11, 94, 234, 16)) {
            if (level(scrollY > 0 ? 1 : -1))
                clickSound();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean rulesClick(double x, double y) {
        if (in(x, y, 50, 18, 198, 20))
            return choose(MOODS, x);
        if (in(x, y, 50, 42, 198, 18))
            return choose(DEATH, x);
        for (int i = 0; i < LOCKS.size(); i++)
            if (in(x, y, 50 + i * 40, 64, 38, 20))
                return toggle(LOCKS.get(i));
        for (int i = 0; i < CHALLENGES.size(); i++)
            if (in(x, y, 8 + i % 2 * 122, 103 + i / 2 * 19, 118, 18))
                return toggle(CHALLENGES.get(i));
        return false;
    }

    private boolean choose(List<CupCondition> group, double x) {
        int index = Math.clamp((int) (x - 51) / (196 / (group.size() + 1)), 0, group.size());
        List<CupCondition> rules = new ArrayList<>(settings.rules());
        if (index > 0 && rules.contains(group.get(index - 1)))
            return false;
        rules.removeAll(group);
        if (index > 0)
            rules.add(group.get(index - 1));
        return setRules(rules);
    }

    private boolean toggle(CupCondition rule) {
        List<CupCondition> rules = new ArrayList<>(settings.rules());
        if (!rules.remove(rule))
            rules.add(rule);
        return setRules(rules);
    }

    private boolean setRules(List<CupCondition> rules) {
        return change(settings.withRules(rules));
    }
}
