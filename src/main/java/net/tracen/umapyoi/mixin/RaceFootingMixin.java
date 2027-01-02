package net.tracen.umapyoi.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.tracen.umapyoi.race.RaceWorld;

/**
 * The game steps up once a tick, and a runner going uphill at an angle to the blocks often meets two of the course's low
 * steps in one tick: she would stop dead at the second. In the race world a player tries again for the rest of the way.
 */
@Mixin(Entity.class)
public abstract class RaceFootingMixin {
    @Shadow
    public abstract Level level();

    @Shadow
    public abstract AABB getBoundingBox();

    @Shadow
    public abstract void setBoundingBox(AABB box);

    @Shadow
    private Vec3 collide(Vec3 wanted) {
        throw new AssertionError();
    }

    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void umapyoi$stepAgain(Vec3 wanted, CallbackInfoReturnable<Vec3> callback) {
        if (!((Object) this instanceof Player) || !RaceWorld.isRaceWorld(level()))
            return;
        Vec3 got = callback.getReturnValue();
        Vec3 rest = new Vec3(wanted.x - got.x, 0, wanted.z - got.z);
        boolean stopped = Mth.equal(got.x, 0) && Mth.equal(got.z, 0), there = Mth.equal(rest.x, 0) && Mth.equal(rest.z, 0);
        if (stopped || there)
            return;
        AABB box = getBoundingBox();
        setBoundingBox(box.move(got));
        Vec3 more = collide(rest);
        setBoundingBox(box);
        callback.setReturnValue(got.add(more));
    }
}
