package net.tracen.umapyoi.registry.skills;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** Prepared to Die evolved, outside a race: Speed III and Strength III for 15 s. */
public class DeterminationSkill extends UmaSkill {
    public DeterminationSkill(Builder builder) {
        super(builder);
    }

    @Override
    public void applySkill(Level level, LivingEntity user) {
        user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 15 * 20, 2));
        user.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 15 * 20, 2));
    }
}
