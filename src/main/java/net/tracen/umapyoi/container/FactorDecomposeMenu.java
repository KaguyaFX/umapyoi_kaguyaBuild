package net.tracen.umapyoi.container;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.registry.UmaFactorRegistry;
import net.tracen.umapyoi.registry.factors.FactorData;
import net.tracen.umapyoi.registry.factors.FactorType;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static net.tracen.umapyoi.block.BlockRegistry.FACTOR_DECOMPOSE_TABLE;
import static net.tracen.umapyoi.item.ItemRegistry.*;
import static net.tracen.umapyoi.item.data.DataComponentsTypeRegistry.COLORED_PICKS;
import static net.tracen.umapyoi.item.data.DataComponentsTypeRegistry.FACTOR_DATA;
import static net.tracen.umapyoi.utils.Inheritance.*;

public class FactorDecomposeMenu extends AbstractContainerMenu {
    /** Button ids; TAKE_BASE + i takes out factor i of the will. */
    public static final int PAY = 0, CONVERT = 1, TAKE_BASE = 2;

    private final ContainerLevelAccess access;
    private final SimpleContainer inputs = new SimpleContainer(2);
    private final DataSlot takenLevel = addDataSlot(DataSlot.standalone());

    public FactorDecomposeMenu(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access) {
        super(type, id);
        this.access = access;
        this.addSlot(new Slot(inputs, 0, 9, 21) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(UMA_FACTOR_ITEM.get());
            }
        });
        this.addSlot(new Slot(inputs, 1, 9, 43) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(FACTOR_BOOK.get());
            }
        });

        for (int i = 0; i < 3; ++i)
            for (int j = 0; j < 9; ++j)
                this.addSlot(new Slot(inventory, j + i * 9 + 9, 9 + j * 18, 154 + i * 18));
        for (int k = 0; k < 9; ++k)
            this.addSlot(new Slot(inventory, k, 9 + k * 18, 212));
    }

    public FactorDecomposeMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        this(ContainerRegistry.FACTOR_DECOMPOSE_MENU.get(), id, inventory, access);
    }

    public FactorDecomposeMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public ItemStack will() {
        return inputs.getItem(0);
    }

    public boolean paid() {
        return will().has(COLORED_PICKS);
    }

    public boolean canPay() {
        return will().is(UMA_FACTOR_ITEM.get()) && !paid() && !factors(will()).isEmpty()
                && inputs.getItem(1).is(FACTOR_BOOK.get());
    }

    public int jewels() {
        return paid() ? OPENED_JEWELS : UNOPENED_JEWELS;
    }

    /** The level of the factor taken out last, after the loss. */
    public int takenLevel() {
        return takenLevel.get();
    }

    private void play(SoundEvent sound, float pitch) {
        access.execute((level, pos) -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 1F, pitch));
    }

    private static boolean gray(FactorData data) {
        return UmaFactorRegistry.REGISTRY.get(data.id()).getFactorType() == FactorType.OTHER;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        ItemStack will = will();
        if (player.level().isClientSide() || !will.is(UMA_FACTOR_ITEM.get()))
            return false;
        if (id == PAY) {
            if (!canPay())
                return false;
            inputs.removeItem(1, 1);
            will.set(COLORED_PICKS, INITIAL_PICKS);
            play(SoundEvents.BOOK_PAGE_TURN, 1F);
            return true;
        }
        if (id == CONVERT) {
            ItemStack jewels = new ItemStack(JEWEL.get(), jewels());
            inputs.removeItem(0, 1);
            player.getInventory().placeItemBackInInventory(jewels);
            play(SoundEvents.AMETHYST_CLUSTER_BREAK, 1F);
            return true;
        }

        List<FactorData> factors = factors(will);
        int index = id - TAKE_BASE;
        if (!paid() || index < 0 || index >= factors.size())
            return false;
        FactorData taken = factors.get(index);
        List<FactorData> remaining = new ArrayList<>(factors);
        remaining.remove(index);
        if (gray(taken)) {
            int[] grayIndices = IntStream.range(0, remaining.size()).filter(i -> gray(remaining.get(i))).toArray();
            if (grayIndices.length > 0)
                remaining.remove(grayIndices[player.getRandom().nextInt(grayIndices.length)]);
        } else {
            int picks = will.get(COLORED_PICKS);
            if (picks <= 0)
                return false;
            will.set(COLORED_PICKS, picks - 1);
        }
        will.set(FACTOR_DATA, remaining);

        boolean dropped = taken.level() > 1 && player.getRandom().nextInt(100) < LEVEL_LOSS_PERCENT;
        takenLevel.set(dropped ? taken.level() - 1 : taken.level());
        // Crystal either way, duller when a level is gone.
        play(SoundEvents.AMETHYST_BLOCK_CHIME, dropped ? 0.7F : 1.3F);
        play(SoundEvents.AMETHYST_BLOCK_BREAK, dropped ? 0.8F : 1.2F);
        ItemStack shard = new ItemStack(FACTOR_SHARD.get());
        shard.set(FACTOR_DATA, List.of(new FactorData(taken.id(), takenLevel.get(), taken.tag())));
        player.getInventory().placeItemBackInInventory(shard);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.getSlot(index);
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int first = inputs.getContainerSize();
        boolean moved = index < first ? moveItemStackTo(stack, first, slots.size(), true)
                : moveItemStackTo(stack, 0, first, false);
        if (!moved)
            return ItemStack.EMPTY;
        if (stack.isEmpty())
            slot.set(ItemStack.EMPTY);
        else
            slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, FACTOR_DECOMPOSE_TABLE.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, inputs));
    }
}
