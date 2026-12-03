package net.tracen.umapyoi.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.container.RaceCustomMenu;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.races.RaceRegistry;

/** The two tabs on the left of the race select block's pages: picking a race, and a custom one. */
final class RaceSelectTabs {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/custom_race.png");
    private static final int X = -22, W = 22, H = 24, SELECTED_W = 25;
    private static final int[] Y = {8, 34};
    private static final String[] NAMES = {"gui.umapyoi.custom_race.tab.select", "gui.umapyoi.custom_race.tab.custom"};

    private RaceSelectTabs() {
    }

    private static ItemStack icon(int tab) {
        ItemStack ticket = ItemRegistry.UMA_RACE_TICKET.get().getDefaultInstance();
        ticket.set(DataComponentsTypeRegistry.RACE_DATA, (tab == 0 ? RaceRegistry.ARIMA_KINEN : RaceRegistry.CUSTOM_RACE).location());
        return ticket;
    }

    /** The tab under the mouse, or -1. */
    static int at(double mouseX, double mouseY, int left, int top) {
        for (int tab = 0; tab < Y.length; tab++)
            if (mouseX >= left + X && mouseX < left + X + W && mouseY >= top + Y[tab] && mouseY < top + Y[tab] + H)
                return tab;
        return -1;
    }

    /** After the page's background: the open tab overlaps its edge. */
    static void render(GuiGraphics graphics, Font font, int left, int top, int open, int mouseX, int mouseY) {
        int hover = at(mouseX, mouseY, left, top);
        for (int tab = 0; tab < Y.length; tab++) {
            int x = left + X, y = top + Y[tab];
            if (tab == open)
                graphics.blit(TEXTURE, x, y, 180, 0, SELECTED_W, H, RaceCustomScreen.TEX, RaceCustomScreen.TEX);
            else
                graphics.blit(TEXTURE, x, y, hover == tab ? 208 : 180, 28, W, H, RaceCustomScreen.TEX, RaceCustomScreen.TEX);
            graphics.renderItem(icon(tab), x + 4, y + 4);
        }
    }

    static void tooltip(GuiGraphics graphics, Font font, int left, int top, int mouseX, int mouseY) {
        int hover = at(mouseX, mouseY, left, top);
        if (hover >= 0)
            graphics.renderTooltip(font, Component.translatable(NAMES[hover]), mouseX, mouseY);
    }

    /** @return whether the click was on a tab */
    static boolean click(double mouseX, double mouseY, int left, int top, int open, int containerId) {
        int tab = at(mouseX, mouseY, left, top);
        if (tab < 0)
            return false;
        if (tab != open) {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            if (minecraft.gameMode != null)
                minecraft.gameMode.handleInventoryButtonClick(containerId, RaceCustomMenu.BUTTON_OTHER_PAGE);
        }
        return true;
    }
}
