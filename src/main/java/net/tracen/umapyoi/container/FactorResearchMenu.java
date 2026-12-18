package net.tracen.umapyoi.container;

import com.google.common.base.Equivalence;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.entity.FactorResearchTableBlockEntity;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.item.factor.FactorReport;
import net.tracen.umapyoi.registry.factors.FactorType;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.utils.UmaFactorUtils;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static net.tracen.umapyoi.item.ItemRegistry.UMA_FACTOR_ITEM;

public class FactorResearchMenu extends ItemCombinerMenu {
    @Nullable
    private final FactorResearchTableBlockEntity table;
    private final DataSlot uses = DataSlot.standalone();
    private final Slot jewelSlot;

    public FactorResearchMenu(int pContainerId, Inventory pPlayerInventory) {
        this(pContainerId, pPlayerInventory, ContainerLevelAccess.NULL);
    }

    public FactorResearchMenu(int pContainerId, Inventory pPlayerInventory, ContainerLevelAccess pAccess) {
        super(ContainerRegistry.FACTOR_RESEARCH_MENU.get(), pContainerId, pPlayerInventory, pAccess);
        table = pAccess.evaluate((level, pos) -> (FactorResearchTableBlockEntity) level.getBlockEntity(pos)).orElse(null);
        jewelSlot = addSlot(new Slot(table == null ? new SimpleContainer(1) : table.getJewels(), 0, 9, 73) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ItemRegistry.JEWEL.get());
            }
        });
        addDataSlot(uses).set(getUses());
        // The window is taller than an anvil's, so the player's inventory sits lower.
        for (int i = getResultSlot() + 1; i < jewelSlot.index; i++) {
            Slot old = slots.get(i), moved = new Slot(pPlayerInventory, old.getContainerSlot(), old.x, old.y + 26);
            moved.index = i;
            slots.set(i, moved);
        }
    }

    public int getUses() {
        return table == null ? uses.get() : table.getUses();
    }

    @Override
    public void broadcastChanges() {
        // Another player can spend the last use or refill the table.
        if (uses.get() != getUses()) {
            uses.set(getUses());
            createResult();
        }
        super.broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        ItemStack stack = slot.getItem();
        if (!stack.is(ItemRegistry.JEWEL.get()))
            return super.quickMoveStack(player, index);

        ItemStack original = stack.copy();
        boolean moved = slot == jewelSlot
                ? moveItemStackTo(stack, getResultSlot() + 1, jewelSlot.index, true)
                : moveItemStackTo(stack, jewelSlot.index, jewelSlot.index + 1, false);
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
    protected boolean mayPickup(Player pPlayer, boolean pHasStack) {
        return problem() == null;
    }

    private static Component message(String key) {
        return Component.translatable("gui.umapyoi.research." + key);
    }

    public boolean hasMaterials() {
        return !inputSlots.getItem(0).isEmpty() && !inputSlots.getItem(1).isEmpty();
    }

    /** Why there is no result, or null when there is one. */
    @Nullable
    public Component problem() {
        if (!hasMaterials())
            return message("insert");
        List<UmaFactorStack> ours = FactorReport.getFactorStacks(inputSlots.getItem(0));
        List<UmaFactorStack> theirs = FactorReport.getFactorStacks(inputSlots.getItem(1));
        boolean will = isFactorItem(inputSlots.getItem(0));
        if (will) {
            FactorType clash = clash(ours, theirs);
            if (clash != null)
                return message("clash_" + clash);
        } else if (!sameKind(ours, theirs))
            return message("other_kind");
        List<UmaFactorStack> merged = merge(ours, theirs);
        if (!gains(merged, ours) || !will && !gains(merged, theirs))
            return message("no_change");
        return getUses() <= 0 ? message("no_uses") : null;
    }

    /** Shards bundle white factors; the others only merge with their own kind. */
    private static boolean sameKind(List<UmaFactorStack> ours, List<UmaFactorStack> theirs) {
        if (ours.isEmpty() || theirs.isEmpty())
            return false;
        var left = ours.getFirst().getFactor();
        var right = theirs.getFirst().getFactor();
        return left == right || left.getFactorType() == FactorType.OTHER && right.getFactorType() == FactorType.OTHER;
    }

    /** Does merging leave anything that wasn't there before, as a factor or a level? */
    private static boolean gains(List<UmaFactorStack> merged, List<UmaFactorStack> before) {
        return merged.stream().anyMatch(factor -> before.stream()
                .noneMatch(old -> factor.equalsFactorStackIgnoreVersion(old) && old.getLevel() >= factor.getLevel()));
    }

    private static FactorType group(UmaFactorStack stack) {
        FactorType type = stack.getFactor().getFactorType();
        return type == FactorType.APTITUDE ? FactorType.EXTRASTATUS : type;
    }

    /** The color of which the will already has another factor, or null. */
    @Nullable
    private static FactorType clash(List<UmaFactorStack> will, List<UmaFactorStack> shard) {
        List<UmaFactorStack> all = new ArrayList<>(will);
        for (UmaFactorStack incoming : shard) {
            FactorType color = group(incoming);
            // An old will can have several in one group. Any existing match can still merge.
            if (color == FactorType.OTHER || all.stream().anyMatch(incoming::equalsFactorStackIgnoreVersion))
                continue;
            if (all.stream().anyMatch(factor -> group(factor) == color))
                return color;
            all.add(incoming);
        }
        return null;
    }

    private static class eq extends Equivalence<UmaFactorStack> {
        @Override
        protected boolean doEquivalent(UmaFactorStack umaFactorStack, UmaFactorStack t1) {
            return umaFactorStack.getFactor().withStackEquals(umaFactorStack, t1);
        }

        @Override
        protected int doHash(UmaFactorStack umaFactorStack) {
            return umaFactorStack.getFactor().hashCode(umaFactorStack);
            // Note: Any factor implementation, if NBT related, shall ensure their hashCode(UmaFactorStack) function
            // is having a reasonable implementation or a degradation to O(n^2) time complexity in the implementation
            // below is likely to be happened.
        }
    }
    private final eq EQInstance = new eq();

    private List<UmaFactorStack> merge(List<UmaFactorStack> left, List<UmaFactorStack> right) {
        return new ArrayList<>(Stream.concat(
                left.stream().map(EQInstance::wrap).distinct(),
                right.stream().map(EQInstance::wrap).distinct()
        ).collect(Collectors.toMap(
                Function.identity(),
                Equivalence.Wrapper::get,
                UmaFactorUtils::merge,
                LinkedHashMap::new
        )).values());
    }

    @Override
    public void createResult() {
        if (problem() != null) {
            this.resultSlots.clearContent();
            return;
        }
        ItemStack left = this.inputSlots.getItem(0);
        ItemStack result = left.copyWithCount(1);
        result.set(DataComponentsTypeRegistry.FACTOR_DATA, UmaFactorUtils.serializeData(
                merge(FactorReport.getFactorStacks(left), FactorReport.getFactorStacks(this.inputSlots.getItem(1)))));
        this.resultSlots.setItem(0, result);
    }

    @Override
    protected boolean isValidBlock(BlockState pState) {
        return pState.is(BlockRegistry.FACTOR_RESEARCH_TABLE.get());
    }

    @Override
    public boolean canTakeItemForPickAll(@Nonnull ItemStack pStack, Slot pSlot) {
        return pSlot.container != this.resultSlots && super.canTakeItemForPickAll(pStack, pSlot);
    }

    private static boolean isSrcAvailable(ItemStack stack) {
        return isFactorItem(stack) || isFactorResearch(stack);
    }
    private static boolean isFactorItem(ItemStack stack) {
        return stack.is(UMA_FACTOR_ITEM.get());
    }
    private static boolean isFactorResearch(ItemStack stack) {
        return stack.is(ItemRegistry.FACTOR_SHARD.get());
    }

    @Nonnull
    @Override
    protected ItemCombinerMenuSlotDefinition createInputSlotDefinitions() {
        return ItemCombinerMenuSlotDefinition.create()
                .withSlot(0, 51, 73, FactorResearchMenu::isSrcAvailable)
                .withSlot(1, 91, 73, FactorResearchMenu::isFactorResearch)
                .withResultSlot(2, 151, 73)
                .build();
    }

    private List<ItemStack> getRelevantItems() {
        return List.of(this.inputSlots.getItem(0), this.inputSlots.getItem(1));
    }

    private void shrinkStackInSlot(int pIndex) {
        ItemStack itemstack = this.inputSlots.getItem(pIndex);
        itemstack.shrink(1);
        this.inputSlots.setItem(pIndex, itemstack);
    }

    @Override
    protected void onTake(Player player, ItemStack resultStack) {
        resultStack.onCraftedBy(player.level(), player, resultStack.getCount());
        this.resultSlots.awardUsedRecipes(player, this.getRelevantItems());
        if (table != null)
            table.spendUse();
        this.shrinkStackInSlot(0);
        this.shrinkStackInSlot(1);
        if (player.level().isClientSide())
            player.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1F, 1F);
    }
}
