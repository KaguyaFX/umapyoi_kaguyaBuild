package net.tracen.umapyoi.client.screen;

import javax.annotation.ParametersAreNonnullByDefault;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.client.race.RaceArt;
import net.tracen.umapyoi.client.race.RaceFlowArt;
import net.tracen.umapyoi.race.RaceJoinPayload;
import net.tracen.umapyoi.race.RaceMeeting;
import net.tracen.umapyoi.race.RaceMeetingClient;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.utils.ClientUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** The small window the join key opens: the race on now, whether one may run, and enter / watch / close. */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RaceJoinScreen extends Screen {
    private static final int W = 176, H = 132;
    private static final int[][] BUTTONS = { { 7, 66 }, { 77, 52 }, { 133, 36 } };
    private static final int BUTTON_Y = 106, BUTTON_H = 18;
    private final RaceJoinPayload answer;
    private final long openedAt = Util.getMillis();
    private int left, top;

    private RaceJoinScreen(RaceJoinPayload answer) {
        super(Component.translatable("key.umapyoi.race_join"));
        this.answer = answer;
    }

    public static void open(RaceJoinPayload answer) {
        Minecraft minecraft = Minecraft.getInstance();
        if (RaceMeetingClient.current() != null && minecraft.screen == null)
            minecraft.setScreen(new RaceJoinScreen(answer));
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
    }

    private boolean canEnter() {
        return answer.entered() || answer.problem().getString().isEmpty();
    }

    private boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        RaceMeetingPayload held = RaceMeetingClient.current();
        if (held == null) {
            this.onClose();
            return;
        }
        float in = RaceFlowArt.easeOut(Util.getMillis() - openedAt, 160);
        int x = this.left, y = this.top + Math.round(6 * (1 - in));
        RaceFlowArt.fade(in);
        RaceFlowArt.blit(graphics, RaceFlowArt.JOIN, x, y, 0, 0, W, H);
        Race race = ClientUtils.getRaceRegistry().get(held.race());
        if (race != null)
            RaceFlowArt.blit(graphics, RaceFlowArt.JOIN, x + 7, y + 6, 24 * RaceFlowArt.badge(race.ranking()), 170, 23, 11);
        boolean close = over(mouseX, mouseY, x + 158, y + 6, 11, 11);
        RaceFlowArt.blit(graphics, RaceFlowArt.JOIN, x + 158, y + 6, close ? 234 : 220, 104, 11, 11);
        if (!canEnter())
            RaceFlowArt.blit(graphics, RaceFlowArt.JOIN, x + 7, y + 87, 0, 136, 162, 15);
        for (int i = 0; i < 3; i++) {
            int bx = x + BUTTONS[i][0], bw = BUTTONS[i][1];
            boolean hover = over(mouseX, mouseY, bx, y + BUTTON_Y, bw, BUTTON_H);
            int v = i == 0 && !canEnter() ? 40 : hover ? 20 : 0;
            int base = i == 0 ? 0 : i == 1 ? 62 : 104;
            RaceFlowArt.blit(graphics, RaceFlowArt.JOIN, bx, y + BUTTON_Y, 180, base + (i == 0 ? v : Math.min(v, 20)), bw, BUTTON_H);
        }
        RaceFlowArt.opaque();

        RaceFlowArt.text(graphics, RaceFlowArt.fit(RaceArt.raceName(held.race()), 158 - 34 - 4), x + 34, y + 8, RaceFlowArt.faded(RaceFlowArt.WHITE, in), true);
        Component course = Component.empty().append(RaceArt.field(held.field())).append(" ").append(RaceArt.surface(held))
                .append(" " + RaceArt.meters(held.meters()) + " ").append(RaceArt.direction(held));
        RaceMeeting.Stage stage = held.stageNow();
        Component clock = stage == RaceMeeting.Stage.OPEN ? Component.translatable("gui.umapyoi.join.left", RaceMeetingClient.clock())
                : Component.translatable(stage.key());
        int clockW = this.font.width(clock);
        RaceFlowArt.text(graphics, RaceFlowArt.fit(course, 160 - clockW - 6), x + 8, y + 25, RaceFlowArt.faded(0xFF2C4E12, in), false);
        RaceFlowArt.text(graphics, clock, x + 168 - clockW, y + 25, RaceFlowArt.faded(0xFFC44424, in), false);

        int dark = RaceFlowArt.faded(0xFF404440, in);
        Component weather = Component.translatable(held.weatherNow().key()).append("·").append(Component.translatable(held.weatherNow().ground().key()));
        long players = held.rows().stream().filter(row -> !row.player().isEmpty()).count();
        RaceFlowArt.text(graphics, RaceFlowArt.fit(Component.translatable("gui.umapyoi.join.field", RaceArt.field(held.field())), 76), x + 12, y + 47, dark, false);
        RaceFlowArt.text(graphics, RaceFlowArt.fit(Component.translatable("gui.umapyoi.join.weather", weather), 74), x + 92, y + 47, dark, false);
        RaceFlowArt.text(graphics, RaceFlowArt.fit(Component.translatable("gui.umapyoi.join.distance", RaceArt.meters(held.meters())), 76), x + 12, y + 69, dark, false);
        RaceFlowArt.text(graphics, RaceFlowArt.fit(Component.translatable("gui.umapyoi.join.entries", players, held.rows().size()), 74), x + 92, y + 69, dark, false);

        Component state;
        int stateColor;
        if (answer.entered()) {
            state = Component.translatable("gui.umapyoi.join.entered");
            stateColor = 0xFF2A7618;
        } else if (canEnter()) {
            ItemStack soul = UmapyoiAPI.getUmaSoul(Minecraft.getInstance().player);
            state = Component.translatable("gui.umapyoi.join.can", RaceArt.umaName(UmaSoulUtils.getName(soul)));
            stateColor = 0xFF2A7618;
        } else {
            state = answer.problem();
            stateColor = 0xFFB22A2A;
        }
        state = RaceFlowArt.fit(state, 156);
        RaceFlowArt.text(graphics, state, x + 88 - this.font.width(state) / 2, y + 91, RaceFlowArt.faded(stateColor, in), false);
        Component[] labels = { Component.translatable(answer.entered() ? "gui.umapyoi.join.back" : "umapyoi.meeting.action.enter"),
                Component.translatable("umapyoi.meeting.action.watch"), Component.translatable("gui.umapyoi.join.close") };
        for (int i = 0; i < 3; i++) {
            Component label = RaceFlowArt.fit(labels[i], BUTTONS[i][1] - 4);
            int cx = x + BUTTONS[i][0] + BUTTONS[i][1] / 2;
            int color = i == 0 && !canEnter() ? 0xFFD8D8D8 : RaceFlowArt.WHITE;
            RaceFlowArt.text(graphics, label, cx - this.font.width(label) / 2, y + BUTTON_Y + 5, RaceFlowArt.faded(color, in), true);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // The world stays in view: no blur, no darkening.
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = this.left, y = this.top;
        if (button == 0) {
            if (over(mouseX, mouseY, x + 158, y + 6, 11, 11) || over(mouseX, mouseY, x + BUTTONS[2][0], y + BUTTON_Y, BUTTONS[2][1], BUTTON_H)) {
                this.onClose();
                return true;
            }
            if (over(mouseX, mouseY, x + BUTTONS[0][0], y + BUTTON_Y, BUTTONS[0][1], BUTTON_H) && canEnter()) {
                PacketDistributor.sendToServer(RaceJoinPayload.ask(RaceJoinPayload.ENTER));
                this.onClose();
                return true;
            }
            if (over(mouseX, mouseY, x + BUTTONS[1][0], y + BUTTON_Y, BUTTONS[1][1], BUTTON_H)) {
                PacketDistributor.sendToServer(RaceJoinPayload.ask(RaceJoinPayload.WATCH));
                this.onClose();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
