package net.tracen.umapyoi.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.item.ItemRegistry;

import static net.tracen.umapyoi.utils.Inheritance.MAX_USES;
import static net.tracen.umapyoi.utils.Inheritance.USES_PER_JEWEL;

public class FactorResearchTableBlockEntity extends BlockEntity {
    private final SimpleContainer jewels = new SimpleContainer(1);
    private int uses;

    public FactorResearchTableBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityRegistry.FACTOR_RESEARCH_TABLE.get(), pos, state);
        jewels.addListener(container -> recharge());
    }

    public SimpleContainer getJewels() {
        return jewels;
    }

    public int getUses() {
        return uses;
    }

    public void spendUse() {
        uses--;
        recharge();
    }

    private void recharge() {
        ItemStack stack = jewels.getItem(0);
        if (stack.is(ItemRegistry.JEWEL.get())) {
            int count = Math.min(stack.getCount(), (MAX_USES - uses) / USES_PER_JEWEL);
            stack.shrink(count);
            uses += count * USES_PER_JEWEL;
            if (count > 0 && level != null)
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1F, 1.2F);
        }
        setChanged();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        uses = Mth.clamp(tag.getInt("Uses"), 0, MAX_USES);
        jewels.setItem(0, ItemStack.parseOptional(registries, tag.getCompound("Jewels")));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Uses", uses);
        tag.put("Jewels", jewels.getItem(0).saveOptional(registries));
    }
}
