package net.tracen.umapyoi.block.entity;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.ContainerSingleItem;
import net.tracen.umapyoi.block.JukeboxBlock;

/**
 * The Tracen jukebox's disc and song, as the vanilla jukebox keeps them. The song plays from the top half, so the
 * notes rise above the whole cabinet.
 */
public class TracenJukeboxBlockEntity extends BlockEntity implements Clearable, ContainerSingleItem.BlockContainerSingleItem {
    private ItemStack item = ItemStack.EMPTY;
    private final JukeboxSongPlayer songPlayer;

    public TracenJukeboxBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityRegistry.JUKEBOX.get(), pos, state);
        this.songPlayer = new JukeboxSongPlayer(this::onSongChanged, pos.above());
    }

    public JukeboxSongPlayer getSongPlayer() {
        return this.songPlayer;
    }

    /** Lights on while a song plays; neighbours hear about it for the redstone signal. */
    private void onSongChanged() {
        if (this.level == null)
            return;
        BlockState state = this.getBlockState();
        boolean playing = this.songPlayer.isPlaying();
        if (this.level.getBlockState(this.getBlockPos()) == state && state.getValue(JukeboxBlock.LIT) != playing)
            this.level.setBlock(this.getBlockPos(), state.setValue(JukeboxBlock.LIT, playing), 3);
        this.level.updateNeighborsAt(this.getBlockPos(), state.getBlock());
        this.setChanged();
    }

    private void notifyItemChanged(boolean hasRecord) {
        if (this.level != null && this.level.getBlockState(this.getBlockPos()) == this.getBlockState()) {
            this.level.setBlock(this.getBlockPos(), this.getBlockState().setValue(JukeboxBlock.HAS_RECORD, hasRecord), 2);
            this.level.gameEvent(GameEvent.BLOCK_CHANGE, this.getBlockPos(), GameEvent.Context.of(this.getBlockState()));
        }
    }

    public void popOutTheItem() {
        if (this.level == null || this.level.isClientSide)
            return;
        ItemStack stack = this.getTheItem();
        if (stack.isEmpty())
            return;
        this.removeTheItem();
        Vec3 at = Vec3.atLowerCornerWithOffset(this.getBlockPos(), 0.5, 1.01, 0.5).offsetRandom(this.level.random, 0.7F);
        ItemEntity entity = new ItemEntity(this.level, at.x(), at.y(), at.z(), stack.copy());
        entity.setDefaultPickUpDelay();
        this.level.addFreshEntity(entity);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, TracenJukeboxBlockEntity jukebox) {
        jukebox.songPlayer.tick(level, state);
    }

    public int getComparatorOutput() {
        return JukeboxSong.fromStack(this.level.registryAccess(), this.item).map(Holder::value).map(JukeboxSong::comparatorOutput)
                .orElse(0);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.item = tag.contains("RecordItem", 10) ? ItemStack.parse(registries, tag.getCompound("RecordItem")).orElse(ItemStack.EMPTY)
                : ItemStack.EMPTY;
        if (tag.contains("ticks_since_song_started", 4))
            JukeboxSong.fromStack(registries, this.item)
                    .ifPresent(song -> this.songPlayer.setSongWithoutPlaying(song, tag.getLong("ticks_since_song_started")));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.getTheItem().isEmpty())
            tag.put("RecordItem", this.getTheItem().save(registries));
        if (this.songPlayer.getSong() != null)
            tag.putLong("ticks_since_song_started", this.songPlayer.getTicksSinceSongStarted());
    }

    @Override
    public ItemStack getTheItem() {
        return this.item;
    }

    @Override
    public ItemStack splitTheItem(int amount) {
        ItemStack stack = this.item;
        this.setTheItem(ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setTheItem(ItemStack stack) {
        this.item = stack;
        boolean hasRecord = !this.item.isEmpty();
        Optional<Holder<JukeboxSong>> song = JukeboxSong.fromStack(this.level.registryAccess(), this.item);
        this.notifyItemChanged(hasRecord);
        if (hasRecord && song.isPresent())
            this.songPlayer.play(this.level, song.get());
        else
            this.songPlayer.stop(this.level, this.getBlockState());
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public BlockEntity getContainerBlockEntity() {
        return this;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.has(DataComponents.JUKEBOX_PLAYABLE) && this.getItem(slot).isEmpty();
    }

    @Override
    public boolean canTakeItem(Container target, int slot, ItemStack stack) {
        return target.hasAnyMatching(ItemStack::isEmpty);
    }
}
