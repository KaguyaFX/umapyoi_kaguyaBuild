package net.tracen.umapyoi.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * A Pony camera. Held up (right click, kept down) it shows the viewfinder and slows the holder like a spyglass; the
 * wheel zooms and a left click takes a screenshot, all on the holder's own client (PonyCameraClient).
 */
public class PonyCameraItem extends Item {
    /** The zoom range. Below 1.0x is a second, wider lens: the wheel jumps between it and 1.0x. */
    private final float minZoom, maxZoom;

    public PonyCameraItem(float minZoom, float maxZoom) {
        super(new Properties().stacksTo(1));
        this.minZoom = minZoom;
        this.maxZoom = maxZoom;
    }

    public float minZoom() {
        return minZoom;
    }

    public float maxZoom() {
        return maxZoom;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.playSound(SoundEvents.SPYGLASS_USE, 1.0F, 1.0F);
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        entity.playSound(SoundEvents.SPYGLASS_STOP_USING, 1.0F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.umapyoi.pony_camera.zoom", zoomText(minZoom), zoomText(maxZoom))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.umapyoi.pony_camera.desc").withStyle(ChatFormatting.GRAY));
    }

    /** 0.8x, 1.0x, 16.0x. */
    public static String zoomText(float zoom) {
        return String.format(java.util.Locale.ROOT, "%.1fx", zoom);
    }
}
