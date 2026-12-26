package net.tracen.umapyoi.container;

import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.tracen.umapyoi.advancements.trigger.UmapyoiActionTrigger;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.events.SkillEvent;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.SkillBookItem;
import net.tracen.umapyoi.item.UmaSoulItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.CustomSkill;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * The skill learning table. A skill book and carrot jewels teach a soul a skill: a plain or special one costs
 * {@link #COST}, an upper one needs its lower skill already and costs {@link #UPPER_COST} (it takes the lower
 * one's place). A strange carrot jewel evolves one of the soul's skills that has an evolution, picked in the
 * list. Both need the wisdom the new skill asks for. A picked skill can also be forgotten, at no cost.
 */
public class SkillLearningMenu extends AbstractContainerMenu {
    public static final int BOOK = 0, JEWELS = 1, STRANGE = 2, SOUL = 3;
    public static final int COST = 3, UPPER_COST = 2;
    public static final int BUTTON_LEARN = 0, BUTTON_EVOLVE = 1, BUTTON_FORGET = 2;
    public static final int BUTTON_TABLE = 3, BUTTON_OWN = 4, BUTTON_PICK = 10;

    private final ContainerLevelAccess access;
    private final Container container = new SimpleContainer(4) {
        @Override
        public void setChanged() {
            super.setChanged();
            SkillLearningMenu.this.slotsChanged(this);
        }
    };
    /** The soul's skill picked in the list, or -1. */
    private final DataSlot picked = DataSlot.standalone();
    private final Level level;
    private boolean ownPage;
    private ItemStack lastSoul = ItemStack.EMPTY;

    public SkillLearningMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public SkillLearningMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(ContainerRegistry.SKILL_LEARNING_TABLE.get(), id);
        this.access = access;
        this.level = inventory.player.level();
        this.addSlot(new LearningSlot(BOOK, 27) {
            @Override
            public boolean mayPlace(@Nonnull ItemStack stack) {
                return stack.getItem() instanceof SkillBookItem;
            }
        });
        this.addSlot(new LearningSlot(JEWELS, 49) {
            @Override
            public boolean mayPlace(@Nonnull ItemStack stack) {
                return stack.is(ItemRegistry.JEWEL.get());
            }
        });
        this.addSlot(new LearningSlot(STRANGE, 101) {
            @Override
            public boolean mayPlace(@Nonnull ItemStack stack) {
                return stack.is(ItemRegistry.STRANGE_JEWEL.get());
            }
        });
        this.addSlot(new Slot(this.container, SOUL, 189, 19) {
            @Override
            public boolean mayPlace(@Nonnull ItemStack stack) {
                return isSoul(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                this.addSlot(inventorySlot(inventory, 9 + row * 9 + column, 8 + column * 18, 140 + row * 18));
        for (int column = 0; column < 9; column++)
            this.addSlot(inventorySlot(inventory, column, 8 + column * 18, 198));
        this.picked.set(-1);
        this.addDataSlot(this.picked);
    }

    /** Materials stay in the table while the other page is open. */
    private abstract class LearningSlot extends Slot {
        LearningSlot(int index, int y) {
            super(SkillLearningMenu.this.container, index, 9, y);
        }

        @Override
        public boolean isActive() {
            return !ownPage;
        }
    }

    private Slot inventorySlot(Inventory inventory, int index, int x, int y) {
        return new Slot(inventory, index, x, y) {
            @Override
            public boolean isActive() {
                return !ownPage || !canSetOwn();
            }
        };
    }

    public boolean ownPage() {
        return this.ownPage;
    }

    public boolean canSetOwn() {
        return isSoul(this.soul()) && CustomSkill.canSet(this.soul(), this.level);
    }

    public static boolean isSoul(ItemStack stack) {
        return stack.getItem() instanceof UmaSoulItem && stack.has(DataComponentsTypeRegistry.UMADATA_TRAINING);
    }

    public ItemStack soul() {
        return this.container.getItem(SOUL);
    }

    public ItemStack book() {
        return this.container.getItem(BOOK);
    }

    public int jewels() {
        return this.container.getItem(JEWELS).getCount();
    }

    public boolean hasStrangeJewel() {
        return !this.container.getItem(STRANGE).isEmpty();
    }

    public int picked() {
        return this.picked.get();
    }

    @Override
    public void slotsChanged(@Nonnull Container container) {
        super.slotsChanged(container);
        // Another soul: nothing of hers is picked.
        if (!ItemStack.isSameItemSameComponents(this.soul(), this.lastSoul)
                && !(isSoul(this.soul()) && isSoul(this.lastSoul) && UmaSoulUtils.getName(this.soul()).equals(UmaSoulUtils.getName(this.lastSoul))))
            this.picked.set(-1);
        this.lastSoul = this.soul().copy();
    }

    // ---- what can be done

    @Nullable
    private static ResourceLocation lowerOf(ResourceLocation upper) {
        for (var entry : UmaSkillRegistry.REGISTRY.entrySet())
            if (upper.equals(entry.getValue().getUpperSkill()))
                return entry.getKey().location();
        return null;
    }

    /** What would be learned from the book in the table, and why not; {@code skill} is null without a book. */
    public record Learn(@Nullable UmaSkill skill, @Nullable ResourceLocation id, int cost, boolean wisdomOk, boolean jewelsOk,
            @Nullable Component problem) {
        public boolean ok() {
            return skill != null && problem == null && wisdomOk && jewelsOk;
        }
    }

    public Learn learnCheck() {
        ItemStack book = this.book();
        if (!(book.getItem() instanceof SkillBookItem item))
            return new Learn(null, null, 0, false, false, null);
        UmaSkill skill = item.getSkill(book);
        ResourceLocation id = UmaSkillRegistry.REGISTRY.getKey(skill);
        ResourceLocation lower = lowerOf(id);
        int cost = lower != null ? UPPER_COST : COST;
        ItemStack soul = this.soul();
        if (!isSoul(soul))
            return new Learn(skill, id, cost, false, false, Component.translatable("gui.umapyoi.skill_table.no_soul"));
        boolean wisdomOk = UmaSoulUtils.getProperty(soul).wisdom() >= skill.getRequiredWisdom();
        boolean jewelsOk = this.jewels() >= cost;
        Component problem = null;
        if (!skill.isLearnable())
            problem = Component.translatable("gui.umapyoi.skill_table.cannot_learn");
        else if (skill.getRarity() == SkillRarity.EVOLVED)
            problem = Component.translatable("gui.umapyoi.skill_table.evolved_only");
        else if (UmaSkillUtils.hasLearnedSkill(soul, id))
            problem = Component.translatable("gui.umapyoi.skill_table.learned");
        else if (better(soul, id) != null)
            problem = Component.translatable("gui.umapyoi.skill_table.has_better", UmaSkillUtils.name(soul, better(soul, id)));
        else if (lower != null && !UmaSkillUtils.hasLearnedSkill(soul, lower))
            problem = Component.translatable("gui.umapyoi.skill_table.needs_lower", UmaSkillUtils.name(soul, lower));
        else if (lower == null && !UmaSoulUtils.hasEmptySkillSlot(soul))
            problem = Component.translatable("gui.umapyoi.skill_table.full");
        return new Learn(skill, id, cost, wisdomOk, jewelsOk, problem);
    }

    /** A skill she has that this one would only be a step down to (its upper skill, or what that evolved into). */
    @Nullable
    private static ResourceLocation better(ItemStack soul, ResourceLocation id) {
        UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
        ResourceLocation next = skill == null ? null : skill.getUpperSkill() != null ? skill.getUpperSkill() : skill.getEvolution();
        for (int i = 0; next != null && i < 4; i++) {
            if (UmaSkillUtils.hasLearnedSkill(soul, next))
                return next;
            UmaSkill step = UmaSkillRegistry.REGISTRY.get(next);
            next = step == null ? null : step.getUpperSkill() != null ? step.getUpperSkill() : step.getEvolution();
        }
        return null;
    }

    /** What the picked skill would evolve into, and why not; {@code into} is null if there's nothing to show. */
    public record Evolve(@Nullable ResourceLocation from, @Nullable UmaSkill into, boolean wisdomOk, @Nullable Component problem) {
        public boolean ok() {
            return into != null && problem == null && wisdomOk;
        }
    }

    public Evolve evolveCheck() {
        ItemStack soul = this.soul();
        List<ResourceLocation> skills = isSoul(soul) ? UmaSoulUtils.getSkills(soul) : List.of();
        int index = this.picked();
        ResourceLocation from = index >= 0 && index < skills.size() ? skills.get(index) : null;
        UmaSkill skill = from == null ? null : UmaSkillRegistry.REGISTRY.get(from);
        UmaSkill into = skill == null || skill.getEvolution() == null ? null : UmaSkillRegistry.REGISTRY.get(skill.getEvolution());
        if (!this.hasStrangeJewel())
            return new Evolve(from, into, false, Component.translatable("gui.umapyoi.skill_table.no_strange"));
        if (from == null)
            return new Evolve(null, null, false, Component.translatable("gui.umapyoi.skill_table.pick"));
        if (into == null)
            return new Evolve(from, null, false, Component.translatable("gui.umapyoi.skill_table.cannot_evolve", UmaSkillUtils.name(soul, from)));
        if (!into.isLearnable())
            return new Evolve(from, into, false, Component.translatable("gui.umapyoi.skill_table.cannot_learn"));
        boolean wisdomOk = UmaSoulUtils.getProperty(soul).wisdom() >= into.getRequiredWisdom();
        Component problem = UmaSkillUtils.hasLearnedSkill(soul, skill.getEvolution())
                ? Component.translatable("gui.umapyoi.skill_table.learned") : null;
        return new Evolve(from, into, wisdomOk, problem);
    }

    /** Whether the skill in this row of the list could be evolved now (a strange jewel is in). */
    public boolean canEvolve(int index) {
        List<ResourceLocation> skills = isSoul(this.soul()) ? UmaSoulUtils.getSkills(this.soul()) : List.of();
        if (!this.hasStrangeJewel() || index < 0 || index >= skills.size())
            return false;
        UmaSkill skill = UmaSkillRegistry.REGISTRY.get(skills.get(index));
        return skill != null && skill.getEvolution() != null && UmaSkillRegistry.REGISTRY.get(skill.getEvolution()).isLearnable()
                && !UmaSkillUtils.hasLearnedSkill(this.soul(), skill.getEvolution());
    }

    /** The picked skill, or null. */
    @Nullable
    public ResourceLocation pickedSkill() {
        List<ResourceLocation> skills = isSoul(this.soul()) ? UmaSoulUtils.getSkills(this.soul()) : List.of();
        return this.picked() >= 0 && this.picked() < skills.size() ? skills.get(this.picked()) : null;
    }

    /** Whether the picked skill can be forgotten: not her own, nor a unique one, nor the last she has. */
    public boolean canForget() {
        ResourceLocation id = this.pickedSkill();
        if (id == null || UmaSoulUtils.getSkills(this.soul()).size() == 1 || id.equals(UmaSoulUtils.ownSkill(this.soul(), this.level)))
            return false;
        UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
        return skill == null || skill.getRarity() != SkillRarity.UNIQUE;
    }

    // ---- doing it

    @Override
    public boolean clickMenuButton(@Nonnull Player player, int id) {
        if (id == BUTTON_TABLE || id == BUTTON_OWN) {
            this.ownPage = id == BUTTON_OWN;
            return true;
        }
        if (this.ownPage)
            return false;
        if (id >= BUTTON_PICK) {
            int index = id - BUTTON_PICK;
            int count = isSoul(this.soul()) ? UmaSoulUtils.getSkills(this.soul()).size() : 0;
            this.picked.set(index < count && index != this.picked() ? index : -1);
            return true;
        }
        if (id == BUTTON_LEARN)
            return this.learn(player);
        if (id == BUTTON_EVOLVE)
            return this.evolve(player);
        if (id == BUTTON_FORGET)
            return this.forget(player);
        return false;
    }

    public void setOwn(Player player, CustomSkill skill) {
        if (!this.ownPage || !this.canSetOwn() || !this.stillValid(player))
            return;
        ItemStack soul = this.soul().copy();
        if (!CustomSkill.set(soul, skill, this.level))
            return;
        this.container.setItem(SOUL, soul);
        this.access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, player.getSoundSource(), 1F, 1F));
    }

    private boolean learn(Player player) {
        Learn learn = this.learnCheck();
        if (!learn.ok())
            return false;
        ItemStack soul = this.soul().copy();
        ResourceLocation lower = lowerOf(learn.id());
        int at = lower == null ? -1 : UmaSoulUtils.getSkills(soul).indexOf(lower);
        if (at >= 0)
            UmaSoulUtils.setSkill(soul, at, learn.id());
        else
            UmaSoulUtils.addSkill(soul, learn.id());
        NeoForge.EVENT_BUS.post(new SkillEvent.LearnSkillEvent(learn.id(), soul));
        this.container.removeItem(BOOK, 1);
        this.container.removeItem(JEWELS, learn.cost());
        this.container.setItem(SOUL, soul);
        UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.LEARN_SKILL);
        this.access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, player.getSoundSource(), 1F, 1F));
        return true;
    }

    private boolean evolve(Player player) {
        Evolve evolve = this.evolveCheck();
        if (!evolve.ok())
            return false;
        ItemStack soul = this.soul().copy();
        ResourceLocation into = UmaSkillRegistry.REGISTRY.getKey(evolve.into());
        UmaSoulUtils.setSkill(soul, this.picked(), into);
        NeoForge.EVENT_BUS.post(new SkillEvent.LearnSkillEvent(into, soul));
        this.container.removeItem(STRANGE, 1);
        this.lastSoul = soul.copy();
        this.container.setItem(SOUL, soul);
        UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.LEARN_SKILL);
        this.access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, player.getSoundSource(), 1F, 1.3F));
        return true;
    }

    private boolean forget(Player player) {
        if (!this.canForget())
            return false;
        ItemStack soul = this.soul().copy();
        UmaSoulUtils.removeSkill(soul, this.picked());
        this.picked.set(-1);
        this.container.setItem(SOUL, soul);
        this.access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, player.getSoundSource(), 1F, 0.8F));
        return true;
    }

    @Override
    public boolean stillValid(@Nonnull Player player) {
        return stillValid(this.access, player, BlockRegistry.SKILL_LEARNING_TABLE.get());
    }

    @Override
    public void clicked(int index, int button, ClickType type, Player player) {
        if (index < 0 || this.slots.get(index).isActive())
            super.clicked(index, button, type, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }

    @Nonnull
    @Override
    public ItemStack quickMoveStack(@Nonnull Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.isActive() || !slot.hasItem() || this.ownPage && !isSoul(slot.getItem()))
            return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index <= SOUL) {
            if (!this.moveItemStackTo(stack, 4, 40, true))
                return ItemStack.EMPTY;
        } else {
            int to = isSoul(stack) ? SOUL : stack.getItem() instanceof SkillBookItem ? BOOK
                    : stack.is(ItemRegistry.JEWEL.get()) ? JEWELS : stack.is(ItemRegistry.STRANGE_JEWEL.get()) ? STRANGE : -1;
            if (to < 0 || !this.moveItemStackTo(stack, to, to + 1, false))
                return ItemStack.EMPTY;
        }
        if (stack.isEmpty())
            slot.set(ItemStack.EMPTY);
        else
            slot.setChanged();
        return before;
    }

    @Override
    public void removed(@Nonnull Player player) {
        super.removed(player);
        this.access.execute((level, pos) -> this.clearContainer(player, this.container));
    }
}
