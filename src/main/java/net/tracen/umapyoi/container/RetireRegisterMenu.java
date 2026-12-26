package net.tracen.umapyoi.container;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import javax.annotation.Nullable;

import com.google.common.collect.Lists;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.career.CareerManager;
import net.tracen.umapyoi.events.RetireEvent;
import net.tracen.umapyoi.item.UmaSoulItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.UmaFactorRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.factors.AptitudeFactor;
import net.tracen.umapyoi.registry.factors.FactorType;
import net.tracen.umapyoi.registry.factors.SkillFactor;
import net.tracen.umapyoi.registry.factors.UmaFactor;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.registry.umadata.UmaDataTraining;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.ResultRankingUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

public class RetireRegisterMenu extends AbstractContainerMenu {
    protected final ResultContainer resultSlots = new ResultContainer();
    protected final Container inputSlots = new SimpleContainer(1) {
        @Override
        public int getContainerSize() {
            return 1;
        };

        /**
         * For tile entities, ensures the chunk containing the tile entity is saved to
         * disk later - the game won't think it hasn't changed and skip it.
         */
        @Override
        public void setChanged() {
            super.setChanged();
            RetireRegisterMenu.this.slotsChanged(this);
        }
    };
    protected final ContainerLevelAccess access;
    protected final Player player;

    protected boolean mayPickup(Player pPlayer, boolean pHasStack) {
        return this.hasResult();
    }

    protected boolean hasResult() {
        ItemStack inputSoul = this.inputSlots.getItem(0);
        if (inputSoul.getItem() instanceof UmaSoulItem) {
            // A soul still in its three-year career can't be registered halfway.
            if (CareerManager.isInCareer(inputSoul))
                return false;
            return inputSoul.getOrDefault(DataComponentsTypeRegistry.UMADATA_TRAINING, new UmaDataTraining(1, 6, false)).hasTrained();
        }
        return false;
    }

    protected void onTake(Player player, ItemStack resultStack) {
        if (player.level().isClientSide())
            return;
        resultStack.onCraftedBy(player.level(), player, resultStack.getCount());
        this.resultSlots.awardUsedRecipes(player, this.getRelevantItems());
        ItemStack inputSoul = this.inputSlots.getItem(0).copy();
        ItemStack inputSoulCopy = inputSoul.copy();
        if (inputSoul.getItem() instanceof UmaSoulItem) {
        	inputSoul.remove(DataComponentsTypeRegistry.UMADATA_TRAINING);
            RetireEvent.Post evt = new RetireEvent.Post(inputSoulCopy, inputSoul, resultStack);
            NeoForge.EVENT_BUS.post(evt);
            this.inputSlots.setItem(0, inputSoul);
            this.access.execute((level, pos) -> {
                player.playSound(SoundEvents.PLAYER_LEVELUP, 1F, 1F);
            });
        }
    }
    
    private List<ItemStack> getRelevantItems() {
        return List.of(this.inputSlots.getItem(0));
    }

    protected boolean isValidBlock(BlockState pState) {
        return pState.is(BlockRegistry.REGISTER_LECTERN.get());
    }

    public RetireRegisterMenu(int pContainerId, Inventory pPlayerInventory) {
        this(pContainerId, pPlayerInventory, ContainerLevelAccess.NULL);
    }

    public RetireRegisterMenu(int pContainerId, Inventory pPlayerInventory, ContainerLevelAccess pAccess) {
        this(ContainerRegistry.RETIRE_REGISTER.get(), pContainerId, pPlayerInventory, pAccess);
    }

    public RetireRegisterMenu(@Nullable MenuType<?> pType, int pContainerId, Inventory pPlayerInventory,
            ContainerLevelAccess pAccess) {
        super(pType, pContainerId);
        this.access = pAccess;
        this.player = pPlayerInventory.player;
        this.addSlot(new Slot(this.inputSlots, 0, 44, 59));
        this.addSlot(new Slot(this.resultSlots, 1, 116, 59) {
            /**
             * Check if the stack is allowed to be placed in this slot, used for armor slots
             * as well as furnace fuel.
             */
            public boolean mayPlace(ItemStack p_39818_) {
                return false;
            }

            /**
             * Return whether this slot's stack can be taken from this slot.
             */
            public boolean mayPickup(Player p_39813_) {
                return RetireRegisterMenu.this.mayPickup(p_39813_, this.hasItem());
            }

            public void onTake(Player p_150604_, ItemStack p_150605_) {
                RetireRegisterMenu.this.onTake(p_150604_, p_150605_);
            }
        });

        for (int i = 0; i < 3; ++i) {
            for (int j = 0; j < 9; ++j) {
                this.addSlot(new Slot(pPlayerInventory, j + i * 9 + 9, 8 + j * 18, 94 + i * 18));
            }
        }

        for (int k = 0; k < 9; ++k) {
            this.addSlot(new Slot(pPlayerInventory, k, 8 + k * 18, 152));
        }
    }

    public void createResult() {
        if (player.level().isClientSide())
            return;

        ItemStack soul = this.inputSlots.getItem(0);
        if (soul.getItem() instanceof UmaSoulItem && !soul.has(DataComponentsTypeRegistry.RETIRE_SEED))
            soul.set(DataComponentsTypeRegistry.RETIRE_SEED, player.level().getRandom().nextInt());

        this.resultSlots.setItem(0, this.hasResult() ? getResultItem(soul.copy()) : ItemStack.EMPTY);
    }

    private ItemStack getResultItem(ItemStack soul) {
        List<UmaFactorStack> factors = createResultFactors(soul, ResultRankingUtils.getRanking(soul));
        RetireEvent.Pre evt = new RetireEvent.Pre(soul.get(DataComponentsTypeRegistry.RETIRE_SEED), factors, soul);
        if (NeoForge.EVENT_BUS.post(evt).isCanceled()) return ItemStack.EMPTY;

        return evt.getOutputStack();
    }

    private UmaFactorStack drawStatus(ItemStack soul, Random rand) {
        int[] stats = UmaSoulUtils.getProperty(soul).toArray();
        int roll = rand.nextInt(Arrays.stream(stats).sum());
        int index = 0;
        while (roll >= stats[index]) {
            roll -= stats[index];
            index++;
        }
        var factors = List.of(UmaFactorRegistry.SPEED_FACTOR, UmaFactorRegistry.STAMINA_FACTOR,
                UmaFactorRegistry.STRENGTH_FACTOR, UmaFactorRegistry.GUTS_FACTOR, UmaFactorRegistry.WISDOM_FACTOR);
        return new UmaFactorStack(factors.get(index).get(), rand.nextInt(stats[index] > 10 ? 3 : 2) + 1);
    }

    private UmaFactor drawRed(ItemStack soul, Random rand) {
        if (rand.nextDouble() >= UmapyoiConfig.APTITUDE_FACTOR_CHANCE.get()) {
            var extras = UmaFactorRegistry.REGISTRY.stream()
                    .filter(factor -> factor.getFactorType() == FactorType.EXTRASTATUS).toList();
            return extras.get(rand.nextInt(extras.size()));
        }

        Aptitude[] surfaces = UmaSoulUtils.getSurfaceAptitude(soul);
        Aptitude[] distances = UmaSoulUtils.getDistanceAptitude(soul);
        var aptitudes = UmaFactorRegistry.REGISTRY.stream()
                .filter(AptitudeFactor.class::isInstance).map(AptitudeFactor.class::cast).toList();
        int best = aptitudes.stream().mapToInt(factor -> factor.getGrade(surfaces, distances).ordinal()).max().orElseThrow();
        int minimum = Math.min(Aptitude.A.ordinal(), best);
        var choices = aptitudes.stream()
                .filter(factor -> factor.getGrade(surfaces, distances).ordinal() >= minimum).toList();
        return choices.get(rand.nextInt(choices.size()));
    }

    public List<UmaFactorStack> createResultFactors(ItemStack inputSoul, int ranking) {
        Random rand = new Random(inputSoul.get(DataComponentsTypeRegistry.RETIRE_SEED));
        UmaFactorStack blue = drawStatus(inputSoul, rand);
        UmaFactorStack red = new UmaFactorStack(drawRed(inputSoul, rand), rand.nextInt(ranking > 18 ? 3 : 2) + 1);
        List<UmaFactorStack> stackList = Lists.newArrayList(blue, red);
        ResourceLocation own = UmaSoulUtils.ownSkill(inputSoul, this.player.level());
        if (own != null && !own.equals(UmaSkillRegistry.CUSTOM_SKILL.getId())) {
            UmaFactorStack uniqueFactor = new UmaFactorStack(UmaFactorRegistry.UNIQUE_SKILL_FACTOR.get(), 1);
            uniqueFactor.getOrCreateTag().putString("skill", own.toString());
            stackList.add(uniqueFactor);
        }

        UmaFactorRegistry.REGISTRY.stream()
                .filter(fac -> fac.getFactorType() == FactorType.OTHER && !(fac instanceof SkillFactor))
                .forEach(fac -> {
                    int level = rand.nextInt(4);
                    if (level > 0)
                        stackList.add(new UmaFactorStack(fac, level));
                });

        UmaSoulUtils.getSkills(inputSoul).stream().filter(skill -> !skill.equals(own)).forEach(skill -> {
            if (!UmaSkillRegistry.REGISTRY.containsKey(skill) || !UmaSkillRegistry.REGISTRY.get(skill).isInheritable())
                return;
            int level = rand.nextInt(4);
            if (level == 0)
                return;
            UmaFactorStack factor = new UmaFactorStack(UmaFactorRegistry.SKILL_FACTOR.get(), level);
            factor.getOrCreateTag().putString("skill", skill.toString());
            stackList.add(factor);
        });
        return stackList;
    }

    /**
     * Callback for when the crafting matrix is changed.
     */
    @Override
    public void slotsChanged(Container pInventory) {
        super.slotsChanged(pInventory);
        if (pInventory == this.inputSlots) {
            this.createResult();
        }

    }

    /**
     * Called when the container is closed.
     */
    @Override
    public void removed(Player pPlayer) {
        super.removed(pPlayer);
        this.access.execute((level, pos) -> {
            this.clearContainer(pPlayer, this.inputSlots);
        });
    }

    /**
     * Determines whether supplied player can use this container
     */
    @Override
    public boolean stillValid(Player pPlayer) {
        return this.access.evaluate((level, pos) -> {
            return !this.isValidBlock(level.getBlockState(pos)) ? false
                    : pPlayer.distanceToSqr((double) pos.getX() + 0.5D, (double) pos.getY() + 0.5D,
                            (double) pos.getZ() + 0.5D) <= 64.0D;
        }, true);
    }

    /**
     * Handle when the stack in slot {@code index} is shift-clicked. Normally this
     * moves the stack between the player inventory and the other inventory(s).
     */
    @Override
    public ItemStack quickMoveStack(Player pPlayer, int pIndex) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(pIndex);
        if (slot != null && slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();
            if (pIndex == 1) {
                if (!this.moveItemStackTo(itemstack1, 2, 38, true)) {
                    return ItemStack.EMPTY;
                }

                slot.onQuickCraft(itemstack1, itemstack);
            } else if (pIndex != 0) {
                if (pIndex >= 2 && pIndex < 38) {
                    int i = 0;
                    if (!this.moveItemStackTo(itemstack1, i, 1, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            } else if (!this.moveItemStackTo(itemstack1, 2, 38, false)) {
                return ItemStack.EMPTY;
            }

            if (itemstack1.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (itemstack1.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(pPlayer, pIndex == 1 ? itemstack : itemstack1);
        }

        return itemstack;
    }
}
