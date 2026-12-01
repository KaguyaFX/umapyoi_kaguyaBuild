package net.tracen.umapyoi.container;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.UmaRaceTicketItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.CustomRace;
import net.tracen.umapyoi.registry.races.RaceRegistry;

import javax.annotation.Nonnull;

/**
 * The race select block's second page: a debut ticket becomes a custom race ticket (EX) with what was chosen
 * ({@link CustomRace}). The choices come from the screen ({@link net.tracen.umapyoi.network.CustomRacePacket}).
 */
public class RaceCustomMenu extends AbstractContainerMenu {
    public static final Component TITLE = Component.translatable("container.umapyoi.custom_race");
    /** The button that goes to the other page. */
    public static final int BUTTON_OTHER_PAGE = 0;

    private final ContainerLevelAccess access;
    private CustomRace settings = CustomRace.DEFAULT;
    final Slot ticketSlot;
    final Slot resultSlot;
    private final Container container = new SimpleContainer(1) {
        @Override
        public void setChanged() {
            super.setChanged();
            RaceCustomMenu.this.slotsChanged(this);
        }
    };
    private final ResultContainer result = new ResultContainer();

    public RaceCustomMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL, ItemStack.EMPTY);
    }

    public RaceCustomMenu(int id, Inventory inventory, ContainerLevelAccess access, ItemStack ticket) {
        super(ContainerRegistry.RACE_CUSTOM_MENU.get(), id);
        this.access = access;
        this.ticketSlot = this.addSlot(new Slot(this.container, 0, 41, 154) {
            @Override
            public boolean mayPlace(@Nonnull ItemStack stack) {
                return isDebutTicket(stack);
            }
        });
        this.resultSlot = this.addSlot(new Slot(this.result, 0, 113, 154) {
            @Override
            public boolean mayPlace(@Nonnull ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(@Nonnull Player player, @Nonnull ItemStack stack) {
                stack.onCraftedBy(player.level(), player, stack.getCount());
                RaceCustomMenu.this.ticketSlot.remove(1);
                RaceCustomMenu.this.refresh();
                super.onTake(player, stack);
            }
        });
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                this.addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 188 + row * 18));
        for (int column = 0; column < 9; column++)
            this.addSlot(new Slot(inventory, column, 8 + column * 18, 246));
        if (!ticket.isEmpty())
            this.container.setItem(0, ticket);
    }

    public static MenuProvider provider(Level level, BlockPos pos, ItemStack ticket) {
        return new SimpleMenuProvider((id, inventory, player) -> new RaceCustomMenu(id, inventory, ContainerLevelAccess.create(level, pos), ticket), TITLE);
    }

    static boolean isDebutTicket(ItemStack stack) {
        return stack.is(ItemRegistry.UMA_RACE_TICKET.get()) && UmaRaceTicketItem.getRaceID(stack).equals(RaceRegistry.MAKE_DEBUT.location());
    }

    /**
     * Opens the block's other page, taking the debut ticket along (anything else in it goes back to the player).
     */
    static void switchPage(Player player, ContainerLevelAccess access, Container from, int ticketSlot, boolean toCustom) {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        ItemStack ticket = from.removeItemNoUpdate(ticketSlot);
        boolean opened = access.evaluate((level, pos) -> serverPlayer.openMenu(toCustom
                ? provider(level, pos, ticket) : RaceSelectMenu.provider(level, pos, ticket)).isPresent()).orElse(false);
        if (!opened && !ticket.isEmpty())
            player.getInventory().placeItemBackInInventory(ticket);
    }

    public CustomRace settings() {
        return this.settings;
    }

    /** What the player chose (checked here: it comes from the client). */
    public void choose(CustomRace settings) {
        this.settings = settings.clamped();
        this.refresh();
    }

    @Override
    public void slotsChanged(@Nonnull Container container) {
        super.slotsChanged(container);
        this.refresh();
    }

    /** The result, made on the server only: the client's copy of it comes from there. */
    private void refresh() {
        if (this.access == ContainerLevelAccess.NULL)
            return;
        if (!isDebutTicket(this.ticketSlot.getItem())) {
            this.result.setItem(0, ItemStack.EMPTY);
        } else {
            ItemStack ticket = ItemRegistry.UMA_RACE_TICKET.get().getDefaultInstance();
            ticket.set(DataComponentsTypeRegistry.RACE_DATA, RaceRegistry.CUSTOM_RACE.location());
            ticket.set(DataComponentsTypeRegistry.CUSTOM_RACE, this.settings);
            this.result.setItem(0, ticket);
        }
        this.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(@Nonnull Player player, int id) {
        if (id != BUTTON_OTHER_PAGE)
            return false;
        switchPage(player, this.access, this.container, 0, false);
        return true;
    }

    @Override
    public boolean stillValid(@Nonnull Player player) {
        return stillValid(this.access, player, BlockRegistry.RACE_SELECT_BLOCK.get());
    }

    @Nonnull
    @Override
    public ItemStack quickMoveStack(@Nonnull Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem())
            return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index == 1) {
            if (!this.moveItemStackTo(stack, 2, 38, true))
                return ItemStack.EMPTY;
            slot.onQuickCraft(stack, before);
        } else if (index == 0) {
            if (!this.moveItemStackTo(stack, 2, 38, false))
                return ItemStack.EMPTY;
        } else if (!isDebutTicket(stack) || !this.moveItemStackTo(stack, 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty())
            slot.set(ItemStack.EMPTY);
        else
            slot.setChanged();
        if (stack.getCount() == before.getCount())
            return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return before;
    }

    @Override
    public void removed(@Nonnull Player player) {
        super.removed(player);
        this.access.execute((level, pos) -> this.clearContainer(player, this.container));
    }
}
