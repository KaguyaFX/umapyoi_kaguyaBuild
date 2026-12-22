package net.tracen.umapyoi.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.race.RaceWorld;

/** Keeps the first-person view at a steady height above the drawn course as the player steps between tiles. */
@Mixin(Camera.class)
public abstract class SlopeCameraMixin {
    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    /** Only small differences between the player's footing and the drawn surface affect the view. */
    @Inject(method = "setup", at = @At("TAIL"))
    private void umapyoi$groundView(BlockGetter world, Entity entity, boolean detached, boolean reverse, float partialTick,
            CallbackInfo callback) {
        if (detached || !(entity instanceof LocalPlayer player) || !player.onGround() || player.isPassenger()
                || player.isSleeping() || player.isSpectator() || !RaceWorld.isRaceWorld(player.level()))
            return;

        Vec3 eye = getPosition();
        double feet = Mth.lerp(partialTick, player.yo, player.getY());
        BlockPos floor = BlockPos.containing(eye.x, feet - 1.0E-5, eye.z);
        if (!CourseSliceBlock.isTile(world, floor)) {
            if (CourseSliceBlock.isTile(world, floor.below()))
                floor = floor.below();
            else if (CourseSliceBlock.isTile(world, floor.above()))
                floor = floor.above();
            else
                return;
        }
        double adjustment = CourseSliceBlock.visibleY(world, floor, eye.x, eye.z) - feet;
        if (Math.abs(adjustment) <= 1.0 / 16)
            setPosition(eye.x, eye.y + adjustment, eye.z);
    }
}
