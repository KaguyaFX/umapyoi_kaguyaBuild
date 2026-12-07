package net.tracen.umapyoi.registry.skills;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** Speed at a set level for a set time, whatever the skill's own level (survival side). */
public class FixedSpeedSkill extends UmaSkill {
    private final int amplifier, ticks;

    /** @param amplifier 0 = Speed I, 1 = Speed II */
    public FixedSpeedSkill(Builder builder, int amplifier, int ticks) {
        super(builder);
        this.amplifier = amplifier;
        this.ticks = ticks;
    }

    @Override
    public void applySkill(Level level, LivingEntity user) {
        user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, amplifier));
    }
}
