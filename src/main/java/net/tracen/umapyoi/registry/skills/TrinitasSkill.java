package net.tracen.umapyoi.registry.skills;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** From the Brink evolved, outside a race: Resistance for 30 s and Regeneration for 40 s, II; below 3/4 health III and a heal. */
public class TrinitasSkill extends UmaSkill {
    public TrinitasSkill(Builder builder) {
        super(builder);
    }

    @Override
    public void applySkill(Level level, LivingEntity user) {
        boolean hurt = user.getHealth() / user.getMaxHealth() < 0.75;
        int amplifier = hurt ? 2 : 1;
        user.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30 * 20, amplifier));
        user.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40 * 20, amplifier));
        if (hurt)
            user.addEffect(new MobEffectInstance(MobEffects.HEAL, 1, 1));
    }
}
