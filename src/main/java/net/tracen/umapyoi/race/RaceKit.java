package net.tracen.umapyoi.race;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.item.ItemRegistry;

/**
 * What everyone who comes to a race is lent: a phone, a spyglass, and the way out, a door in the last hotbar slot
 * that goes home. For a runner whose entry is settled that is giving up, so it takes sneaking too. Whoever may skip
 * a meeting ahead ({@link RaceMeeting#mayHurry}) also gets a clock for it. Whoever brought a Pony camera gets one
 * of that kind too (one of each kind, however many they had). Runners hand it all in at the stalls and get it
 * again when the result is out.
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
final class RaceKit {
    private static final String TAG = "umapyoi_race_kit";
    private static final String EXIT_TAG = "umapyoi_race_exit";
    private static final String HURRY_TAG = "umapyoi_race_hurry";
    private static final int PHONE_SLOT = 0;
    private static final int SPYGLASS_SLOT = 1;
    private static final int CAMERA_SLOT = 2;
    private static final int HURRY_SLOT = 7;
    /** Which bringable things the player had on the way in, kept as long as their things are in keeping. */
    private static final String BROUGHT = "umapyoi_race_brought";
    private static final int EXIT_SLOT = 8;

    private RaceKit() {
    }

    static void give(ServerPlayer player) {
        // Whoever still has their things on them (they couldn't be put in keeping) is sent back anyway.
        if (!RaceStash.marked(player))
            return;
        if (player.getInventory().getItem(EXIT_SLOT).isEmpty())
            player.getInventory().setItem(EXIT_SLOT, named(marked(new ItemStack(Items.OAK_DOOR), EXIT_TAG),
                    "umapyoi.meeting.exit", Component.translatable("umapyoi.meeting.exit.hint")));
        lend(player, new ItemStack(ItemRegistry.RACE_PHONE.get()), PHONE_SLOT);
        lend(player, new ItemStack(Items.SPYGLASS), SPYGLASS_SLOT);
        int slot = CAMERA_SLOT;
        for (Item item : brought(player))
            lend(player, new ItemStack(item), slot++);
        giveHurry(player);
    }

    /** Things a player may bring in: they get one of each kind they had, lent like the rest. */
    private static List<Item> bringable() {
        return List.of(ItemRegistry.PONY_CAMERA.get(), ItemRegistry.PONY_TELEPHOTO_CAMERA.get());
    }

    /** On the way in, before their things go into keeping: which bringable things they carry. */
    static void noteBrought(ServerPlayer player) {
        ListTag brought = new ListTag();
        for (Item item : bringable())
            if (player.getInventory().hasAnyMatching(stack -> stack.is(item)) || player.containerMenu.getCarried().is(item))
                brought.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()));
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(BROUGHT, brought);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Their things are back: nothing brought any more. */
    static void forgetBrought(ServerPlayer player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.remove(BROUGHT);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static List<Item> brought(ServerPlayer player) {
        ListTag brought = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(BROUGHT, Tag.TAG_STRING);
        List<Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < brought.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(brought.getString(i));
            Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
            if (item != null && bringable().contains(item))
                items.add(item);
        }
        return items;
    }

    /** The clock that skips the meeting ahead, while it can be and for whoever may. */
    static void giveHurry(ServerPlayer player) {
        if (!RaceMeeting.hurryable() || !RaceMeeting.mayHurry(player))
            return;
        Inventory inventory = player.getInventory();
        if (inventory.contains(RaceKit::isHurry))
            return;
        String name = RaceMeeting.hurriesToTalk() ? "umapyoi.meeting.hurry.talk" : "umapyoi.meeting.hurry";
        ItemStack stack = named(marked(new ItemStack(Items.CLOCK), TAG, HURRY_TAG), name,
                Component.translatable(name + ".hint", RaceMeeting.hurrySeconds()));
        if (inventory.getItem(HURRY_SLOT).isEmpty())
            inventory.setItem(HURRY_SLOT, stack);
        else
            inventory.add(stack);
    }

    private static void lend(ServerPlayer player, ItemStack stack, int slot) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
            if (inventory.getItem(i).is(stack.getItem()))
                return;
        marked(stack, TAG);
        if (inventory.getItem(slot).isEmpty())
            inventory.setItem(slot, stack);
        else
            inventory.add(stack);
    }

    private static ItemStack marked(ItemStack stack, String... tags) {
        CompoundTag data = new CompoundTag();
        for (String tag : tags)
            data.putBoolean(tag, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    private static ItemStack named(ItemStack stack, String name, Component hint) {
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable(name).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.YELLOW)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(hint.copy().withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)))));
        return stack;
    }

    /** Takes it all back. */
    static void take(ServerPlayer player) {
        remove(player, stack -> has(stack, TAG) || has(stack, EXIT_TAG));
    }

    /** Takes the clock off a player: the meeting was skipped ahead, or it's too late for that. */
    static void takeHurry(ServerPlayer player) {
        remove(player, RaceKit::isHurry);
    }

    /** A new clock for whoever has one, when entries close: it goes on to the stalls from now. */
    static void renewHurry(ServerPlayer player) {
        if (!player.getInventory().contains(RaceKit::isHurry))
            return;
        takeHurry(player);
        giveHurry(player);
    }

    private static void remove(ServerPlayer player, Predicate<ItemStack> which) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (which.test(inventory.getItem(slot)))
                inventory.setItem(slot, ItemStack.EMPTY);
        if (which.test(player.containerMenu.getCarried()))
            player.containerMenu.setCarried(ItemStack.EMPTY);
    }

    static boolean isHurry(ItemStack stack) {
        return has(stack, HURRY_TAG);
    }

    private static boolean has(ItemStack stack, String tag) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(tag);
    }

    // ---- using it

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickItem event) {
        use(event, event);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        use(event, event);
    }

    private static void use(PlayerInteractEvent event, ICancellableEvent cancel) {
        ItemStack stack = event.getItemStack();
        boolean exit = has(stack, EXIT_TAG);
        if (!RaceWorld.isRaceWorld(event.getLevel()) || !exit && !isHurry(stack))
            return;
        cancel.setCanceled(true);
        if (event instanceof PlayerInteractEvent.RightClickItem item)
            item.setCancellationResult(InteractionResult.SUCCESS);
        else if (event instanceof PlayerInteractEvent.RightClickBlock block)
            block.setCancellationResult(InteractionResult.SUCCESS);
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        if (exit)
            goHome(player);
        else
            hurry(player);
    }

    private static void goHome(ServerPlayer player) {
        if (RaceMeeting.bound(player)) {
            player.displayClientMessage(Component.translatable("umapyoi.meeting.exit.racing").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (RaceMeeting.committed(player) && !player.isShiftKeyDown()) {
            player.displayClientMessage(Component.translatable("umapyoi.meeting.exit.sneak").withStyle(ChatFormatting.RED), true);
            return;
        }
        // Not in the middle of handling the click.
        player.server.tell(new TickTask(player.server.getTickCount() + 1, () -> {
            if (!player.hasDisconnected())
                RaceMeeting.leave(player);
        }));
    }

    private static void hurry(ServerPlayer player) {
        Component problem = RaceMeeting.hurry(player);
        if (problem != null)
            player.displayClientMessage(problem.copy().withStyle(ChatFormatting.RED), true);
    }

    /** It isn't thrown away: back into the pocket. */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        ItemStack stack = event.getEntity().getItem();
        if (!(event.getPlayer() instanceof ServerPlayer player) || !RaceWorld.isRaceWorld(player.level())
                || !has(stack, TAG) && !has(stack, EXIT_TAG))
            return;
        event.setCanceled(true);
        player.getInventory().add(stack.copy());
    }
}
